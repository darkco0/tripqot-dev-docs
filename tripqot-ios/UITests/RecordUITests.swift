import XCTest

/// App Store 審査提出用の操作録画シナリオ。
///
/// GitHub Actions の macOS ランナー上で iPhone シミュレータを起動し、
/// `xcrun simctl io <udid> recordVideo` でシミュレータ画面を録画しながら
/// 下記シナリオを自動操作する（実行手順は `.github/workflows/ios-record.yml`）。
///
///   testRegister   … ユーザー登録（Cognito は自動確認のため入力のみで完了）
///   testWithdrawal … ユーザー退会（設定 → アカウント削除（退会）→ 退会を申請）
///   testReport     … 通報（旅程詳細 → 通報 → 通報する）
///   testAdminHide  … 屏蔽 ＝ 管理者（admin）による旅程の非公開化
///
/// 実際のバックエンド（Cognito / AppSync / S3）へ接続するため、
/// 新規登録は毎回ユニークなユーザーを作成し、退会もその使い捨てアカウントで行う。
final class RecordUITests: XCTestCase {

    /// 新規登録に使うパスワード（Cognito ポリシー: 8 文字以上・英大文字/小文字/数字を含む）。
    private let defaultPassword = "Tripqot1"

    /// 管理者アカウント（通報後の旅程を非公開化するデモ用）。
    /// CI では GitHub Secret を `TEST_RUNNER_TRIPQOT_ADMIN_*` で渡せば上書きされる。
    private var adminUsername: String { envOr("TRIPQOT_ADMIN_USERNAME", "admin") }
    private var adminPassword: String { envOr("TRIPQOT_ADMIN_PASSWORD", "jOMk19r3fJFt") }

    private var app: XCUIApplication!

