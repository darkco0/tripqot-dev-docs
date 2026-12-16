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

        // 管理者の「新着」は非公開旅程も含む全件スキャンで、上位のほとんどが非公開。
        // 「非公開」ボタンは他人の公開/限定公開の旅程でだけ出るため、先頭から順にカードを開いて探す。
        let hide = app.buttons["非公開"]
        var tried: [String] = []
        for index in 0..<12 {
            guard openPlanCard(index: index) else { break }
            // 詳細を開けたかを戻るボタンの出現で確認する（開けていないと「非公開」も出ない）。
            guard app.buttons["backButton"].waitForExistence(timeout: 30) else { continue }
            tried.append(detailOwnerText())
            // サムネイルが大きいと「非公開」が画面外になるため、スクロールしながら探す。
            if waitForButton(hide, timeout: 15, swipes: 2) { break }
            tapWhenReady(app.buttons["backButton"])
        }
        XCTAssertTrue(
            hide.exists,
            "管理者用の「非公開」ボタンが表示されませんでした。開いた旅程の作者: \(tried.joined(separator: " / "))"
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
        return by.exists ? by.label : "(作者不明)"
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
    ///
    /// SwiftUI の大きな Button は中心が画面外だと `isHittable=false` になり、
    /// 座標タップも accessibility frame が画面外を指すため空振りしやすい。
    /// そこで「画面内に入り実際にタップできる状態」になるまでスクロールしてからタップする。
    @discardableResult
    private func openPlanCard(index: Int) -> Bool {
        let cards = app.buttons.matching(identifier: "planCard")
        guard waitUntil(timeout: 120, { cards.count > index }) else {
            return false
        }
        let card = cards.element(boundBy: index)
        guard card.exists else { return false }

        for _ in 0..<8 where !card.isHittable {
            app.swipeUp()
            if !card.exists { return false }
        }
        if card.isHittable {
            card.tap()
            return true
        }
        // どうしても画面内に入らない場合は、要素と画面の重なりの中央を座標タップする。
        let visible = card.frame.intersection(app.frame)
        guard !visible.isNull, visible.width > 40, visible.height > 40 else { return false }
        app.coordinate(withNormalizedOffset: .zero)
            .withOffset(CGVector(dx: visible.midX, dy: visible.midY))
            .tap()
        return true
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
