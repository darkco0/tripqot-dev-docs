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
    /// 固定文言は設定言語に追従する（`t()` は AppState.appLanguage を参照）。
    /// `t()` が `@MainActor` のため本プロパティも MainActor 上でのみ参照できる（View body から利用）。
    @MainActor
    var title: String? {
        switch self {
        case .home, .bbs, .account: return nil
        case .notifications: return t("title_notifications")
        case .bbsChannel: return t("tab_bbs")
        case .bbsTopic(_, _, _, let topicTitle): return topicTitle
        case .tripDetail: return t("title_trip")
        case .tripEdit: return t("title_trip_edit")
        case .tripCreate: return t("title_trip_create")
        case .aiChat: return t("title_ai")
        case .userPage(let username): return username
        case .likedPlans: return t("title_liked")
        case .commentedPlans: return t("title_commented")
        case .profileEdit: return t("title_profile_edit")
        case .settings: return t("title_settings")
        case .notices: return t("title_notices")
        case .featureRequest: return t("title_feature_request")
        case .withdrawal: return t("title_withdrawal")
        }
    }
}
