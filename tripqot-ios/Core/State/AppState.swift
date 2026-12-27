import Foundation
import Observation
import Amplify
import AWSCognitoAuthPlugin

// MARK: - 画面補助型（Android AppViewModel.kt 冒頭の data class に対応）

/// AI チャットの1メッセージ。
struct ChatMessage: Identifiable, Sendable {
    let id = UUID()
    let fromUser: Bool
    let text: String
}

/// 掲示板トップの階層（親チャンネル + 子チャンネル）。
struct BbsTopChannel: Identifiable, Sendable {
    var id: String { channel.channelId ?? UUID().uuidString }
    let channel: BbsChannel
    let children: [BbsChannel]
}

/// 新規旅程作成のリクエスト。
struct NewTripPlanRequest: Sendable {
    let name: String
    let days: Int
    let startAt: String
    let expenses: Int?
    let expensesUnit: String
    let description: String
}

/// コメント欄を開いている地点（spot）。掲示板システムを routeID/spotId で流用する。
struct SpotCommentTarget: Sendable, Hashable {
    let ownername: String
    let tripPlanID: String
    let routeID: String
    let spotId: String
    let spotName: String
}

/// クイック作成用の写真1枚分（Web版 create-button.tsx の PhotoInfo 相当）。
struct QuickPhoto: Sendable {
    let id: String
    let input: PhotoInput

    var dateTime: Date? { input.dateTime }
    /// 撮影日時（EXIF）。無い場合はファイル更新日時で代用する。
    var effectiveDate: Date {
        dateTime ?? Date(timeIntervalSince1970: TimeInterval(input.lastModifiedSec))
    }
    var lat: Double? { input.latitude }
    var lng: Double? { input.longitude }
}

/// クイック作成で生成したルート群と、写真から判定した国。
struct QuickRoutes {
    let routes: [[String: Any?]]
    let country: String?
}

/// クイック作成のルート1日分の生成結果。
struct QuickRouteResult {
    let route: [String: Any?]
    let country: String?
}

/// アプリ全体の画面状態と業務ロジック。
/// Android 版 `ui/AppViewModel.kt` の全状態・操作を 1 つの `@Observable` クラスへ移植したもの。
@MainActor
@Observable
final class AppState {

    /// アプリ全体で共有するシングルトン。
    static let shared = AppState()

    let repo = Repository.shared

    // ---- ナビゲーション ----
    var routeStack: [AppRoute] = [.home]

    var route: AppRoute { routeStack.last ?? .home }
    var canGoBack: Bool { routeStack.count > 1 }

    func navigate(_ r: AppRoute) {
        // 一覧画面(ホーム/いいね/コメント)から別画面(旅程詳細など)へ進む時、戻ったらスクロール位置を復元する合図を立てる。
        // 復元先は「今その画面を離れる時点」の位置を控えておく(戻り先で再描画されても値が変わらないように)。
        if route == .home {
            restoreHomeScroll = true
            restoreHomeTargetIndex = homeScrollIndex
        }
        if route == .likedPlans {
            restoreLikedPlansScroll = true
            restoreLikedPlansTargetIndex = likedPlansScrollIndex
        }
        if route == .commentedPlans {
            restoreCommentedPlansScroll = true
            restoreCommentedPlansTargetIndex = commentedPlansScrollIndex
        }
        routeStack.append(r)
    }

    func goBack() {
        if routeStack.count > 1 { routeStack.removeLast() }
    }

    /// 現在の画面を置き換えて遷移する。編集画面→プレビューのように戻したくない場合に使う。
    func replaceTop(_ r: AppRoute) {
        if routeStack.isEmpty {
            routeStack = [r]
        } else {
            routeStack[routeStack.count - 1] = r
        }
    }

    /// 下部タブの切り替え（履歴をリセットしてそのタブのルートへ）。
    func selectTab(_ r: AppRoute) {
        routeStack = [r]
        // タブ切替は先頭表示なのでスクロール復元はしない
        restoreHomeScroll = false
        restoreLikedPlansScroll = false
        restoreCommentedPlansScroll = false
        if r == .home { refreshHome() }
        refreshNotificationBadge()
    }

    /// ホーム画面を現在の並びに応じて読み込み直す。
    /// `selectTab` と `.refreshable` から同期的に呼ばれるため、非 async のまま内部で Task を起動する。
    func refreshHome() {
        Task { @MainActor in
            if !searchQuery.isEmpty {
                searchPlans(query: searchQuery, type: searchType)
            } else if plansOrderBy == "recommend" {
                await loadRecommendPlans()
            } else if plansOrderBy == "my" {
                await loadMyTabPlans()
            } else {
                await loadPlans()
            }
        }
    }

