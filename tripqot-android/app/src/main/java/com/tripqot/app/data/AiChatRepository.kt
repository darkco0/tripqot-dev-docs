package com.tripqot.app.data

import android.util.Log
import com.amplifyframework.core.Amplify
import com.amplifyframework.storage.StorageAccessLevel
import com.amplifyframework.storage.options.StorageGetUrlOptions
import com.amplifyframework.storage.options.StorageRemoveOptions
import com.amplifyframework.storage.options.StorageUploadFileOptions
import com.tripqot.app.data.model.AddFirstPublishedOnData
import com.tripqot.app.data.model.AddLikeToTripPlanData
import com.tripqot.app.data.model.AddTripPlanKeyToQuoteOriginData
import com.tripqot.app.data.model.AddTripPlanViewsData
import com.tripqot.app.data.model.AppNotification
import com.tripqot.app.data.model.BbsChannel
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.BbsTopic
import com.tripqot.app.data.model.CreateTripPlanData
import com.tripqot.app.data.model.CreateUserData
import com.tripqot.app.data.model.CreateUserRequestData
import com.tripqot.app.data.model.CreateWithdrawalRequestData
import com.tripqot.app.data.model.DeleteTripPlanData
import com.tripqot.app.data.model.ListCategorizedTripPlansData
import com.tripqot.app.data.model.ListLikedTripPlansData
import com.tripqot.app.data.model.ListPublishedCountriesData
import com.tripqot.app.data.model.ListTranslatedNtfsFromMngData
import com.tripqot.app.data.model.ListUserCommentsData
import com.tripqot.app.data.model.ReportInappropriateData
import com.tripqot.app.data.model.TranslatedNtfFromMng
import com.tripqot.app.data.model.UpdateUserProfileData
import com.tripqot.app.data.model.UpdateUserProfileResult
import com.tripqot.app.data.model.UserComment
import com.tripqot.app.data.model.UserRequestResult
import com.tripqot.app.data.model.WithdrawalRequestResult
import com.tripqot.app.data.model.GeoCodeResult
import com.tripqot.app.data.model.GeoLocation
import com.tripqot.app.data.model.GetBbsChannelsByParentData
import com.tripqot.app.data.model.GetPublishedTripPlanData
import com.tripqot.app.data.model.GetTranslatedTripPlanData
import com.tripqot.app.data.model.GetTripPlanData
import com.tripqot.app.data.model.GetUserData
import com.tripqot.app.data.model.GetUserPointResourceData
import com.tripqot.app.data.model.GetUserStatisticsData
import com.tripqot.app.data.model.ListChannelTopicsData
import com.tripqot.app.data.model.ListCommentCountsData
import com.tripqot.app.data.model.ListNotificationsFromAppData
import com.tripqot.app.data.model.ListPublishedTripPlansData
import com.tripqot.app.data.model.ListPublishedTripPlansResult
import com.tripqot.app.data.model.ListTopicPostsData
import com.tripqot.app.data.model.ListTripPlansData
import com.tripqot.app.data.model.NewAIBbsData
import com.tripqot.app.data.model.PostBbsData
import com.tripqot.app.data.model.PostBbsResult
import com.tripqot.app.data.model.RemoveLikeToTripPlanData
import com.tripqot.app.data.model.SearchGeoCodesData
import com.tripqot.app.data.model.SearchLocationData
import com.tripqot.app.data.model.SearchPublishedTripPlansData
import com.tripqot.app.data.model.SpotCommentCount
import com.tripqot.app.data.model.TripPlan
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.UpdateTripPlanData
import com.tripqot.app.data.model.UpdateUserData
import com.tripqot.app.data.model.UpdateUserResult
import com.tripqot.app.data.model.UpdateUserTripPlanData
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserPointResource
import com.tripqot.app.data.model.UserStatistics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class FirstQuestion(val destination: String, val purpose: String) {
    fun toMap(): Map<String, String> = mapOf("destination" to destination, "purpose" to purpose)
}

private const val TAG = "tripqot.upload"

/** 通信の一時的な失敗(名前解決失敗・タイムアウト等)に備えたアップロードの再試行回数 */
private const val UPLOAD_MAX_ATTEMPTS = 3

/** tripqot のデータアクセス(旅程・掲示板・AI アドバイザー等)を扱うリポジトリ。 */
class AiChatRepository {

    /** nanoid(14) 相当のIDを生成 */
    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(14)

