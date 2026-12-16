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

        let hide = app.buttons["非公開"]
        // 先頭のカードが admin 自身の旅程だと「非公開」が出ないため、数枚試す。
        for index in 0..<3 {
            openPlanCard(index: index)
            if hide.waitForExistence(timeout: 30) { break }
            tapWhenReady(app.buttons["backButton"])
        }
        XCTAssertTrue(hide.exists, "管理者用の「非公開」ボタンが表示されませんでした")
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
    /// ログアウトするとアプリはホームタブへ戻るため、アカウントタブを開き直して確認する。
    private func ensureSignedOut() {
        for _ in 0..<4 {
            openAccountTab()
            guard app.buttons["ログアウト"].waitForExistence(timeout: 10) else { return }
            tapWhenReady(app.buttons["ログアウト"])
            // ログアウト完了（ホームタブへ戻る）まで少し待つ。
            Thread.sleep(forTimeInterval: 3)
        }
        openAccountTab()
        XCTAssertTrue(app.buttons["ログイン"].waitForExistence(timeout: 60), "ログアウトに失敗しました")
    }

    /// 新規登録フォーム（ユーザー名 / パスワード / メール / 規約同意）を入力する。
    private func fillSignUpForm(user: String, email: String, password: String) {
        typeInto(app.textFields["ユーザー名"], text: user)
        typeInto(app.secureTextFields["パスワード"], text: password)

        // メール欄で改行を送ると単一行 TextField のキーボードが閉じる。
        let emailField = app.textFields["メールアドレス（新規登録時・必須）"]
        XCTAssertTrue(emailField.waitForExistence(timeout: 30), "メールアドレス欄がありません")
        scrollToVisible(emailField)
        emailField.tap()
        emailField.typeText(email + "\n")

        // 利用規約への同意（新規登録ボタンの有効化に必須）。
        let toggle = app.switches.element(boundBy: 0)
        XCTAssertTrue(toggle.waitForExistence(timeout: 30), "利用規約の同意トグルがありません")
        scrollToVisible(toggle)
        if (toggle.value as? String) != "1" {
            toggle.tap()
        }
        XCTAssertTrue(
            waitUntil(timeout: 10) { app.buttons["新規登録"].isEnabled },
            "利用規約に同意しても新規登録ボタンが有効になりません"
        )
    }

    /// 既存アカウントでログインする。
    private func signIn(user: String, password: String) {
        let userField = app.textFields["ユーザー名"]
        XCTAssertTrue(userField.waitForExistence(timeout: 30), "ユーザー名欄がありません")
        typeInto(userField, text: user)

        let passwordField = app.secureTextFields["パスワード"]
        XCTAssertTrue(passwordField.waitForExistence(timeout: 30), "パスワード欄がありません")
        scrollToVisible(passwordField)
        passwordField.tap()
        passwordField.typeText(password + "\n")

        tapWhenReady(app.buttons["ログイン"])
        XCTAssertTrue(
            app.buttons["ログアウト"].waitForExistence(timeout: 120),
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

    /// ホームの旅程カード（PlanOverviewCard）をインデックス指定で開く。
    private func openPlanCard(index: Int) {
        let cards = app.buttons.matching(identifier: "planCard")
        XCTAssertTrue(
            waitUntil(timeout: 120) { cards.count > index },
            "旅程カードが読み込まれませんでした (index: \(index))"
        )
        let card = cards.element(boundBy: index)
        tapRobustly(card)
    }

    private func typeInto(_ element: XCUIElement, text: String) {
        XCTAssertTrue(element.waitForExistence(timeout: 30), "入力欄が見つかりません")
        tapRobustly(element)
        element.typeText(text)
    }

    /// 要素が画面内（上下に余白を残した範囲）に収まるまでスクロールする。
    /// `isHittable` は SwiftUI の Button で誤って false を返すことがあるため、
    /// 判定には要素のフレーム位置（座標）を使い、上下どちらへスワイプするかも位置で決める。
    private func scrollToVisible(_ element: XCUIElement, maxSwipes: Int = 12) {
        guard element.exists else { return }
        var swipes = 0
        while swipes < maxSwipes {
            let frame = element.frame
            let screen = app.frame
            if frame.minY >= screen.minY + 70 && frame.maxY <= screen.maxY - 70 {
                return
            }
            if frame.maxY <= screen.minY + 40 {
                // 要素は画面より上にある → 上へスクロール（下スワイプ）。
                app.swipeDown()
            } else {
                // 要素は画面より下にある → 下へスクロール（上スワイプ）。
                app.swipeUp()
            }
            swipes += 1
        }
    }

    private func tapWhenReady(_ element: XCUIElement, timeout: TimeInterval = 30) {
        XCTAssertTrue(element.waitForExistence(timeout: timeout), "要素が見つかりません")
        tapRobustly(element)
    }

    /// 要素をタップする。SwiftUI の Button は XCUITest から `isHittable=false`（hit point {-1,-1}）
    /// と誤判定されることがあるため、その場合は hit-point 計算を避けた座標タップを使う。
    private func tapRobustly(_ element: XCUIElement) {
        scrollToVisible(element)
        if element.isHittable {
            element.tap()
        } else {
            element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        }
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