    // ---- 認証 ----
    var username: String?
    var authBusy = false
    var authMessage: String?
    var needConfirm = false
    /// 起動時の認証状態判定が完了したかどうか。
    /// 未判定のうちにログイン画面を出すとログイン済みユーザーにも一瞬ちらつくため、
    /// 判定完了までは待機表示にする（`RootView` 参照）。
    var authChecked = false
    /// ログイン/登録成功直後、システムパスワードマネージャへ保存を促すための一時値。
    var pendingPasswordSave: (user: String, password: String)?

    func clearPendingPasswordSave() { pendingPasswordSave = nil }

    // ---- タイムライン（公開旅程） ----
    var plans: [TripPlanOverview] = []
    var plansBusy = false
    var plansLoadingMore = false
    var plansHasMore = true
    var plansError: String?
    var plansPage = 1
    var plansTotal = 0
    var plansOrderBy = "firstPublishedOn"
    /// 先頭ページの取得（またはキャッシュ復元）が終わるまで追記読み込みを禁止する。
    var allowLoadMore = false
    /// 新しい要求で古い応答を破棄するための世代番号。
    var plansLoadToken = 0

    // ---- プロフィール（個人画面） ----
    var profile: UserProfile?
    var statistics: UserStatistics?
    var avatarUrl: String?
    var myPlans: [TripPlanOverview] = []
    var myPoints: Int?
    var profileBusy = false
    var profileError: String?

    // ---- AI チャット ----
    var messages: [ChatMessage] = []
    var chatBusy = false
    var chatError: String?
    var aiChannelId: String?
    var aiTopicId: String?
    var aiOwnername: String?

    // ---- 旅程詳細 ----
    var detailPlan: TripPlan?
    var detailBusy = false
    var detailError: String?
    var detailMessage: String?
    var detailAccessCode: String?

    // ---- 旅程作成 ----
    var createBusy = false
    var createError: String?

    // ---- クイック作成（写真から自動作成） ----
    var quickCreateBusy = false
    var quickCreateMessage: String?
    var quickCreateProgress: Float = 0
    var quickCreateError: String?
    var quickCreatedPlanId: String?

    // ---- 旅程編集 ----
    var editPlan: TripPlan?
    var editBusy = false
    var editError: String?
    var editMessage: String?

    // ---- 通知 ----
    var notifications: [AppNotification] = []
    var notificationsBusy = false
    var notificationsError: String?
    var hasUnreadNotifications = false

    // ---- 掲示板（BBS） ----
    var bbsTopChannels: [BbsTopChannel] = []
    var bbsBusy = false
    var bbsError: String?
    var bbsChildChannels: [BbsChannel] = []
    var bbsTopics: [BbsTopic] = []
    var bbsTopicsBusy = false
    var bbsTopicsError: String?
    var bbsPosts: [BbsPost] = []
    var bbsPostsBusy = false
    var bbsPostsError: String?
    var bbsPostBusy = false
    var bbsPostMessage: String?

    // ---- ユーザページ（他人・自分のプロフィール） ----
    var userPageUser: UserProfile?
    var userPageStatistics: UserStatistics?
    var userPagePlans: [TripPlanOverview] = []
    var userPageAvatar: String?
    var userPageBusy = false
    var userPageError: String?

    // ---- 旅程のコメント ----
    var planComments: [BbsPost] = []
    var planCommentsBusy = false
    var planCommentsError: String?
    var planCommentSending = false
    var planCommentMessage: String?

    // ---- 地点（spot）のコメント & AI 質問 ----
    var spotCommentTarget: SpotCommentTarget?
    var spotComments: [BbsPost] = []
    var spotCommentsBusy = false
    var spotCommentsError: String?
    var spotCommentSending = false
    var spotCommentMessage: String?
    /// "routeID/spotId" -> コメント件数
    var spotCommentCounts: [String: Int] = [:]

    // ---- 旅程の翻訳 ----
    var translatedPlan: TripPlan?
    var translateTarget: String?
    var translateBusy = false
    var translateError: String?

    // ---- ホームのスクロール位置 ----
    var homeScrollIndex = 0
    var homeScrollOffset = 0
    /// ホーム並びタブを切り替えるたびに +1。リストを先頭へ戻す合図。
    var homeOrderEpoch = 0
    /// 旅程詳細などからホームへ戻った時にスクロール位置を復元する合図。
    var restoreHomeScroll = false
    /// 復元先(ホームを離れた時点の先頭カード位置)。復元処理はこの値だけを見る。
    var restoreHomeTargetIndex = 0

    func saveHomeScroll(index: Int, offset: Int) {
        homeScrollIndex = index
        homeScrollOffset = offset
    }

    // ---- 「いいねした旅程」のスクロール位置 ----
    var likedPlansScrollIndex = 0
    /// 旅程詳細などから「いいねした旅程」へ戻った時にスクロール位置を復元する合図。
    var restoreLikedPlansScroll = false
    /// 復元先(画面を離れた時点の先頭カード位置)。復元処理はこの値だけを見る。
    var restoreLikedPlansTargetIndex = 0

