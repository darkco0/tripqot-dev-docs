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

        openPlanCard(index: 0)
        // 旅程詳細が開けたことを戻るボタンの出現で確認する（開けていないと通報リンクも出ない）。
        XCTAssertTrue(
            app.buttons["backButton"].waitForExistence(timeout: 60),
            "旅程詳細を開けませんでした"
        )

        let report = app.buttons["通報"]
        XCTAssertTrue(report.waitForExistence(timeout: 90), "「通報」リンクが表示されませんでした")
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

        // タップできない原因の切り分け用に、ホームのカード状態をログへ残す。
        print("[RecordUITests] home frame=\(app.frame)")
        print("[RecordUITests] cards:\n\(cardSummary())")

        // 「非公開」ボタンは他人の公開/限定公開の旅程でだけ出る。
        // 管理者の「新着」先頭は公開旅程なので、まず最上部のカードを開く。
        // 開けなかった／非公開でない場合は下へスクロールして次のカードを試す。
        let hide = app.buttons["非公開"]
        var tried: [String] = []
        var found = false

        for _ in 0..<10 {
            guard let card = topVisibleCard() else { break }
            let label = String(card.label.prefix(30))
            guard openCard(card) else {
                print("[RecordUITests] open failed: label=\(label) rect=\(card.frame) hittable=\(card.isHittable)")
                app.swipeUp()
                continue
            }
            tried.append(detailOwnerText())
            // サムネイルが大きいと「非公開」が画面外になるため、スクロールしながら探す。
            if hide.exists || waitForButton(hide, timeout: 12, swipes: 2) {
                found = true
                break
            }
            tapWhenReady(app.buttons["backButton"])
            app.swipeUp()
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

    /// 開いている旅程詳細の投稿者表示（「by ○○」）。診断用。
    private func detailOwnerText() -> String {
        let by = app.staticTexts
            .matching(NSPredicate(format: "label BEGINSWITH %@", "by "))
            .firstMatch
        if by.exists { return by.label }
        // 他人の非公開旅程は取得できず「旅程が見つかりません。」になる（非公開ボタンも出ない）。
        if app.staticTexts["旅程が見つかりません。"].exists { return "(旅程が見つかりません)" }
        return "(作者不明)"
    }

    /// ボタンが現れるまで待つ。見つからない場合は詳細画面を少しスクロールして再確認する
    /// （LazyVStack は画面外の行を accessibility tree に載せないため）。
    @discardableResult
    private func waitForButton(_ element: XCUIElement, timeout: TimeInterval, swipes: Int) -> Bool {
        if element.waitForExistence(timeout: timeout) { return true }
        for _ in 0..<swipes {
            app.swipeUp()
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

    /// ホームの旅程カード（PlanOverviewCard）をインデックス指定で開く。開けたら true。
    @discardableResult
    private func openPlanCard(index: Int) -> Bool {
        let cards = app.buttons.matching(identifier: "planCard")
        guard waitUntil(timeout: 120, { cards.count > index }) else {
            return false
        }
        return openCard(cards.element(boundBy: index))
    }

    /// カードを開く。SwiftUI の大きな Button は中心が画面外だと `isHittable=false` になり、
    /// 要素タップも座標タップも空振りしやすいため、複数の方法を順に試す。
    /// 成否は旅程詳細（戻るボタン）の出現で判定する。
    @discardableResult
    private func openCard(_ card: XCUIElement) -> Bool {
        guard card.exists else { return false }
        if card.isHittable {
            card.tap()
            if waitForDetail(timeout: 12) { return true }
        }
        // まだなら「画面内に見えている部分」を座標タップする（事前スクロールはしない）。
        if tapVisiblePortion(of: card), waitForDetail(timeout: 12) { return true }
        return false
    }

    /// カードとタップ可能領域の重なりの中央を座標タップする。
    /// カード中心は画面外を指すことが多い（ホームはカード上部に検索欄などがあり、
    /// カードが画面外へはみ出す）ため、実際に見えている範囲の中央を狙う。
    @discardableResult
    private func tapVisiblePortion(of card: XCUIElement) -> Bool {
        guard card.exists else { return false }
        let visible = card.frame.intersection(safeContentFrame)
        guard !visible.isNull, visible.width > 40, visible.height > 40 else { return false }
        // 上部バー / 下部タブに掛からないよう、タップ可能領域内に収める。
        let x = visible.midX
        let y = min(max(visible.midY, safeContentFrame.minY + 40), safeContentFrame.maxY - 40)
        app.coordinate(withNormalizedOffset: .zero)
            .withOffset(CGVector(dx: x, dy: y))
            .tap()
        return true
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