    private func envOr(_ key: String, _ fallback: String) -> String {
        if let value = ProcessInfo.processInfo.environment[key], !value.isEmpty {
            return value
        }
        return fallback
    }

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launch()
        // 起動直後の初期表示（下部タブ）が出るまで待つ。
        XCTAssertTrue(app.buttons["ホーム"].waitForExistence(timeout: 90), "アプリの起動に失敗しました")
    }

    // MARK: - ① ユーザー登録

    func testRegister() throws {
        ensureSignedOut()
        openAccountTab()

        let user = uniqueUsername()
        fillSignUpForm(user: user, email: "\(user)@example.com", password: defaultPassword)

        tapWhenReady(app.buttons["新規登録"])
        // 登録直後にも iOS の「パスワードを保存しますか？」が出る（全画面を覆うため必ず閉じる）。
        dismissPasswordSavePrompt(timeout: 25)
        XCTAssertTrue(
            app.buttons["ログアウト"].waitForExistence(timeout: 120),
            "新規登録後にプロフィール画面が表示されませんでした。画面テキスト: \(visibleTexts())"
        )
        // 録画に完了状態を残す。
        Thread.sleep(forTimeInterval: 4)
    }

    // MARK: - ② ユーザー退会

    func testWithdrawal() throws {
        registerFreshUserAndSignIn()

        tapWhenReady(app.buttons["設定"])
        tapWhenReady(app.buttons["アカウント削除（退会）"])
        tapWhenReady(app.buttons["退会する"])

        let confirm = app.alerts.buttons["退会を申請"]
        XCTAssertTrue(confirm.waitForExistence(timeout: 30), "退会確認アラートが表示されませんでした")
        confirm.tap()
        // 申請後はログアウトしてホームへ戻る（完了メッセージのスナックバーを録画）。
        Thread.sleep(forTimeInterval: 8)
    }

    // MARK: - ③ 通報

    func testReport() throws {
        // 使い捨ての新規ユーザーでログイン（自分の旅程が無いので他人の旅程を開ける）。
        registerFreshUserAndSignIn()
        openHomeTab()

        // 実際に見えているカードを開く（LazyVStack の都合で index:0 は画面外のことがある）。
        XCTAssertTrue(
            openVisiblePlanDetail(),
            "旅程詳細を開けませんでした。カード: \(cardSummary())"
        )

        let report = app.buttons["通報"]
        XCTAssertTrue(
            waitForButton(report, timeout: 90, swipes: 3),
            "「通報」リンクが表示されませんでした（\(detailStateText())）"
        )
        tapWhenReady(report)

        chooseReportReason("誹謗中傷・嫌がらせ")

        let submit = app.buttons["通報する"]
        XCTAssertTrue(submit.waitForExistence(timeout: 30), "「通報する」ボタンが表示されませんでした")
        tapWhenReady(submit)
        Thread.sleep(forTimeInterval: 8)
    }

    // MARK: - ④ 屏蔽（管理者による非公開化）

    func testAdminHide() throws {
        ensureSignedOut()
        openAccountTab()
        signIn(user: adminUsername, password: adminPassword)
        openHomeTab()
        // 念のためもう一度確認する（保存ダイアログが遅れて出ると以降の操作が全部奪われる）。
        dismissPasswordSavePrompt(timeout: 5)

        // タップできない原因の切り分け用に、ホームのカード状態をログへ残す。
        dumpState("ホーム到着直後")

        // 「非公開」ボタンは他人の公開・限定公開の旅程にだけ出る。
        // 管理者の「新着」一覧は非公開旅程も含むため、公開旅程しか返らない
        // 都道府県検索で一覧を切り替えてから、確実に対象を探す。
        searchPublicPlansByPrefecture("東京都")

        let hide = app.buttons["非公開"]
        let report = app.buttons["通報"]
        var tried: [String] = []
        var found = false

        for _ in 0..<10 {
            guard let card = topVisibleCard() else {
                scrollHome()
                continue
            }
            let label = String(card.label.prefix(24))
            if openCard(card) {
                // 他人の旅程の詳細が読み込まれると「通報」リンクが出る。
                let loaded = waitForButton(report, timeout: 25, swipes: 2)
                if loaded, hide.exists || waitForButton(hide, timeout: 12, swipes: 2) {
                    tried.append("\(label) → 詳細OK・非公開あり")
                    found = true
                    break
                }
                tried.append("\(label) → \(loaded ? "詳細OK・非公開なし" : "詳細NG(\(detailStateText()))")")
                tapWhenReady(app.buttons["backButton"])
            } else {
                tried.append("\(label) → 開けず rect=\(card.frame)")
            }
            scrollHome()
        }

        XCTAssertTrue(
            found,
            "管理者用の「非公開」ボタンが表示されませんでした。開いた旅程: \(tried.joined(separator: " ／ "))"
        )
        tapWhenReady(hide)

        let confirm = app.alerts.buttons["非公開にする"]
        XCTAssertTrue(confirm.waitForExistence(timeout: 30), "非公開の確認アラートが表示されませんでした")
        confirm.tap()
        Thread.sleep(forTimeInterval: 8)
    }

    // MARK: - シナリオ共通

    /// Cognito 上で一意になるようタイムスタンプを付けたユーザー名（先頭は英字）。
    private func uniqueUsername() -> String {
        "ci" + String(Int(Date().timeIntervalSince1970))
    }

    /// 使い捨ての新規ユーザーを登録してログイン状態にする。
    /// まれに登録が完了しないことがあるため、1 回だけ再試行する（使い捨てアカウントなので重複は無害）。
    private func registerFreshUserAndSignIn() {
        for attempt in 0..<2 {
            ensureSignedOut()
            openAccountTab()
            let user = uniqueUsername()
            fillSignUpForm(user: user, email: "\(user)@example.com", password: defaultPassword)
            tapWhenReady(app.buttons["新規登録"])
            // 登録直後にも iOS の「パスワードを保存しますか？」が出る（全画面を覆うため必ず閉じる）。
            dismissPasswordSavePrompt(timeout: 25)
            if app.buttons["ログアウト"].waitForExistence(timeout: 120) {
                return
            }
            XCTAssertLessThan(
                attempt, 1,
                "新規登録に失敗しました。画面テキスト: \(visibleTexts())"
            )
        }
    }

    /// 未ログイン状態にする（ログイン済みならログアウト）。
    /// ログアウトは Cognito へのトークン失効要求を伴い、完了まで数十秒かかることがある。
    /// 完了するとアプリはホームタブへ戻るため、アカウントタブを開き直してログインフォームを確認する。
    private func ensureSignedOut() {
        openAccountTab()
        guard app.buttons["ログアウト"].waitForExistence(timeout: 15) else {
            // すでに未ログイン（ログインフォームが出ている）。
            return
        }
        tapWhenReady(app.buttons["ログアウト"])

        let deadline = Date().addingTimeInterval(150)
        while Date() < deadline {
            openAccountTab()
            if app.buttons["ログイン"].waitForExistence(timeout: 5) { return }
        }
        XCTAssertTrue(app.buttons["ログイン"].exists, "ログアウトに失敗しました")
    }

    /// 新規登録フォーム（ユーザー名 / パスワード / メール / 規約同意）を入力する。
    private func fillSignUpForm(user: String, email: String, password: String) {
        typeInto(app.textFields["ユーザー名"], text: user)
        typeInto(app.secureTextFields["パスワード"], text: password)

        // メール欄で改行を送ると単一行 TextField のキーボードが閉じる。
        let emailField = app.textFields["メールアドレス（新規登録時・必須）"]
        XCTAssertTrue(emailField.waitForExistence(timeout: 30), "メールアドレス欄がありません")
        bringIntoView(emailField)
        emailField.tap()
        emailField.typeText(email + "\n")

        // 利用規約への同意（新規登録ボタンの有効化に必須）。
        let toggle = app.switches.element(boundBy: 0)
        XCTAssertTrue(toggle.waitForExistence(timeout: 30), "利用規約の同意トグルがありません")
        bringIntoView(toggle)
        if (toggle.value as? String) != "1" {
            toggle.tap()
        }
        XCTAssertTrue(
            waitUntil(timeout: 10) { app.buttons["新規登録"].isEnabled },
            "利用規約に同意しても新規登録ボタンが有効になりません"
        )
    }

    /// ログイン／新規登録の送信後に iOS が出す「パスワードを保存しますか？」を閉じる。
    ///
    /// このダイアログは画面全体を覆うため、開いたままにすると以降のタップ / スワイプが
    /// すべてダイアログに奪われ、アプリ側は何も反応しなくなる（録画も台無しになる）。
    /// アプリ自身が保持している場合と SpringBoard が表示する場合の両方を確認する。
    private func dismissPasswordSavePrompt(timeout: TimeInterval) {
        let labels = ["Not Now", "後で", "保存しない", "今はしない"]
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let targets: [XCUIApplication] = [app, springboard]
        let deadline = Date().addingTimeInterval(timeout)
        repeat {
            for target in targets {
                for label in labels {
                    let button = target.buttons[label]
                    if button.exists {
                        if button.isHittable {
                            button.tap()
                        } else {
                            button.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
                        }
                        return
                    }
                }
            }
            Thread.sleep(forTimeInterval: 0.5)
        } while Date() < deadline
    }

    /// 既存アカウントでログインする。
    ///
    /// まれに 1 回のタップでログインが成立しないことがある（エラー表示も出ずフォームのまま）。
    /// その場合はアプリを再起動して再試行する（Amplify が保存済みセッションを復元していれば
    /// そのままログイン状態になる）。
    private func signIn(user: String, password: String) {
        for attempt in 0..<3 {
            if attempt > 0 {
                app.terminate()
                app.launch()
                XCTAssertTrue(app.buttons["ホーム"].waitForExistence(timeout: 90), "アプリの再起動に失敗しました")
            }
            openAccountTab()
            if app.buttons["ログアウト"].waitForExistence(timeout: 15) {
                // すでにログイン済み（保存済みセッションの復元を含む）。
                return
            }

            let userField = app.textFields["ユーザー名"]
            XCTAssertTrue(userField.waitForExistence(timeout: 30), "ユーザー名欄がありません")
            typeInto(userField, text: user)

            let passwordField = app.secureTextFields["パスワード"]
            XCTAssertTrue(passwordField.waitForExistence(timeout: 30), "パスワード欄がありません")
            bringIntoView(passwordField)
            passwordField.tap()
            passwordField.typeText(password + "\n")

            tapWhenReady(app.buttons["ログイン"])
            // iOS が「パスワードを保存しますか？」を出すと全画面を覆い、以降の操作が奪われる。
            dismissPasswordSavePrompt(timeout: 20)
            if app.buttons["ログアウト"].waitForExistence(timeout: 60) {
                return
            }
        }
        XCTAssertTrue(
            app.buttons["ログアウト"].exists,
            "ログインに失敗しました。画面テキスト: \(visibleTexts())"
        )
    }

    /// 通報理由を選ぶ（インライン Picker はボタン/静的テキストのどちらでも拾う）。
    private func chooseReportReason(_ label: String) {
        let asButton = app.buttons[label]
        if asButton.waitForExistence(timeout: 6) {
            asButton.tap()
            return
        }
        let asText = app.staticTexts[label]
        if asText.waitForExistence(timeout: 6) {
            asText.tap()
        }
    }

    // MARK: - 要素操作ヘルパー

    /// 失敗の切り分け用に、現在画面に見えているテキスト（エラーメッセージ等）を列挙する。
    private func visibleTexts() -> String {
        let labels = app.staticTexts.allElementsBoundByIndex
            .filter { $0.exists }
            .map { $0.label }
            .filter { !$0.isEmpty }
        return labels.joined(separator: " ／ ")
    }

    /// ボタンが現れるまで待つ。見つからない場合は詳細画面を少しスクロールして再確認する
    /// （LazyVStack は画面外の行を accessibility tree に載せないため）。
    @discardableResult
    private func waitForButton(_ element: XCUIElement, timeout: TimeInterval, swipes: Int) -> Bool {
        if element.waitForExistence(timeout: timeout) { return true }
        for _ in 0..<swipes {
            dragUp()
            if element.waitForExistence(timeout: 4) { return true }
        }
        return element.exists
    }

    private func openHomeTab() {
        let tab = app.buttons["ホーム"]
        XCTAssertTrue(tab.waitForExistence(timeout: 30), "ホームタブがありません")
        tab.tap()
    }

    private func openAccountTab() {
        let tab = app.buttons["アカウント"]
        XCTAssertTrue(tab.waitForExistence(timeout: 30), "アカウントタブがありません")
        tab.tap()
    }

    /// いま見えている旅程カードを上から順に開き、詳細（戻るボタン）が出たら true。
    ///
    /// `element(boundBy:)` で index 指定すると LazyVStack が保持している画面外のカードを
    /// 掴んでしまい、タップが空振りする（見えている先頭は `topVisibleCard()` で選ぶ）。
    @discardableResult
    private func openVisiblePlanDetail(maxAttempts: Int = 8) -> Bool {
        for _ in 0..<maxAttempts {
            if let card = topVisibleCard(), openCard(card) { return true }
            scrollHome()
        }
        return false
    }

    /// カードを開く。SwiftUI の大きな Button は中心が画面外だと `isHittable=false` になり、
    /// 要素タップも座標タップも空振りしやすいため、複数の方法を順に試す。
    /// 成否は旅程詳細（戻るボタン）の出現で判定する。
    @discardableResult
    private func openCard(_ card: XCUIElement) -> Bool {
        guard card.exists else { return false }
        if card.isHittable {
            card.tap()
            if waitForDetail(timeout: 10) { return true }
        }
        return tapVisiblePortion(of: card)
    }

    /// カードの「見えている部分」を座標タップする。
    ///
    /// カード中心は画面外を指すことが多く、また中央付近は他の要素（キーボード等）に
    /// 掛かることがあるため、上端寄り → 中央の順に試す。
    @discardableResult
    private func tapVisiblePortion(of card: XCUIElement) -> Bool {
        guard card.exists else { return false }
        let visible = card.frame.intersection(safeContentFrame)
        guard !visible.isNull, visible.width > 40, visible.height > 20 else { return false }
        let x = visible.midX
        for y in [visible.minY + 24, visible.midY] {
            let clamped = min(max(y, safeContentFrame.minY + 8), safeContentFrame.maxY - 8)
            app.coordinate(withNormalizedOffset: .zero)
                .withOffset(CGVector(dx: x, dy: clamped))
                .tap()
            if waitForDetail(timeout: 8) { return true }
        }
        return false
    }

    /// 画面の上寄りを下から上へドラッグしてリストを 1 画面弱送る。
    /// `swipeUp()` は画面中央〜下部を使うためキーボード等に奪われることがある。
    private func dragUp(fromY: CGFloat = 470, toY: CGFloat = 200) {
        let mid = app.frame.midX
        let origin = app.coordinate(withNormalizedOffset: .zero)
        origin.withOffset(CGVector(dx: mid, dy: fromY))
            .press(forDuration: 0.08, thenDragTo: origin.withOffset(CGVector(dx: mid, dy: toY)))
    }

    /// ホームのリストを下へ送る。
    private func scrollHome() {
        dragUp()
    }

    /// 都道府県検索で「公開旅程だけ」の一覧へ切り替える。
    ///
    /// 管理者の「新着」一覧は非公開旅程も含むため、そのままでは「非公開」ボタンの出る
    /// 旅程（他人の公開・限定公開）に当たらないことがある。都道府県検索は公開旅程しか
    /// 返らないので、ここで一覧を置き換える。結果が得られない場合は何もせず元の一覧を使う。
    private func searchPublicPlansByPrefecture(_ prefecture: String) {
        guard app.buttons["都道府県"].waitForExistence(timeout: 20) else { return }
        tapWhenReady(app.buttons["都道府県"])

        // ピッカー（シート）のリスト項目はボタン／静的テキストのどちらでも拾う。
        let asButton = app.buttons[prefecture]
        if asButton.waitForExistence(timeout: 20) {
            tapWhenReady(asButton)
        } else if app.staticTexts[prefecture].waitForExistence(timeout: 10) {
            tapWhenReady(app.staticTexts[prefecture])
        } else {
            if app.buttons["閉じる"].exists { tapWhenReady(app.buttons["閉じる"]) }
            return
        }

        // 検索結果のカードが出るまで待つ。出なければ元の一覧のまま進む。
        let cards = app.buttons.matching(identifier: "planCard")
        if waitUntil(timeout: 60, { cards.count > 0 }) { return }
        if app.buttons["検索をクリア"].exists { tapWhenReady(app.buttons["検索をクリア"]) }
    }

    /// 詳細画面が読み込めなかった時の手がかりになる文言を返す（診断用）。
    /// 表示中のテキストをそのまま返すので、エラー文言（旅程を表示できませんでした 等）も拾える。
    private func detailStateText() -> String {
        let texts = app.staticTexts.allElementsBoundByIndex
            .filter { $0.exists }
            .map { $0.label }
            .filter { !$0.isEmpty }
        if texts.isEmpty { return "画面不明" }
        return String(texts.joined(separator: "|").prefix(200))
    }

    /// 失敗の切り分け用に、画面の状態（キーボード/アラート/要素ツリー）をログへ残す。
    private func dumpState(_ label: String) {
        print("[RecordUITests] === \(label) ===")
        print("[RecordUITests] cards:\n\(cardSummary())")
        print("[RecordUITests] keyboards=\(app.keyboards.count) alerts=\(app.alerts.count) sheets=\(app.sheets.count)")
        print("[RecordUITests] tree:\n\(String(app.debugDescription.prefix(8000)))")
    }


    /// いまツリーに載っている planCard のうち、いちばん上に見えているもの。
    /// スクロールでリストが動くとインデックスがずれるため、常に「見えている先頭」を対象にする。
    private func topVisibleCard() -> XCUIElement? {
        let cards = app.buttons.matching(identifier: "planCard")
        var best: XCUIElement?
        var bestMinY = CGFloat.greatestFiniteMagnitude
        for i in 0..<12 {
            // カードは遅延生成・追加読み込みで増減するため、都度件数を確認する。
            guard i < cards.count else { break }
            let candidate = cards.element(boundBy: i)
            guard candidate.exists else { continue }
            let frame = candidate.frame
            guard !frame.isNull, frame.height > 0 else { continue }
            let intersects = frame.minY < safeContentFrame.maxY && frame.maxY > safeContentFrame.minY
            if intersects, frame.minY < bestMinY {
                bestMinY = frame.minY
                best = candidate
            }
        }
        return best
    }

    /// 旅程詳細が開いたか（戻るボタンの出現で判定）。
    private func waitForDetail(timeout: TimeInterval) -> Bool {
        app.buttons["backButton"].waitForExistence(timeout: timeout)
    }

    /// ホームのカード状態をログへ出す（タップできない原因の切り分け用）。
    private func cardSummary() -> String {
        let cards = app.buttons.matching(identifier: "planCard")
        var lines: [String] = ["count=\(cards.count) safeContent=\(safeContentFrame)"]
        for i in 0..<8 {
            guard i < cards.count else { break }
            let card = cards.element(boundBy: i)
            guard card.exists else {
                lines.append("#\(i) (gone)")
                continue
            }
            lines.append("#\(i) hit=\(card.isHittable) rect=\(card.frame)")
        }
        return lines.joined(separator: "\n")
    }

    private func typeInto(_ element: XCUIElement, text: String) {
        XCTAssertTrue(element.waitForExistence(timeout: 30), "入力欄が見つかりません")
        tapElement(element)
        element.typeText(text)
    }

    /// 画面上部のバーと下部タブを除いた「実際にタップできる領域」。
    private var safeContentFrame: CGRect {
        let screen = app.frame
        let top = screen.minY + 116
        let bottom = screen.maxY - 116
        return CGRect(
            x: screen.minX,
            y: top,
            width: screen.width,
            height: max(bottom - top, 1)
        )
    }

    /// 要素が画面内に入るまでスクロールする。
    ///
    /// 上部バー（戻るボタン等）や下部タブの要素は元から画面内にあるため、
    /// ここではスクロールしない。画面外に完全に出ている場合だけスワイプする。
    private func bringIntoView(_ element: XCUIElement, maxSwipes: Int = 8) {
        guard element.exists else { return }
        let screen = app.frame
        var previous = CGRect.null
        for _ in 0..<maxSwipes {
            let frame = element.frame
            // 画面内に少しでも入っていればスクロール不要。
            if frame.maxY > screen.minY && frame.minY < screen.maxY {
                return
            }
            if frame.maxY <= screen.minY {
                // 要素は画面より上にある → 下へスクロール（下スワイプ）。
                app.swipeDown()
            } else {
                // 要素は画面より下にある → 上へスクロール（上スワイプ）。
                app.swipeUp()
            }
            // スワイプしても位置が変わらないなら、それ以上スワイプしても無駄。
            if frame == previous { return }
            previous = frame
        }
    }

    private func tapWhenReady(_ element: XCUIElement, timeout: TimeInterval = 30) {
        tapElement(element, timeout: timeout)
    }

    /// 要素をタップする。
    ///
    /// SwiftUI の大きな Button（旅程カード等）は XCUITest から `isHittable=false`
    /// （`Computed hit point {-1, -1}`）と判定されることがある。これは要素の中心が
    /// 画面外（上部バーや下部タブの下など）にあるためで、その場合は「要素」と
    /// 「タップ可能領域」の重なりの中央を座標タップする（要素の中心をタップすると
    /// 画面外を指してしまうため）。
    private func tapElement(_ element: XCUIElement, timeout: TimeInterval = 30) {
        XCTAssertTrue(element.waitForExistence(timeout: timeout), "要素が見つかりません")

        // 通常のボタン（戻るボタン等）はそのままタップできる。
        if element.isHittable {
            element.tap()
            return
        }

        // 画面外に完全に出ている場合だけスクロールして再判定する。
        bringIntoView(element)
        if element.isHittable {
            element.tap()
            return
        }

        // SwiftUI の大きな Button は isHittable=false（中心が画面外）になるため座標タップする。
        let frame = element.frame
        guard frame.height > 0, frame.width > 0 else {
            element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
            return
        }
        let screen = app.frame
        let content = safeContentFrame
        let top = max(frame.minY, content.minY)
        let bottom = min(frame.maxY, content.maxY)
        let targetY: CGFloat
        if bottom > top {
            // 要素と「タップ可能領域」の重なりのうち、上寄りを狙う。
            // 中央（特に下端寄り）だと下部タブに隠れてタップが届かないことがある。
            targetY = min(top + 24, (top + bottom) / 2)
        } else {
            // 上部バー / 下部タブなど安全領域の外にある要素は、要素自身の中央（画面内）を狙う。
            targetY = min(max(frame.midY, screen.minY + 4), screen.maxY - 4)
        }
        let dy = (targetY - frame.minY) / frame.height
        element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: min(max(dy, 0.02), 0.98))).tap()
    }

    @discardableResult
    private func waitUntil(timeout: TimeInterval, _ condition: () -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            if condition() { return true }
            Thread.sleep(forTimeInterval: 0.4)
        }
        return condition()
    }
}