    func saveLikedPlansScroll(index: Int) {
        likedPlansScrollIndex = index
    }

    // ---- 「コメントした旅程」のスクロール位置 ----
    var commentedPlansScrollIndex = 0
    /// 旅程詳細などから「コメントした旅程」へ戻った時にスクロール位置を復元する合図。
    var restoreCommentedPlansScroll = false
    /// 復元先(画面を離れた時点の先頭カード位置)。復元処理はこの値だけを見る。
    var restoreCommentedPlansTargetIndex = 0

    func saveCommentedPlansScroll(index: Int) {
        commentedPlansScrollIndex = index
    }

    // ---- 検索 ----
    var searchResults: [TripPlanOverview] = []
    var searchBusy = false
    var searchError: String?
    var searchQuery = ""
    var searchType = "FREE_WORD"

    // ---- 並びタブ（おすすめ / マイ旅程） ----
    var recommendPlans: [TripPlanOverview] = []
    var recommendBusy = false
    var recommendError: String?
    var myTabPlans: [TripPlanOverview] = []
    var myTabBusy = false
    var myTabError: String?

    // ---- いいね/コメントした旅程 ----
    var likedPlans: [TripPlanOverview] = []
    var likedPlansBusy = false
    var likedPlansError: String?
    var commentedPlans: [UserComment] = []
    var commentedPlansBusy = false
    var commentedPlansError: String?

    // ---- 国/都道府県 ----
    var publishedCountries: [String] = []
    var countriesBusy = false

    // ---- 言語/設定 ----
    /// 表示言語。端末に保存し、アプリ再起動後も選択言語を維持する。
    /// 未保存（初回起動・未ログイン）の既定は英語。
    var appLanguage = UserDefaults.standard.string(forKey: "app_language") ?? "en"
    var featureRequestBusy = false
    var featureRequestMessage: String?
    var withdrawalBusy = false
    var withdrawalMessage: String?
    /// 運営からのお知らせ（掲示板の announce チャンネルのトピック）。
    var announceTopics: [BbsTopic] = []
    var announceBusy = false
    var announceError: String?

    // ---- 旅程削除 ----
    var deletePlanBusy = false
    var deletePlanError: String?

    // ---- プロフィール編集 ----
    var profileEditBusy = false
    var profileEditMessage: String?

    // ---- 通報（App Store 1.2 / AppState+Moderation.swift） ----
    var reportBusy = false

    // ---- BBS リアルタイム購読 ----
    var topicPostsSubscriptionTask: Task<Void, Never>?
    var channelTopicsSubscriptionTask: Task<Void, Never>?

    /// 管理者ログイン中かどうか。
    var isAdmin: Bool { username == AppState.adminUsername }

    // ---- 起動 ----
    init() {
        // 起動直後は端末キャッシュを先に表示。Amplify 認証が落ち着いてからネット更新する。
        if restorePlansCache() {
            allowLoadMore = true
        }
        Task { @MainActor [weak self] in
            guard let self else { return }
            await self.refreshAuth()
            try? await Task.sleep(nanoseconds: 400_000_000)
            await self.loadPlans(autoRetry: true)
        }
    }

    // MARK: - 定数（Android AppViewModel companion object に対応）

    static let maxDayNum = 14
    static let maxSpotNum = 50
    static let maxSpotPhotoNum = 10
    static let notificationsLimit = 20
    static let pageSize = 8
    static let maxQuickCreatePhotos = 40
    static let maxAiPhotos = 40
    static let maxAiConcurrency = 3
    static let aiPhotosPerNode = 3
    static let recommendCategory = "おすすめ"
    static let adminUsername = "admin"
    /// 掲示板の運営お知らせチャンネル（admin のみ投稿可）。
    static let cnlAnnounce = "announce"
    /// 掲示板の機能要望・改善チャンネル。
    static let cnlRequest = "request"
    static let maxSpotNameLength = 30

