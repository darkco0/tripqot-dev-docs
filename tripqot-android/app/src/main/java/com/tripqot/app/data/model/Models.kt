package com.tripqot.app.data.model

/**
 * AppSync(GraphQL) のレスポンスをマッピングするためのデータクラス。
 * Gson により data ノードからデシリアライズされる。
 */

data class ChatbotEvent(
    val username: String? = null,
    val queryID: String? = null,
    val prompt: String? = null,
    val choices: List<String>? = null,
    val conversationID: String? = null,
    val error: String? = null,
    val nextId: String? = null,
)

data class GetChatbotEventUnauthData(
    val getChatbotEventUnauth: ChatbotEvent? = null,
)

data class GetChatbotEventData(
    val getChatbotEvent: ChatbotEvent? = null,
)

data class TalkToChatbotData(
    val talkToChatbot: String? = null,
)

data class GetPreQueryIdData(
    val getPreQueryId: String? = null,
)

data class TripPlanOverview(
    val username: String? = null,
    val tripPlanID: String? = null,
    val tripPlanName: String? = null,
    val tripPlanTags: List<String>? = null,
    val tripPlanThumbnailID: String? = null,
    val identityID: String? = null,
    val likedCount: Int? = null,
    val quotedCount: Int? = null,
    val tripExpenses: Int? = null,
    val tripExpensesUnit: String? = null,
    val description: String? = null,
    val displayName: String? = null,
    val hasProfileImage: Boolean? = null,
    val accessLevel: String? = null,
    val accessCode: String? = null,
    val createdOn: String? = null,
    val updatedOn: String? = null,
    val firstPublishedOn: String? = null,
    val commentCount: Int? = null,
)

data class ListPublishedTripPlansResult(
    val count: Int? = null,
    @com.google.gson.annotations.SerializedName("TripPlanOverviews")
    val tripPlanOverviews: List<TripPlanOverview>? = null,
)

data class ListPublishedTripPlansData(
    val listPublishedTripPlans: ListPublishedTripPlansResult? = null,
)

/** Web版の User 型のうちプロフィール画面で使う項目 */
data class UserProfile(
    val username: String? = null,
    val identityID: String? = null,
    val displayName: String? = null,
    val gainedTotalPoints: Int? = null,
    val hasProfileImage: Boolean? = null,
    val linkToTwitter: String? = null,
    val linkToFacebook: String? = null,
    val linkToInstagram: String? = null,
    val linkToTikTok: String? = null,
    val linkToYouTube: String? = null,
    val linkToNicoVideo: String? = null,
    val linkToHomepage: String? = null,
    val introduction: String? = null,
    val createdOn: String? = null,
    val updatedOn: String? = null,
)

data class GetUserData(
    val getUser: UserProfile? = null,
)

data class UserStatistics(
    val createdTripPlansCount: Int? = null,
    val stayedNightsCount: Int? = null,
    val likedTripPlansCount: Int? = null,
    val quotedTripPlansCount: Int? = null,
    val commentsCount: Int? = null,
    val gainedTotalPoints: Int? = null,
)

data class GetUserStatisticsData(
    val getUserStatistics: UserStatistics? = null,
)