    // ------------------------------------------------------------ AI アドバイザー

    /**
     * 新規 AI 相談トピックを作成する(Web版 create-aitheme.tsx の newAIBbs と同じ)。
     * 戻り値の ownername/topicId で listTopicPosts から AI の回答を取得できる。
     */
    suspend fun newAIBbs(
        destination: String,
        purpose: String,
        language: String = "ja",
        anonymous: Boolean = false,
    ): PostBbsResult? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.NEW_AI_BBS,
            mapOf(
                "newTheme" to FirstQuestion(destination, purpose).toMap(),
                "language" to language,
                "anonymous" to anonymous,
            ),
            NewAIBbsData::class.java,
        )?.newAIBbs

    /**
     * 新規相談の AI 回答が書き込まれるまでポーリングする。
     * newAIBbs 直後に作成される空の AI 投稿(postId)の content が埋まるのを待つ。
     */
    suspend fun waitForNewThemeAnswer(
        ownername: String,
        topicId: String,
        postId: String,
        maxAttempts: Int = 60,
        intervalMs: Long = 1000L,
    ): String {
        var attempts = 0
        while (attempts < maxAttempts) {
            delay(intervalMs)
            attempts++
            val posts = listTopicPosts(ownername = ownername, topicId = topicId, member = true)
            val content = posts.firstOrNull { it.postId == postId }?.content
            if (!content.isNullOrBlank()) return content
        }
        throw IllegalStateException("タイムアウトしました。時間をおいて再度お試しください。")
    }

    /**
     * AI 相談トピックへの追加質問(Web版 topic-body.tsx の askAI 投稿と同じ)。
     * postBbs(askAI=true) で質問を投稿し、生成される AI 回答投稿をポーリングして返す。
     */
    suspend fun askFollowUp(
        channelId: String,
        ownername: String,
        topicId: String,
        prompt: String,
        maxAttempts: Int = 60,
        intervalMs: Long = 1000L,
    ): String {
        val userPost = postBbs(
            channelId = channelId,
            topicId = topicId,
            content = prompt,
            askAI = true,
            anonymous = false,
        ) ?: throw IllegalStateException("質問の投稿に失敗しました")
        val userPostId = userPost.postId
            ?: throw IllegalStateException("質問の投稿に失敗しました")

        var attempts = 0
        while (attempts < maxAttempts) {
            delay(intervalMs)
            attempts++
            val posts = listTopicPosts(ownername = ownername, topicId = topicId, member = true)
            val content = posts.firstOrNull { it.replyPostId == userPostId }?.content
            if (!content.isNullOrBlank()) return content
        }
        throw IllegalStateException("タイムアウトしました。時間をおいて再度お試しください。")
    }

    /** 公開された旅程の一覧を取得。管理者(asAdmin)は USER_POOLS で非公開も含む。 */
    suspend fun listPublishedTripPlans(
        page: Int = 1,
        orderBy: String = "firstPublishedOn",
        asAdmin: Boolean = false,
    ): List<TripPlanOverview> =
        ApiClient.query(
            if (asAdmin) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
            GraphQLDocuments.LIST_PUBLISHED_TRIP_PLANS,
            mapOf("page" to page, "orderBy" to orderBy),
            ListPublishedTripPlansData::class.java,
        )?.listPublishedTripPlans?.tripPlanOverviews ?: emptyList()

    /** 公開旅程の一覧を総件数つきで取得(ページング用)。管理者は非公開も含む。 */
    suspend fun listPublishedTripPlansPage(
        page: Int = 1,
        orderBy: String = "firstPublishedOn",
        asAdmin: Boolean = false,
    ): ListPublishedTripPlansResult? =
        ApiClient.query(
            if (asAdmin) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
            GraphQLDocuments.LIST_PUBLISHED_TRIP_PLANS,
            mapOf("page" to page, "orderBy" to orderBy),
            ListPublishedTripPlansData::class.java,
        )?.listPublishedTripPlans

    /**
     * 特定ユーザの旅程一覧。管理者は非公開も含む。
     * NOTE: バックエンドは username 指定時に orderBy を併用できないため page/orderBy は渡さない。
     */
    suspend fun listUserTripPlans(username: String, asAdmin: Boolean = false): List<TripPlanOverview> =
        ApiClient.query(
            if (asAdmin) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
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
     * 通信が一時的に途切れると Amplify は原因の分からない汎用メッセージで失敗するため、
     * 同じキーへ送り直すだけで安全に再試行できる。
     */
    suspend fun uploadImage(key: String, file: File, contentType: String = "image/jpeg"): String {
        var lastError: Throwable? = null
        for (attempt in 1..UPLOAD_MAX_ATTEMPTS) {
            try {
                return uploadImageOnce(key, file, contentType)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lastError = e
                Log.w(TAG, "uploadImage failed ($attempt/$UPLOAD_MAX_ATTEMPTS) key=$key", e)
                if (attempt < UPLOAD_MAX_ATTEMPTS) delay(2_000L * attempt)
            }
        }
        throw IllegalStateException(
            "写真のアップロードに失敗しました。通信環境を確認してもう一度お試しください。",
            lastError,
        )
    }

    private suspend fun uploadImageOnce(
        key: String,
        file: File,
        contentType: String,
    ): String =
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

    /**
     * S3(protected)の画像/動画を署名付きURL経由でローカルファイルへダウンロードする。
     * AI 解析に渡す写真の取得などに使う。
     */
    suspend fun downloadImage(key: String, dest: File, identityId: String? = null) {
        val url = getImageUrl(key, identityId)
        withContext(Dispatchers.IO) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 30_000
                readTimeout = 120_000
            }
            try {
                conn.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
            } finally {
                conn.disconnect()
            }
        }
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

    /**
     * 会員登録直後の User 初期レコード作成(Web版 confirm-sign-up.tsx / USER_POOLS)。
     * identityID は Cognito Identity Pool の ID。
     */
    suspend fun createUser(input: Map<String, Any?>): UserProfile? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.CREATE_USER,
            mapOf("input" to input),
            CreateUserData::class.java,
        )?.createUser

    /** ユーザ統計情報を取得(Web版 getUserStatistics / AWS_IAM) */
    suspend fun getUserStatistics(username: String): UserStatistics? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.GET_USER_STATISTICS,
            mapOf("username" to username),
            GetUserStatisticsData::class.java,
        )?.getUserStatistics

    /** 自分の現在ポイントを取得(Web版 user-page/point-info.tsx / USER_POOLS) */
    suspend fun getUserPointResource(username: String): UserPointResource? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.GET_USER_POINT_RESOURCE,
            mapOf("username" to username),
            GetUserPointResourceData::class.java,
        )?.getUserPointResource

    /**
     * 自分の旅程一覧を取得(Web版 components/utils.tsx の fetchMyPlans / USER_POOLS)。
     * ホームの「マイ旅程」タブで使用。更新日時の降順に並べ替えて返す。
     */
    suspend fun listMyTripPlans(username: String): List<TripPlanOverview> {
        val items = ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.LIST_TRIP_PLANS,
            mapOf("username" to username),
            ListTripPlansData::class.java,
        )?.listTripPlans?.items ?: emptyList()
        return items.map { it.toOverview() }.sortedByDescending { it.updatedOn ?: "" }
    }

    /** TripPlan(listTripPlans の item)を一覧表示用の TripPlanOverview へ変換する */
    private fun TripPlan.toOverview(): TripPlanOverview = TripPlanOverview(
        username = username,
        tripPlanID = tripPlanID,
        tripPlanName = tripPlanName,
        tripPlanTags = tripPlanTags,
        tripPlanThumbnailID = tripPlanThumbnailID ?: tripPlanPhotoList?.firstOrNull()?.photoID,
        identityID = identityID,
        likedCount = likedCount ?: likedUsernames?.size ?: 0,
        quotedCount = quotedCount ?: quoteDestinationTripPlanKeys?.size ?: 0,
        tripExpenses = tripExpenses,
        tripExpensesUnit = tripExpensesUnit,
        description = description,
        displayName = displayName,
        hasProfileImage = hasProfileImage,
        accessLevel = accessLevel,
        accessCode = accessCode,
        createdOn = createdOn,
        updatedOn = updatedOn,
        firstPublishedOn = firstPublishedOn,
        views = views,
    )

    /** メールマガジン配信の拒否設定を保存(Web版 edit-magazine.tsx / USER_POOLS) */
    suspend fun updateUserNoMagazine(username: String, noMagazine: Boolean) {
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.UPDATE_USER,
            mapOf("input" to mapOf("username" to username, "noMagazine" to noMagazine)),
            UpdateUserData::class.java,
        )
    }

    // ---------------------------------------------------------- 旅程詳細/作成/編集

    /**
     * 他人の旅程詳細を取得。
     * 通常は AWS_IAM(公開範囲のみ)。管理者(asAdmin)は USER_POOLS で非公開・全地点を取得。
     */
    suspend fun getPublishedTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String? = null,
        asAdmin: Boolean = false,
    ): TripPlan? =
        ApiClient.query(
            if (asAdmin) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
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

    /**
     * 公開旅程を指定言語へ翻訳して取得(Web版 getTranslatedTripPlan / AWS_IAM)。
     * target は "ja" / "en" / "zh-CN" / "zh-TW" / "ko" / "es" のいずれか。
     */
    suspend fun getTranslatedTripPlan(
        username: String,
        tripPlanID: String,
        accessCode: String? = null,
        target: String,
    ): TripPlan? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.GET_TRANSLATED_TRIP_PLAN,
            mapOf(
                "username" to username,
                "tripPlanID" to tripPlanID,
                // null だと変数自体が落ち、Lambda が失敗することがあるため空文字を送る
                "accessCode" to (accessCode ?: ""),
                "target" to target,
            ),
            GetTranslatedTripPlanData::class.java,
        )?.getTranslatedTripPlan

    /**
     * 場所名から緯度経度を取得する(Web版 hotel-search.tsx の searchLocation / USER_POOLS)。
     * ホテル連盟検索(楽天)で使用する。
     */
    suspend fun searchLocation(location: String, language: String = "ja"): GeoLocation? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.SEARCH_LOCATION,
            mapOf("location" to location, "language" to language),
            SearchLocationData::class.java,
        )?.searchLocation

    /**
     * 写真の EXIF(GPS/日時)から場所を推定する(Web版 create-button.tsx の searchGeoCodes / AWS_IAM)。
     * geocodes は photoID/latitude/longitude を持つ Map のリスト。
     */
    suspend fun searchGeoCodes(
        tripPlanID: String?,
        geocodes: List<Map<String, Any?>>,
        language: String = "ja",
        weekday: Int? = null,
    ): GeoCodeResult? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.SEARCH_GEO_CODES,
            mapOf(
                "tripPlanID" to tripPlanID,
                "geocodes" to geocodes,
                "language" to language,
                "weekday" to weekday,
            ),
            SearchGeoCodesData::class.java,
        )?.searchGeoCodes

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

    /**
     * 旅程の閲覧数を1増やす(Web版 addTripPlanViews / AWS_IAM)。
     * 非公開の旅程は加算されない(バックエンドで公開のみ対象)。加算後の閲覧数を返す。
     */
    suspend fun addTripPlanViews(username: String, tripPlanID: String): Int? =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.ADD_TRIP_PLAN_VIEWS,
            mapOf("tripPlanKey" to mapOf("username" to username, "tripPlanID" to tripPlanID)),
            AddTripPlanViewsData::class.java,
        )?.addTripPlanViews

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

    /** 地点(spot)ごとのコメント数を取得(Web版 listCommentCounts / AWS_IAM) */
    suspend fun listCommentCounts(
        ownername: String,
        tripPlanID: String,
    ): List<SpotCommentCount> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_COMMENT_COUNTS,
            mapOf("ownername" to ownername, "tripPlanID" to tripPlanID),
            ListCommentCountsData::class.java,
        )?.listCommentCounts ?: emptyList()

    /**
     * spot のコメント欄で AI へ質問する(postBbs(askAI=true) → AI 回答投稿をポーリング)。
     * Web版 topic-body.tsx の spot 単位の投稿と同じく ownername/tripPlanID/routeID/spotId を指定する。
     */
    suspend fun askSpotAI(
        ownername: String,
        tripPlanID: String,
        routeID: String,
        spotId: String,
        prompt: String,
        anonymous: Boolean = false,
        maxAttempts: Int = 60,
        intervalMs: Long = 1000L,
    ): String {
        val userPost = postBbs(
            content = prompt,
            askAI = true,
            anonymous = anonymous,
            ownername = ownername,
            tripPlanID = tripPlanID,
            routeID = routeID,
            spotId = spotId,
        ) ?: throw IllegalStateException("質問の投稿に失敗しました")
        val userPostId = userPost.postId
            ?: throw IllegalStateException("質問の投稿に失敗しました")

        var attempts = 0
        while (attempts < maxAttempts) {
            delay(intervalMs)
            attempts++
            val posts = listTopicPosts(
                ownername = ownername,
                tripPlanID = tripPlanID,
                routeID = routeID,
                spotId = spotId,
                member = true,
            )
            val content = posts.firstOrNull { it.replyPostId == userPostId }?.content
            if (!content.isNullOrBlank()) return content
        }
        throw IllegalStateException("タイムアウトしました。時間をおいて再度お試しください。")
    }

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

    /** 旅程を削除する(Web版 delete-trip-plan.tsx / @auth owner) */
    suspend fun deleteTripPlan(username: String, tripPlanID: String): TripPlan? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.DELETE_TRIP_PLAN,
            mapOf(
                "input" to mapOf(
                    "username" to username,
                    "tripPlanID" to tripPlanID,
                ),
            ),
            DeleteTripPlanData::class.java,
        )?.deleteTripPlan

    /** いいねした旅程一覧(Web版 liked-trip-plans.tsx / @auth private,userPools) */
    suspend fun listLikedTripPlans(
        likedTripPlanKeys: List<Map<String, Any?>>,
    ): List<TripPlanOverview> =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.LIST_LIKED_TRIP_PLANS,
            mapOf("likedTripPlanKeys" to likedTripPlanKeys),
            ListLikedTripPlansData::class.java,
        )?.listLikedTripPlans ?: emptyList()

    /** コメントした旅程一覧(Web版 commented-trip-plans.tsx / @auth private,userPools) */
    suspend fun listUserComments(): List<UserComment> =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.LIST_USER_COMMENTS,
            emptyMap(),
            ListUserCommentsData::class.java,
        )?.listUserComments ?: emptyList()

    /** プロフィール(表示名/自己紹介/SNSリンク等)を更新(Web版 edit-* 相当) */
    suspend fun updateUserProfile(input: Map<String, Any?>): UpdateUserProfileResult? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.UPDATE_USER_PROFILE,
            mapOf("input" to input),
            UpdateUserProfileData::class.java,
        )?.updateUser

    /** 不適切な投稿を通報する(Web版 reportInappropriate) */
    suspend fun reportInappropriate(ownername: String, postId: String): Boolean? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.REPORT_INAPPROPRIATE,
            mapOf("ownername" to ownername, "postId" to postId),
            ReportInappropriateData::class.java,
        )?.reportInappropriate

    /** 公開旅程の国/都道府県一覧(Web版 listPublishedCountries / AWS_IAM) */
    suspend fun listPublishedCountries(
        countries: Boolean,
        language: String?,
        refresh: Boolean? = null,
    ): List<String> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_PUBLISHED_COUNTRIES,
            mapOf(
                "countries" to countries,
                "language" to language,
                "refresh" to refresh,
            ),
            ListPublishedCountriesData::class.java,
        )?.listPublishedCountries ?: emptyList()

    /** 分類済みの公開旅程一覧(Web版 listCategorizedTripPlans / AWS_IAM) */
    suspend fun listCategorizedTripPlans(
        categoryName: String?,
        refresh: Boolean? = null,
    ): List<TripPlanOverview> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_CATEGORIZED_TRIP_PLANS,
            mapOf("categoryName" to categoryName, "refresh" to refresh),
            ListCategorizedTripPlansData::class.java,
        )?.listCategorizedTripPlans ?: emptyList()

    /** 機能要望を送信する(Web版 feature-request.tsx) */
    suspend fun createUserRequest(input: Map<String, Any?>): UserRequestResult? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.CREATE_USER_REQUEST,
            mapOf("input" to input),
            CreateUserRequestData::class.java,
        )?.createUserRequest

    /** 退会リクエストを送信する(Web版 /withdrawal) */
    suspend fun createWithdrawalRequest(username: String): WithdrawalRequestResult? =
        ApiClient.query(
            ApiClient.API_USER_POOLS,
            GraphQLDocuments.CREATE_WITHDRAWAL_REQUEST,
            mapOf("input" to mapOf("username" to username)),
            CreateWithdrawalRequestData::class.java,
        )?.createWithdrawalRequest

    /** 運営からのお知らせ一覧(Web版 notification-list.tsx / AWS_IAM) */
    suspend fun listTranslatedNtfsFromMng(target: String?): List<TranslatedNtfFromMng> =
        ApiClient.query(
            ApiClient.API_IAM,
            GraphQLDocuments.LIST_TRANSLATED_NTFS_FROM_MNG,
            mapOf("target" to target),
            ListTranslatedNtfsFromMngData::class.java,
        )?.listTranslatedNtfsFromMng ?: emptyList()
}
