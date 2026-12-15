package com.tripqot.app.ui

/** アプリ内の画面遷移先。AppViewModel のナビゲーションスタックで管理する。 */
sealed class AppRoute {
    /** ホーム(公開旅程タイムライン) */
    object Home : AppRoute()

    /** 掲示板トップ */
    object Bbs : AppRoute()

    /** アカウント(プロフィール/ログイン) */
    object Account : AppRoute()

    /** アプリ内通知一覧 */
    object Notifications : AppRoute()

    /** 掲示板チャンネル内のトピック一覧 */
    data class BbsChannel(val channelId: String, val channelName: String) : AppRoute()

    /** 掲示板トピック(投稿一覧) */
    data class BbsTopic(
        val channelId: String,
        val ownername: String,
        val topicId: String,
        val topicTitle: String,
    ) : AppRoute()

    /** 旅程詳細 */
    data class TripDetail(
        val username: String,
        val tripPlanID: String,
        val accessCode: String? = null,
    ) : AppRoute()

    /** 旅程の編集(自分の旅程) */
    data class TripEdit(val username: String, val tripPlanID: String) : AppRoute()

    /** 旅程の新規作成 */
    object TripCreate : AppRoute()

    /** AI アドバイザーとのチャット */
    object AiChat : AppRoute()

    /** ユーザページ(他人・自分のプロフィール) */
    data class UserPage(val username: String) : AppRoute()

    /** いいねした旅程一覧(自分のみ) */
    object LikedPlans : AppRoute()

    /** コメントした旅程一覧(自分のみ) */
    object CommentedPlans : AppRoute()

    /** プロフィール編集(表示名/自己紹介/SNS/アイコン) */
    object ProfileEdit : AppRoute()

    /** 設定画面 */
    object Settings : AppRoute()

    /** 運営からのお知らせ一覧 */
    object Notices : AppRoute()

    /** 機能要望/お問い合わせフォーム */
    object FeatureRequest : AppRoute()

    /** 退会リクエスト */
    object Withdrawal : AppRoute()

    /** ブロック中のユーザー一覧 */
    object BlockedUsers : AppRoute()
}
