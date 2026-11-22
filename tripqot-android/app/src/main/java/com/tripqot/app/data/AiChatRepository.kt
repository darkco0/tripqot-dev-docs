package com.tripqot.app.data

import com.amplifyframework.core.Amplify
import com.amplifyframework.storage.StorageAccessLevel
import com.amplifyframework.storage.options.StorageGetUrlOptions
import com.amplifyframework.storage.options.StorageRemoveOptions
import com.amplifyframework.storage.options.StorageUploadFileOptions
import com.tripqot.app.data.model.AddFirstPublishedOnData
import com.tripqot.app.data.model.AddLikeToTripPlanData
import com.tripqot.app.data.model.AddTripPlanKeyToQuoteOriginData
import com.tripqot.app.data.model.AppNotification
import com.tripqot.app.data.model.BbsChannel
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.BbsTopic
import com.tripqot.app.data.model.ChatbotEvent
import com.tripqot.app.data.model.CreateTripPlanData
import com.tripqot.app.data.model.GetBbsChannelsByParentData
import com.tripqot.app.data.model.GetChatbotEventData
import com.tripqot.app.data.model.GetChatbotEventUnauthData
import com.tripqot.app.data.model.GetPreQueryIdData
import com.tripqot.app.data.model.GetPublishedTripPlanData
import com.tripqot.app.data.model.GetTripPlanData
import com.tripqot.app.data.model.GetUserData
import com.tripqot.app.data.model.GetUserStatisticsData
import com.tripqot.app.data.model.ListChannelTopicsData
import com.tripqot.app.data.model.ListNotificationsFromAppData
import com.tripqot.app.data.model.ListPublishedTripPlansData
import com.tripqot.app.data.model.ListPublishedTripPlansResult
import com.tripqot.app.data.model.ListTopicPostsData
import com.tripqot.app.data.model.PostBbsData
import com.tripqot.app.data.model.PostBbsResult
import com.tripqot.app.data.model.RemoveLikeToTripPlanData
import com.tripqot.app.data.model.SearchPublishedTripPlansData
import com.tripqot.app.data.model.TalkToChatbotData
import com.tripqot.app.data.model.TripPlan
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.UpdateTripPlanData
import com.tripqot.app.data.model.UpdateUserData
import com.tripqot.app.data.model.UpdateUserResult
import com.tripqot.app.data.model.UpdateUserTripPlanData
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserStatistics
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class FirstQuestion(val destination: String, val purpose: String) {
    fun toMap(): Map<String, String> = mapOf("destination" to destination, "purpose" to purpose)
}

/** tripqot の AI アドバイザー(talkToChatbot)との会話を扱うリポジトリ。 */
class AiChatRepository {

    /** nanoid(14) 相当のIDを生成 */
    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(14)

    suspend fun getPreQueryId(apiName: String, conversationId: String): String? =
        ApiClient.query(
            apiName,
            GraphQLDocuments.GET_PRE_QUERY_ID,
            mapOf("conversationID" to conversationId),
            GetPreQueryIdData::class.java,
        )?.getPreQueryId

    private suspend fun talkToChatbot(
        apiName: String,
        queryId: String,
        conversationId: String,
        prompt: String?,
        firstQuestion: FirstQuestion?,
        language: String,
    ) {
        ApiClient.query(
            apiName,
            GraphQLDocuments.TALK_TO_CHATBOT,
            mapOf(
                "queryID" to queryId,
                "conversationID" to conversationId,
                "prompt" to prompt,
                "firstQuestion" to firstQuestion?.toMap(),
                "language" to language,
            ),
            TalkToChatbotData::class.java,
        )
    }

    private suspend fun fetchEvent(
        apiName: String,
        username: String?,
        queryId: String,
    ): ChatbotEvent? =
        if (username != null) {
            ApiClient.query(
                apiName,
                GraphQLDocuments.GET_CHATBOT_EVENT,
                mapOf("username" to username, "queryID" to queryId),
                GetChatbotEventData::class.java,
            )?.getChatbotEvent
        } else {
            ApiClient.query(
                apiName,
                GraphQLDocuments.GET_CHATBOT_EVENT_UNAUTH,
                mapOf("queryID" to queryId),
                GetChatbotEventUnauthData::class.java,
            )?.getChatbotEventUnauth
        }

