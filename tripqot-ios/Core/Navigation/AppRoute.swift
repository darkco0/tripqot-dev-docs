import Foundation

/// アプリ内の画面遷移先。AppState のナビゲーションスタックで管理する。
/// Android 版 `ui/AppRoute.kt` と同一の遷移先。
enum AppRoute: Hashable, Identifiable {
    /// ホーム(公開旅程タイムライン)
    case home
    /// 掲示板トップ
    case bbs
    /// アカウント(プロフィール/ログイン)
    case account
    /// アプリ内通知一覧
    case notifications
    /// 掲示板チャンネル内のトピック一覧
    case bbsChannel(channelId: String, channelName: String)
    /// 掲示板トピック(投稿一覧)
    case bbsTopic(channelId: String, ownername: String, topicId: String, topicTitle: String)
    /// 旅程詳細
    case tripDetail(username: String, tripPlanID: String, accessCode: String?)
    /// 旅程の編集(自分の旅程)
    case tripEdit(username: String, tripPlanID: String)
    /// 旅程の新規作成
    case tripCreate
    /// AI アドバイザーとのチャット
    case aiChat
    /// ユーザページ(他人・自分のプロフィール)
    case userPage(username: String)
    /// いいねした旅程一覧(自分のみ)
    case likedPlans
    /// コメントした旅程一覧(自分のみ)
    case commentedPlans
    /// プロフィール編集(表示名/自己紹介/SNS/アイコン)
    case profileEdit
    /// 設定画面
    case settings
    /// 運営からのお知らせ一覧
    case notices
    /// 機能要望/お問い合わせフォーム
    case featureRequest
    /// 退会リクエスト
    case withdrawal
    /// ブロック中のユーザー一覧
    case blockedUsers

    var id: String {
        switch self {
        case .home: return "home"
        case .bbs: return "bbs"
        case .account: return "account"
        case .notifications: return "notifications"
        case .bbsChannel(let channelId, _): return "bbsChannel#\(channelId)"
        case .bbsTopic(_, _, let topicId, _): return "bbsTopic#\(topicId)"
        case .tripDetail(let username, let tripPlanID, _): return "tripDetail#\(username)#\(tripPlanID)"
        case .tripEdit(let username, let tripPlanID): return "tripEdit#\(username)#\(tripPlanID)"
        case .tripCreate: return "tripCreate"
        case .aiChat: return "aiChat"
        case .userPage(let username): return "userPage#\(username)"
        case .likedPlans: return "likedPlans"
        case .commentedPlans: return "commentedPlans"
        case .profileEdit: return "profileEdit"
        case .settings: return "settings"
        case .notices: return "notices"
        case .featureRequest: return "featureRequest"
        case .withdrawal: return "withdrawal"
        case .blockedUsers: return "blockedUsers"
        }
    }

    /// 下部タブで直接開けるルート(ホーム/掲示板/アカウント)かどうか。
    var isTab: Bool {
        switch self {
        case .home, .bbs, .account: return true
        default: return false
        }
    }

    /// 上部バーに表示するタイトル。ニルはタブ(ロゴ表示)であることを示す。
    var title: String? {
        switch self {
        case .home, .bbs, .account: return nil
        case .notifications: return "通知"
        case .bbsChannel: return "掲示板"
        case .bbsTopic(_, _, _, let topicTitle): return topicTitle
        case .tripDetail: return "旅程"
        case .tripEdit: return "旅程の編集"
        case .tripCreate: return "旅程の作成"
        case .aiChat: return "AI アドバイザー"
        case .userPage(let username): return username
        case .likedPlans: return "いいねした旅程"
        case .commentedPlans: return "コメントした旅程"
        case .profileEdit: return "プロフィール編集"
        case .settings: return "設定"
        case .notices: return "お知らせ"
        case .featureRequest: return "ご意見・ご要望"
        case .withdrawal: return "アカウント削除（退会）"
        case .blockedUsers: return "ブロック中のユーザー"
        }
    }
}