    /// 地点の動画の最大秒数（Android ImageUtils.MAX_SPOT_VIDEO_SECONDS と同一）。
    static let maxSpotVideoSeconds = 30
    /// 許可する動画 MIME（Android ImageUtils.ALLOWED_SPOT_VIDEO_MIME_TYPES と同一）。
    static let allowedSpotVideoMimeTypes: [String] = [
        "video/mp4", "video/quicktime", "video/webm", "video/3gpp",
        "video/x-m4v", "video/mpeg",
    ]
    /// 仮地点名の判定（Android TEMPORARY_SPOT_NAME_REGEX と同一）。
    static let temporarySpotNameRegex = try! NSRegularExpression(pattern: #"^仮地点(\d+)$"#)

    // 編集操作タイプ（Web版 API と同一）
    static let uptypeStart = 1
    static let uptypeRouteAdd = 3
    static let uptypeRouteDel = 4
    static let uptypeSpotAdd = 5
    static let uptypeSpotUpd = 6
    static let uptypeSpotDel = 7
    static let uptypeAttrUpd = 8
    static let uptypeEnd = 9
    static let uptypeCtgrAdd = 11
    static let uptypeCtgrDel = 12
    /// 管理者による旅程の非公開化（作者へ通知）。バックエンド updateUserTripPlan の TYPE.adminHide と同一。
    static let uptypeAdminHide = 13

    // MARK: - 認証

    /// Cognito のセッション状態を読み直し、ログイン状態・ユーザー名を更新する。
    func refreshAuth() async {
        await refreshAuthInternal()
    }

    private func refreshAuthInternal() async {
        do {
            let session = try await Amplify.Auth.fetchAuthSession()
            if session.isSignedIn {
                username = (try? await Amplify.Auth.getCurrentUser().username)
            } else {
                username = nil
            }
        } catch {
            username = nil
        }
        authChecked = true
    }

    /// ログイン。成功時はプロフィールを読み込む。
    func signIn(user: String, password: String) async {
        // 入力の前後空白を除去してから送信する(Android 版と同じ)。
        let name = user.trimmingCharacters(in: .whitespacesAndNewlines)
        let pass = password.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !name.isEmpty, !pass.isEmpty else {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        authBusy = true
        authMessage = nil
        defer { authBusy = false }
        do {
            let result = try await Amplify.Auth.signIn(username: name, password: pass)
            if result.isSignedIn {
                username = (try? await Amplify.Auth.getCurrentUser().username)
                // ログイン画面で選んだ言語を端末の設定へ同期する。
                syncAppLanguageOnLogin()
                needConfirm = false
                pendingPasswordSave = (name, pass)
                // Cognito にユーザーがいても DynamoDB の User レコードが無い場合がある。
                // getUserStatistics 等が「ユーザが存在しません」で失敗しないよう、先に作成を保証する。
                await ensureCurrentUserProfile()
                await loadProfile()
            } else {
                needConfirm = true
                authMessage = "確認コードを入力してください"
            }
        } catch {
            authMessage = friendlyAuthError(error)
        }
    }

    func clearAuthMessage() { authMessage = nil }

    /// 会員登録。成功時は確認コード入力へ進む。
    func signUp(user: String, password: String, email: String) async {
        authMessage = nil
        // 入力の前後空白を除去してから送信する(Android 版と同じ)。
        let name = user.trimmingCharacters(in: .whitespacesAndNewlines)
        let mail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let pass = password.trimmingCharacters(in: .whitespacesAndNewlines)
        if let policy = passwordPolicyError(pass) { authMessage = policy; return }
        if let bad = emailFormatError(mail) { authMessage = bad; return }
        authBusy = true
        defer { authBusy = false }
        do {
            let options = AuthSignUpRequest.Options(userAttributes: [AuthUserAttribute(.email, value: mail)])
            let result = try await Amplify.Auth.signUp(username: name, password: pass, options: options)
            if result.isSignUpComplete {
                // 自動確認(SKIP_CONFIRM)の場合、確認コード入力は不要でそのままログインして会員画面へ。
                await signInAfterRegistration(name: name, password: pass)
            } else {
                needConfirm = true
                authMessage = "確認コードをメールに送信しました。メールを確認してコードを入力してください。"
            }
        } catch {
            authMessage = friendlyAuthError(error)
        }
    }

    /// 確認コードによる登録確定。
    func confirmSignUp(user: String, code: String, password: String?) async {
        let name = user.trimmingCharacters(in: .whitespacesAndNewlines)
        let confirmCode = code.trimmingCharacters(in: .whitespacesAndNewlines)
        let pass = password?.trimmingCharacters(in: .whitespacesAndNewlines)
        authBusy = true
        authMessage = nil
        defer { authBusy = false }
        do {
            _ = try await Amplify.Auth.confirmSignUp(for: name, confirmationCode: confirmCode)
            needConfirm = false
            if let pass, !pass.isEmpty {
                await signInAfterRegistration(name: name, password: pass)
            } else {
                authMessage = "登録が完了しました。ログインしてください。"
            }
        } catch {
            authMessage = friendlyAuthError(error)
        }
    }

    private func signInAfterRegistration(name: String, password: String) async {
        do {
            let result = try await Amplify.Auth.signIn(username: name, password: password)
            if result.isSignedIn {
                username = (try? await Amplify.Auth.getCurrentUser().username)
                // 新規登録(ログイン画面)で選んだ言語を端末の設定へ同期する。
                syncAppLanguageOnLogin()
                pendingPasswordSave = (name, password)
                // 新規登録直後は DynamoDB の User レコードが未作成のため、先に作成を保証する。
                await ensureCurrentUserProfile()
                await loadProfile()
            }
        } catch {
            authMessage = "登録は完了しましたが、ログインに失敗しました。再度ログインしてください。"
        }
    }

    /// 初回ログイン後に User レコードが無ければ作成し、プロフィールを取得して返す。
    @discardableResult
    func ensureCurrentUserProfile() async -> UserProfile? {
        let name: String?
        if let username {
            name = username
        } else {
            name = try? await Amplify.Auth.getCurrentUser().username
        }
        guard let name else { return nil }
        if let existing = try? await repo.getUser(username: name) {
            profile = existing
            return existing
        }
        let identityId = await fetchCognitoIdentityId() ?? ""
        let input: [String: Any?] = [
            "username": name,
            "identityID": identityId,
            "displayName": "",
            "gainedTotalPoints": 0,
            "readNotifications": [String](),
            "isDisplayUnreadMark": true,
        ]
        do {
            if let created = try await repo.createUser(input: input) {
                profile = created
                return created
            }
        } catch {
            // 競合で既に作成済みの場合は再取得
            if let again = try? await repo.getUser(username: name) {
                profile = again
                return again
            }
        }
        return profile
    }

    /// Cognito Identity ID を取得する（取得できなければ nil）。
    func fetchCognitoIdentityId() async -> String? {
        do {
            let session = try await Amplify.Auth.fetchAuthSession()
            if let cognito = session as? AWSAuthCognitoSession,
               case .success(let identityId) = cognito.identityIdResult {
                return identityId
            }
        } catch {}
        return nil
    }

    /// ログアウト。成功時は全状態をリセットする。
    func signOut() async {
        authBusy = true
        defer { authBusy = false }
        do {
            _ = try await Amplify.Auth.signOut()
        } catch {
            authMessage = friendlyAuthError(error)
        }
        username = nil
        profile = nil
        statistics = nil
        avatarUrl = nil
        myPlans = []
        myPoints = nil
        routeStack = [.home]
        plansOrderBy = "firstPublishedOn"
        clearQuickCreate()
        await loadPlans()
    }

    /// パスワードリセット要求。
    func requestPasswordReset(userInput: String) async {
        authBusy = true
        authMessage = nil
        defer { authBusy = false }
        do {
            _ = try await Amplify.Auth.resetPassword(for: userInput)
            needConfirm = true
            authMessage = "確認コードを入力してください"
        } catch {
            authMessage = friendlyAuthError(error)
        }
    }

    /// パスワードリセットの確定。
    func confirmPasswordReset(userInput: String, code: String, newPassword: String) async {
        if let policy = passwordPolicyError(newPassword) { authMessage = policy; return }
        authBusy = true
        authMessage = nil
        defer { authBusy = false }
        do {
            try await Amplify.Auth.confirmResetPassword(for: userInput, with: newPassword, confirmationCode: code)
            needConfirm = false
            authMessage = "パスワードを変更しました。新しいパスワードでログインしてください。"
        } catch {
            authMessage = friendlyAuthError(error)
        }
    }

    func clearPasswordReset() {
        needConfirm = false
        authMessage = nil
    }

    /// パスワードの簡易ポリシーチェック（8文字以上・英数字混在）。
    func passwordPolicyError(_ password: String) -> String? {
        if password.count < 8 { return "パスワードは8文字以上で入力してください" }
        let hasLetter = password.rangeOfCharacter(from: .letters) != nil
        let hasDigit = password.rangeOfCharacter(from: .decimalDigits) != nil
        if !hasLetter || !hasDigit { return "パスワードは英字と数字を組み合わせてください" }
        return nil
    }

    /// メール形式の簡易チェック。
    func emailFormatError(_ email: String) -> String? {
        let regex = try? NSRegularExpression(pattern: #"^[^\s@]+@[^\s@]+\.[^\s@]+$"#)
        let range = NSRange(email.startIndex..<email.endIndex, in: email)
        let matched = regex?.firstMatch(in: email, options: [], range: range) != nil
        return matched ? nil : "メールアドレスの形式が正しくありません"
    }

    /// エラーから利用者向けメッセージを生成する（Cognito の主要エラーを日本語化）。
    func friendlyAuthError(_ error: Error) -> String {
        let blob = authErrorBlob(error).lowercased()
        if blob.contains("usernameexists") || blob.contains("alias exists") || blob.contains("already exists") {
            return "このユーザー名は既に登録されています"
        }
        if blob.contains("invalidpassword") || blob.contains("password did not conform") {
            return "パスワードの条件を満たしていません"
        }
        if blob.contains("invalidparameter") {
            return "入力内容に誤りがあります。確認してください"
        }
        if blob.contains("usernotconfirmed") || blob.contains("not confirmed") {
            return "確認コードの入力が必要です"
        }
        if blob.contains("codemismatch") {
            return "確認コードが正しくありません"
        }
        if blob.contains("expiredcode") {
            return "確認コードの有効期限が切れています。再送信してください"
        }
        if blob.contains("limitexceeded") || blob.contains("toomanyrequests") {
            return "試行回数が上限に達しました。しばらくしてからお試しください"
        }
        if blob.contains("passwordresetrequired") {
            return "パスワードの再設定が必要です"
        }
        if blob.contains("usernotfound") {
            return "ユーザーが見つかりません"
        }
        if blob.contains("notauthorized") || blob.contains("incorrect username or password") {
            return "ユーザー名またはパスワードが正しくありません"
        }
        if blob.contains("code delivery") {
            return "確認コードの送信に失敗しました。メールアドレスを確認してください"
        }
        // 上記のいずれにも当てはまらない場合でも、原因が分かるよう実際のエラー内容を表示する。
        let detail = authErrorDetail(error)
        if !detail.isEmpty {
            return "エラーが発生しました：\(detail)"
        }
        return "処理に失敗しました。時間をおいて再度お試しください"
    }

    /// エラーの実際の内容（Cognito のメッセージ等）を取り出す。
    /// 「処理に失敗しました」だけでは原因を切り分けられないため、利用者に具体的な理由を提示する。
    func authErrorDetail(_ error: Error, depth: Int = 0) -> String {
        if depth > 8 { return "" }
        let nsError = error as NSError
        if let reason = nsError.userInfo[NSLocalizedFailureReasonErrorKey] as? String,
           !reason.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return reason
        }
        let desc = nsError.localizedDescription.trimmingCharacters(in: .whitespacesAndNewlines)
        if !desc.isEmpty, !isGenericErrorDescription(desc) {
            return desc
        }
        for child in nsError.underlyingErrors {
            let detail = authErrorDetail(child, depth: depth + 1)
            if !detail.isEmpty, !isGenericErrorDescription(detail) {
                return detail
            }
        }
        return ""
    }

    /// iOS が自動生成する汎用的な説明文かどうか（原因として使えないため除外する）。
    private func isGenericErrorDescription(_ text: String) -> Bool {
        text.hasPrefix("The operation couldn’t be completed")
            || text.hasPrefix("The operation could not be completed")
    }

    /// エラーの内容を深さ優先で 1 つの文字列にまとめる（原因特定用）。
    func authErrorBlob(_ error: Error, depth: Int = 0) -> String {
        if depth > 8 { return "" }
        var parts: [String] = []
        let nsError = error as NSError
        parts.append(nsError.localizedDescription)
        parts.append(String(describing: type(of: error)))
        // enum のケース名（notAuthorized 等）も照合できるよう含める。
        parts.append(String(describing: error))
        for child in nsError.underlyingErrors {
            parts.append(authErrorBlob(child, depth: depth + 1))
        }
        if let reason = nsError.userInfo[NSLocalizedFailureReasonErrorKey] as? String, !reason.isEmpty {
            parts.append(reason)
        }
        return parts.joined(separator: " | ")
    }

    // MARK: - ホーム一覧（公開旅程タイムライン）

    /// ホーム一覧の端末キャッシュを復元する（現在の orderBy と一致する場合のみ）。
    @discardableResult
    func restorePlansCache() -> Bool {
        guard let cached = PlansCache.load(orderBy: plansOrderBy) else { return false }
        plansPage = estimatePlansPage(loadedCount: cached.plans.count, cachedPage: cached.page)
        plansTotal = cached.total
        plans = cached.plans
        plansHasMore = !cached.plans.isEmpty && cached.plans.count < cached.total
        plansError = nil
        return !cached.plans.isEmpty
    }

    /// キャッシュのページ番号を、実際に読み込んだ件数と突き合わせて補正する。
    func estimatePlansPage(loadedCount: Int, cachedPage: Int) -> Int {
        let byCount = max(1, (loadedCount + AppState.pageSize - 1) / AppState.pageSize)
        if cachedPage >= 1 && cachedPage <= byCount {
            return cachedPage
        }
        return byCount
    }

    func friendlyPlansError(_ error: Error) -> String {
        let text = authErrorBlob(error)
        if text.lowercased().contains("network") || text.lowercased().contains("timeout") {
            return "通信に失敗しました。接続を確認してください"
        }
        return "公開中の旅程を取得できませんでした"
    }

    /// 先頭ページを取得する。orderBy が変わっていたら破棄する。
    func loadPlans(autoRetry: Bool = false) async {
        plansLoadToken += 1
        let token = plansLoadToken
        let showBlockingBusy = plans.isEmpty
        if showBlockingBusy { plansBusy = true }
        defer { if token == plansLoadToken { plansBusy = false } }

        let orderBy = plansOrderBy
        let admin = isAdmin
        let maxAttempts = autoRetry ? 4 : 1
        var attempt = 0

        while attempt < maxAttempts {
            do {
                let result = try await withGuestRetry {
                    try await self.repo.listPublishedTripPlansPage(page: 1, orderBy: orderBy, asAdmin: admin)
                }
                guard token == plansLoadToken, orderBy == plansOrderBy else { return }
                let raw = result?.tripPlanOverviews ?? []
                let deduped = dedupeOverviews(raw)
                if deduped.isEmpty {
                    if plans.isEmpty {
                        if attempt < maxAttempts - 1 {
                            attempt += 1
                            try? await Task.sleep(nanoseconds: UInt64(700 * attempt) * 1_000_000)
                            continue
                        }
                        if !restorePlansCache() {
                            plansError = "公開中の旅程を取得できませんでした"
                        }
                        allowLoadMore = true
                        return
                    }
                    return
                }
                plans = deduped
                plansPage = 1
                plansTotal = result?.count ?? deduped.count
                plansHasMore = deduped.count < plansTotal
                plansError = nil
                allowLoadMore = true
                persistPlansCache()
                return
            } catch is CancellationError {
                return
            } catch {
                attempt += 1
                if attempt >= maxAttempts {
                    guard token == plansLoadToken else { return }
                    if plans.isEmpty, !restorePlansCache() {
                        plansError = friendlyPlansError(error)
                    }
                    return
                }
                try? await Task.sleep(nanoseconds: UInt64(700 * attempt) * 1_000_000)
            }
        }
    }

    /// 現在のリストを端末キャッシュへ保存する。
    func persistPlansCache() {
        PlansCache.save(orderBy: plansOrderBy, plans: plans, total: plansTotal, page: plansPage)
    }

    private func dedupeOverviews(_ list: [TripPlanOverview]) -> [TripPlanOverview] {
        var seen = Set<String>()
        var out: [TripPlanOverview] = []
        for item in list {
            let key: String
            if let id = item.tripPlanID, !id.isEmpty {
                key = "\(item.username ?? ""):\(id)"
            } else {
                key = "\(item.username ?? ""):\(item.tripPlanName ?? "")"
            }
            if seen.insert(key).inserted {
                out.append(item)
            }
        }
        return out
    }

    /// 追記読み込み。
    func loadMorePlans() async {
        guard allowLoadMore, !plans.isEmpty, !plansBusy, !plansLoadingMore, plansHasMore else { return }
        plansLoadingMore = true
        defer { plansLoadingMore = false }
        let orderBy = plansOrderBy
        let admin = isAdmin
        let nextPage = plansPage + 1
        do {
            let result = try await withGuestRetry {
                try await self.repo.listPublishedTripPlansPage(page: nextPage, orderBy: orderBy, asAdmin: admin)
            }
            guard orderBy == plansOrderBy else { return }
            let raw = result?.tripPlanOverviews ?? []
            if raw.isEmpty {
                plansHasMore = false
                return
            }
            var existingIds = Set(plans.map { "\($0.username ?? ""):\($0.tripPlanID ?? "")" })
            var appended: [TripPlanOverview] = []
            for item in raw {
                let key = "\(item.username ?? ""):\(item.tripPlanID ?? "")"
                if existingIds.insert(key).inserted {
                    appended.append(item)
                }
            }
            plans.append(contentsOf: appended)
            plansPage = nextPage
            if let count = result?.count { plansTotal = count }
            plansHasMore = plans.count < plansTotal
            persistPlansCache()
        } catch is CancellationError {
            return
        } catch {
            if plans.isEmpty {
                plansError = friendlyPlansError(error)
                plansHasMore = false
            }
        }
    }

    /// ホームの並びを切り替える（同じなら何もしない）。
    func setPlansOrder(_ orderBy: String) async {
        if orderBy == plansOrderBy { return }
        plansOrderBy = orderBy
        homeScrollIndex = 0
        homeScrollOffset = 0
        homeOrderEpoch += 1
        // 並び替え後は先頭表示なのでスクロール復元はしない
        restoreHomeScroll = false
        if orderBy != "recommend", orderBy != "my" {
            if restorePlansCache() {
                allowLoadMore = true
            } else {
                plans = []
                plansHasMore = true
                plansTotal = 0
                plansPage = 1
            }
        }
        await loadPlans()
    }

    /// マイ旅程（自分の旅程）タブ。
    func loadMyTabPlans() async {
        guard let name = username else {
            myTabPlans = []
            return
        }
        myTabBusy = true
        myTabError = nil
        defer { myTabBusy = false }
        do {
            myTabPlans = try await repo.listMyTripPlans(username: name)
        } catch is CancellationError {
            return
        } catch {
            myTabError = friendlyPlansError(error)
        }
    }

    /// おすすめタブ。
    func loadRecommendPlans() async {
        recommendBusy = true
        recommendError = nil
        defer { recommendBusy = false }
        do {
            recommendPlans = try await withGuestRetry {
                try await self.repo.listCategorizedTripPlans(categoryName: AppState.recommendCategory)
            }
        } catch is CancellationError {
            return
        } catch {
            recommendError = friendlyPlansError(error)
        }
    }

    // MARK: - 検索

    func searchPlans(query: String, type: String) {
        searchQuery = query
        searchType = type
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty {
            searchResults = []
            searchError = nil
            return
        }
        Task { @MainActor [weak self] in
            guard let self else { return }
            self.searchBusy = true
            self.searchError = nil
            defer { self.searchBusy = false }
            do {
                self.searchResults = try await self.repo.searchPublishedTripPlans(
                    searchType: type,
                    searchQuery: trimmed
                )
            } catch {
                self.searchError = self.friendlyPlansError(error)
            }
        }
    }

    func clearSearch() {
        searchQuery = ""
        searchResults = []
        searchError = nil
    }

    // MARK: - 旅程詳細

    /// 旅程詳細を読み込む。owner が自分なら getTripPlan、他人なら getPublishedTripPlan。
    func openTripDetail(owner: String, planId: String, accessCode: String?) async {
        detailBusy = true
        detailError = nil
        detailMessage = nil
        detailAccessCode = accessCode
        clearTranslation()
        // 設定言語へ翻訳済みのキャッシュがあれば先に適用（再表示時は翻訳内容を直接表示）
        if let cachedTranslation = TripLocalCache.loadTranslation(owner: owner, planId: planId, lang: appLanguage) {
            translatedPlan = cachedTranslation
            translateTarget = appLanguage
        }
        defer { detailBusy = false }
        let isMine = (owner == username)
        do {
            var loaded: TripPlan?
            if isMine || isAdmin {
                // 管理者が他人の旅程を開くと getTripPlan(owner限定) は Unauthorized で失敗する。
                // 失敗/未取得でも公開用クエリにフォールバックできるよう try? で受ける。
                loaded = try? await repo.getTripPlan(username: owner, tripPlanID: planId)
                if loaded == nil {
                    loaded = try await repo.getPublishedTripPlan(
                        username: owner,
                        tripPlanID: planId,
                        accessCode: accessCode,
                        asAdmin: isAdmin
                    )
                }
            } else {
                loaded = try await repo.getPublishedTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: accessCode,
                    asAdmin: isAdmin
                )
            }
            let plan = loaded
            guard let plan else {
                detailError = "旅程を表示できませんでした"
                return
            }
            detailPlan = plan
            persistDetailCache(plan: plan)
            await addTripPlanViewsIfNeeded(owner: owner, planId: planId)
            await loadSpotCommentCounts(owner: owner, planId: planId)
            // 原文が設定言語と異なる場合のみバックグラウンドで AI 翻訳する
            maybeAutoTranslate(owner: owner, planId: planId, accessCode: accessCode, plan: plan)
        } catch is CancellationError {
            return
        } catch {
            if isCredentialError(error) {
                await clearStaleSession()
                await openTripDetail(owner: owner, planId: planId, accessCode: accessCode)
                return
            }
            detailError = "旅程を表示できませんでした"
        }
    }

    func clearDetailMessage() { detailMessage = nil }

    private func addTripPlanViewsIfNeeded(owner: String, planId: String) async {
        guard owner != username else { return }
        _ = try? await repo.addTripPlanViews(username: owner, tripPlanID: planId)
    }

    // MARK: - いいね/コメントした旅程

    func loadLikedPlans() async {
        likedPlansBusy = true
        likedPlansError = nil
        defer { likedPlansBusy = false }
        guard let name = username else {
            likedPlans = []
            return
        }
        var keys = profile?.likedTripPlanKeys
        if keys == nil {
            keys = (try? await repo.getUser(username: name))??.likedTripPlanKeys
        }
        guard let keys, !keys.isEmpty else {
            likedPlans = []
            return
        }
        let input = keys.map { ["username": $0.username, "tripPlanID": $0.tripPlanID] as [String: Any?] }
        do {
            likedPlans = try await repo.listLikedTripPlans(likedTripPlanKeys: input)
        } catch is CancellationError {
            return
        } catch {
            likedPlansError = friendlyPlansError(error)
        }
    }

    func loadCommentedPlans() async {
        commentedPlansBusy = true
        commentedPlansError = nil
        defer { commentedPlansBusy = false }
        do {
            commentedPlans = try await repo.listUserComments()
        } catch is CancellationError {
            return
        } catch {
            commentedPlansError = friendlyPlansError(error)
        }
    }

    // MARK: - セッション/エラー判定

    /// 認証切れを表すエラーかどうか。
    func isCredentialError(_ error: Error) -> Bool {
        let text = authErrorBlob(error).lowercased()
        return text.contains("sessionexpired")
            || text.contains("notauthorized")
            || text.contains("authexception")
            || text.contains("failed to get credentials")
            || text.contains("session has expired")
            || text.contains("user has been deleted")
            || text.contains("signedout")
    }

    /// 無効なセッションを静かに破棄する。
    func clearStaleSession() async {
        try? await Amplify.Auth.signOut()
        username = nil
    }

    /// guest（未ログイン）としてリトライするラッパー。
    func withGuestRetry<T>(_ block: () async throws -> T) async throws -> T {
        do {
            return try await block()
        } catch {
            if isCredentialError(error) {
                await clearStaleSession()
                return try await block()
            }
            throw error
        }
    }
}
