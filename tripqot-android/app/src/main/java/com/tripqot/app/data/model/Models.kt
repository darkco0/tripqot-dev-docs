package com.tripqot.app.data.model

/**
 * AppSync(GraphQL) のレスポンスをマッピングするためのデータクラス。
 * Gson により data ノードからデシリアライズされる。
 */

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
    val views: Int? = null,
)

data class ListPublishedTripPlansResult(
    val count: Int? = null,
    @com.google.gson.annotations.SerializedName("TripPlanOverviews")
    val tripPlanOverviews: List<TripPlanOverview>? = null,
)

data class ListPublishedTripPlansData(
    val listPublishedTripPlans: ListPublishedTripPlansResult? = null,
)

/** 検索結果(searchPublishedTripPlans) */
data class SearchPublishedTripPlansData(
    val searchPublishedTripPlans: List<TripPlanOverview>? = null,
)

/** 引用情報の引用元への登録結果 */
data class AddTripPlanKeyToQuoteOriginData(
    val addTripPlanKeyToQuoteOrigin: Boolean? = null,
)

/** Web版の User 型のうちプロフィール画面で使う項目 */
data class UserProfile(
    val username: String? = null,
    val identityID: String? = null,
    val displayName: String? = null,
    val gainedTotalPoints: Int? = null,
    val noMagazine: Boolean? = null,
    val readNotifications: List<String>? = null,
    val checkedLastNoticeOn: String? = null,
    val isDisplayUnreadMark: Boolean? = null,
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
    val likedTripPlanKeys: List<TripPlanKey>? = null,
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

/** 現在ポイント(getUserPointResource)。Web版 point-info.tsx と同じ */
data class UserPointResource(
    val username: String? = null,
    val currentPoints: Int? = null,
    val owner: String? = null,
)

data class GetUserPointResourceData(
    val getUserPointResource: UserPointResource? = null,
)

// ------------------------------------------------------------------ 自分の旅程一覧

/** listTripPlans の戻り値(items は TripPlan 形状) */
data class ListTripPlansResult(
    val items: List<TripPlan>? = null,
    val nextToken: String? = null,
)

data class ListTripPlansData(
    val listTripPlans: ListTripPlansResult? = null,
)

// ------------------------------------------------------------------ 旅程詳細

data class TripPlanKey(
    val username: String? = null,
    val tripPlanID: String? = null,
)

data class PublicSettings(
    val isHideTime: Boolean? = null,
    val startSpotID: String? = null,
    val startSpotName: String? = null,
    val endSpotID: String? = null,
    val endSpotName: String? = null,
)

data class TripPlanPhoto(
    val photoID: String? = null,
    val note: String? = null,
    val lastModifiedOn: Int? = null,
)

data class SpotModel(
    val spotId: String? = null,
    val name: String? = null,
    val departureTime: String? = null,
    val note: String? = null,
    val spotType: String? = null,
    val arrivalTime: String? = null,
    val transportation: String? = null,
    val transportationNote: String? = null,
    val thumbnailID: String? = null,
    val photoIDs: List<String>? = null,
    val videos: String? = null,
    val address: String? = null,
    val nearestStation: String? = null,
    val businessHourOpen: String? = null,
    val businessHourClose: String? = null,
    val budget: Int? = null,
    val budgetUnit: String? = null,
)

data class RouteModel(
    val routeID: String? = null,
    val spots: List<SpotModel>? = null,
)

data class TripPlan(
    val username: String? = null,
    val tripPlanID: String? = null,
    val tripPlanName: String? = null,
    val tripPlanTags: List<String>? = null,
    val tripPlanCategories: List<String>? = null,
    val tripPlanPhotoList: List<TripPlanPhoto>? = null,
    val tripPlanThumbnailID: String? = null,
    val thumbnailURL: String? = null,
    val identityID: String? = null,
    val accessLevel: String? = null,
    val accessCode: String? = null,
    val publicSettings: PublicSettings? = null,
    val likedUsernames: List<String>? = null,
    val likedCount: Int? = null,
    val quoteOriginTripPlanKey: TripPlanKey? = null,
    val quoteDestinationTripPlanKeys: List<TripPlanKey>? = null,
    val quotedCount: Int? = null,
    val startAt: String? = null,
    val startDayOfWeek: Int? = null,
    val tripExpenses: Int? = null,
    val tripExpensesUnit: String? = null,
    val tripVideos: String? = null,
    val searchString: String? = null,
    val views: Int? = null,
    val routes: List<RouteModel>? = null,
    val displayName: String? = null,
    val hasProfileImage: Boolean? = null,
    val description: String? = null,
    val createdOn: String? = null,
    val updatedOn: String? = null,
    val firstPublishedOn: String? = null,
    val coEdit: Boolean? = null,
    val editingUser: String? = null,
    // getTranslatedTripPlan(TripPlanNotOwner)のみ返す翻訳結果
    val translatedDesc: String? = null,
    val translatedTags: List<String>? = null,
    val translatedRoutes: List<TranslatedRoute>? = null,
)

data class TranslatedSpot(
    val spotId: String? = null,
    val name: String? = null,
    val note: String? = null,
    val transportationNote: String? = null,
    val address: String? = null,
    val nearestStation: String? = null,
)

data class TranslatedRoute(
    val routeID: String? = null,
    val spots: List<TranslatedSpot>? = null,
)

data class GetTranslatedTripPlanData(val getTranslatedTripPlan: TripPlan? = null)

data class GetTripPlanData(val getTripPlan: TripPlan? = null)

data class GetPublishedTripPlanData(val getPublishedTripPlan: TripPlan? = null)

// ------------------------------------------------------------------ 位置情報/ホテル検索

/** 緯度経度(Web版 GeoCodes / LocationInfo.location) */
data class GeoLocation(
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/** searchLocation の戻り値(Web版 searchLocation / USER_POOLS) */
data class SearchLocationData(val searchLocation: GeoLocation? = null)

/**
 * searchGeoCodes の戻り値(Web版 LocationInfo)。
 * 写真の EXIF(GPS/日時)から場所を推定するために使用する。
 */
data class GeoCodeResult(
    val name: String? = null,
    val address: String? = null,
    val hourOpen: String? = null,
    val hourClose: String? = null,
    val country: String? = null,
    val url: String? = null,
    val type: String? = null,
    val location: GeoLocation? = null,
)

data class SearchGeoCodesData(val searchGeoCodes: GeoCodeResult? = null)

data class CreateTripPlanData(val createTripPlan: TripPlan? = null)

data class UpdateTripPlanData(val updateTripPlan: TripPlan? = null)

data class UpdateUserTripPlanData(val updateUserTripPlan: TripPlan? = null)

data class AddFirstPublishedOnData(val addFirstPublishedOn: Boolean? = null)

data class AddLikeToTripPlanData(val addLikeToTripPlan: Boolean? = null)

data class AddTripPlanViewsData(val addTripPlanViews: Int? = null)

data class RemoveLikeToTripPlanData(val removeLikeToTripPlan: Boolean? = null)

// ------------------------------------------------------------------ 通知

data class AppNotification(
    val username: String? = null,
    val notificationID: String? = null,
    val notifiedOn: String? = null,
    val type: String? = null,
    val tripPlanID: String? = null,
    val tripPlanName: String? = null,
    val fromUsername: String? = null,
    val fromDisplayName: String? = null,
    val fromIdentityID: String? = null,
    val fromHasProfileImage: Boolean? = null,
    val fromTripPlanID: String? = null,
    val fromTripPlanName: String? = null,
)

data class ListNotificationsFromAppResult(
    val notifications: List<AppNotification>? = null,
)

data class ListNotificationsFromAppData(
    val listNotificationsFromApp: ListNotificationsFromAppResult? = null,
)

data class UpdateUserResult(
    val username: String? = null,
    val readNotifications: List<String>? = null,
    val checkedLastNoticeOn: String? = null,
    val isDisplayUnreadMark: Boolean? = null,
)

data class UpdateUserData(val updateUser: UpdateUserResult? = null)

// ------------------------------------------------------------------ 掲示板(BBS)

data class MultiLang(
    val language: String? = null,
    val value: String? = null,
)

data class BbsChannel(
    val channelId: String? = null,
    val channelName: List<MultiLang>? = null,
    val parentChannelId: String? = null,
    val order: Int? = null,
    val createdOn: String? = null,
    val deletedOn: String? = null,
    val topicCount: Int? = null,
    val lastPostedOn: String? = null,
)

data class BbsChannelList(
    val items: List<BbsChannel>? = null,
    val nextToken: String? = null,
)

data class GetBbsChannelsByParentData(
    val getBbsChannelsByParent: BbsChannelList? = null,
)

data class BbsTopic(
    val ownername: String? = null,
    val topicId: String? = null,
    val topic: String? = null,
    val channelId: String? = null,
    val postCount: Int? = null,
    val lastPostedOn: String? = null,
    val closedOn: String? = null,
    val pinTop: Boolean? = null,
    val ownerOnly: Boolean? = null,
)

data class ListChannelTopicsData(
    val listChannelTopics: List<BbsTopic>? = null,
)

data class BbsPost(
    val username: String? = null,
    val displayName: String? = null,
    val profileId: String? = null,
    val postId: String? = null,
    val topicId: String? = null,
    val content: String? = null,
    val replyPostId: String? = null,
    val deleted: Boolean? = null,
    val createdOn: String? = null,
    val updatedOn: String? = null,
)

data class ListTopicPostsData(
    val listTopicPosts: List<BbsPost>? = null,
)

// ---- 掲示板 リアルタイム購読(onCreateBbsPost / onCreateBbsTopic) ----

data class OnCreateBbsPostData(val onCreateBbsPost: BbsPost? = null)

data class OnCreateBbsTopicData(val onCreateBbsTopic: BbsTopic? = null)

data class PostBbsResult(
    val channelId: String? = null,
    val ownername: String? = null,
    val topicId: String? = null,
    val postId: String? = null,
)

data class PostBbsData(val postBbs: PostBbsResult? = null)

/** 地点(spot)ごとのコメント数(Web版 listCommentCounts) */
data class SpotCommentCount(
    val ownername: String? = null,
    val tripPlanID: String? = null,
    val routeID: String? = null,
    val spotId: String? = null,
    val count: Int? = null,
)

data class ListCommentCountsData(
    val listCommentCounts: List<SpotCommentCount>? = null,
)

/** newAIBbs の戻り値(BbsKeys と同形) */
data class NewAIBbsData(val newAIBbs: PostBbsResult? = null)

// ------------------------------------------------------------------ 追加機能(削除/プロフィール/一覧など)

data class DeleteTripPlanData(val deleteTripPlan: TripPlan? = null)

data class ListLikedTripPlansData(val listLikedTripPlans: List<TripPlanOverview>? = null)

/** コメントした旅程(listUserComments) */
data class UserComment(
    val ownername: String? = null,
    val tripPlanID: String? = null,
    val tripPlanName: String? = null,
    val identityID: String? = null,
    val tripPlanThumbnailID: String? = null,
    val commentCount: Int? = null,
)

data class ListUserCommentsData(val listUserComments: List<UserComment>? = null)

/** プロフィール更新(updateUser)の戻り値 */
data class UpdateUserProfileResult(
    val username: String? = null,
    val displayName: String? = null,
    val introduction: String? = null,
    val hasProfileImage: Boolean? = null,
    val linkToTwitter: String? = null,
    val linkToFacebook: String? = null,
    val linkToInstagram: String? = null,
    val linkToTikTok: String? = null,
    val linkToYouTube: String? = null,
    val linkToNicoVideo: String? = null,
    val linkToHomepage: String? = null,
    val isDisplayUnreadMark: Boolean? = null,
)

data class UpdateUserProfileData(val updateUser: UpdateUserProfileResult? = null)

data class ReportInappropriateData(val reportInappropriate: Boolean? = null)

data class ListPublishedCountriesData(val listPublishedCountries: List<String>? = null)

data class ListCategorizedTripPlansData(val listCategorizedTripPlans: List<TripPlanOverview>? = null)

data class UserRequestResult(val username: String? = null, val requestID: String? = null)

data class CreateUserRequestData(val createUserRequest: UserRequestResult? = null)

/** Web版 confirm-sign-up.tsx の createUser 応答 */
data class CreateUserData(val createUser: UserProfile? = null)

data class WithdrawalRequestResult(val username: String? = null)

data class CreateWithdrawalRequestData(val createWithdrawalRequest: WithdrawalRequestResult? = null)

/** 運営からのお知らせ(listTranslatedNtfsFromMng) */
data class TranslatedNtfFromMng(
    val type: String? = null,
    val title: String? = null,
    val bodies: List<String>? = null,
    val notifyOn: String? = null,
    val isMain: Boolean? = null,
    val translatedTitle: String? = null,
    val translatedBody: List<String>? = null,
)

data class ListTranslatedNtfsFromMngData(
    val listTranslatedNtfsFromMng: List<TranslatedNtfFromMng>? = null,
)