    /** 公開された旅程の一覧を取得(AWS_IAM / ゲストでも可) */
    suspend fun listPublishedTripPlans(
        page: Int = 1,
        orderBy: String = "firstPublishedOn",
    ): List<TripPlanOverview> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_PUBLISHED_TRIP_PLANS,
            mapOf("page" to page, "orderBy" to orderBy),
            ListPublishedTripPlansData::class.java,
        )?.listPublishedTripPlans?.tripPlanOverviews ?: emptyList()

    /** 公開旅程の一覧を総件数つきで取得(ページング用) */
    suspend fun listPublishedTripPlansPage(
        page: Int = 1,
        orderBy: String = "firstPublishedOn",
    ): ListPublishedTripPlansResult? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_PUBLISHED_TRIP_PLANS,
            mapOf("page" to page, "orderBy" to orderBy),
            ListPublishedTripPlansData::class.java,
        )?.listPublishedTripPlans

    /**
     * 特定ユーザの公開旅程を取得(Web版個人ページの listPublishedTripPlans(username) と同じ)。
     * NOTE: バックエンドは username 指定時に orderBy を併用できないため page/orderBy は渡さない。
     */
    suspend fun listUserTripPlans(username: String): List<TripPlanOverview> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_PUBLISHED_TRIP_PLANS,
            mapOf("username" to username),
            ListPublishedTripPlansData::class.java,
        )?.listPublishedTripPlans?.tripPlanOverviews ?: emptyList()

    /**
     * S3(protected)の画像URLを取得する。Web版の
     * Storage.get(key, {level:"protected", identityId, contentType:"image/jpeg", download:true}) と同じ。
     * 対象が他人の画像の場合は targetIdentityId に所有者の identityID を渡す。
     */
    suspend fun getImageUrl(key: String, identityId: String? = null): String =
        suspendCancellableCoroutine { cont ->
            val options = StorageGetUrlOptions.builder()
                .accessLevel(StorageAccessLevel.PROTECTED)
                .apply { identityId?.let { targetIdentityId(it) } }
                .build()
            Amplify.Storage.getUrl(
                key,
                options,
                { result -> cont.resume(result.url.toString()) },
                { error -> cont.resumeWithException(error) },
            )
        }

    /**
     * S3(protected)へ画像をアップロードする。Web版の
     * Storage.put(key, compressedFile, {level:"protected", contentType:"image/jpeg"}) と同じ。
     */
    suspend fun uploadImage(key: String, file: File, contentType: String = "image/jpeg"): String =
        suspendCancellableCoroutine { cont ->
            val options = StorageUploadFileOptions.builder()
                .accessLevel(StorageAccessLevel.PROTECTED)
                .contentType(contentType)
                .build()
            Amplify.Storage.uploadFile(
                key,
                file,
                options,
                { result -> cont.resume(result.key) },
                { error -> cont.resumeWithException(error) },
            )
        }

    /** S3(protected)の画像を削除する。 */
    suspend fun removeImage(key: String) {
        suspendCancellableCoroutine { cont ->
            val options = StorageRemoveOptions.builder()
                .accessLevel(StorageAccessLevel.PROTECTED)
                .build()
            Amplify.Storage.remove(
                key,
                options,
                { cont.resume(Unit) },
                { error -> cont.resumeWithException(error) },
            )
        }
    }

    /** ユーザ情報を取得(Web版 Constant.ts の getOtherUser と同じ / AWS_IAM) */
    suspend fun getUser(username: String): UserProfile? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.GET_USER,
            mapOf("username" to username),
            GetUserData::class.java,
        )?.getUser

    /** ユーザ統計情報を取得(Web版 getUserStatistics / AWS_IAM) */
    suspend fun getUserStatistics(username: String): UserStatistics? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.GET_USER_STATISTICS,
            mapOf("username" to username),
            GetUserStatisticsData::class.java,
        )?.getUserStatistics

    /**
     * 質問を送信し、回答(choices)が得られるまでポーリングして返す。
     * Web版と同じく talkToChatbot 実行後に getChatbotEvent(Unauth) を一定間隔で確認する。
     */
    suspend fun ask(
        apiName: String,
        language: String,
        conversationId: String,
        queryId: String,
        username: String?,
        prompt: String?,
        firstQuestion: FirstQuestion?,
        maxAttempts: Int = 60,
        intervalMs: Long = 1000L,
    ): List<String> {
        talkToChatbot(apiName, queryId, conversationId, prompt, firstQuestion, language)

        var currentQueryId = queryId
        var attempts = 0
        while (attempts < maxAttempts) {
            delay(intervalMs)
            attempts++
            val event = fetchEvent(apiName, username, currentQueryId) ?: continue
            if (!event.error.isNullOrBlank()) {
                throw IllegalStateException(event.error)
            }
            if (!event.choices.isNullOrEmpty()) {
                return event.choices!!
            }
            if (!event.nextId.isNullOrBlank()) {
                currentQueryId = event.nextId!!
            }
        }
        throw IllegalStateException("タイムアウトしました。時間をおいて再度お試しください。")
    }

    // ---------------------------------------------------------- 旅程詳細/作成/編集

    /** 他人の公開旅程の詳細を取得(公開データ / AWS_IAM) */
    suspend fun getPublishedTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String? = null,
    ): TripPlan? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.GET_PUBLISHED_TRIP_PLAN,
            mapOf("username" to username, "tripPlanID" to tripPlanID, "accessCode" to accessCode),
            GetPublishedTripPlanData::class.java,
        )?.getPublishedTripPlan

    /** 自分の旅程の詳細を取得(AMAZON_COGNITO_USER_POOLS) */
    suspend fun getTripPlan(username: String, tripPlanID: String): TripPlan? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.GET_TRIP_PLAN,
            mapOf("username" to username, "tripPlanID" to tripPlanID),
            GetTripPlanData::class.java,
        )?.getTripPlan

    /** 新規旅程を作成(Web版 create-button.tsx と同じ input 形状) */
    suspend fun createTripPlan(input: Map<String, Any?>): TripPlan? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.CREATE_TRIP_PLAN,
            mapOf("input" to input),
            CreateTripPlanData::class.java,
        )?.createTripPlan

    /** 公開設定の保存(Web版 save-button.tsx と同じ input 形状) */
    suspend fun updateTripPlan(input: Map<String, Any?>): TripPlan? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.UPDATE_TRIP_PLAN,
            mapOf("input" to input),
            UpdateTripPlanData::class.java,
        )?.updateTripPlan

    /** 旅程の編集(地点追加/変更/削除、日程追加/削除、属性更新)。Web版 useUpdateTripPlan と同じ */
    suspend fun updateUserTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String?,
        type: Int,
        attributes: Map<String, Any?>? = null,
        route: Map<String, Any?>? = null,
        spot: Map<String, Any?>? = null,
        categoryName: String? = null,
    ): TripPlan? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.UPDATE_USER_TRIP_PLAN,
            mapOf(
                "username" to username,
                "tripPlanID" to tripPlanID,
                "accessCode" to accessCode,
                "type" to type,
                "attributes" to attributes,
                "route" to route,
                "spot" to spot,
                "categoryName" to categoryName,
            ),
            UpdateUserTripPlanData::class.java,
        )?.updateUserTripPlan

    /** 初回公開日を設定(public で初公開時のみ) */
    suspend fun addFirstPublishedOn(username: String, tripPlanID: String): Boolean? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.ADD_FIRST_PUBLISHED_ON,
            mapOf("tripPlanKey" to mapOf("username" to username, "tripPlanID" to tripPlanID)),
            AddFirstPublishedOnData::class.java,
        )?.addFirstPublishedOn

    suspend fun addLikeToTripPlan(username: String, tripPlanID: String): Boolean? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.ADD_LIKE_TO_TRIP_PLAN,
            mapOf("tripPlanKey" to mapOf("username" to username, "tripPlanID" to tripPlanID)),
            AddLikeToTripPlanData::class.java,
        )?.addLikeToTripPlan

    suspend fun removeLikeToTripPlan(username: String, tripPlanID: String): Boolean? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.REMOVE_LIKE_TO_TRIP_PLAN,
            mapOf("tripPlanKey" to mapOf("username" to username, "tripPlanID" to tripPlanID)),
            RemoveLikeToTripPlanData::class.java,
        )?.removeLikeToTripPlan

    // ---------------------------------------------------------------- 通知

    /**
     * アプリ内通知を取得(getType="latest" で最新、指定なしで一覧)。
     * Web版 components/header.tsx と同じく AMAZON_COGNITO_USER_POOLS で実行する。
     */
    suspend fun listNotificationsFromApp(
        limit: Int = 20,
        getType: String? = null,
        username: String? = null,
        notificationID: String? = null,
        notifiedOn: String? = null,
    ): List<AppNotification> =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.LIST_NOTIFICATIONS_FROM_APP,
            mapOf(
                "limit" to limit,
                "getType" to getType,
                "username" to username,
                "notificationID" to notificationID,
                "notifiedOn" to notifiedOn,
            ),
            ListNotificationsFromAppData::class.java,
        )?.listNotificationsFromApp?.notifications ?: emptyList()

    /** 通知の既読状態を保存 */
    suspend fun markNotificationsRead(
        username: String,
        readNotifications: List<String>,
        checkedLastNoticeOn: String?,
    ): UpdateUserResult? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.UPDATE_USER,
            mapOf(
                "input" to mapOf(
                    "username" to username,
                    "readNotifications" to readNotifications,
                    "checkedLastNoticeOn" to checkedLastNoticeOn,
                ),
            ),
            UpdateUserData::class.java,
        )?.updateUser

    // -------------------------------------------------------------- 掲示板(BBS)

    /** 指定チャンネルの子チャンネルを取得(parentChannelId="top" でトップ階層) */
    suspend fun getBbsChannelsByParent(parentChannelId: String): List<BbsChannel> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.GET_BBS_CHANNELS_BY_PARENT,
            mapOf("parentChannelId" to parentChannelId),
            GetBbsChannelsByParentData::class.java,
        )?.getBbsChannelsByParent?.items?.filter { it.deletedOn.isNullOrBlank() } ?: emptyList()

    /** チャンネル内のトピック一覧を取得(チャンネルID または 投稿者+トピックID) */
    suspend fun listChannelTopics(
        channelId: String? = null,
        ownername: String? = null,
        topicId: String? = null,
        member: Boolean = false,
    ): List<BbsTopic> =
        ApiClient.query(
            if (member) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
            GraphQLDocuments.LIST_CHANNEL_TOPICS,
            mapOf("channelId" to channelId, "ownername" to ownername, "topicId" to topicId),
            ListChannelTopicsData::class.java,
        )?.listChannelTopics ?: emptyList()

    /** トピック内の投稿一覧を取得(旅程のコメントは tripPlanID/routeID/spotId で指定) */
    suspend fun listTopicPosts(
        ownername: String,
        topicId: String? = null,
        tripPlanID: String? = null,
        routeID: String? = null,
        spotId: String? = null,
        member: Boolean = false,
    ): List<BbsPost> =
        ApiClient.query(
            if (member) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
            GraphQLDocuments.LIST_TOPIC_POSTS,
            mapOf(
                "ownername" to ownername,
                "topicId" to topicId,
                "tripPlanID" to tripPlanID,
                "routeID" to routeID,
                "spotId" to spotId,
            ),
            ListTopicPostsData::class.java,
        )?.listTopicPosts ?: emptyList()

    /** 掲示板へ投稿(トピック作成・返信・旅程へのコメント) */
    suspend fun postBbs(
        channelId: String? = null,
        topicId: String? = null,
        topic: String? = null,
        topicModifyType: Int? = null,
        content: String? = null,
        replyPostId: String? = null,
        postId: String? = null,
        askAI: Boolean? = null,
        anonymous: Boolean? = null,
        ownername: String? = null,
        tripPlanID: String? = null,
        routeID: String? = null,
        spotId: String? = null,
    ): PostBbsResult? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.POST_BBS,
            mapOf(
                "channelId" to channelId,
                "topicId" to topicId,
                "topic" to topic,
                "topicModifyType" to topicModifyType,
                "content" to content,
                "replyPostId" to replyPostId,
                "postId" to postId,
                "askAI" to askAI,
                "anonymous" to anonymous,
                "ownername" to ownername,
                "tripPlanID" to tripPlanID,
                "routeID" to routeID,
                "spotId" to spotId,
            ),
            PostBbsData::class.java,
        )?.postBbs

    /** キーワード/タグ/都道府県で公開旅程を検索(Web版 searchPublishedTripPlans / AWS_IAM) */
    suspend fun searchPublishedTripPlans(
        searchType: String,
        searchQuery: String,
    ): List<TripPlanOverview> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.SEARCH_PUBLISHED_TRIP_PLANS,
            mapOf("searchType" to searchType, "searchQuery" to searchQuery),
            SearchPublishedTripPlansData::class.java,
        )?.searchPublishedTripPlans ?: emptyList()

    /** 引用元の旅程に引用先の旅程キーを登録する(Web版 execute-quote-button.tsx) */
    suspend fun addTripPlanKeyToQuoteOrigin(
        originUsername: String,
        originTripPlanID: String,
        destinationUsername: String,
        destinationTripPlanID: String,
    ): Boolean? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.ADD_TRIP_PLAN_KEY_TO_QUOTE_ORIGIN,
            mapOf(
                "quoteOriginTripPlanKey" to mapOf(
                    "username" to originUsername,
                    "tripPlanID" to originTripPlanID,
                ),
                "quoteDestinationTripPlanKey" to mapOf(
                    "username" to destinationUsername,
                    "tripPlanID" to destinationTripPlanID,
                ),
            ),
            AddTripPlanKeyToQuoteOriginData::class.java,
        )?.addTripPlanKeyToQuoteOrigin
}
