package com.tripqot.app.data

import com.amplifyframework.core.Amplify
import com.amplifyframework.storage.StorageAccessLevel
import com.amplifyframework.storage.options.StorageGetUrlOptions
import com.tripqot.app.data.model.ChatbotEvent
import com.tripqot.app.data.model.GetChatbotEventData
import com.tripqot.app.data.model.GetChatbotEventUnauthData
import com.tripqot.app.data.model.GetPreQueryIdData
import com.tripqot.app.data.model.GetUserData
import com.tripqot.app.data.model.GetUserStatisticsData
import com.tripqot.app.data.model.ListPublishedTripPlansData
import com.tripqot.app.data.model.TalkToChatbotData
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserStatistics
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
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
}
