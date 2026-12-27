package com.tripqot.app.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amplifyframework.auth.AuthUserAttributeKey
import com.amplifyframework.auth.AuthSession
import com.amplifyframework.auth.cognito.AWSCognitoAuthSession
import com.amplifyframework.auth.options.AuthSignUpOptions
import com.amplifyframework.auth.result.AuthResetPasswordResult
import com.amplifyframework.auth.result.AuthSessionResult
import com.amplifyframework.auth.result.AuthSignInResult
import com.amplifyframework.auth.result.AuthSignOutResult
import com.amplifyframework.auth.result.AuthSignUpResult
import com.amplifyframework.api.graphql.GraphQLOperation
import com.amplifyframework.core.Amplify
import com.tripqot.app.TripqotApplication
import com.tripqot.app.data.AiChatRepository
import com.tripqot.app.data.ApiClient
import com.tripqot.app.data.GraphQLDocuments
import com.tripqot.app.data.JapanRegions
import com.tripqot.app.data.PhotoAiRecognizer
import com.tripqot.app.data.PlaceVerifier
import com.tripqot.app.data.PlansCache
import com.tripqot.app.data.TripLocalCache
import com.tripqot.app.data.RecognizedPlace
import com.tripqot.app.data.model.AppNotification
import com.tripqot.app.data.model.BbsChannel
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.BbsTopic
import com.tripqot.app.data.model.GeoCodeResult
import com.tripqot.app.data.model.GeoLocation
import com.tripqot.app.data.model.OnCreateBbsPostData
import com.tripqot.app.data.model.OnCreateBbsTopicData
import com.tripqot.app.data.model.RouteModel
import com.tripqot.app.data.model.SpotModel
import com.tripqot.app.data.model.TripPlan
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.TripPlanPhoto
import com.tripqot.app.data.model.UserComment
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserStatistics
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ChatMessage(val fromUser: Boolean, val text: String)

/** 掲示板トップの階層(親チャンネル + 子チャンネル) */
data class BbsTopChannel(val channel: BbsChannel, val children: List<BbsChannel>)

/** 新規旅程作成のリクエスト */
data class NewTripPlanRequest(
    val name: String,
    val days: Int,
    val startAt: String,
    val expenses: Int?,
    val expensesUnit: String,
    val description: String,
)

/** コメント欄を開いている地点(spot)。掲示板システムを routeID/spotId で流用する。 */
data class SpotCommentTarget(
    val ownername: String,
    val tripPlanID: String,
    val routeID: String,
    val spotId: String,
    val spotName: String,
)

/** クイック作成用の写真1枚分(Web版 create-button.tsx の PhotoInfo 相当) */
private data class QuickPhoto(val id: String, val input: PhotoInput) {
    val dateTime: java.util.Date? get() = input.dateTime
    /** 撮影日時(EXIF)。無い場合はファイル更新日時で代用する */
    val effectiveDate: java.util.Date
        get() = dateTime ?: java.util.Date(input.lastModifiedSec * 1000L)
    val lat: Double? get() = input.latitude
    val lng: Double? get() = input.longitude
}

/** クイック作成で生成したルート群と、写真から判定した国 */
private data class QuickRoutes(val routes: List<Map<String, Any?>>, val country: String?)

/** クイック作成のルート1日分の生成結果 */
private data class QuickRouteResult(val route: MutableMap<String, Any?>, val country: String?)

class AppViewModel : ViewModel() {

    private val repo = AiChatRepository()

    // ---- ナビゲーション ----
    private var routeStack by mutableStateOf<List<AppRoute>>(listOf(AppRoute.Home))

    val route: AppRoute get() = routeStack.last()
    val canGoBack: Boolean get() = routeStack.size > 1

    fun navigate(r: AppRoute) {
        // 一覧画面(ホーム/いいね/コメント)から別画面(旅程詳細など)へ進む時、戻ったらスクロール位置を復元する合図を立てる。
        // 復元先は「今その画面を離れる時点」の位置を控えておく(戻り先で再描画されても値が変わらないように)。
        if (route == AppRoute.Home) {
            restoreHomeScroll = true
            restoreHomeTargetIndex = homeScrollIndex
            restoreHomeTargetOffset = homeScrollOffset
        }
        if (route == AppRoute.LikedPlans) {
            restoreLikedPlansScroll = true
            restoreLikedPlansTargetIndex = likedPlansScrollIndex
            restoreLikedPlansTargetOffset = likedPlansScrollOffset
        }
        if (route == AppRoute.CommentedPlans) {
            restoreCommentedPlansScroll = true
            restoreCommentedPlansTargetIndex = commentedPlansScrollIndex
            restoreCommentedPlansTargetOffset = commentedPlansScrollOffset
        }
        routeStack = routeStack + r
    }

    fun goBack() {
        if (routeStack.size > 1) routeStack = routeStack.dropLast(1)
    }

    /**
     * 現在の画面を置き換えて遷移する。編集画面→プレビュー(旅程詳細)のように、
     * 「戻る」で編集画面へ戻したくない場合に使う。
     */
    fun replaceTop(r: AppRoute) {
        routeStack = if (routeStack.isEmpty()) listOf(r) else routeStack.dropLast(1) + r
    }

    /** 下部タブの切り替え(履歴をリセットしてそのタブのルートへ) */
    fun selectTab(r: AppRoute) {
        routeStack = listOf(r)
        // タブ切替は先頭表示なのでスクロール復元はしない
        restoreHomeScroll = false
        restoreLikedPlansScroll = false
        restoreCommentedPlansScroll = false
        // ホームを開いた時は常に最新の旅程を読み込み直す(タブを切り替えて戻った時も最新化する)
        if (r == AppRoute.Home) refreshHome()
        // 未読通知の有無も最新化する(Web版 header.tsx がページ表示ごとに判定するのと同じ)
        refreshNotificationBadge()
    }

    /**
     * ホーム画面を最新の状態に読み込み直す。
     * 現在の表示内容(検索/おすすめ/マイ旅程/新着などの並び)に応じて対象のみ再取得する。
     */
    fun refreshHome() {
        when {
            searchQuery.isNotBlank() -> searchPlans(searchQuery, searchType)
            plansOrderBy == "recommend" -> loadRecommendPlans()
            plansOrderBy == "my" -> loadMyTabPlans()
            else -> loadPlans()
        }
    }

    // ---- 認証 ----
    var username by mutableStateOf<String?>(null)
        private set
    var authBusy by mutableStateOf(false)
        private set
    var authMessage by mutableStateOf<String?>(null)
        private set
    var needConfirm by mutableStateOf(false)
        private set

    /**
     * 起動時の認証状態判定が完了したかどうか。
     * 未判定のうちにログイン画面を出すとログイン済みユーザーにも一瞬ちらつくため、
     * 判定完了までは待機表示にする([MainActivity.TripqotApp] 参照)。
     */
    var authChecked by mutableStateOf(false)
        private set

    /**
     * ログイン/登録成功直後、システムパスワードマネージャへ保存を促すための一時値。
     * UI 側で Credential Manager / Autofill commit 後に [clearPendingPasswordSave] する。
     */
    var pendingPasswordSave by mutableStateOf<Pair<String, String>?>(null)
        private set

    fun clearPendingPasswordSave() {
        pendingPasswordSave = null
    }

    // ---- タイムライン(公開旅程) ----
    var plans by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var plansBusy by mutableStateOf(false)
        private set
    var plansLoadingMore by mutableStateOf(false)
        private set
    var plansHasMore by mutableStateOf(true)
        private set
    var plansError by mutableStateOf<String?>(null)
        private set
    private var plansPage = 1
    private var plansTotal = 0
    /** キャッシュ表示中のバックグラウンド更新用ジョブ(新しい要求でキャンセルする) */
    private var plansLoadJob: Job? = null
    /**
     * 先頭ページの取得(またはキャッシュ復元)が終わるまで追記読み込みを禁止する。
     * 空の一覧のまま page=2 だけが載り「最新8件が欠ける」のを防ぐ。
     */
    private var allowLoadMore = false

    // ---- プロフィール(個人画面) ----
    var profile by mutableStateOf<UserProfile?>(null)
        private set
    var statistics by mutableStateOf<UserStatistics?>(null)
        private set
    var avatarUrl by mutableStateOf<String?>(null)
        private set
    var myPlans by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var myPoints by mutableStateOf<Int?>(null)
        private set
    var profileBusy by mutableStateOf(false)
        private set
    var profileError by mutableStateOf<String?>(null)
        private set

    // ---- AI チャット ----
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var chatBusy by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set

    // AI 相談トピック(BBS)。newAIBbs で作成し、以降の追加質問で再利用する。
    private var aiChannelId: String? = null
    private var aiTopicId: String? = null
    private var aiOwnername: String? = null

    // ---- 旅程詳細 ----
    var detailPlan by mutableStateOf<TripPlan?>(null)
        private set
    var detailBusy by mutableStateOf(false)
        private set
    var detailError by mutableStateOf<String?>(null)
        private set
    var detailMessage by mutableStateOf<String?>(null)
        private set
    private var detailAccessCode: String? = null

    // ---- 旅程作成 ----
    var createBusy by mutableStateOf(false)
        private set
    var createError by mutableStateOf<String?>(null)
        private set

    // ---- クイック作成(写真から自動作成) ----
    var quickCreateBusy by mutableStateOf(false)
        private set
    var quickCreateMessage by mutableStateOf<String?>(null)
        private set
    var quickCreateProgress by mutableStateOf(0f)
        private set
    var quickCreateError by mutableStateOf<String?>(null)
        private set

    /** クイック作成が完了して非公開で保存された旅程のID(未作成なら null) */
    var quickCreatedPlanId by mutableStateOf<String?>(null)
        private set

    // ---- 旅程編集 ----
    var editPlan by mutableStateOf<TripPlan?>(null)
        private set
    var editBusy by mutableStateOf(false)
        private set
    var editError by mutableStateOf<String?>(null)
        private set
    var editMessage by mutableStateOf<String?>(null)
        private set

    // ---- 通知 ----
    var notifications by mutableStateOf<List<AppNotification>>(emptyList())
        private set
    var notificationsBusy by mutableStateOf(false)
        private set
    var notificationsError by mutableStateOf<String?>(null)
        private set
    var hasUnreadNotifications by mutableStateOf(false)
        private set

    // ---- 掲示板(BBS) ----
    var bbsTopChannels by mutableStateOf<List<BbsTopChannel>>(emptyList())
        private set
    var bbsBusy by mutableStateOf(false)
        private set
    var bbsError by mutableStateOf<String?>(null)
        private set
    var bbsTopics by mutableStateOf<List<BbsTopic>>(emptyList())
        private set
    var bbsTopicsBusy by mutableStateOf(false)
        private set
    var bbsTopicsError by mutableStateOf<String?>(null)
        private set
    var bbsPosts by mutableStateOf<List<BbsPost>>(emptyList())
        private set
    var bbsPostsBusy by mutableStateOf(false)
        private set
    var bbsPostsError by mutableStateOf<String?>(null)
        private set
    var bbsPostBusy by mutableStateOf(false)
        private set
    var bbsPostMessage by mutableStateOf<String?>(null)
        private set

    // ---- ユーザページ(他人・自分のプロフィール) ----
    var userPageUser by mutableStateOf<UserProfile?>(null)
        private set
    var userPageStatistics by mutableStateOf<UserStatistics?>(null)
        private set
    var userPagePlans by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var userPageAvatar by mutableStateOf<String?>(null)
        private set
    var userPageBusy by mutableStateOf(false)
        private set
    var userPageError by mutableStateOf<String?>(null)
        private set

    // ---- 旅程のコメント ----
    var planComments by mutableStateOf<List<BbsPost>>(emptyList())
        private set
    var planCommentsBusy by mutableStateOf(false)
        private set
    var planCommentsError by mutableStateOf<String?>(null)
        private set
    var planCommentSending by mutableStateOf(false)
        private set
    var planCommentMessage by mutableStateOf<String?>(null)
        private set

    // ---- 地点(spot)のコメント & AI 質問 ----
    var spotCommentTarget by mutableStateOf<SpotCommentTarget?>(null)
        private set
    var spotComments by mutableStateOf<List<BbsPost>>(emptyList())
        private set
    var spotCommentsBusy by mutableStateOf(false)
        private set
    var spotCommentsError by mutableStateOf<String?>(null)
        private set
    var spotCommentSending by mutableStateOf(false)
        private set
    var spotCommentMessage by mutableStateOf<String?>(null)
        private set
    /** "routeID/spotId" -> コメント件数 */
    var spotCommentCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    // ---- 旅程の翻訳 ----
    var translatedPlan by mutableStateOf<TripPlan?>(null)
        private set
    var translateTarget by mutableStateOf<String?>(null)
        private set
    var translateBusy by mutableStateOf(false)
        private set
    var translateError by mutableStateOf<String?>(null)
        private set

    // ---- ホームのスクロール位置(旅程詳細から戻った時に復元する) ----
    var homeScrollIndex by mutableStateOf(0)
        private set
    var homeScrollOffset by mutableStateOf(0)
        private set

    fun saveHomeScroll(index: Int, offset: Int) {
        homeScrollIndex = index
        homeScrollOffset = offset
    }

    /** ホーム並びタブを切り替えるたびに +1。LazyColumn を先頭へ戻す合図 */
    var homeOrderEpoch by mutableStateOf(0)
        private set

    /** 旅程詳細などからホームへ戻った時にスクロール位置を復元する合図 */
    var restoreHomeScroll by mutableStateOf(false)
        private set

    /** 復元先(ホームを離れた時点の位置)。復元処理はこの値だけを見る */
    var restoreHomeTargetIndex by mutableStateOf(0)
        private set
    var restoreHomeTargetOffset by mutableStateOf(0)
        private set

    fun clearHomeScrollRestore() {
        restoreHomeScroll = false
    }

    // ---- 検索 ----
    var searchResults by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var searchBusy by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set
    var searchQuery by mutableStateOf("")
        private set
    var searchType by mutableStateOf("FREE_WORD")
        private set

    init {
        // 起動直後は端末キャッシュを先に表示。Amplify 認証が落ち着いてからネット更新する。
        // (起動直後の IAM/認証未準備で NPE・失敗し、手動プル更新が必要になるのを防ぐ)
        if (restorePlansCache()) {
            allowLoadMore = true
        }
        viewModelScope.launch {
            refreshAuthInternal()
            // Amplify API プラグインが使えるまで短く待つ
            delay(400)
            loadPlans(autoRetry = true)
        }
    }

    /**
     * ホーム一覧の端末キャッシュを復元する(現在の orderBy と一致する場合のみ)。
     * @return キャッシュを適用できたとき true
     */
    private fun restorePlansCache(): Boolean {
        return try {
            val app = TripqotApplication.instance
            val cached = PlansCache.load(app, plansOrderBy) ?: return false
            plans = cached.plans
            plansTotal = cached.total
            // ページ番号は「何件分か」から推定し直す。古いキャッシュが page=2 のみ等の
            // 不整合でも、追記が page=3 へ飛んで先頭を欠くのを避ける。
            plansPage = estimatePlansPage(cached.plans.size, cached.page)
            plansHasMore = plans.isNotEmpty() && plans.size < plansTotal
            plansError = null
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 1ページあたりの件数(Web / Lambda と同じ 8 件) */
    private fun estimatePlansPage(loadedCount: Int, cachedPage: Int): Int {
        if (loadedCount <= 0) return 1
        val byCount = ((loadedCount + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
        // キャッシュ page が件数と大きく食い違う(例: 8件なのに page=2)ときは件数側を信じる
        return if (cachedPage in 1..byCount) cachedPage.coerceAtLeast(1) else byCount
    }

    /** ユーザー向けの読み込みエラー文言(内部例外メッセージは出さない) */
    private fun friendlyPlansError(e: Exception): String {
        val raw = e.message.orEmpty()
        if (raw.contains("null object reference", ignoreCase = true) ||
            raw.contains("NullPointer", ignoreCase = true) ||
            raw.contains("getValue()", ignoreCase = true)
        ) {
            return "読み込みに失敗しました。画面を下に引いて再読み込みしてください。"
        }
        if (raw.isBlank() || raw.length > 120 || raw.contains('\n')) {
            return "読み込みに失敗しました"
        }
        return raw
    }

    private fun persistPlansCache() {
        try {
            PlansCache.save(
                context = TripqotApplication.instance,
                orderBy = plansOrderBy,
                plans = plans,
                total = plansTotal,
                page = plansPage,
            )
        } catch (_: Exception) {
            // キャッシュ保存失敗は無視する
        }
    }

    // ---------------------------------------------------------------- 認証

    fun refreshAuth() {
        viewModelScope.launch { refreshAuthInternal() }
    }

    private suspend fun refreshAuthInternal() {
        try {
            val session = fetchSession()
            username = if (session.isSignedIn) fetchCurrentUsername() else null
        } catch (_: Exception) {
            username = null
        }
        authChecked = true
        if (username != null) loadProfile() else clearProfile()
    }

    fun signIn(user: String, password: String) {
        val name = user.trim()
        val pass = password.trim()
        if (name.isBlank() || pass.isBlank()) {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        authBusy = true
        authMessage = null
        viewModelScope.launch {
            try {
                val result = doSignIn(name, pass)
                if (result.isSignedIn) {
                    username = fetchCurrentUsername() ?: name
                    // ログイン画面で選んだ言語を端末の設定へ同期する。
                    syncAppLanguageOnLogin()
                    pendingPasswordSave = name to pass
                    authMessage = "ログインしました"
                    needConfirm = false
                    // DynamoDB の User レコードが無いアカウントでも失敗しないよう、先に作成を保証する。
                    ensureCurrentUserProfile()
                    loadPlans()
                    loadProfile()
                } else {
                    authMessage = "追加の確認が必要です"
                }
            } catch (e: Exception) {
                authMessage = friendlySignInError(e)
            } finally {
                authBusy = false
            }
        }
    }

    /** authMessage を消す(スナックバー表示後に呼ばれる) */
    fun clearAuthMessage() {
        authMessage = null
    }

    /**
     * パスワードポリシー: 8文字以上、英大文字・英小文字・数字を各1文字以上。
     * 問題がなければ null、あれば利用者向けメッセージを返す。
     */
    private fun passwordPolicyError(password: String): String? {
        val hasLower = password.any { it in 'a'..'z' }
        val hasUpper = password.any { it in 'A'..'Z' }
        val hasDigit = password.any { it.isDigit() }
        return when {
            password.length < 8 || !hasLower || !hasUpper || !hasDigit ->
                "パスワードは8文字以上で、英大文字・英小文字・数字をそれぞれ1文字以上含めてください"
            else -> null
        }
    }

    private fun emailFormatError(email: String): String? {
        val trimmed = email.trim()
        if (trimmed.isBlank()) return "新規登録にはメールアドレスが必要です"
        // Cognito が受け付ける簡易形式チェック
        val ok = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(trimmed)
        return if (ok) null else "メールアドレスの形式が正しくありません"
    }

    /** Amplify/Cognito 例外の message・cause・クラス名をまとめて照合できるようにする */
    private fun authErrorBlob(e: Throwable): String {
        val parts = mutableListOf<String>()
        var cur: Throwable? = e
        var depth = 0
        while (cur != null && depth < 8) {
            cur.message?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            parts.add(cur.javaClass.name)
            parts.add(cur.javaClass.simpleName)
            cur = cur.cause
            depth++
        }
        return parts.joinToString("\n")
    }

    /** Cognito のエラーを利用者向けの日本語メッセージに変換する */
    private fun friendlyAuthError(e: Exception): String {
        val text = authErrorBlob(e)
        return when {
            text.contains("UsernameExists", ignoreCase = true) ->
                "このユーザー名は既に登録されています。ログインしてください。"
            text.contains("AliasExists", ignoreCase = true) ->
                "このメールアドレスは既に登録されています。別のメールかログインをお試しください。"
            text.contains("InvalidPassword", ignoreCase = true) ||
                text.contains("Password did not conform", ignoreCase = true) ->
                "パスワードの形式が正しくありません。8文字以上で英大文字・英小文字・数字を含めてください。"
            text.contains("InvalidParameter", ignoreCase = true) ->
                "入力内容に問題があります。ユーザー名・メールアドレス・パスワードを確認してください。"
            text.contains("CodeDelivery", ignoreCase = true) ->
                "確認メールを送信できませんでした。メールアドレスを確認してください。"
            text.contains("UserNotConfirmed", ignoreCase = true) ->
                "メールの確認が完了していません。確認コードを入力してください。"
            text.contains("CodeMismatch", ignoreCase = true) -> "確認コードが正しくありません"
            text.contains("ExpiredCode", ignoreCase = true) ->
                "確認コードの有効期限が切れています。再送信するか新規登録からやり直してください。"
            text.contains("LimitExceeded", ignoreCase = true) ||
                text.contains("TooManyRequests", ignoreCase = true) ->
                "試行回数が上限に達しました。しばらくしてからお試しください"
            text.contains("PasswordResetRequired", ignoreCase = true) -> "パスワードの再設定が必要です"
            text.contains("UserNotFound", ignoreCase = true) -> "ユーザーが見つかりません"
            text.contains("NotAuthorized", ignoreCase = true) ||
                text.contains("Incorrect username or password", ignoreCase = true) ->
                "ユーザー名またはパスワードが正しくありません"
            text.contains("not authorized", ignoreCase = true) ->
                "ユーザー名またはパスワードが正しくありません"
            else -> {
                // 上記のいずれにも当てはまらない場合でも、原因が分かるよう実際のエラー内容を表示する。
                val detail = authErrorDetail(e) ?: e.message?.trim()
                if (detail.isNullOrBlank()) {
                    "処理に失敗しました。時間をおいて再度お試しください"
                } else {
                    "エラーが発生しました：$detail"
                }
            }
        }
    }

    /** 例外チェーンから最も具体的なメッセージを取り出す（原因不明時の表示用）。 */
    private fun authErrorDetail(e: Throwable?): String? {
        var cur = e
        var depth = 0
        var fallback: String? = null
        while (cur != null && depth < 8) {
            val msg = cur.message?.trim()
            if (!msg.isNullOrBlank() && !msg.equals("Unknown error", ignoreCase = true)) {
                fallback = fallback ?: msg
                // Cognito 由来の例外はメッセージが具体的なので優先して返す。
                val cls = cur.javaClass.simpleName
                if (cls.contains("Exception", ignoreCase = true) && cls != "AuthException") {
                    return msg
                }
            }
            cur = cur.cause
            depth++
        }
        return fallback
    }

    private fun friendlySignInError(e: Exception): String {
        val base = friendlyAuthError(e)
        return if (base == "ユーザー名またはパスワードが正しくありません") {
            "ユーザー名またはパスワードが正しくありません。初めての方は「新規登録」を押してください。"
        } else {
            base
        }
    }

    private fun friendlySignUpError(e: Exception): String {
        val base = friendlyAuthError(e)
        // 登録フローでログイン用メッセージが出ると原因が分からなくなる
        return if (base == "ユーザー名またはパスワードが正しくありません") {
            "登録に失敗しました。ユーザー名・メールアドレス・パスワードを確認してください。"
        } else {
            base
        }
    }

    fun signUp(user: String, password: String, email: String) {
        val name = user.trim()
        val mail = email.trim()
        val pass = password.trim()
        if (name.isBlank() || pass.isBlank()) {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        emailFormatError(mail)?.let {
            authMessage = it
            return
        }
        passwordPolicyError(pass)?.let {
            authMessage = it
            return
        }
        authBusy = true
        authMessage = null
        viewModelScope.launch {
            try {
                val result = doSignUp(name, pass, mail)
                if (result.isSignUpComplete) {
                    // 登録完了後はそのままログインして会員画面へ
                    signInAfterRegistration(name, pass)
                } else {
                    needConfirm = true
                    authMessage = "確認コードをメールに送信しました。メールを確認してコードを入力してください。"
                }
            } catch (e: Exception) {
                authMessage = friendlySignUpError(e)
            } finally {
                authBusy = false
            }
        }
    }

    fun confirmSignUp(user: String, code: String, password: String) {
        val pass = password.trim()
        authBusy = true
        viewModelScope.launch {
            try {
                val name = user.trim()
                val result = doConfirm(name, code.trim())
                if (result.isSignUpComplete) {
                    needConfirm = false
                    // メール確認後もそのままログインして会員画面へ
                    if (pass.isNotBlank()) {
                        signInAfterRegistration(name, pass)
                    } else {
                        authMessage = "確認が完了しました。ログインしてください。"
                    }
                } else {
                    needConfirm = true
                    authMessage = "確認コードが正しくありません"
                }
            } catch (e: Exception) {
                authMessage = friendlySignUpError(e)
            } finally {
                authBusy = false
            }
        }
    }

    /** 新規登録(または確認)完了後に自動ログインし、会員画面へ進める */
    private suspend fun signInAfterRegistration(name: String, password: String) {
        try {
            val result = doSignIn(name, password)
            if (result.isSignedIn) {
                username = fetchCurrentUsername() ?: name
                // 新規登録(ログイン画面)で選んだ言語を端末の設定へ同期する。
                syncAppLanguageOnLogin()
                pendingPasswordSave = name to password
                needConfirm = false
                // Web版 confirm-sign-up.tsx と同様、サインイン直後に User 初期レコードを作成する
                ensureCurrentUserProfile()
                authMessage = "登録が完了しました"
                loadPlans()
                loadProfile()
            } else {
                authMessage = "登録は完了しました。ログインしてください。"
            }
        } catch (e: Exception) {
            // 登録自体は成功している可能性があるので、ログイン失敗を登録失敗と誤表示しない
            needConfirm = false
            authMessage = "登録は完了しました。下の「ログイン」を押してください。"
        }
    }

    /**
     * ログイン中ユーザの DynamoDB User を返す。未作成なら Cognito identityID で createUser する。
     * 新規登録直後に getUser が空だと旅程作成で「ユーザー情報の取得に失敗」になるため必須。
     */
    private suspend fun ensureCurrentUserProfile(): UserProfile {
        val user = username
            ?: throw IllegalStateException("ログインが必要です")
        val existing = profile ?: repo.getUser(user)?.also { profile = it }
        if (!existing?.identityID.isNullOrBlank()) {
            return existing!!
        }
        val identityId = fetchCognitoIdentityId()
            ?: throw IllegalStateException("ユーザー情報の取得に失敗しました。再度ログインしてください。")
        return try {
            val created = repo.createUser(
                mapOf(
                    "username" to user,
                    "identityID" to identityId,
                    "displayName" to "",
                    "gainedTotalPoints" to 0,
                    "readNotifications" to emptyList<String>(),
                    "isDisplayUnreadMark" to true,
                ),
            ) ?: throw IllegalStateException("ユーザー情報の作成に失敗しました")
            profile = created
            created
        } catch (e: Exception) {
            // 既に作成済み(競合)なら再取得
            val retried = repo.getUser(user)?.also { profile = it }
            if (!retried?.identityID.isNullOrBlank()) {
                retried!!
            } else {
                throw e
            }
        }
    }

    /** Cognito Identity Pool の identityId(Web版 Auth.currentUserInfo().id 相当) */
    private suspend fun fetchCognitoIdentityId(): String? {
        val session = fetchSession() as? AWSCognitoAuthSession ?: return null
        val result = session.identityIdResult
        return if (result.type == AuthSessionResult.Type.SUCCESS) result.value else null
    }

    fun signOut() {
        authBusy = true
        viewModelScope.launch {
            try {
                doSignOut()
            } catch (_: Exception) {
                // 無視
            } finally {
                username = null
                clearProfile()
                hasUnreadNotifications = false
                stopTopicPostsSubscription()
                stopChannelTopicsSubscription()
                authBusy = false
                authMessage = "ログアウトしました"
            }
        }
    }

    // ---- パスワード再設定(Web版 reset-password.tsx) ----
    var resetBusy by mutableStateOf(false)
        private set
    var resetMessage by mutableStateOf<String?>(null)
        private set

    /** パスワード再設定コードを送信済みかどうか(UI のステップ切り替え用) */
    var resetCodeSent by mutableStateOf(false)
        private set

    /** パスワード再設定コードをメール送信する(Web版 Auth.forgotPassword) */
    fun requestPasswordReset(userInput: String) {
        val name = userInput.trim()
        if (name.isBlank()) {
            resetMessage = "ユーザー名を入力してください"
            return
        }
        resetBusy = true
        resetMessage = null
        viewModelScope.launch {
            try {
                doResetPassword(name)
                resetCodeSent = true
                resetMessage = "確認コードをメールで送信しました"
            } catch (e: Exception) {
                resetMessage = friendlyAuthError(e)
            } finally {
                resetBusy = false
            }
        }
    }

    /**
     * 確認コードと新しいパスワードで再設定を確定し、Web版と同じくそのままログインする。
     * (Web版 reset-password.tsx: forgotPasswordSubmit → signIn)
     */
    fun confirmPasswordReset(userInput: String, code: String, newPassword: String) {
        val name = userInput.trim()
        val pass = newPassword.trim()
        if (name.isBlank() || code.isBlank() || pass.isBlank()) {
            resetMessage = "確認コードと新しいパスワードを入力してください"
            return
        }
        passwordPolicyError(pass)?.let {
            resetMessage = it
            return
        }
        resetBusy = true
        resetMessage = null
        viewModelScope.launch {
            try {
                doConfirmResetPassword(name, pass, code.trim())
                // 再設定後はそのままログインする
                val result = doSignIn(name, pass)
                if (result.isSignedIn) {
                    username = fetchCurrentUsername() ?: name
                    pendingPasswordSave = name to pass
                    resetCodeSent = false
                    authMessage = "パスワードを変更してログインしました"
                    loadPlans()
                    loadProfile()
                } else {
                    authMessage = "パスワードを変更しました。ログインしてください。"
                    resetCodeSent = false
                }
            } catch (e: Exception) {
                resetMessage = friendlyAuthError(e)
            } finally {
                resetBusy = false
            }
        }
    }

    /** パスワード再設定フォームを初期状態に戻す */
    fun clearPasswordReset() {
        resetCodeSent = false
        resetMessage = null
    }

    // ------------------------------------------------------------ タイムライン

    /** S3(protected)の画像URLを取得(失敗時はnull) */
    suspend fun imageUrl(key: String, identityId: String? = null): String? =
        try {
            repo.getImageUrl(key, identityId)
        } catch (_: Exception) {
            null
        }

    /**
     * 地点に紐づけた写真から AI(視覚モデル) + GPS 逆引きで
     * 地点名・旅行小記・住所・最寄り駅・営業時間を推定する。
     * 写真は S3 から一時ファイルへダウンロードして解析する。生成できなければ null を返す。
     */
    suspend fun generateSpotPlaceFromPhotos(
        context: Context,
        planId: String?,
        identityID: String?,
        photoIDs: List<String>,
    ): RecognizedPlace? {
        if (planId.isNullOrBlank() || photoIDs.isEmpty()) return null
        val ids = photoIDs.filter { it.isNotBlank() }.take(AI_PHOTOS_PER_NODE)
        // アップロード時に note へ保存した GPS(__TQGEO__)を優先(圧縮 JPEG は EXIF GPS が落ちる)
        val gpsFromNotes = ids.firstNotNullOfOrNull { id ->
            editPlan?.tripPlanPhotoList
                ?.firstOrNull { it.photoID == id }
                ?.let { parsePhotoGeo(it.note) }
        }
        val files = withContext(Dispatchers.IO) {
            ids.mapNotNull { photoId ->
                runCatching {
                    val f = File.createTempFile("tripqot_ai_", ".jpg", context.cacheDir)
                    repo.downloadImage("$planId/$photoId", f, identityID)
                    f
                }.getOrNull()
            }
        }
        if (files.isEmpty() && gpsFromNotes == null) return null
        val gpsFromExif = files.firstNotNullOfOrNull { readExifGpsFromFile(it) }
        val gps = gpsFromNotes ?: gpsFromExif

        // 1) Web と同じ searchGeoCodes(GPS→地点名・住所)
        val geo = if (gps != null) {
            runCatching {
                repo.searchGeoCodes(
                    tripPlanID = planId,
                    geocodes = listOf(
                        mapOf(
                            "photoID" to ids.first(),
                            "latitude" to gps.first,
                            "longitude" to gps.second,
                        ),
                    ),
                    language = "ja",
                    weekday = null,
                )
            }.getOrNull()
        } else {
            null
        }

        // 2) 視覚モデルで小記 + 地点補完
        val ai = if (PhotoAiRecognizer.isConfigured && files.isNotEmpty()) {
            runCatching {
                PhotoAiRecognizer.recognize(files, gps?.first, gps?.second)
            }.getOrNull()
        } else {
            null
        }
        files.forEach { runCatching { it.delete() } }

        // 3) ネット照合 / 逆ジオコーディング
        val seed = RecognizedPlace(
            name = geo?.name?.takeIf { it.isNotBlank() } ?: ai?.name,
            address = geo?.address?.takeIf { it.isNotBlank() } ?: ai?.address,
            country = geo?.country?.takeIf { it.isNotBlank() } ?: ai?.country,
            spotType = geo?.type?.takeIf { it.isNotBlank() } ?: ai?.spotType.orEmpty(),
            latitude = gps?.first ?: ai?.latitude ?: geo?.location?.latitude,
            longitude = gps?.second ?: ai?.longitude ?: geo?.location?.longitude,
            note = ai?.note,
            confidence = ai?.confidence ?: if (geo != null) 0.8 else 0.0,
            nearestStation = ai?.nearestStation,
            businessHourOpen = geo?.hourOpen?.takeIf { it.isNotBlank() } ?: ai?.businessHourOpen,
            businessHourClose = geo?.hourClose?.takeIf { it.isNotBlank() } ?: ai?.businessHourClose,
        )
        if (seed.name.isNullOrBlank() && seed.note.isNullOrBlank() &&
            seed.address.isNullOrBlank() && seed.nearestStation.isNullOrBlank()
        ) {
            return null
        }
        val verified = runCatching { PlaceVerifier.verify(seed) }.getOrNull()
        var merged = if (verified != null) {
            seed.copy(
                name = listOfNotNull(verified.name, seed.name).firstOrNull { it.isNotBlank() },
                address = listOfNotNull(verified.address, seed.address).firstOrNull { it.isNotBlank() },
                country = listOfNotNull(seed.country, verified.country).firstOrNull { it.isNotBlank() },
                nearestStation = listOfNotNull(verified.nearestStation, seed.nearestStation)
                    .firstOrNull { it.isNotBlank() },
                businessHourOpen = listOfNotNull(verified.businessHourOpen, seed.businessHourOpen)
                    .firstOrNull { it.isNotBlank() },
                businessHourClose = listOfNotNull(verified.businessHourClose, seed.businessHourClose)
                    .firstOrNull { it.isNotBlank() },
            )
        } else {
            seed
        }
        // 名称が空で住所がある場合は住所先頭を名称にする
        if (merged.name.isNullOrBlank() && !merged.address.isNullOrBlank()) {
            merged = merged.copy(
                name = merged.address.substringBefore(',').trim().take(MAX_SPOT_NAME_LENGTH),
            )
        }
        return merged
    }

    /** @deprecated 互換のため残す。新規は [generateSpotPlaceFromPhotos] を使う */
    suspend fun generateSpotNote(
        context: Context,
        planId: String?,
        identityID: String?,
        photoIDs: List<String>,
    ): String? = generateSpotPlaceFromPhotos(context, planId, identityID, photoIDs)
        ?.note?.takeIf { it.isNotBlank() }

    /**
     * 端末から選択した動画を S3(protected) へアップロードする。
     * Web 版と同じく **videoID のみ** を返し、再生時に `planId/videoID` へ解決する。
     * 長さは [MAX_SPOT_VIDEO_SECONDS] 秒以内、MIME は主流動画形式のみ許可。
     */
    suspend fun uploadSpotVideo(context: Context, planId: String, uri: Uri): String {
        val contentType = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val mimeOk = contentType.startsWith("video/") && (
            contentType in ALLOWED_SPOT_VIDEO_MIME_TYPES ||
                contentType == "video/*" ||
                contentType.substringBefore(';') in ALLOWED_SPOT_VIDEO_MIME_TYPES
            )
        if (contentType.isNotBlank() && !mimeOk) {
            throw IllegalStateException(
                "対応していない動画形式です（MP4 / MOV / WebM / 3GP などをご利用ください）",
            )
        }
        val durationMs = withContext(Dispatchers.IO) { readVideoDurationMs(context, uri) }
        if (durationMs != null && durationMs > MAX_SPOT_VIDEO_SECONDS * 1000L) {
            throw IllegalStateException(
                "動画は${MAX_SPOT_VIDEO_SECONDS}秒以内にしてください（現在 ${((durationMs + 999) / 1000)}秒）",
            )
        }
        val videoId = repo.newId()
        val key = "$planId/$videoId"
        val ext = when {
            contentType.contains("webm") -> ".webm"
            contentType.contains("quicktime") || contentType.contains("mov") -> ".mov"
            contentType.contains("3gpp") -> ".3gp"
            else -> ".mp4"
        }
        val tmp = File.createTempFile("tripqot_video_", ext, context.cacheDir)
        withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            } ?: throw IllegalStateException("動画を読み取れませんでした")
            // コピー後にも長さを再確認(一部端末で URI 直読みが失敗するため)
            if (durationMs == null) {
                val copiedMs = readVideoDurationMs(tmp)
                if (copiedMs != null && copiedMs > MAX_SPOT_VIDEO_SECONDS * 1000L) {
                    throw IllegalStateException(
                        "動画は${MAX_SPOT_VIDEO_SECONDS}秒以内にしてください（現在 ${((copiedMs + 999) / 1000)}秒）",
                    )
                }
            }
        }
        val uploadType = contentType.takeIf { it.startsWith("video/") } ?: "video/mp4"
        try {
            repo.uploadImage(key, tmp, uploadType)
        } finally {
            runCatching { tmp.delete() }
        }
        return videoId
    }

    private fun readVideoDurationMs(context: Context, uri: Uri): Long? {
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    private fun readVideoDurationMs(file: File): Long? {
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    /** タイムラインの並び順(新着=firstPublishedOn / いいね順=likedCount / 引用順=quotedCount) */
    var plansOrderBy by mutableStateOf("firstPublishedOn")
        private set

    /** 認証情報の失効(IAM クレデンシャル取得失敗)が原因のエラーかどうか */
    private fun isCredentialError(e: Throwable): Boolean {
        var t: Throwable? = e
        var depth = 0
        while (t != null && depth < 8) {
            val name = t.javaClass.simpleName
            val msg = t.message.orEmpty()
            if (
                name.contains("SessionExpired") ||
                name.contains("NotAuthorized") ||
                name.contains("AuthException") ||
                msg.contains("Failed to get credentials") ||
                msg.contains("session has expired", ignoreCase = true) ||
                msg.contains("user has been deleted", ignoreCase = true)
            ) {
                return true
            }
            val cause = t.cause
            if (cause === t) break
            t = cause
            depth++
        }
        return false
    }

    /**
     * 失効したログインセッションを破棄してゲスト(未ログイン)状態に戻す。
     * IAM 認可のクエリが認証情報の失効で失敗した時に呼び出す。
     */
    private suspend fun clearStaleSession() {
        try {
            doSignOut()
        } catch (_: Exception) {
            // 破棄に失敗しても続行する
        }
        username = null
        clearProfile()
        hasUnreadNotifications = false
        stopTopicPostsSubscription()
        stopChannelTopicsSubscription()
    }

    /**
     * 公開データの取得を実行する。ログインセッションの失効が原因で失敗した場合は
     * セッションを破棄し、ゲストとして一度だけ再試行する。
     */
    private suspend fun <T> withGuestRetry(block: suspend () -> T): T =
        try {
            block()
        } catch (e: Exception) {
            if (!isCredentialError(e)) throw e
            clearStaleSession()
            block()
        }

    /**
     * 先頭ページから最新の公開旅程を取得する。
     * 既に一覧(キャッシュ含む)がある場合は画面を空にせず、バックグラウンドで差し替える。
     * [autoRetry] が true のときは起動直後の一時失敗を数回自動で再試行する。
     */
    fun loadPlans(autoRetry: Boolean = false) {
        plansError = null
        // 先頭ページ取得中は追記を止め、空一覧へ page=2 だけ載る事故を防ぐ
        allowLoadMore = false
        // キャッシュがある時はフルスクリーンの読み込み表示を出さず、静かに更新する
        val showBlockingBusy = plans.isEmpty()
        if (showBlockingBusy) plansBusy = true
        plansLoadJob?.cancel()
        plansLoadJob = viewModelScope.launch {
            val maxAttempts = if (autoRetry) 4 else 1
            var lastError: Exception? = null
            for (attempt in 0 until maxAttempts) {
                try {
                    val orderBy = plansOrderBy
                    // Compose State をコルーチン内で何度も読まない(NPE 回避)
                    val admin = username == ADMIN_USERNAME
                    val result = withGuestRetry {
                        repo.listPublishedTripPlansPage(
                            page = 1,
                            orderBy = orderBy,
                            asAdmin = admin,
                        )
                    }
                    // 取得中に並び順が変わっていたら結果を捨てる
                    if (orderBy != plansOrderBy) return@launch
                    val items = result?.tripPlanOverviews.orEmpty()
                        .distinctBy {
                            it.tripPlanID?.takeIf { id -> id.isNotBlank() }
                                ?: "${it.username}:${it.tripPlanName}:${it.hashCode()}"
                        }
                    // ネットが空/失敗相当でも、既に出しているキャッシュを消さない
                    if (items.isEmpty()) {
                        if (attempt < maxAttempts - 1) {
                            delay(700L * (attempt + 1))
                            continue
                        }
                        if (plans.isEmpty()) {
                            if (!restorePlansCache()) {
                                plansError = "公開中の旅程を取得できませんでした"
                            }
                        }
                        allowLoadMore = plans.isNotEmpty()
                        return@launch
                    }
                    // 成功時は必ず page1 で置き換え(最新8件を先頭に戻す)
                    plans = items
                    plansPage = 1
                    plansTotal = result?.count ?: items.size
                    plansHasMore = plans.size < plansTotal
                    allowLoadMore = true
                    plansError = null
                    persistPlansCache()
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    Log.w("tripqot.home", "loadPlans attempt ${attempt + 1}/$maxAttempts failed: ${e.message}")
                    if (attempt < maxAttempts - 1) {
                        delay(700L * (attempt + 1))
                    }
                }
            }
            // 全再試行失敗: キャッシュを残し、空の時だけエラーを出す
            if (plans.isEmpty()) {
                if (restorePlansCache()) {
                    allowLoadMore = true
                    plansError = null
                } else {
                    plansError = friendlyPlansError(
                        lastError ?: IllegalStateException("読み込みに失敗しました"),
                    )
                    allowLoadMore = false
                }
            } else {
                allowLoadMore = true
                plansError = null
            }
        }.also { job ->
            job.invokeOnCompletion { plansBusy = false }
        }
    }

    /** 下端到達時に次ページを追記読み込みする */
    fun loadMorePlans() {
        // 空のまま page>=2 を取ると「最新8件が欠ける」ため厳禁
        if (!allowLoadMore || plans.isEmpty()) return
        if (plansBusy || plansLoadingMore || !plansHasMore) return
        plansLoadingMore = true
        val next = plansPage + 1
        val orderBy = plansOrderBy
        viewModelScope.launch {
            try {
                val result = withGuestRetry {
                    repo.listPublishedTripPlansPage(
                        page = next,
                        orderBy = orderBy,
                        asAdmin = isAdmin(),
                    )
                }
                if (orderBy != plansOrderBy) return@launch
                val items = result?.tripPlanOverviews.orEmpty()
                if (items.isEmpty()) {
                    plansHasMore = false
                } else {
                    val existingIds = plans.mapNotNull { it.tripPlanID }.toHashSet()
                    val appended = items.filter { it.tripPlanID == null || it.tripPlanID !in existingIds }
                    if (appended.isEmpty()) {
                        plansHasMore = false
                    } else {
                        plans = plans + appended
                        plansPage = next
                        result?.count?.let { plansTotal = it }
                        plansHasMore = plans.size < plansTotal
                        persistPlansCache()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 追記失敗では既存一覧を消さず、内部例外もそのまま出さない
                if (plans.isEmpty()) {
                    plansError = friendlyPlansError(e)
                }
                plansHasMore = false
            } finally {
                plansLoadingMore = false
            }
        }
    }

    // ------------------------------------------------------------ プロフィール

    private fun clearProfile() {
        profile = null
        statistics = null
        avatarUrl = null
        myPlans = emptyList()
        myPoints = null
        profileError = null
    }

    /**
     * Web版個人ページと同じ内容(ユーザ情報・統計・自分の旅程・アイコン)を取得。
     * 自分の旅程は非公開も含めて全て表示するため listMyTripPlans(USER_POOLS) を使う
     * (公開分だけの listUserTripPlans は他人のページ表示用)。
     */
    fun loadProfile() {
        val user = username ?: return
        profileBusy = true
        profileError = null
        viewModelScope.launch {
            try {
                val p = repo.getUser(user)
                profile = p
                statistics = repo.getUserStatistics(user)
                myPlans = repo.listMyTripPlans(user)
                myPoints = repo.getUserPointResource(user)?.currentPoints
                avatarUrl = if (p?.hasProfileImage == true) {
                    try {
                        repo.getImageUrl("profile", p.identityID)
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
                refreshNotificationBadge()
            } catch (e: Exception) {
                profileError = e.message ?: "プロフィールの読み込みに失敗しました"
            } finally {
                profileBusy = false
            }
        }
    }

    // ------------------------------------------------------------------ AI

    fun resetChat() {
        messages = emptyList()
        chatError = null
        aiChannelId = null
        aiTopicId = null
        aiOwnername = null
    }

    fun askFirst(destination: String, purpose: String) {
        if (destination.isBlank() || purpose.isBlank()) {
            chatError = "行き先と目的を入力してください"
            return
        }
        if (username == null) {
            chatError = "AIアドバイザーを利用するにはログインしてください"
            return
        }
        chatBusy = true
        chatError = null
        messages = messages + ChatMessage(fromUser = true, text = "行き先: $destination\n目的: $purpose")
        viewModelScope.launch {
            try {
                val keys = repo.newAIBbs(destination.trim(), purpose.trim())
                    ?: throw IllegalStateException("AIとの相談を開始できませんでした")
                val topicId = keys.topicId
                    ?: throw IllegalStateException("AIとの相談を開始できませんでした")
                val ownername = keys.ownername
                    ?: throw IllegalStateException("AIとの相談を開始できませんでした")
                aiChannelId = keys.channelId
                aiTopicId = topicId
                aiOwnername = ownername
                val answer = repo.waitForNewThemeAnswer(ownername, topicId, keys.postId.orEmpty())
                messages = messages + ChatMessage(fromUser = false, text = answer)
            } catch (e: Exception) {
                chatError = e.message ?: "エラーが発生しました"
            } finally {
                chatBusy = false
            }
        }
    }

    fun askFollowUp(prompt: String) {
        if (prompt.isBlank()) return
        val channelId = aiChannelId
        val topicId = aiTopicId
        val ownername = aiOwnername
        if (channelId == null || topicId == null || ownername == null) {
            chatError = "先に行き先と目的を入力してください"
            return
        }
        if (username == null) {
            chatError = "AIアドバイザーを利用するにはログインしてください"
            return
        }
        chatBusy = true
        chatError = null
        messages = messages + ChatMessage(fromUser = true, text = prompt)
        viewModelScope.launch {
            try {
                val answer = repo.askFollowUp(channelId, ownername, topicId, prompt)
                messages = messages + ChatMessage(fromUser = false, text = answer)
            } catch (e: Exception) {
                chatError = e.message ?: "エラーが発生しました"
            } finally {
                chatBusy = false
            }
        }
    }

    // ------------------------------------------------------------ 旅程詳細

    fun openPlanDetail(owner: String, planId: String, accessCode: String? = null) {
        detailError = null
        detailMessage = null
        detailAccessCode = accessCode
        clearTranslation()
        closeSpotComments()

        // 設定言語へ翻訳済みのキャッシュがあれば先に適用(再度開いた時に翻訳内容を直接表示)
        runCatching {
            TripLocalCache.loadTranslation(TripqotApplication.instance, owner, planId, appLanguage)
        }.getOrNull()?.let {
            translatedPlan = it
            translateTarget = appLanguage
        }

        // 端末キャッシュを先に表示し、バックグラウンドで最新化する
        val cached = runCatching {
            TripLocalCache.loadDetail(TripqotApplication.instance, owner, planId)
        }.getOrNull()
        if (cached != null) {
            detailPlan = cached
            detailBusy = false
            loadSpotCommentCounts(owner, planId)
            maybeAutoTranslate(owner, planId, accessCode, cached)
            // キャッシュ表示でも開いた時点で閲覧数を数える(Web版 [tripPlanID].tsx と同じ)。
            refreshDetailInBackground(owner, planId, accessCode, countView = true)
            return
        }

        detailPlan = null
        detailBusy = true
        viewModelScope.launch {
            try {
                val loaded = fetchDetailPlan(owner, planId, accessCode)
                detailPlan = loaded
                if (loaded != null) {
                    persistDetailCache(loaded)
                    loadSpotCommentCounts(owner, planId)
                    maybeAutoTranslate(owner, planId, accessCode, loaded)
                    // 閲覧数のインクリメント(Web版 [tripPlanID].tsx と同じく本人以外の閲覧時のみ)。
                    if (owner != username) {
                        runCatching { repo.addTripPlanViews(owner, planId) }
                    }
                }
            } catch (e: Exception) {
                detailError = e.message ?: "旅程の読み込みに失敗しました"
            } finally {
                detailBusy = false
            }
        }
    }

    /**
     * 旅程が設定言語と異なる場合のみバックグラウンドでAI翻訳する。
     * 同一言語(誤翻訳防止含む)や既に訳がある場合は何もしない。
     */
    private fun maybeAutoTranslate(owner: String, planId: String, accessCode: String?, plan: TripPlan?) {
        if (plan == null) return
        if (translateBusy) return
        if (translatedPlan != null) return
        if (!shouldAutoTranslate(plan)) return
        translatePlan(owner, planId, accessCode, appLanguage)
    }

    /** zh 系は全て zh に正規化する */
    private fun normalizeLang(code: String): String = if (code.startsWith("zh")) "zh" else code

    /**
     * 本文の言語を簡易判定する(クライアント側のみ、バックエンドは変更しない)。
     * かな→ja、ハングル→ko、漢字のみ/空→ja(本プラットフォームの正文は日本語中心)、
     * それ以外→en。
     */
    private fun detectLang(text: String): String {
        if (text.isEmpty()) return "ja"
        if (text.any { it in '\u3040'..'\u30FF' }) return "ja"
        if (text.any { it in '\uAC00'..'\uD7A3' }) return "ko"
        if (text.any { it in '\u4E00'..'\u9FFF' }) return "ja"
        return "en"
    }

    /** 旅程本文をサンプリングして、設定言語と異なる場合のみ翻訳対象とする */
    private fun shouldAutoTranslate(plan: TripPlan): Boolean {
        val sb = StringBuilder()
        plan.tripPlanName?.let { sb.append(it).append('\n') }
        plan.description?.let { sb.append(it).append('\n') }
        plan.routes?.forEach { route ->
            route.spots?.forEach { spot ->
                spot.name?.let { sb.append(it).append('\n') }
                spot.note?.let { sb.append(it).append('\n') }
            }
        }
        return detectLang(sb.toString()) != normalizeLang(appLanguage)
    }

    /**
     * 詳細画面をブロックせずにネットから差し替える。
     * キャッシュ表示中の失敗は握りつぶし、画面上の旅程は残す。
     */
    private fun refreshDetailInBackground(
        owner: String,
        planId: String,
        accessCode: String?,
        countView: Boolean,
    ) {
        viewModelScope.launch {
            try {
                val loaded = fetchDetailPlan(owner, planId, accessCode) ?: return@launch
                // 別の旅程を開いていたら結果を捨てる
                if (detailPlan?.tripPlanID != null && detailPlan?.tripPlanID != planId) return@launch
                detailPlan = loaded
                persistDetailCache(loaded)
                loadSpotCommentCounts(owner, planId)
                maybeAutoTranslate(owner, planId, accessCode, loaded)
                if (countView && owner != username) {
                    runCatching { repo.addTripPlanViews(owner, planId) }
                }
            } catch (_: Exception) {
                // キャッシュ表示を維持
            }
        }
    }

    /**
     * 表示中の旅程詳細をネットから再読み込みする(プル・トゥ・リフレッシュ用)。
     * 成功時は詳細・ルート概要キャッシュを更新する。
     */
    fun refreshDetail() {
        val plan = detailPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        detailBusy = true
        detailError = null
        viewModelScope.launch {
            try {
                val loaded = fetchDetailPlan(owner, planId, detailAccessCode)
                detailPlan = loaded
                if (loaded != null) {
                    persistDetailCache(loaded)
                    // 旅程が変わったのでルート概要は作り直す
                    runCatching {
                        TripLocalCache.invalidateMap(TripqotApplication.instance, planId)
                    }
                    loadSpotCommentCounts(owner, planId)
                    maybeAutoTranslate(owner, planId, detailAccessCode, loaded)
                }
            } catch (e: Exception) {
                detailError = e.message ?: "旅程の読み込みに失敗しました"
            } finally {
                detailBusy = false
            }
        }
    }

    private suspend fun fetchDetailPlan(
        owner: String,
        planId: String,
        accessCode: String?,
    ): TripPlan? = when {
        owner == username -> repo.getTripPlan(owner, planId)
        isAdmin() -> repo.getPublishedTripPlan(owner, planId, accessCode, asAdmin = true)
        else -> repo.getPublishedTripPlan(owner, planId, accessCode, asAdmin = false)
    }

    /** 旅程を端末キャッシュへ保存。ルート変更時は概要マップも無効化する */
    private fun persistDetailCache(plan: TripPlan, invalidateMap: Boolean = false) {
        runCatching {
            TripLocalCache.saveDetail(TripqotApplication.instance, plan)
        }
        if (invalidateMap) {
            plan.tripPlanID?.let { id ->
                runCatching { TripLocalCache.invalidateMap(TripqotApplication.instance, id) }
            }
        }
    }

    private fun applyUpdatedPlan(plan: TripPlan, asEdit: Boolean = true) {
        if (asEdit) editPlan = plan
        if (detailPlan?.tripPlanID == plan.tripPlanID) detailPlan = plan
        persistDetailCache(plan, invalidateMap = true)
    }

    fun isMyPlan(plan: TripPlan?): Boolean =
        plan?.username != null && plan.username == username

    /** Web版 useCurrentUser.isAdmin と同じ(ユーザ名 admin) */
    fun isAdmin(): Boolean = username == ADMIN_USERNAME

    fun isLiked(plan: TripPlan?): Boolean =
        plan?.likedUsernames?.contains(username) == true

    /** おすすめカテゴリの追加/削除(管理者のみ・公開旅程向け) */
    fun toggleRecommendCategory() {
        val plan = detailPlan ?: return
        if (!isAdmin()) {
            detailMessage = "管理者のみおすすめを設定できます"
            return
        }
        if (plan.accessLevel != "public") {
            detailMessage = "非公開の旅程にはおすすめを付けられません"
            return
        }
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        val has = plan.tripPlanCategories?.contains(RECOMMEND_CATEGORY) == true
        detailBusy = true
        viewModelScope.launch {
            try {
                val updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = detailAccessCode,
                    type = if (has) UPTYPE_CTGR_DEL else UPTYPE_CTGR_ADD,
                    categoryName = RECOMMEND_CATEGORY,
                )
                if (updated != null) {
                    detailPlan = updated
                    persistDetailCache(updated)
                }
                detailMessage = if (has) "おすすめから外しました" else "おすすめに追加しました"
            } catch (e: Exception) {
                detailMessage = e.message ?: "おすすめの更新に失敗しました"
            } finally {
                detailBusy = false
            }
        }
    }

    /** いいねの追加/解除(ログイン必須)。成功時は詳細を更新する */
    fun toggleLike() {
        val plan = detailPlan ?: return
        val user = username
        if (user == null) {
            detailMessage = "いいねするにはログインしてください"
            return
        }
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        viewModelScope.launch {
            try {
                val liked = isLiked(plan)
                if (liked) {
                    repo.removeLikeToTripPlan(owner, planId)
                    val list = plan.likedUsernames?.filter { it != user } ?: emptyList()
                    detailPlan = plan.copy(
                        likedUsernames = list,
                        likedCount = ((plan.likedCount ?: 1) - 1).coerceAtLeast(0),
                    )
                } else {
                    repo.addLikeToTripPlan(owner, planId)
                    val list = (plan.likedUsernames ?: emptyList()) + user
                    detailPlan = plan.copy(
                        likedUsernames = list,
                        likedCount = (plan.likedCount ?: 0) + 1,
                    )
                }
                detailMessage = null
            } catch (e: Exception) {
                detailMessage = e.message ?: "いいねの更新に失敗しました"
            }
        }
    }

    /** 旅程のコメント(掲示板システムを tripPlanID で流用)を読み込む */
    fun loadPlanComments(owner: String, planId: String) {
        planCommentsBusy = true
        planCommentsError = null
        viewModelScope.launch {
            try {
                planComments = repo.listTopicPosts(
                    ownername = owner,
                    tripPlanID = planId,
                    member = username != null,
                )
            } catch (e: Exception) {
                planCommentsError = e.message ?: "コメントの読み込みに失敗しました"
            } finally {
                planCommentsBusy = false
            }
        }
    }

    /** 旅程へコメントを投稿する(ログイン必須) */
    fun postPlanComment(owner: String, planId: String, content: String) {
        if (username == null) {
            planCommentMessage = "コメントするにはログインしてください"
            return
        }
        if (content.isBlank()) {
            planCommentMessage = "コメントを入力してください"
            return
        }
        planCommentSending = true
        planCommentMessage = null
        viewModelScope.launch {
            try {
                repo.postBbs(
                    content = content,
                    askAI = false,
                    anonymous = false,
                    ownername = owner,
                    tripPlanID = planId,
                )
                planCommentMessage = "コメントを投稿しました"
                loadPlanComments(owner, planId)
            } catch (e: Exception) {
                planCommentMessage = e.message ?: "コメントの投稿に失敗しました"
            } finally {
                planCommentSending = false
            }
        }
    }

    // -------------------------------------------------- 地点(spot)のコメント & AI

    /** 旅程内の各地点のコメント数を取得して保持する(件数は補助情報なので失敗は無視) */
    fun loadSpotCommentCounts(owner: String, planId: String) {
        viewModelScope.launch {
            try {
                val counts = repo.listCommentCounts(owner, planId)
                spotCommentCounts = counts.mapNotNull { c ->
                    val r = c.routeID
                    val s = c.spotId
                    if (r.isNullOrBlank() || s.isNullOrBlank()) null else "$r/$s" to (c.count ?: 0)
                }.toMap()
            } catch (_: Exception) {
                // 件数取得の失敗は無視
            }
        }
    }

    /** 地点のコメント欄を開く */
    fun openSpotComments(
        owner: String,
        planId: String,
        routeId: String,
        spotId: String,
        spotName: String,
    ) {
        spotCommentTarget = SpotCommentTarget(owner, planId, routeId, spotId, spotName)
        loadSpotComments()
    }

    fun closeSpotComments() {
        spotCommentTarget = null
        spotComments = emptyList()
        spotCommentsError = null
        spotCommentMessage = null
    }

    /** 開いている地点のコメント一覧を取得 */
    fun loadSpotComments() {
        val t = spotCommentTarget ?: return
        spotCommentsBusy = true
        spotCommentsError = null
        viewModelScope.launch {
            try {
                spotComments = repo.listTopicPosts(
                    ownername = t.ownername,
                    tripPlanID = t.tripPlanID,
                    routeID = t.routeID,
                    spotId = t.spotId,
                    member = username != null,
                )
                val visible = spotComments.count { it.deleted != true }
                spotCommentCounts = spotCommentCounts + ("${t.routeID}/${t.spotId}" to visible)
            } catch (e: Exception) {
                spotCommentsError = e.message ?: "コメントの読み込みに失敗しました"
            } finally {
                spotCommentsBusy = false
            }
        }
    }

    /** 地点へコメント(または AI への質問)を投稿する(ログイン必須) */
    fun postSpotComment(content: String, askAI: Boolean, anonymous: Boolean) {
        val t = spotCommentTarget ?: return
        if (username == null) {
            spotCommentMessage = "コメントするにはログインしてください"
            return
        }
        if (content.isBlank()) {
            spotCommentMessage = "コメントを入力してください"
            return
        }
        spotCommentSending = true
        spotCommentMessage = null
        viewModelScope.launch {
            try {
                if (askAI) {
                    repo.askSpotAI(
                        ownername = t.ownername,
                        tripPlanID = t.tripPlanID,
                        routeID = t.routeID,
                        spotId = t.spotId,
                        prompt = content,
                        anonymous = anonymous,
                    )
                    spotCommentMessage = "AIが回答しました"
                } else {
                    repo.postBbs(
                        content = content,
                        askAI = false,
                        anonymous = anonymous,
                        ownername = t.ownername,
                        tripPlanID = t.tripPlanID,
                        routeID = t.routeID,
                        spotId = t.spotId,
                    )
                    spotCommentMessage = "コメントを投稿しました"
                }
                loadSpotComments()
            } catch (e: Exception) {
                spotCommentMessage = e.message ?: "投稿に失敗しました"
            } finally {
                spotCommentSending = false
            }
        }
    }

    // ------------------------------------------------------------ 旅程の翻訳

    /** 公開旅程を指定言語へ翻訳する(target: ja / en / zh-CN / zh-TW / ko / es) */
    fun translatePlan(owner: String, planId: String, accessCode: String?, target: String) {
        translateBusy = true
        translateError = null
        translateTarget = target
        viewModelScope.launch {
            try {
                val code = accessCode?.takeIf { it.isNotBlank() }
                    ?: detailPlan?.accessCode?.takeIf { it.isNotBlank() }
                    ?: ""
                translatedPlan = repo.getTranslatedTripPlan(owner, planId, code, target)
                    ?: throw IllegalStateException(
                        "翻訳結果を取得できませんでした。公開旅程のみ翻訳できます。しばらくして再試行してください。",
                    )
                // 翻訳結果を端末へキャッシュし、次回同じ言語で開いた時に再利用する
                translatedPlan?.let { plan ->
                    runCatching {
                        TripLocalCache.saveTranslation(
                            TripqotApplication.instance, owner, planId, target, plan,
                        )
                    }
                }
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "翻訳に失敗しました"
                translateError = when {
                    msg.contains("timeout", ignoreCase = true) ||
                        msg.contains("OkHttp", ignoreCase = true) ->
                        "翻訳がタイムアウトしました。旅程が大きい場合は時間をおいて再試行してください。"
                    else -> msg
                }
                translatedPlan = null
                translateTarget = null
            } finally {
                translateBusy = false
            }
        }
    }

    /** 翻訳表示を解除して原文に戻す */
    fun clearTranslation() {
        translatedPlan = null
        translateTarget = null
        translateError = null
    }

    // ------------------------------------------------------------ 公開旅程の引用

    /**
     * 公開旅程を引用して自分の旅程を作成する(Web版 execute-quote-button.tsx と同じ)。
     * 開始/終了地点で範囲を切り出し、写真/サムネイルの紐づけを外して新規の非公開旅程を作成する。
     */
    fun quotePlan(origin: TripPlan, startSpotId: String, endSpotId: String) {
        val user = username
        if (user == null) {
            detailMessage = "引用するにはログインしてください"
            return
        }
        if (startSpotId.isBlank() || endSpotId.isBlank()) {
            detailMessage = "開始地点と終了地点を選択してください"
            return
        }
        val originOwner = origin.username
        val originPlanId = origin.tripPlanID
        if (originOwner.isNullOrBlank() || originPlanId.isNullOrBlank()) {
            detailMessage = "引用元の旅程情報が不正です"
            return
        }
        detailBusy = true
        detailMessage = null
        viewModelScope.launch {
            try {
                val routes = origin.routes ?: emptyList()
                val flat = mutableListOf<Pair<Int, Int>>()
                routes.forEachIndexed { ri, r ->
                    r.spots?.forEachIndexed { si, _ -> flat.add(ri to si) }
                }
                val startIdx = flat.indexOfFirst {
                    routes[it.first].spots?.getOrNull(it.second)?.spotId == startSpotId
                }
                val endIdx = flat.indexOfFirst {
                    routes[it.first].spots?.getOrNull(it.second)?.spotId == endSpotId
                }
                if (startIdx < 0 || endIdx < 0 || startIdx > endIdx) {
                    throw IllegalStateException("引用範囲の指定が正しくありません")
                }
                val grouped = linkedMapOf<Int, MutableList<SpotModel>>()
                flat.subList(startIdx, endIdx + 1).forEach { (ri, si) ->
                    val spot = routes[ri].spots?.getOrNull(si) ?: return@forEach
                    grouped.getOrPut(ri) { mutableListOf() }
                        .add(spot.copy(thumbnailID = "", photoIDs = emptyList()))
                }
                val newRoutes = grouped.values.map { spots ->
                    mapOf(
                        "routeID" to repo.newId(),
                        "spots" to spots.map { spotToMap(it) },
                    )
                }
                val me = profile ?: repo.getUser(user).also { profile = it }
                val newPlanId = repo.newId()
                val input = mapOf(
                    "username" to user,
                    "tripPlanID" to newPlanId,
                    "tripPlanName" to origin.tripPlanName,
                    "tripPlanTags" to (origin.tripPlanTags ?: emptyList<String>()),
                    "accessLevel" to "private",
                    "identityID" to me?.identityID,
                    "publicSettings" to mapOf(
                        "endSpotID" to "",
                        "startSpotName" to "",
                        "endSpotName" to "",
                        "isHideTime" to false,
                        "startSpotID" to "",
                    ),
                    "quoteOriginTripPlanKey" to mapOf(
                        "username" to originOwner,
                        "tripPlanID" to originPlanId,
                    ),
                    "quoteDestinationTripPlanKeys" to emptyList<String>(),
                    "likedUsernames" to emptyList<String>(),
                    "startAt" to java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.JAPAN)
                        .format(java.util.Date()),
                    "displayName" to me?.displayName,
                    "hasProfileImage" to (me?.hasProfileImage ?: false),
                    "routes" to newRoutes,
                )
                val created = repo.createTripPlan(input)
                    ?: throw IllegalStateException("引用した旅程の作成に失敗しました")
                // 引用元に引用先キーを登録(失敗しても致命的ではない)
                try {
                    repo.addTripPlanKeyToQuoteOrigin(
                        originUsername = originOwner,
                        originTripPlanID = originPlanId,
                        destinationUsername = user,
                        destinationTripPlanID = newPlanId,
                    )
                } catch (_: Exception) {
                    // 無視
                }
                navigate(AppRoute.TripDetail(user, created.tripPlanID ?: newPlanId))
                loadProfile()
                loadPlans()
            } catch (e: Exception) {
                detailMessage = e.message ?: "引用に失敗しました"
            } finally {
                detailBusy = false
            }
        }
    }

    // ------------------------------------------------------------ ユーザページ

    /**
     * 他人(または自分)のプロフィール・統計・公開旅程を読み込む。
     * [clear] が false の場合は表示中の内容を保持したまま再取得する(プル・トゥ・リフレッシュ用)。
     */
    fun openUserPage(username: String, clear: Boolean = true) {
        if (username.isBlank()) return
        userPageBusy = true
        userPageError = null
        if (clear) {
            userPageUser = null
            userPageStatistics = null
            userPagePlans = emptyList()
            userPageAvatar = null
        }
        viewModelScope.launch {
            try {
                val u = repo.getUser(username)
                    ?: throw IllegalStateException("ユーザーが見つかりません")
                userPageUser = u
                userPageStatistics = repo.getUserStatistics(username)
                userPagePlans = repo.listUserTripPlans(username, asAdmin = isAdmin())
                userPageAvatar = if (u.hasProfileImage == true) {
                    try {
                        repo.getImageUrl("profile", u.identityID)
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
            } catch (e: Exception) {
                userPageError = e.message ?: "ユーザー情報の読み込みに失敗しました"
            } finally {
                userPageBusy = false
            }
        }
    }

    // ------------------------------------------------------------ 検索

    /** 公開旅程をキーワード/タグ/都道府県で検索する(Web版 /search) */
    fun searchPlans(query: String, type: String) {
        val q = query.trim()
        searchQuery = q
        searchType = type
        if (q.isBlank()) {
            searchResults = emptyList()
            searchError = null
            searchBusy = false
            return
        }
        searchBusy = true
        searchError = null
        viewModelScope.launch {
            try {
                searchResults = repo.searchPublishedTripPlans(type, q)
                    .sortedByDescending { it.updatedOn ?: "" }
            } catch (e: Exception) {
                searchError = e.message ?: "検索に失敗しました"
            } finally {
                searchBusy = false
            }
        }
    }

    /** 検索結果をクリアして通常のタイムライン表示に戻す */
    fun clearSearch() {
        searchQuery = ""
        searchResults = emptyList()
        searchError = null
        searchBusy = false
    }

    // ------------------------------------------------------------ 旅程作成

    /** 新規旅程を作成し、作成した旅程の詳細画面へ遷移する */
    fun createTripPlan(req: NewTripPlanRequest) {
        val user = username
        if (user == null) {
            createError = "旅程を作成するにはログインしてください"
            return
        }
        if (req.name.isBlank()) {
            createError = "旅程の名前を入力してください"
            return
        }
        if (req.days < 0 || req.days > MAX_DAY_NUM) {
            createError = "日程は0(日帰り)〜${MAX_DAY_NUM}泊で指定してください"
            return
        }
        if (!isValidDate(req.startAt)) {
            createError = "出発日を選択してください（形式: YYYY-MM-DD）"
            return
        }
        createBusy = true
        createError = null
        viewModelScope.launch {
            try {
                val me = ensureCurrentUserProfile()
                val planId = repo.newId()
                val days = req.days
                val routes = buildRoutes(days)
                val input = mapOf(
                    "username" to user,
                    "tripPlanID" to planId,
                    "tripPlanName" to req.name.trim(),
                    "tripPlanTags" to listOf(daysTag(days)),
                    "accessLevel" to "private",
                    "publicSettings" to mapOf(
                        "endSpotID" to "",
                        "startSpotName" to "",
                        "endSpotName" to "",
                        "isHideTime" to false,
                        "startSpotID" to "",
                    ),
                    "identityID" to me?.identityID,
                    "quoteOriginTripPlanKey" to emptyMap<String, Any?>(),
                    "quoteDestinationTripPlanKeys" to emptyList<String>(),
                    "likedUsernames" to emptyList<String>(),
                    "startAt" to req.startAt.trim(),
                    "displayName" to me?.displayName,
                    "hasProfileImage" to (me?.hasProfileImage ?: false),
                    "routes" to routes,
                    "description" to req.description,
                    "tripVideos" to "",
                    "tripExpenses" to (req.expenses ?: 0),
                    "tripExpensesUnit" to req.expensesUnit,
                    "editingUser" to (me?.displayName?.takeIf { it.isNotBlank() } ?: user),
                )
                val created = repo.createTripPlan(input)
                    ?: throw IllegalStateException("旅程の作成に失敗しました")
                navigate(AppRoute.TripDetail(user, created.tripPlanID ?: planId))
                loadProfile()
                loadPlans()
            } catch (e: Exception) {
                createError = e.message ?: "旅程の作成に失敗しました"
            } finally {
                createBusy = false
            }
        }
    }

    // ------------------------------------------------------------ クイック作成(写真から)

    /** クイック作成の状態をクリアする */
    fun clearQuickCreate() {
        quickCreateBusy = false
        quickCreateMessage = null
        quickCreateProgress = 0f
        quickCreateError = null
        quickCreatedPlanId = null
    }

    /** 作成済みの旅程を開く(完了カードの「旅程を見る」) */
    fun openQuickCreatedPlan() {
        val user = username
        val planId = quickCreatedPlanId
        if (user != null && planId != null) {
            clearQuickCreate()
            navigate(AppRoute.TripDetail(user, planId))
        }
    }

    /**
     * ギャラリーで選択した写真から旅程を生成し、完了後に自動的に非公開(private)で保存する。
     * 作成中に画面を離れると処理は中断されるため、完了まで作成画面に留まる必要がある。
     *
     * 1) 写真を S3 へアップロード、2) EXIF(撮影日時・GPS)で日付ごとに地点をクラスタリング、
     * 3) GPS が無い地点は AI(OpenAI 視覚モデル)が写真内容から場所を推定、
     * 4) 推定地点をネット検索で照合(OpenAI 優先 → OpenStreetMap フォールバック)、
     * 5) 旅程を非公開で保存する。不要な地点は作成後の旅程編集画面から削除できる。
     *
     * @param generateNote 地点のメモ(旅行小記)を AI で自動生成するか。false の場合は
     *   地点名・住所などの補完は行うが、メモは生成しない(ユーザーが自分で入力する)。
     */
    fun startQuickCreateFromPhotos(inputs: List<PhotoInput>, generateNote: Boolean = true) {
        val user = username
        if (user == null) {
            quickCreateError = "旅程を作成するにはログインしてください"
            return
        }
        if (inputs.isEmpty()) {
            quickCreateError = "写真を選択してください"
            return
        }
        if (inputs.size > MAX_QUICK_CREATE_PHOTOS) {
            quickCreateError =
                "一度に選べる写真は最大${MAX_QUICK_CREATE_PHOTOS}枚です。" +
                    "それ以上は作成後の旅程編集画面から追加できます。"
            return
        }
        val photos = inputs.map { QuickPhoto(repo.newId(), it) }
        val sorted = photos.sortedBy { it.effectiveDate.time }
        val firstDate = dateOnly(sorted.first().effectiveDate)
        val startAt = toDateString(firstDate)
        val month0 = java.util.Calendar.getInstance().apply { time = firstDate }
            .get(java.util.Calendar.MONTH)
        var days = 0
        if (sorted.size > 1) {
            val lastDate = dateOnly(sorted.last().effectiveDate)
            days = ((lastDate.time - firstDate.time) / 86_400_000L).toInt()
            if (days > MAX_DAY_NUM) {
                quickCreateError =
                    "写真からの自動作成は最大${MAX_DAY_NUM}泊" +
                        "（${MAX_DAY_NUM + 1}日間）までの旅程に対応しています" +
                        "（${startAt}〜${toDateString(lastDate)}）。" +
                        "期間が長い場合は写真を絞り込むか、作成後に旅程編集で日程を追加してください。"
                return
            }
        }

        clearQuickCreate()
        quickCreateBusy = true
        quickCreateMessage = "写真をアップロードしています…"
        quickCreateProgress = 0f
        viewModelScope.launch {
            try {
                val me = ensureCurrentUserProfile()
                val planId = repo.newId()

                // 1) 写真を S3(protected) へアップロード
                photos.forEachIndexed { i, photo ->
                    repo.uploadImage("$planId/${photo.id}", photo.input.file)
                    quickCreateProgress = 0.20f * (i + 1) / photos.size
                }

                // 2) 写真から日程・地点を生成(GPS が無い地点は AI が画像内容から推定 → ネット検索で照合)
                quickCreateMessage = if (PhotoAiRecognizer.isConfigured) {
                    "AIが写真を解析し、ネット検索で地点を照合しています…"
                } else {
                    "写真から場所を判定しています…"
                }
                val rc = makeQuickRoutesFromPhoto(
                    planId = planId,
                    photos = sorted,
                    generateNote = generateNote,
                    onAiProgress = { done, total ->
                        quickCreateProgress = 0.20f + 0.35f * done / total.coerceAtLeast(1)
                    },
                    onVerifyProgress = { done, total ->
                        quickCreateProgress = 0.55f + 0.25f * done / total.coerceAtLeast(1)
                    },
                    onProgress = { idx, total ->
                        quickCreateProgress = 0.80f + 0.17f * (idx + 1) / total.coerceAtLeast(1)
                    },
                )

                // 3) 説明文・都道府県タグを補って非公開の旅程として自動保存する
                quickCreateMessage = "旅程の説明とタグを作成しています…"
                quickCreateProgress = 0.96f
                val meta = makeQuickTripMeta(days = days, startAt = startAt, routes = rc.routes, country = rc.country)
                quickCreateMessage = "旅程を保存しています…"
                quickCreateProgress = 0.98f
                val input = mapOf<String, Any?>(
                    "username" to user,
                    "tripPlanID" to planId,
                    "tripPlanName" to makeQuickTripPlanName(days, month0),
                    "tripPlanTags" to meta.tags,
                    "accessLevel" to "private",
                    "publicSettings" to mapOf(
                        "endSpotID" to "",
                        "startSpotName" to "",
                        "endSpotName" to "",
                        "isHideTime" to false,
                        "startSpotID" to "",
                    ),
                    "identityID" to me.identityID,
                    "quoteOriginTripPlanKey" to emptyMap<String, Any?>(),
                    "quoteDestinationTripPlanKeys" to emptyList<String>(),
                    "likedUsernames" to emptyList<String>(),
                    "startAt" to startAt,
                    "displayName" to me.displayName,
                    "hasProfileImage" to me.hasProfileImage,
                    "routes" to rc.routes,
                    "description" to meta.description,
                    "tripVideos" to "",
                    "tripExpenses" to 0,
                    "tripExpensesUnit" to "円",
                    "editingUser" to (me.displayName?.takeIf { it.isNotBlank() } ?: user),
                    "tripPlanThumbnailID" to sorted.firstOrNull()?.id,
                    "tripPlanPhotoList" to sorted.map { p ->
                        mapOf(
                            "photoID" to p.id,
                            "lastModifiedOn" to p.input.lastModifiedSec,
                            // ギャラリー EXIF GPS を写真メモに埋め込み(ルート概要用)
                            "note" to photoGeoNote(p.lat, p.lng),
                        )
                    },
                )
                val created = repo.createTripPlan(input)
                    ?: throw IllegalStateException("旅程の作成に失敗しました")
                persistDetailCache(created)
                quickCreateProgress = 1f
                quickCreateMessage = null
                quickCreatedPlanId = created.tripPlanID ?: planId
                loadProfile()
                loadPlans()
            } catch (e: Exception) {
                quickCreateError = e.message ?: "写真の解析に失敗しました"
                quickCreateMessage = null
            } finally {
                quickCreateBusy = false
            }
        }
    }

    /** 写真(撮影日時・GPS)からルート群を生成する(Web版 makeRoutesFromPhoto) */
    private suspend fun makeQuickRoutesFromPhoto(
        planId: String,
        photos: List<QuickPhoto>,
        generateNote: Boolean,
        onAiProgress: (Int, Int) -> Unit,
        onVerifyProgress: (Int, Int) -> Unit,
        onProgress: (Int, Int) -> Unit,
    ): QuickRoutes {
        // 撮影日ごとにまとめ、GPS が 1km 以内の写真を同じ地点とする
        val proutes = clusterPhotosByDay(photos)
        val spotCount = proutes.sumOf { it.size }

        // 各地点(同日・近距離の写真クラスタ)を AI で解析(GPS が無い地点の場所名・旅行小記の生成に使う)
        val aiPlaces = recognizePlaces(proutes.flatten(), onAiProgress)

        // AI 推定地点をネット検索で照合(名称・住所の精度を上げる)
        val places = verifyPlaces(aiPlaces, onVerifyProgress)

        val routes = mutableListOf<Map<String, Any?>>()
        var country: String? = null
        var lastSpot: MutableMap<String, Any?> = mutableMapOf<String, Any?>(
            "departureTime" to "",
            "note" to "",
            "spotId" to "",
            "arrivalTime" to "",
            "name" to "自宅",
            "spotType" to "home",
            "transportation" to "walk",
        )
        var st = 0
        proutes.forEachIndexed { i, prt ->
            val rt: MutableMap<String, Any?>
            if (prt.isNotEmpty()) {
                val rtc = quickCreateRoute(planId, lastSpot, prt, spotCount, st, places, generateNote, onProgress)
                rt = rtc.route
                if (country == null && rtc.country != null) country = rtc.country
                st += prt.size
            } else {
                rt = quickEmptyRoute(dayFirst = i == 0, dayFinal = i == proutes.size - 1)
            }
            routes.add(rt)
            val spots = rt["spots"] as MutableList<MutableMap<String, Any?>>
            var ls = spots.last()
            if (ls["spotType"] != "home" && ls["spotType"] != "hotel") {
                val isLastDay = i == proutes.size - 1
                ls = mutableMapOf<String, Any?>(
                    "departureTime" to "",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "",
                    "name" to if (isLastDay) "自宅" else "ホテル",
                    "spotType" to if (isLastDay) "home" else "hotel",
                    "transportation" to "",
                )
                spots.add(ls)
            }
            lastSpot = ls
        }
        return QuickRoutes(routes, country)
    }

    /**
     * 撮影日ごとにグループ化し、GPS が 1km 以内の写真を同じ地点としてまとめる。
     * 戻り値は「日 → 地点 → 写真」の入れ子リスト(写真が無い日は空リスト)。
     */
    private fun clusterPhotosByDay(
        photos: List<QuickPhoto>,
    ): List<MutableList<MutableList<QuickPhoto>>> {
        var curroute = mutableListOf<MutableList<QuickPhoto>>()
        val proutes = mutableListOf(curroute)
        var curdate: java.util.Date? = null
        var lastLat: Double? = null
        var lastLng: Double? = null
        photos.forEach { photo ->
            val dt = dateOnly(photo.effectiveDate)
            if (curdate != null) {
                while (curdate!!.time < dt.time) {
                    curdate = java.util.Date(curdate!!.time + 86_400_000L)
                    curroute = mutableListOf()
                    proutes.add(curroute)
                    lastLat = null
                    lastLng = null
                }
            } else {
                curdate = dt
            }
            val lat = photo.lat
            val lng = photo.lng
            if (lat != null && lng != null) {
                // 1km 以内の写真は同じ地点とみなす
                if (lastLat != null && lastLng != null && distanceKm(lat, lng, lastLat!!, lastLng!!) < 1.0) {
                    curroute.last().add(photo)
                } else {
                    curroute.add(mutableListOf(photo))
                }
                lastLat = lat
                lastLng = lng
            } else {
                if (curroute.isEmpty()) {
                    curroute.add(mutableListOf(photo))
                } else {
                    curroute.last().add(photo)
                }
            }
        }
        return proutes
    }

    /**
     * 各地点(同日・近距離でまとめた写真の集合)を AI(視覚モデル)で解析し、
     * 代表写真ID → 推定地点 の対応を返す。地点の写真を最大 [AI_PHOTOS_PER_NODE] 枚まとめて
     * 送ることで、旅行小記の内容を地点の写真全体から生成する。
     * 解析は並列(最大 [MAX_AI_CONCURRENCY] 件)で行い、進捗は完了順に [onProgress] へ通知する。
     * API キー未設定時や枚数超過時は解析せず空を返す(EXIF/GPS 由来の情報のみで生成する)。
     */
    private suspend fun recognizePlaces(
        nodes: List<List<QuickPhoto>>,
        onProgress: (Int, Int) -> Unit,
    ): Map<String, RecognizedPlace> {
        val targets = nodes.filter { it.isNotEmpty() }.take(MAX_AI_PHOTOS)
        if (!PhotoAiRecognizer.isConfigured || targets.isEmpty()) {
            onProgress(1, 1)
            return emptyMap()
        }
        val results = HashMap<String, RecognizedPlace>()
        val semaphore = Semaphore(MAX_AI_CONCURRENCY)
        coroutineScope {
            val jobs = targets.map { node ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        // 地点の写真を複数枚まとめて送る(1枚目は代表写真)
                        val files = node.take(AI_PHOTOS_PER_NODE).map { it.input.file }
                        // GPS がある写真は座標も手がかりとして AI に渡す
                        val lat = node.first().lat
                        val lng = node.first().lng
                        runCatching {
                            PhotoAiRecognizer.recognize(files, lat, lng)
                        }.getOrNull()
                    } to node.first().id
                }
            }
            jobs.forEachIndexed { i, job ->
                val (place, id) = job.await()
                if (place != null) results[id] = place
                onProgress(i + 1, targets.size)
            }
        }
        return results
    }

    /**
     * AI が推定した地点をネット検索で照合し、名称・住所をより正確な値に置き換えたマップを返す。
     * 照合は [PlaceVerifier](OpenAI 優先 → OpenStreetMap フォールバック) を使い、並列(最大
     * [MAX_AI_CONCURRENCY] 件)で実行する。照合できた地点だけを上書きする。
     */
    private suspend fun verifyPlaces(
        places: Map<String, RecognizedPlace>,
        onProgress: (Int, Int) -> Unit,
    ): Map<String, RecognizedPlace> {
        if (places.isEmpty()) {
            onProgress(1, 1)
            return places
        }
        val entries = places.entries.take(MAX_AI_PHOTOS)
        val merged = HashMap(places)
        val semaphore = Semaphore(MAX_AI_CONCURRENCY)
        coroutineScope {
            val jobs = entries.map { entry ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        runCatching { PlaceVerifier.verify(entry.value) }.getOrNull()
                    } to entry.key
                }
            }
            jobs.forEachIndexed { i, job ->
                val (verified, id) = job.await()
                val original = places[id]
                if (verified != null && original != null) {
                    merged[id] = original.copy(
                        name = verified.name ?: original.name,
                        address = verified.address ?: original.address,
                        country = original.country ?: verified.country,
                        nearestStation = verified.nearestStation ?: original.nearestStation,
                        businessHourOpen = verified.businessHourOpen ?: original.businessHourOpen,
                        businessHourClose = verified.businessHourClose ?: original.businessHourClose,
                    )
                }
                onProgress(i + 1, entries.size)
            }
        }
        return merged
    }

    /** 1日分のルートを写真クラスタから生成する(Web版 createRoute) */
    private suspend fun quickCreateRoute(
        planId: String,
        lastAccommodation: Map<String, Any?>,
        prt: List<MutableList<QuickPhoto>>,
        spotCount: Int,
        st: Int,
        aiPlaces: Map<String, RecognizedPlace>,
        generateNote: Boolean,
        onProgress: (Int, Int) -> Unit,
    ): QuickRouteResult {
        val lastSpot = lastAccommodation.toMutableMap()
        lastSpot["spotId"] = repo.newId()
        lastSpot["arrivalTime"] = ""
        lastSpot["departureTime"] = ""
        val spots = mutableListOf<MutableMap<String, Any?>>(lastSpot)
        var country: String? = null
        for (i in prt.indices) {
            onProgress(st + i, spotCount)
            val psp = prt[i]
            val spt = mutableMapOf<String, Any?>(
                "departureTime" to getTimeStr(psp.last().effectiveDate),
                "note" to "",
                "spotId" to repo.newId(),
                "arrivalTime" to getTimeStr(psp.first().effectiveDate),
                "name" to "",
                "spotType" to "",
                "transportation" to "",
                "thumbnailID" to psp.first().id,
                "photoIDs" to getPhotoIds(psp),
            )
            val ai = aiPlaces[psp.first().id]
            val locinf = findLocation(planId, psp)
            if (locinf != null) {
                val laddr = locinf.address
                val lurl = locinf.url
                if (!locinf.name.isNullOrBlank()) {
                    spt["name"] = locinf.name.take(MAX_SPOT_NAME_LENGTH)
                }
                if (!locinf.type.isNullOrBlank()) {
                    spt["spotType"] = locinf.type
                }
                if (!laddr.isNullOrBlank()) {
                    spt["address"] = if (!lurl.isNullOrBlank()) "$laddr($lurl)" else laddr
                }
                if (!locinf.hourOpen.isNullOrBlank()) spt["businessHourOpen"] = locinf.hourOpen
                if (!locinf.hourClose.isNullOrBlank()) spt["businessHourClose"] = locinf.hourClose
                if (country == null && !locinf.country.isNullOrBlank()) country = locinf.country
            }
            // AI が写真内容から推定した場所で不足分を補完する(GPS が無い写真でも地点名が付く)
            // 最寄り駅・住所・営業時間も空欄なら埋める
            if (ai != null) {
                if (spt["name"].toString().isBlank() && !ai.name.isNullOrBlank()) {
                    spt["name"] = ai.name.take(MAX_SPOT_NAME_LENGTH)
                }
                if (spt["spotType"].toString().isBlank() && ai.spotType.isNotBlank()) {
                    spt["spotType"] = ai.spotType
                }
                if (spt["address"] == null && !ai.address.isNullOrBlank()) {
                    spt["address"] = ai.address
                }
                if (spt["nearestStation"] == null && !ai.nearestStation.isNullOrBlank()) {
                    spt["nearestStation"] = ai.nearestStation
                }
                if (spt["businessHourOpen"] == null && !ai.businessHourOpen.isNullOrBlank()) {
                    spt["businessHourOpen"] = ai.businessHourOpen
                }
                if (spt["businessHourClose"] == null && !ai.businessHourClose.isNullOrBlank()) {
                    spt["businessHourClose"] = ai.businessHourClose
                }
                // 地点の写真から生成した旅行小記を、この地点の注釈として設定する
                // (作成画面で「地点のメモを自動生成」を外している場合は生成しない)
                if (generateNote && !ai.note.isNullOrBlank()) {
                    spt["note"] = ai.note
                }
                if (country == null && !ai.country.isNullOrBlank()) country = ai.country
            }
            if (spt["name"].toString().isBlank()) {
                spt["name"] = "思い出の場所"
            }
            if (!lastSpot["name"].toString().isNullOrBlank() && spt["name"] == lastSpot["name"]) {
                // 直前の宿泊地と同じ場所なら写真を統合する
                lastSpot["departureTime"] = spt["departureTime"]
                val prev = (lastSpot["photoIDs"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                val added = (spt["photoIDs"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                lastSpot["photoIDs"] = (prev + added).distinct().take(MAX_SPOT_PHOTO_NUM)
            } else {
                spots.add(spt)
                if (spots.size >= MAX_SPOT_NUM) break
            }
        }
        return QuickRouteResult(mutableMapOf<String, Any?>("routeID" to repo.newId(), "spots" to spots), country)
    }

    /** 写真クラスタから searchGeoCodes で場所情報を取得する(Web版 findLocation) */
    private suspend fun findLocation(planId: String, pspot: List<QuickPhoto>): GeoCodeResult? {
        val geocodes = pspot.mapNotNull { photo ->
            val lat = photo.lat
            val lng = photo.lng
            if (lat != null && lng != null) {
                mapOf<String, Any?>("photoID" to photo.id, "latitude" to lat, "longitude" to lng)
            } else {
                null
            }
        }
        if (geocodes.isEmpty()) return null
        val weekday = pspot.first().dateTime?.let { dayOfWeekSun0(it) }
        return repo.searchGeoCodes(planId, geocodes, "ja", weekday)
    }

    /** 写真がない日のテンプレートルート(Web版 createEmptyRoute) */
    private fun quickEmptyRoute(dayFirst: Boolean, dayFinal: Boolean): MutableMap<String, Any?> =
        mutableMapOf<String, Any?>(
            "routeID" to repo.newId(),
            "spots" to mutableListOf<MutableMap<String, Any?>>(
                mutableMapOf<String, Any?>(
                    "departureTime" to "09:00",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "",
                    "name" to if (dayFirst) "自宅" else "ホテル",
                    "spotType" to if (dayFirst) "home" else "hotel",
                    "transportation" to "walk",
                ),
                mutableMapOf<String, Any?>(
                    "departureTime" to "17:30",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "09:30",
                    "name" to "観光スポット",
                    "spotType" to "",
                    "transportation" to "",
                ),
                mutableMapOf<String, Any?>(
                    "departureTime" to "",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "19:00",
                    "name" to if (dayFinal) "自宅" else "ホテル",
                    "spotType" to if (dayFinal) "home" else "hotel",
                    "transportation" to "",
                ),
            ),
        )

    private fun dateOnly(dt: java.util.Date): java.util.Date {
        val cal = java.util.Calendar.getInstance()
        cal.time = dt
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.time
    }

    private fun toDateString(dt: java.util.Date): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(dt)

    private fun getTimeStr(dt: java.util.Date): String {
        val cal = java.util.Calendar.getInstance()
        cal.time = dt
        val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val m = cal.get(java.util.Calendar.MINUTE)
        return (if (h < 10) "0" else "") + h + ":" + (if (m < 10) "0" else "") + m
    }

    /** JS の Date.getDay() と同じ(日曜=0〜土曜=6) */
    private fun dayOfWeekSun0(dt: java.util.Date): Int {
        val cal = java.util.Calendar.getInstance()
        cal.time = dt
        return cal.get(java.util.Calendar.DAY_OF_WEEK) - 1
    }

    private fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = Math.PI / 180.0
        val la1 = lat1 * r
        val lo1 = lng1 * r
        val la2 = lat2 * r
        val lo2 = lng2 * r
        return 6371.0 * Math.acos(
            Math.cos(la1) * Math.cos(la2) * Math.cos(lo2 - lo1) + Math.sin(la1) * Math.sin(la2),
        )
    }

    /** Web版 create-button.tsx の makeTripPlanName と同じく季節名を付与する */
    private fun makeQuickTripPlanName(days: Int, month0: Int): String {
        val season = when (month0) {
            11, 0, 1 -> "冬"
            2, 3, 4 -> "春"
            5, 6, 7 -> "夏"
            else -> "秋"
        }
        return "${season}の${daysTag(days)}の旅"
    }

    private fun makeQuickTags(days: Int, country: String?): List<String> {
        val tags = mutableListOf(daysTag(days))
        if (!country.isNullOrBlank()) {
            country.split("|").forEach { tag ->
                if (tag.isNotBlank() && !tags.contains(tag)) tags.add(tag)
            }
        }
        return tags
    }

    private data class QuickTripMeta(val description: String, val tags: List<String>)

    /**
     * 写真生成旅程の説明文(目的・日程・特徴)とタグ(日程・国・都道府県)を作る。
     * AI が使える場合は要約を依頼し、失敗時は地点一覧からテンプレート文を生成する。
     */
    private suspend fun makeQuickTripMeta(
        days: Int,
        startAt: String,
        routes: List<Map<String, Any?>>,
        country: String?,
    ): QuickTripMeta {
        val spotLines = mutableListOf<String>()
        val textForPref = mutableListOf<String>()
        routes.forEachIndexed { dayIndex, route ->
            @Suppress("UNCHECKED_CAST")
            val spots = route["spots"] as? List<Map<String, Any?>> ?: emptyList()
            spots.forEach { spot ->
                val name = (spot["name"] as? String)?.trim().orEmpty()
                val address = (spot["address"] as? String)?.trim().orEmpty()
                val note = (spot["note"] as? String)?.trim().orEmpty()
                val spotType = (spot["spotType"] as? String).orEmpty()
                if (spotType == "home" || name.isBlank()) return@forEach
                val line = buildString {
                    append("${dayIndex + 1}日目: $name")
                    if (address.isNotBlank()) append("（$address）")
                    if (note.isNotBlank()) append(" / $note")
                }
                spotLines.add(line)
                textForPref.add(name)
                textForPref.add(address)
            }
        }
        val prefectures = JapanRegions.extractPrefectures(*textForPref.toTypedArray())
        val tags = (makeQuickTags(days, country) + prefectures).distinct()
        val daysLabel = daysTag(days)
        val aiDesc = runCatching {
            PhotoAiRecognizer.summarizeTrip(
                daysLabel = daysLabel,
                startAt = startAt,
                spotLines = spotLines,
                prefectures = prefectures,
            )
        }.getOrNull()
        val description = aiDesc?.takeIf { it.isNotBlank() }
            ?: buildFallbackQuickDescription(daysLabel, startAt, spotLines, prefectures)
        return QuickTripMeta(description = description, tags = tags)
    }

    private fun buildFallbackQuickDescription(
        daysLabel: String,
        startAt: String,
        spotLines: List<String>,
        prefectures: List<String>,
    ): String {
        val places = spotLines.mapNotNull { line ->
            line.substringAfter(": ", "").substringBefore("（").trim().takeIf { it.isNotBlank() }
        }.distinct().take(6)
        val placePart = if (places.isNotEmpty()) places.joinToString("、") else "写真の撮影地"
        val prefPart = if (prefectures.isNotEmpty()) {
            "主なエリアは${prefectures.joinToString("、")}。"
        } else {
            ""
        }
        return "${daysLabel}の旅（出発日 $startAt）。" +
            "写真から自動作成した旅程で、$placePart などを巡ります。" +
            prefPart +
            "各地の様子は写真と小記に残しています。"
    }

    private fun getPhotoIds(psp: List<QuickPhoto>): List<String> =
        psp.take(MAX_SPOT_PHOTO_NUM).map { it.id }

    // ------------------------------------------------------------ 旅程編集

    /** 自分の旅程を編集用に読み込み、編集ロックを取得する */
    fun openPlanEdit(owner: String, planId: String) {
        editPlan = null
        editError = null
        editMessage = null
        editBusy = true
        viewModelScope.launch {
            try {
                val plan = repo.getTripPlan(owner, planId)
                    ?: throw IllegalStateException("旅程の読み込みに失敗しました")
                editPlan = plan
                acquireEditLock(plan, quiet = true)
            } catch (e: Exception) {
                editError = e.message ?: "旅程の読み込みに失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    /** 編集モード終了(ロック解放) */
    fun finishEdit() {
        val plan = editPlan
        if (plan != null) {
            viewModelScope.launch {
                try {
                    repo.updateUserTripPlan(
                        username = plan.username ?: return@launch,
                        tripPlanID = plan.tripPlanID ?: return@launch,
                        accessCode = plan.accessCode,
                        type = UPTYPE_END,
                    )
                } catch (_: Exception) {
                    // 無視
                }
            }
        }
        editPlan = null
        editError = null
        editMessage = null
    }

    private fun acquireEditLock(plan: TripPlan, quiet: Boolean) {
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        if (owner != username) return
        viewModelScope.launch {
            try {
                val updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = plan.accessCode,
                    type = UPTYPE_START,
                )
                if (updated != null) {
                    applyUpdatedPlan(updated)
                }
            } catch (e: Exception) {
                if (!quiet) editError = e.message ?: "編集の開始に失敗しました"
            }
        }
    }

    /**
     * 旅程の属性(名前・タグ・説明・費用・通貨単位など)の更新。
     * Web版 edit-plan-attributes.tsx と同じく標準の updateTripPlan を使う。
     */
    fun updatePlanAttributes(attributes: Map<String, Any?>) {
        val plan = editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val input = mapOf("username" to owner, "tripPlanID" to planId) + attributes
                val updated = repo.updateTripPlan(input)
                if (updated != null) {
                    applyUpdatedPlan(updated)
                }
                editMessage = "保存しました"
            } catch (e: Exception) {
                editError = e.message ?: "更新に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    /** 出発日の更新(Web版 trip-plan-date.tsx と同じ attrUpd) */
    fun updatePlanStartAt(startAt: String) {
        val plan = editPlan ?: return
        applyEdit(plan, type = UPTYPE_ATTR_UPD, attributes = mapOf("startAt" to startAt))
    }

    /**
     * 編集画面の「保存」ボタン。基本情報(名前/タグ/説明/費用)と出発日を保存し、
     * 編集ロックを解放してから旅程詳細(プレビュー)へ遷移する。
     * 日程・地点・写真は各操作時に保存済みのため、ここでは全体の確定と遷移のみ行う。
     */
    fun saveEditAndPreview(attributes: Map<String, Any?>, startAt: String) {
        val plan = editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                // 基本情報を保存(Web版 edit-plan-attributes.tsx と同じ標準 updateTripPlan)
                repo.updateTripPlan(mapOf("username" to owner, "tripPlanID" to planId) + attributes)
                // 出発日を保存(Web版 trip-plan-date.tsx と同じ attrUpd)
                if (startAt.isNotBlank()) {
                    repo.updateUserTripPlan(
                        username = owner,
                        tripPlanID = planId,
                        accessCode = plan.accessCode,
                        type = UPTYPE_ATTR_UPD,
                        attributes = mapOf("startAt" to startAt),
                    )
                }
                // 編集ロックを解放
                repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = plan.accessCode,
                    type = UPTYPE_END,
                )
                // 編集画面を旅程詳細(プレビュー)に置き換える
                editPlan = null
                editError = null
                editMessage = null
                replaceTop(AppRoute.TripDetail(owner, planId, plan.accessCode))
            } catch (e: Exception) {
                editError = e.message ?: "保存に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    fun addRoute(routeIndex: Int) {
        val plan = editPlan ?: return
        val n = plan.routes?.size ?: 0
        if (n > MAX_DAY_NUM) {
            editMessage = "日程は最大${MAX_DAY_NUM + 1}日まで追加できます"
            return
        }
        // Lambda は routeIndex の直後へ挿入。有効範囲は -1 .. n-1（n は越界でデータ不正）。
        val insertAfter = routeIndex.coerceIn(-1, (n - 1).coerceAtLeast(-1))
        applyEdit(
            plan,
            type = UPTYPE_ROUTE_ADD,
            route = mapOf("routeIndex" to insertAfter, "routeID" to repo.newId()),
        )
    }

    fun deleteRoute(routeIndex: Int) {
        val plan = editPlan ?: return
        val route = plan.routes?.getOrNull(routeIndex) ?: return
        applyEdit(plan, type = UPTYPE_ROUTE_DEL, route = mapOf("routeIndex" to routeIndex, "routeID" to route.routeID))
    }

    fun addSpot(routeIndex: Int, spotIndex: Int) {
        val plan = editPlan ?: return
        val route = plan.routes?.getOrNull(routeIndex) ?: return
        if ((route.spots?.size ?: 0) >= MAX_SPOT_NUM) {
            editMessage = "1日の地点は最大${MAX_SPOT_NUM}件までです"
            return
        }
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        val spotId = repo.newId()
        val defaultName = nextTemporarySpotName(plan)
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                // 1) 地点を追加(spotIndex の直後。先頭追加は -1)
                var updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = plan.accessCode,
                    type = UPTYPE_SPOT_ADD,
                    route = mapOf("routeIndex" to routeIndex, "routeID" to route.routeID),
                    spot = mapOf(
                        "spotIndex" to spotIndex,
                        "spotId" to spotId,
                        "name" to defaultName,
                    ),
                )
                // 2) バックエンドが ADD 時に name を無視する場合があるため、空なら UPD で仮地点名を入れる
                if (updated != null) {
                    val newIndex = updated.routes
                        ?.getOrNull(routeIndex)
                        ?.spots
                        ?.indexOfFirst { it.spotId == spotId }
                        ?: -1
                    val newSpot = updated.routes?.getOrNull(routeIndex)?.spots?.getOrNull(newIndex)
                    if (newIndex >= 0 && newSpot?.name.isNullOrBlank()) {
                        updated = repo.updateUserTripPlan(
                            username = owner,
                            tripPlanID = planId,
                            accessCode = updated.accessCode ?: plan.accessCode,
                            type = UPTYPE_SPOT_UPD,
                            route = mapOf("routeIndex" to routeIndex, "routeID" to route.routeID),
                            spot = mapOf("spotIndex" to newIndex, "spotId" to spotId, "name" to defaultName),
                        ) ?: updated
                    }
                    applyUpdatedPlan(updated)
                }
            } catch (e: Exception) {
                editError = e.message ?: "更新に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    /** 旅程全体で未使用の「仮地点N」名を返す */
    private fun nextTemporarySpotName(plan: TripPlan): String {
        val used = plan.routes
            ?.flatMap { it.spots.orEmpty() }
            ?.mapNotNull { spot ->
                val name = spot.name?.trim().orEmpty()
                TEMPORARY_SPOT_NAME_REGEX.matchEntire(name)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            ?.toSet()
            .orEmpty()
        var n = 1
        while (n in used) n++
        return "仮地点$n"
    }

    fun saveSpot(routeIndex: Int, spotIndex: Int, values: Map<String, Any?>) {
        val plan = editPlan ?: return
        val route = plan.routes?.getOrNull(routeIndex) ?: return
        applyEdit(
            plan,
            type = UPTYPE_SPOT_UPD,
            route = mapOf("routeIndex" to routeIndex, "routeID" to route.routeID),
            spot = mapOf("spotIndex" to spotIndex) + values,
        )
    }

    fun deleteSpot(routeIndex: Int, spotIndex: Int) {
        val plan = editPlan ?: return
        val route = plan.routes?.getOrNull(routeIndex) ?: return
        val spot = route.spots?.getOrNull(spotIndex) ?: return
        applyEdit(
            plan,
            type = UPTYPE_SPOT_DEL,
            route = mapOf("routeIndex" to routeIndex, "routeID" to route.routeID),
            spot = mapOf("spotIndex" to spotIndex, "spotId" to spot.spotId),
        )
    }

    private fun applyEdit(
        plan: TripPlan,
        type: Int,
        attributes: Map<String, Any?>? = null,
        route: Map<String, Any?>? = null,
        spot: Map<String, Any?>? = null,
    ) {
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = plan.accessCode,
                    type = type,
                    attributes = attributes,
                    route = route,
                    spot = spot,
                )
                if (updated != null) {
                    applyUpdatedPlan(updated)
                }
            } catch (e: Exception) {
                editError = e.message ?: "更新に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    // ------------------------------------------------------------ 写真

    /**
     * 旅程の写真をアップロードする。Web版 post-trip-plan-photo.tsx と同じく
     * S3(protected)へ `${tripPlanID}/${photoID}` で保存し、tripPlanPhotoList を
     * 最終変更日時の昇順で更新する(attrUpd)。
     */
    fun uploadTripPlanPhotos(files: List<File>) {
        if (files.isEmpty()) return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                uploadTripPlanPhotosSuspend(files)
                editMessage = "写真を追加しました"
            } catch (e: Exception) {
                editError = e.message ?: "写真の追加に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    /**
     * 旅程へ写真をアップロードし、追加された photoID 一覧を返す。
     * 地点編集ダイアログからアルバム直接追加する際に使う。
     * [gpsList] は各ファイルに対応する EXIF GPS(圧縮前に取得したもの)。note に保存し AI 認識で使う。
     */
    suspend fun uploadTripPlanPhotosSuspend(
        files: List<File>,
        gpsList: List<Pair<Double, Double>?> = emptyList(),
    ): List<String> {
        if (files.isEmpty()) return emptyList()
        val plan = editPlan ?: throw IllegalStateException("旅程が読み込まれていません")
        val owner = plan.username ?: throw IllegalStateException("旅程の所有者が不明です")
        val planId = plan.tripPlanID ?: throw IllegalStateException("旅程IDが不明です")
        val added = mutableListOf<TripPlanPhoto>()
        files.forEachIndexed { index, file ->
            val photoId = repo.newId()
            repo.uploadImage("$planId/$photoId", file)
            val gps = gpsList.getOrNull(index)
            added.add(
                TripPlanPhoto(
                    photoID = photoId,
                    note = photoGeoNote(gps?.first, gps?.second).orEmpty(),
                    lastModifiedOn = (file.lastModified() / 1000).toInt(),
                ),
            )
        }
        val existing = plan.tripPlanPhotoList ?: emptyList()
        val merged = (added + existing).sortedBy { it.lastModifiedOn ?: 0 }
        val updated = repo.updateUserTripPlan(
            username = owner,
            tripPlanID = planId,
            accessCode = plan.accessCode,
            type = UPTYPE_ATTR_UPD,
            attributes = mapOf("tripPlanPhotoList" to merged.map { photoToMap(it) }),
        )
        if (updated != null) {
                    applyUpdatedPlan(updated)
                }
        return added.mapNotNull { it.photoID }
    }

    /** 旅程のサムネイルに設定(Web版 trip-plan-photo-edit-button.tsx と同じ標準 updateTripPlan) */
    fun setTripPlanThumbnail(photoID: String) {
        val plan = editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val updated = repo.updateTripPlan(
                    mapOf(
                        "username" to owner,
                        "tripPlanID" to planId,
                        "tripPlanThumbnailID" to photoID,
                    ),
                )
                if (updated != null) {
                    applyUpdatedPlan(updated)
                }
                editMessage = "サムネイルを設定しました"
            } catch (e: Exception) {
                editError = e.message ?: "サムネイルの設定に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    /** 旅程の写真のメモ(note)を保存する(Web版 post-trip-plan-photo.tsx の note 相当) */
    fun setTripPlanPhotoNote(photoID: String, note: String) {
        val plan = editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val updatedList = plan.tripPlanPhotoList?.map { p ->
                    if (p.photoID == photoID) {
                        // 既存のギャラリー GPS マーカーは消さない
                        p.copy(note = mergePhotoNoteWithGeo(note, p.note))
                    } else {
                        p
                    }
                } ?: return@launch
                val updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = plan.accessCode,
                    type = UPTYPE_ATTR_UPD,
                    attributes = mapOf("tripPlanPhotoList" to updatedList.map { photoToMap(it) }),
                )
                if (updated != null) {
                    applyUpdatedPlan(updated)
                }
                editMessage = "写真のメモを保存しました"
            } catch (e: Exception) {
                editError = e.message ?: "写真のメモの保存に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    /**
     * 旅程の写真を削除する。Web版 delete-trip-plan-photo.tsx と同じく
     * S3 から削除し、地点との紐づけ解除・サムネイル再設定・ルート更新をまとめて行う。
     */
    fun deleteTripPlanPhotos(photoIDs: List<String>) {
        if (photoIDs.isEmpty()) return
        val plan = editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val selected = photoIDs.toSet()
                val deletedThumbnail = plan.tripPlanThumbnailID?.let { it in selected } == true

                val newRoutes: List<RouteModel>? = plan.routes?.map { r ->
                    val spots = r.spots?.map { s ->
                        val remaining = s.photoIDs?.filter { it !in selected }
                        val thumb = if (s.thumbnailID?.let { it in selected } == true) {
                            remaining?.firstOrNull() ?: ""
                        } else {
                            s.thumbnailID
                        }
                        s.copy(photoIDs = remaining, thumbnailID = thumb)
                    }
                    r.copy(spots = spots)
                }

                val remainingList = plan.tripPlanPhotoList?.filter { it.photoID !in selected } ?: emptyList()
                val thumbnailId = when {
                    !deletedThumbnail -> plan.tripPlanThumbnailID ?: ""
                    else -> remainingList.firstOrNull()?.photoID ?: ""
                }

                photoIDs.forEach { id ->
                    try {
                        repo.removeImage("$planId/$id")
                    } catch (_: Exception) {
                        // 既に存在しない写真は無視
                    }
                }

                val input = mutableMapOf<String, Any?>(
                    "username" to owner,
                    "tripPlanID" to planId,
                    "tripPlanPhotoList" to remainingList.map { photoToMap(it) },
                    "tripPlanThumbnailID" to thumbnailId,
                )
                newRoutes?.let { input["routes"] = it.map { routeToMap(it) } }

                val updated = repo.updateTripPlan(input)
                if (updated != null) {
                    applyUpdatedPlan(updated)
                }
                editMessage = "写真を削除しました"
            } catch (e: Exception) {
                editError = e.message ?: "写真の削除に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    private fun photoToMap(p: TripPlanPhoto): Map<String, Any?> = mapOf(
        "photoID" to p.photoID,
        "note" to p.note,
        "lastModifiedOn" to p.lastModifiedOn,
    )

    private fun routeToMap(r: RouteModel): Map<String, Any?> = mapOf(
        "routeID" to r.routeID,
        "spots" to r.spots?.map { spotToMap(it) },
    )

    private fun spotToMap(s: SpotModel): Map<String, Any?> = mapOf(
        "spotId" to s.spotId,
        "name" to s.name,
        "departureTime" to s.departureTime,
        "note" to s.note,
        "spotType" to s.spotType,
        "arrivalTime" to s.arrivalTime,
        "transportation" to s.transportation,
        "transportationNote" to s.transportationNote,
        "thumbnailID" to s.thumbnailID,
        "photoIDs" to s.photoIDs,
        "videos" to s.videos,
        "address" to s.address,
        "nearestStation" to s.nearestStation,
        "businessHourOpen" to s.businessHourOpen,
        "businessHourClose" to s.businessHourClose,
        "budget" to s.budget,
        "budgetUnit" to s.budgetUnit,
    )

    // ------------------------------------------------------------ 公開設定

    /** 公開設定を保存する(private/limited/public)。公開後は詳細を再読込する */
    fun publishPlan(
        accessLevel: String,
        startSpotID: String,
        startSpotName: String,
        endSpotID: String,
        endSpotName: String,
        isHideTime: Boolean,
    ) {
        val plan = editPlan ?: detailPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        if (accessLevel != "private" && (startSpotID.isBlank() || endSpotID.isBlank())) {
            editError = "公開するには開始地点と終了地点を指定してください"
            return
        }
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val me = profile
                val input = mapOf(
                    "username" to owner,
                    "tripPlanID" to planId,
                    "publicSettings" to mapOf(
                        "isHideTime" to isHideTime,
                        "startSpotID" to startSpotID,
                        "startSpotName" to startSpotName,
                        "endSpotID" to endSpotID,
                        "endSpotName" to endSpotName,
                    ),
                    "searchString" to if (accessLevel == "public") {
                        createSearchString(plan, me?.displayName, startSpotID, endSpotID)
                    } else "",
                    "accessCode" to when {
                        accessLevel == "limited" && plan.accessCode.isNullOrBlank() -> repo.newId() + repo.newId()
                        else -> plan.accessCode ?: ""
                    },
                    "accessLevel" to accessLevel,
                )
                val updated = repo.updateTripPlan(input)
                    ?: throw IllegalStateException("公開設定の保存に失敗しました")
                if (accessLevel == "public" && plan.firstPublishedOn.isNullOrBlank()) {
                    try {
                        repo.addFirstPublishedOn(owner, planId)
                    } catch (_: Exception) {
                        // 初回公開日の設定失敗は致命的ではない
                    }
                }
                applyUpdatedPlan(updated, asEdit = editPlan != null)
                detailPlan = updated
                editMessage = "公開設定を保存しました"
                loadProfile()
            } catch (e: Exception) {
                editError = e.message ?: "公開設定の保存に失敗しました"
            } finally {
                editBusy = false
            }
        }
    }

    // ------------------------------------------------------------ 通知

    /** 未読通知の有無を最新1件から判定する(Web版 header.tsx と同じ) */
    fun refreshNotificationBadge() {
        if (username == null) {
            hasUnreadNotifications = false
            return
        }
        if (profile?.isDisplayUnreadMark == false) {
            hasUnreadNotifications = false
            return
        }
        viewModelScope.launch {
            try {
                val latest = repo.listNotificationsFromApp(limit = 1).firstOrNull()?.notifiedOn
                hasUnreadNotifications = if (latest == null) {
                    false
                } else {
                    profile?.checkedLastNoticeOn?.let { it < latest } ?: true
                }
            } catch (_: Exception) {
                // 未読判定の失敗は無視
            }
        }
    }

    fun loadNotifications() {
        val user = username ?: return
        notificationsBusy = true
        notificationsError = null
        viewModelScope.launch {
            try {
                notifications = repo.listNotificationsFromApp(limit = NOTIFICATIONS_LIMIT, username = user)
            } catch (e: Exception) {
                notificationsError = e.message ?: "通知の読み込みに失敗しました"
            } finally {
                notificationsBusy = false
            }
        }
    }

    /**
     * 通知一覧を既読にする。
     * 未読判定 [refreshNotificationBadge] と同じ「最新1件(limit=1)」を基準にし、
     * 既存の `checkedLastNoticeOn` より古い値では絶対に上書きしない。
     * (一覧(20件)の先頭だけを使うと判定側と食い違ったり、後から陳腐化した値で
     *  上書きされて赤点が復活するため)
     */
    fun markNotificationsRead() {
        val user = username ?: return
        viewModelScope.launch {
            try {
                // 判定と同じ取得(最新1件)を基準にする。取れなければ一覧の先頭で補う。
                val latest = repo.listNotificationsFromApp(limit = 1).firstOrNull()?.notifiedOn
                val listLatest = notifications.firstOrNull()?.notifiedOn
                var checked = profile?.checkedLastNoticeOn
                for (candidate in listOfNotNull(latest, listLatest)) {
                    val current = checked
                    if (current == null || current < candidate) checked = candidate
                }
                val newChecked = checked
                if (newChecked == null) {
                    // 既読にすべき通知が無い(判定側も未読にならない)
                    hasUnreadNotifications = false
                    return@launch
                }
                repo.markNotificationsRead(
                    username = user,
                    readNotifications = profile?.readNotifications ?: emptyList(),
                    checkedLastNoticeOn = newChecked,
                )
                profile = profile?.copy(checkedLastNoticeOn = newChecked)
                hasUnreadNotifications = false
            } catch (_: Exception) {
                // 既読保存の失敗は無視
            }
        }
    }

    // ------------------------------------------------------------ 掲示板(BBS)

    fun loadBbsHome() {
        bbsBusy = true
        bbsError = null
        viewModelScope.launch {
            try {
                val tops = repo.getBbsChannelsByParent("top")
                bbsTopChannels = tops.map { top ->
                    val children = top.channelId?.let { repo.getBbsChannelsByParent(it) } ?: emptyList()
                    BbsTopChannel(top, children)
                }
            } catch (e: Exception) {
                bbsError = e.message ?: "掲示板の読み込みに失敗しました"
            } finally {
                bbsBusy = false
            }
        }
    }

    fun loadChannelTopics(channelId: String) {
        bbsTopicsBusy = true
        bbsTopicsError = null
        viewModelScope.launch {
            try {
                bbsTopics = repo.listChannelTopics(channelId = channelId, member = username != null)
                    .sortedByDescending { it.pinTop == true }
            } catch (e: Exception) {
                bbsTopicsError = e.message ?: "トピックの読み込みに失敗しました"
            } finally {
                bbsTopicsBusy = false
            }
        }
    }

    fun loadTopicPosts(ownername: String, topicId: String) {
        bbsPostsBusy = true
        bbsPostsError = null
        viewModelScope.launch {
            try {
                bbsPosts = repo.listTopicPosts(ownername, topicId, member = username != null)
            } catch (e: Exception) {
                bbsPostsError = e.message ?: "投稿の読み込みに失敗しました"
            } finally {
                bbsPostsBusy = false
            }
        }
    }

    /**
     * 通知から掲示板トピックを開く。
     * 通知には channelId が含まれないため、トピック情報から channelId を解決してから遷移する。
     */
    fun openBbsTopicFromNotification(ownername: String, topicId: String, topicTitle: String) {
        viewModelScope.launch {
            val channelId = try {
                repo.listChannelTopics(ownername = ownername, topicId = topicId, member = username != null)
                    .firstOrNull()?.channelId ?: ""
            } catch (_: Exception) {
                ""
            }
            navigate(
                AppRoute.BbsTopic(
                    channelId = channelId,
                    ownername = ownername,
                    topicId = topicId,
                    topicTitle = topicTitle,
                ),
            )
        }
    }

    /** 新規トピックを作成(ログイン必須) */
    fun createBbsTopic(
        channelId: String,
        title: String,
        content: String,
        askAI: Boolean,
        anonymous: Boolean = false,
    ) {
        if (username == null) {
            bbsPostMessage = "投稿するにはログインしてください"
            return
        }
        // お知らせチャンネルは管理者のみ投稿可能(Web版 canCreateTopic と同じ)
        if (channelId == CNL_ANNOUNCE && !isAdmin()) {
            bbsPostMessage = "お知らせは管理者のみ投稿できます"
            return
        }
        if (title.isBlank() || content.isBlank()) {
            bbsPostMessage = "タイトルと本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                // 管理者系チャンネル(admin/announce/request)ではAIアシスタントの返信を行わない
                val askAiFinal =
                    askAI && channelId != ADMIN_USERNAME &&
                        channelId != CNL_ANNOUNCE && channelId != CNL_REQUEST
                repo.postBbs(
                    channelId = channelId,
                    topic = title.trim(),
                    content = content,
                    askAI = askAiFinal,
                    anonymous = anonymous,
                )
                bbsPostMessage = "トピックを作成しました"
                loadChannelTopics(channelId)
            } catch (e: Exception) {
                bbsPostMessage = e.message ?: "トピックの作成に失敗しました"
            } finally {
                bbsPostBusy = false
            }
        }
    }

    /** トピックへ返信(ログイン必須) */
    fun replyBbsTopic(
        ownername: String,
        topicId: String,
        channelId: String?,
        content: String,
        anonymous: Boolean = false,
    ) {
        if (username == null) {
            bbsPostMessage = "投稿するにはログインしてください"
            return
        }
        if (content.isBlank()) {
            bbsPostMessage = "本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                repo.postBbs(
                    channelId = channelId,
                    topicId = topicId,
                    content = content,
                    askAI = false,
                    anonymous = anonymous,
                )
                bbsPostMessage = null
                loadTopicPosts(ownername, topicId)
            } catch (e: Exception) {
                bbsPostMessage = e.message ?: "返信に失敗しました"
            } finally {
                bbsPostBusy = false
            }
        }
    }

    // ------------------------------------------------------------ 旅程削除

    var deletePlanBusy by mutableStateOf(false)
        private set
    var deletePlanError by mutableStateOf<String?>(null)
        private set

    /** 自分の旅程を削除する(Web版 delete-trip-plan.tsx) */
    fun deletePlan() {
        val plan = detailPlan ?: editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        deletePlanBusy = true
        deletePlanError = null
        viewModelScope.launch {
            try {
                repo.deleteTripPlan(owner, planId)
                detailPlan = null
                loadPlans()
                loadProfile()
                goBack()
            } catch (e: Exception) {
                deletePlanError = e.message ?: "旅程の削除に失敗しました"
            } finally {
                deletePlanBusy = false
            }
        }
    }

    fun clearDeletePlanError() {
        deletePlanError = null
    }

    // ------------------------------------------------------ プロフィール編集

    var profileEditBusy by mutableStateOf(false)
        private set
    var profileEditMessage by mutableStateOf<String?>(null)
        private set

    /** 表示名/自己紹介/SNSリンクを更新する(Web版 edit-display-name / edit-introduction / edit-sns) */
    fun saveProfile(
        displayName: String,
        introduction: String,
        twitter: String,
        facebook: String,
        instagram: String,
        tiktok: String,
        youtube: String,
        nicoVideo: String,
        homepage: String,
    ) {
        val user = username ?: run { profileEditMessage = "ログインしてください"; return }
        if (displayName.isBlank()) {
            profileEditMessage = "表示名を入力してください"
            return
        }
        profileEditBusy = true
        profileEditMessage = null
        viewModelScope.launch {
            try {
                repo.updateUserProfile(
                    mapOf(
                        "username" to user,
                        "displayName" to displayName.trim(),
                        "introduction" to introduction.trim(),
                        "linkToTwitter" to twitter.trim(),
                        "linkToFacebook" to facebook.trim(),
                        "linkToInstagram" to instagram.trim(),
                        "linkToTikTok" to tiktok.trim(),
                        "linkToYouTube" to youtube.trim(),
                        "linkToNicoVideo" to nicoVideo.trim(),
                        "linkToHomepage" to homepage.trim(),
                    ),
                )
                profileEditMessage = "プロフィールを更新しました"
                loadProfile()
            } catch (e: Exception) {
                profileEditMessage = e.message ?: "プロフィールの更新に失敗しました"
            } finally {
                profileEditBusy = false
            }
        }
    }

    /** プロフィールアイコンをアップロードする(キーは Web版と同じ "profile") */
    fun uploadProfileImage(file: File) {
        val me = profile ?: return
        val user = me.username ?: return
        profileEditBusy = true
        profileEditMessage = null
        viewModelScope.launch {
            try {
                repo.uploadImage("profile", file)
                repo.updateUserProfile(mapOf("username" to user, "hasProfileImage" to true))
                avatarUrl = try {
                    repo.getImageUrl("profile", me.identityID)
                } catch (_: Exception) {
                    avatarUrl
                }
                profile = me.copy(hasProfileImage = true)
                profileEditMessage = "アイコンを更新しました"
            } catch (e: Exception) {
                profileEditMessage = e.message ?: "アイコンの更新に失敗しました"
            } finally {
                profileEditBusy = false
            }
        }
    }

    /** 未読マーク表示設定の切り替え(Web版 confirm-hidden-unread-mark.tsx) */
    fun setDisplayUnreadMark(enabled: Boolean) {
        val user = username ?: return
        profile = profile?.copy(isDisplayUnreadMark = enabled)
        if (!enabled) hasUnreadNotifications = false
        viewModelScope.launch {
            try {
                repo.updateUserProfile(mapOf("username" to user, "isDisplayUnreadMark" to enabled))
            } catch (_: Exception) {
                // 設定保存の失敗は無視
            }
        }
    }

    /**
     * メールマガジン配信の可否を切り替える(Web版 edit-magazine.tsx)。
     * true で配信を拒否(noMagazine=true)。
     */
    fun setNoMagazine(refuse: Boolean) {
        val user = username ?: return
        profile = profile?.copy(noMagazine = refuse)
        viewModelScope.launch {
            try {
                repo.updateUserNoMagazine(user, refuse)
            } catch (_: Exception) {
                // 設定保存の失敗は無視
            }
        }
    }

    fun clearProfileEditMessage() {
        profileEditMessage = null
    }

    // ------------------------------------------ いいねした旅程 / コメントした旅程

    var likedPlans by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var likedPlansBusy by mutableStateOf(false)
        private set
    var likedPlansError by mutableStateOf<String?>(null)
        private set

    var commentedPlans by mutableStateOf<List<UserComment>>(emptyList())
        private set
    var commentedPlansBusy by mutableStateOf(false)
        private set
    var commentedPlansError by mutableStateOf<String?>(null)
        private set

    // ---- 「いいねした旅程」のスクロール位置(旅程詳細から戻った時に復元する) ----
    var likedPlansScrollIndex by mutableStateOf(0)
        private set
    var likedPlansScrollOffset by mutableStateOf(0)
        private set

    fun saveLikedPlansScroll(index: Int, offset: Int) {
        likedPlansScrollIndex = index
        likedPlansScrollOffset = offset
    }

    /** 旅程詳細などから「いいねした旅程」へ戻った時にスクロール位置を復元する合図 */
    var restoreLikedPlansScroll by mutableStateOf(false)
        private set

    /** 復元先(画面を離れた時点の位置)。復元処理はこの値だけを見る */
    var restoreLikedPlansTargetIndex by mutableStateOf(0)
        private set
    var restoreLikedPlansTargetOffset by mutableStateOf(0)
        private set

    fun clearLikedPlansScrollRestore() {
        restoreLikedPlansScroll = false
    }

    // ---- 「コメントした旅程」のスクロール位置(旅程詳細から戻った時に復元する) ----
    var commentedPlansScrollIndex by mutableStateOf(0)
        private set
    var commentedPlansScrollOffset by mutableStateOf(0)
        private set

    fun saveCommentedPlansScroll(index: Int, offset: Int) {
        commentedPlansScrollIndex = index
        commentedPlansScrollOffset = offset
    }

    /** 旅程詳細などから「コメントした旅程」へ戻った時にスクロール位置を復元する合図 */
    var restoreCommentedPlansScroll by mutableStateOf(false)
        private set

    /** 復元先(画面を離れた時点の位置)。復元処理はこの値だけを見る */
    var restoreCommentedPlansTargetIndex by mutableStateOf(0)
        private set
    var restoreCommentedPlansTargetOffset by mutableStateOf(0)
        private set

    fun clearCommentedPlansScrollRestore() {
        restoreCommentedPlansScroll = false
    }

    /** いいねした旅程一覧を取得(Web版 liked-trip-plans.tsx) */
    fun loadLikedPlans() {
        likedPlansBusy = true
        likedPlansError = null
        viewModelScope.launch {
            try {
                val keys = profile?.likedTripPlanKeys
                    ?: username?.let { repo.getUser(it)?.likedTripPlanKeys }
                val input = (keys ?: emptyList()).mapNotNull { key ->
                    val u = key.username
                    val id = key.tripPlanID
                    if (u != null && id != null) {
                        mapOf<String, Any?>("username" to u, "tripPlanID" to id)
                    } else {
                        null
                    }
                }
                likedPlans = if (input.isEmpty()) emptyList() else repo.listLikedTripPlans(input)
            } catch (e: Exception) {
                likedPlansError = e.message ?: "読み込みに失敗しました"
            } finally {
                likedPlansBusy = false
            }
        }
    }

    /** コメントした旅程一覧を取得(Web版 commented-trip-plans.tsx) */
    fun loadCommentedPlans() {
        commentedPlansBusy = true
        commentedPlansError = null
        viewModelScope.launch {
            try {
                commentedPlans = repo.listUserComments()
            } catch (e: Exception) {
                commentedPlansError = e.message ?: "読み込みに失敗しました"
            } finally {
                commentedPlansBusy = false
            }
        }
    }

    // -------------------------------------------------- タイムライン(並び替え/分類)

    var recommendPlans by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var recommendBusy by mutableStateOf(false)
        private set
    var recommendError by mutableStateOf<String?>(null)
        private set

    // ホームの「マイ旅程」タブ(Web版 index.tsx の myPlans / listTripPlans)
    var myTabPlans by mutableStateOf<List<TripPlanOverview>>(emptyList())
        private set
    var myTabBusy by mutableStateOf(false)
        private set
    var myTabError by mutableStateOf<String?>(null)
        private set

    /** 並び順を切り替えて再読み込みする(orderBy: firstPublishedOn / likedCount / quotedCount / recommend / my) */
    fun setPlansOrder(orderBy: String) {
        if (plansOrderBy == orderBy) return
        // 先にスクロール位置と epoch を更新し、Compose 側が先頭の LazyList を作ってから一覧を差し替える
        homeScrollIndex = 0
        homeScrollOffset = 0
        homeOrderEpoch++
        // 並び替え後は先頭表示なのでスクロール復元はしない
        restoreHomeScroll = false
        plansOrderBy = orderBy
        // "recommend" / "my" は別APIを使うためここでは再読み込みしない
        if (orderBy != "recommend" && orderBy != "my") {
            // キャッシュが無ければ空にしてから取得(古い並びの一覧を誤表示しない)
            if (restorePlansCache()) {
                allowLoadMore = true
            } else {
                plans = emptyList()
                plansTotal = 0
                plansPage = 1
                plansHasMore = false
                allowLoadMore = false
            }
            loadPlans()
        }
    }

    /** 自分の旅程一覧を取得(Web版 index.tsx のマイ旅程タブ / listTripPlans) */
    fun loadMyTabPlans() {
        val user = username ?: return
        myTabBusy = true
        myTabError = null
        viewModelScope.launch {
            try {
                myTabPlans = repo.listMyTripPlans(user)
            } catch (e: Exception) {
                myTabError = e.message ?: "マイ旅程の読み込みに失敗しました"
            } finally {
                myTabBusy = false
            }
        }
    }

    /** おすすめカテゴリの旅程を取得(Web版 index.tsx / listCategorizedTripPlans) */
    fun loadRecommendPlans() {
        recommendBusy = true
        recommendError = null
        viewModelScope.launch {
            try {
                recommendPlans = withGuestRetry {
                    repo.listCategorizedTripPlans(categoryName = RECOMMEND_CATEGORY)
                }
            } catch (e: Exception) {
                recommendError = e.message ?: "おすすめの読み込みに失敗しました"
            } finally {
                recommendBusy = false
            }
        }
    }

    // -------------------------------------------------- 国 / 都道府県検索

    var publishedCountries by mutableStateOf<List<String>>(emptyList())
        private set
    var countriesBusy by mutableStateOf(false)
        private set

    /** 公開旅程に含まれる国(ハッシュタグ)一覧を取得 */
    fun loadPublishedCountries() {
        if (publishedCountries.isNotEmpty() || countriesBusy) return
        countriesBusy = true
        viewModelScope.launch {
            try {
                publishedCountries = repo.listPublishedCountries(countries = true, language = appLanguage)
            } catch (_: Exception) {
                // 取得失敗は無視
            } finally {
                countriesBusy = false
            }
        }
    }

    // -------------------------------------------------- 言語 / 設定

    // 端末に保存した設定(言語など)。アプリ再起動後も選択言語を維持する。
    private val settingsPrefs by lazy {
        TripqotApplication.instance.getSharedPreferences("tripqot_settings", Context.MODE_PRIVATE)
    }

    var appLanguage by mutableStateOf(settingsPrefs.getString("app_language", "en") ?: "en")
        private set

    /**
     * ログイン成功時に、ログイン画面で選択中の言語を端末の設定へ確定保存する。
     * 未ログイン時のログイン画面は既定で英語(未保存なら "en")のため、
     * 何も選ばずログインした場合も英語がユーザー設定として保存される。
     */
    fun syncAppLanguageOnLogin() {
        settingsPrefs.edit().putString("app_language", appLanguage).apply()
    }

    fun changeAppLanguage(code: String) {
        appLanguage = code
        settingsPrefs.edit().putString("app_language", code).apply()
        publishedCountries = emptyList()
        // 言語が変わったら翻訳表示を解除し、表示中の旅程を新言語で翻訳し直す
        clearTranslation()
        detailPlan?.let { plan ->
            val owner = plan.username
            val planId = plan.tripPlanID
            if (owner != null && planId != null) {
                maybeAutoTranslate(owner, planId, detailAccessCode, plan)
            }
        }
    }

    var featureRequestBusy by mutableStateOf(false)
        private set
    var featureRequestMessage by mutableStateOf<String?>(null)
        private set

    /** 機能要望/お問い合わせを送信。匿名で掲示板の機能要望(改善)チャンネルへ投稿する */
    fun sendFeatureRequest(abstract: String, detail: String) {
        val user = username ?: run { featureRequestMessage = "ログインしてください"; return }
        if (abstract.isBlank()) {
            featureRequestMessage = "件名を入力してください"
            return
        }
        featureRequestBusy = true
        featureRequestMessage = null
        viewModelScope.launch {
            try {
                repo.postBbs(
                    channelId = CNL_REQUEST,
                    topic = abstract.trim(),
                    content = detail.trim(),
                    askAI = false,
                    anonymous = true,
                )
                featureRequestMessage = "送信しました。ありがとうございます。"
            } catch (e: Exception) {
                featureRequestMessage = e.message ?: "送信に失敗しました"
            } finally {
                featureRequestBusy = false
            }
        }
    }

    fun clearFeatureRequestMessage() {
        featureRequestMessage = null
    }

    var withdrawalBusy by mutableStateOf(false)
        private set
    var withdrawalMessage by mutableStateOf<String?>(null)
        private set

    /** 退会リクエストを送信(Web版 /withdrawal) */
    fun requestWithdrawal() {
        val user = username ?: run { withdrawalMessage = "ログインしてください"; return }
        withdrawalBusy = true
        withdrawalMessage = null
        viewModelScope.launch {
            try {
                repo.createWithdrawalRequest(user)
                withdrawalMessage =
                    "アカウント削除（退会）のリクエストを受け付けました。アカウントと投稿データは運営が削除します。ログアウトしました。"
                // 申請後はログイン状態を残さない(App Store 5.1.1(v) アカウント削除)
                signOut()
            } catch (e: Exception) {
                withdrawalMessage = e.message ?: "送信に失敗しました"
            } finally {
                withdrawalBusy = false
            }
        }
    }

    fun clearWithdrawalMessage() {
        withdrawalMessage = null
    }

    // -------------------------------------------------- 運営からのお知らせ(BBS announce チャンネル)

    var announceTopics by mutableStateOf<List<BbsTopic>>(emptyList())
        private set
    var announceBusy by mutableStateOf(false)
        private set
    var announceError by mutableStateOf<String?>(null)
        private set

    /** 運営からのお知らせ(BBS のお知らせチャンネルのトピック)を取得する */
    fun loadAnnounceTopics() {
        announceBusy = true
        announceError = null
        viewModelScope.launch {
            try {
                announceTopics = repo.listChannelTopics(
                    channelId = CNL_ANNOUNCE,
                    member = username != null,
                ).sortedWith(
                    compareByDescending<BbsTopic> { it.pinTop == true }
                        .thenByDescending { it.lastPostedOn ?: "" },
                )
            } catch (e: Exception) {
                announceError = e.message ?: "お知らせの読み込みに失敗しました"
            } finally {
                announceBusy = false
            }
        }
    }

    // -------------------------------------------------- 掲示板(BBS) 拡張

    var bbsChildChannels by mutableStateOf<List<BbsChannel>>(emptyList())
        private set

    /** チャンネル直下の子チャンネル一覧を取得 */
    fun loadBbsChildChannels(channelId: String) {
        viewModelScope.launch {
            try {
                bbsChildChannels = repo.getBbsChannelsByParent(channelId)
            } catch (_: Exception) {
                bbsChildChannels = emptyList()
            }
        }
    }

    /** 投稿の編集(Web版 postBbs(postId, content)) */
    fun updateBbsPost(ownername: String, topicId: String, postId: String, content: String) {
        if (content.isBlank()) {
            bbsPostMessage = "本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                repo.postBbs(postId = postId, content = content)
                bbsPostMessage = "投稿を更新しました"
                loadTopicPosts(ownername, topicId)
            } catch (e: Exception) {
                bbsPostMessage = e.message ?: "投稿の更新に失敗しました"
            } finally {
                bbsPostBusy = false
            }
        }
    }

    /** 投稿の削除(Web版 postBbs(postId, content=null)) */
    fun deleteBbsPost(ownername: String, topicId: String, postId: String) {
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                // 主貼(先頭の投稿)を削除すると、トピック(タイトル)と後続の跟贴ごと削除される
                val isMainPost = bbsPosts.firstOrNull()?.postId == postId
                repo.postBbs(postId = postId)
                if (isMainPost) {
                    bbsPostMessage = "トピックを削除しました"
                    goBack()
                } else {
                    bbsPostMessage = "投稿を削除しました"
                    loadTopicPosts(ownername, topicId)
                }
            } catch (e: Exception) {
                bbsPostMessage = e.message ?: "投稿の削除に失敗しました"
            } finally {
                bbsPostBusy = false
            }
        }
    }

    /** 投稿へ返信する(replyPostId を指定) */
    fun replyBbsPost(
        ownername: String,
        topicId: String,
        replyPostId: String,
        content: String,
        anonymous: Boolean,
    ) {
        if (username == null) {
            bbsPostMessage = "投稿するにはログインしてください"
            return
        }
        if (content.isBlank()) {
            bbsPostMessage = "本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                repo.postBbs(
                    topicId = topicId,
                    content = content,
                    replyPostId = replyPostId,
                    anonymous = anonymous,
                )
                bbsPostMessage = null
                loadTopicPosts(ownername, topicId)
            } catch (e: Exception) {
                bbsPostMessage = e.message ?: "返信に失敗しました"
            } finally {
                bbsPostBusy = false
            }
        }
    }

    // ------------------------------------------------ 通報(App Store 1.2 対応)
    // 通報 = 運営(admin)へのメッセージ。既存の createUserRequest(機能要望と同じ受付)へ
    //        abstract「【通報】…」で送る。運営は内容を確認し、旅程を非公開にする。

    var reportBusy by mutableStateOf(false)
        private set

    /** 通報の対象にできるユーザーか(自分・未ログインの匿名投稿は除く) */
    fun canModerateUser(user: String?): Boolean = !user.isNullOrBlank() && user != username

    /**
     * 通報を運営(admin)へ送る。メッセージ本文には被通報旅程の URL を含める。
     * 掲示板投稿は従来の reportInappropriate(InapproReport)にも記録する。
     */
    fun submitReport(
        target: ReportTarget,
        reason: String,
        detail: String,
        onResult: (ok: Boolean, message: String) -> Unit,
    ) {
        val reporter = username ?: run { onResult(false, "通報するにはログインしてください"); return }
        if (reportBusy) return
        reportBusy = true
        viewModelScope.launch {
            try {
                val body = buildString {
                    appendLine("種別: ${target.kind.label}")
                    appendLine("対象ユーザー: ${target.ownerUsername ?: "(匿名)"}${target.ownerLabel?.let { " ($it)" } ?: ""}")
                    target.planId?.let { appendLine("旅程ID: $it") }
                    target.planName?.let { appendLine("旅程名: $it") }
                    target.postId?.let { appendLine("投稿ID: $it") }
                    target.topicId?.let { appendLine("トピックID: $it") }
                    target.url?.let { appendLine("URL: $it") }
                    appendLine("理由: $reason")
                    if (detail.isNotBlank()) appendLine("詳細: ${detail.trim()}")
                    target.excerpt?.takeIf { it.isNotBlank() }?.let { appendLine("抜粋: ${it.take(300)}") }
                    appendLine("通報者: $reporter")
                    append("送信元: Android")
                }
                repo.createUserRequest(
                    mapOf(
                        "username" to ADMIN_USERNAME,
                        "requestID" to repo.newId(),
                        "abstract" to "【通報】${target.kind.label}: ${target.title}".take(100),
                        "detail" to body,
                    ),
                )
                if (target.kind == ReportKind.BBS_POST && target.postId != null && target.ownerUsername != null) {
                    runCatching { repo.reportInappropriate(ownername = target.ownerUsername, postId = target.postId) }
                }
                onResult(true, "通報を受け付けました。運営が内容を確認し、規約違反の投稿は非公開にします。")
            } catch (e: Exception) {
                onResult(false, e.message ?: "通報に失敗しました")
            } finally {
                reportBusy = false
            }
        }
    }

    /** 管理者: 通報された旅程を非公開にする */
    fun adminHidePlan() {
        val plan = detailPlan ?: return
        if (!isAdmin()) {
            detailMessage = "管理者のみ実行できます"
            return
        }
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        detailBusy = true
        viewModelScope.launch {
            try {
                // 管理者専用の updateUserTripPlan(type=13) で旅程を非公開化し、作者へ通知する。
                val updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = detailAccessCode,
                    type = UPTYPE_ADMIN_HIDE,
                    attributes = null,
                ) ?: throw IllegalStateException("非公開への変更に失敗しました")
                if (updated.accessLevel != "private") {
                    throw IllegalStateException("非公開への変更に失敗しました")
                }
                detailPlan = updated
                persistDetailCache(updated)
                plans = plans.filterNot { it.username == owner && it.tripPlanID == planId }
                recommendPlans = recommendPlans.filterNot { it.username == owner && it.tripPlanID == planId }
                searchResults = searchResults.filterNot { it.username == owner && it.tripPlanID == planId }
                persistPlansCache()
                detailMessage = "旅程を非公開にしました"
            } catch (e: Exception) {
                detailMessage = e.message ?: "非公開への変更に失敗しました"
            } finally {
                detailBusy = false
            }
        }
    }

    // ------------------------------------------------ 掲示板 リアルタイム購読
    // Web版 topic-body.tsx / channel 画面と同じく onCreateBbsPost / onCreateBbsTopic を購読し、
    // 新規投稿・新規トピックが届いたら一覧へ自動追記する。画面離脱時に cancel する。

    private var topicPostsSubscription: GraphQLOperation<OnCreateBbsPostData>? = null
    private var channelTopicsSubscription: GraphQLOperation<OnCreateBbsTopicData>? = null

    /** トピックの新規投稿を購読して一覧へ自動追記する */
    fun subscribeTopicPosts(topicId: String) {
        stopTopicPostsSubscription()
        topicPostsSubscription = ApiClient.subscribe(
            if (username != null) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
            GraphQLDocuments.ON_CREATE_BBS_POST,
            mapOf("topicId" to topicId),
            OnCreateBbsPostData::class.java,
            onData = { data ->
                val post = data.onCreateBbsPost
                if (post != null) {
                    viewModelScope.launch {
                        if (post.deleted != true && bbsPosts.none { it.postId == post.postId }) {
                            bbsPosts = bbsPosts + post
                        }
                    }
                }
            },
        )
    }

    fun stopTopicPostsSubscription() {
        topicPostsSubscription?.cancel()
        topicPostsSubscription = null
    }

    /** チャンネルの新規トピックを購読して一覧へ自動追記する */
    fun subscribeChannelTopics(channelId: String) {
        stopChannelTopicsSubscription()
        channelTopicsSubscription = ApiClient.subscribe(
            if (username != null) ApiClient.API_USER_POOLS else ApiClient.API_IAM,
            GraphQLDocuments.ON_CREATE_BBS_TOPIC,
            mapOf("channelId" to channelId),
            OnCreateBbsTopicData::class.java,
            onData = { data ->
                val topic = data.onCreateBbsTopic
                if (topic != null) {
                    viewModelScope.launch {
                        if (bbsTopics.none { it.ownername == topic.ownername && it.topicId == topic.topicId }) {
                            bbsTopics = listOf(topic) + bbsTopics
                        }
                    }
                }
            },
        )
    }

    fun stopChannelTopicsSubscription() {
        channelTopicsSubscription?.cancel()
        channelTopicsSubscription = null
    }

    // --------------------------------------------------------- 内部ユーティリティ

    private fun daysTag(days: Int): String =
        if (days > 0) "${days}泊${days + 1}日" else "日帰り"

    /** "YYYY-MM-DD" 形式かつ実在する日付かどうか(schema の AWSDate! は空文字を受け付けない) */
    private fun isValidDate(value: String): Boolean {
        val v = value.trim()
        if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(v)) return false
        return try {
            java.time.LocalDate.parse(v)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Web版 create-button.tsx の makeRoutes/createEmptyRoute と同じテンプレート */
    private fun buildRoutes(days: Int): List<Map<String, Any?>> {
        val routes = mutableListOf(emptyRoute(dayFirst = true, dayFinal = days == 0))
        for (i in 0 until days) {
            routes.add(emptyRoute(dayFirst = false, dayFinal = days - 1 == i))
        }
        return routes
    }

    private fun emptyRoute(dayFirst: Boolean, dayFinal: Boolean): Map<String, Any?> =
        mapOf(
            "routeID" to repo.newId(),
            "spots" to listOf(
                mapOf(
                    "departureTime" to "09:00",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "",
                    "name" to if (dayFirst) "自宅" else "ホテル",
                    "spotType" to if (dayFirst) "home" else "hotel",
                    "transportation" to "walk",
                ),
                mapOf(
                    "departureTime" to "17:30",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "09:30",
                    "name" to "観光スポット",
                    "spotType" to "",
                    "transportation" to "",
                ),
                mapOf(
                    "departureTime" to "",
                    "note" to "",
                    "spotId" to repo.newId(),
                    "arrivalTime" to "19:00",
                    "name" to if (dayFinal) "自宅" else "ホテル",
                    "spotType" to if (dayFinal) "home" else "hotel",
                    "transportation" to "",
                ),
            ),
        )

    /** Web版 useCreateSearchString と同じ検索文字列を生成 */
    private fun createSearchString(
        plan: TripPlan,
        displayName: String?,
        startSpotID: String,
        endSpotID: String,
    ): String {
        val sb = StringBuilder()
        sb.append(plan.username ?: "")
        if (!displayName.isNullOrBlank()) sb.append(",").append(displayName)
        plan.tripPlanTags?.forEach { sb.append(",#").append(it) }
        var isPublic = false
        plan.routes?.forEach { route ->
            route.spots?.forEach { spot ->
                if (spot.spotId == startSpotID) isPublic = true
                if (isPublic) sb.append(",").append(spot.name ?: "")
                if (spot.spotId == endSpotID) isPublic = false
            }
        }
        return sb.toString()
    }

    // ------------------------------------------------------- suspend wrappers

    private suspend fun fetchSession(): AuthSession =
        suspendCancellableCoroutine { cont ->
            Amplify.Auth.fetchAuthSession(
                { cont.resume(it) },
                { cont.resumeWithException(it) },
            )
        }

    private suspend fun fetchCurrentUsername(): String? =
        suspendCancellableCoroutine { cont ->
            Amplify.Auth.getCurrentUser(
                { cont.resume(it.username) },
                { cont.resume(null) },
            )
        }

    private suspend fun doSignIn(user: String, password: String): AuthSignInResult =
        suspendCancellableCoroutine { cont ->
            Amplify.Auth.signIn(
                user,
                password,
                { cont.resume(it) },
                { cont.resumeWithException(it) },
            )
        }

    private suspend fun doSignUp(user: String, password: String, email: String): AuthSignUpResult =
        suspendCancellableCoroutine { cont ->
            val options = AuthSignUpOptions.builder()
                .userAttribute(AuthUserAttributeKey.email(), email)
                .build()
            Amplify.Auth.signUp(
                user,
                password,
                options,
                { cont.resume(it) },
                { cont.resumeWithException(it) },
            )
        }

    private suspend fun doConfirm(user: String, code: String): AuthSignUpResult =
        suspendCancellableCoroutine { cont ->
            Amplify.Auth.confirmSignUp(
                user,
                code,
                { cont.resume(it) },
                { cont.resumeWithException(it) },
            )
        }

    private suspend fun doSignOut(): AuthSignOutResult =
        suspendCancellableCoroutine { cont ->
            Amplify.Auth.signOut { result ->
                cont.resume(result)
            }
        }

    private suspend fun doResetPassword(user: String): AuthResetPasswordResult =
        suspendCancellableCoroutine { cont ->
            Amplify.Auth.resetPassword(
                user,
                { cont.resume(it) },
                { cont.resumeWithException(it) },
            )
        }

    private suspend fun doConfirmResetPassword(user: String, newPassword: String, code: String) {
        suspendCancellableCoroutine<Unit> { cont ->
            Amplify.Auth.confirmResetPassword(
                user,
                newPassword,
                code,
                { cont.resume(Unit) },
                { cont.resumeWithException(it) },
            )
        }
    }

    companion object {
        const val MAX_DAY_NUM = 14

        /** 1日に追加できる地点の上限。Web版 Constant.ts の MAX_SPOT_NUM と同じ値 */
        const val MAX_SPOT_NUM = 50
        const val MAX_SPOT_PHOTO_NUM = 10
        const val NOTIFICATIONS_LIMIT = 20
        /** 公開旅程一覧の1ページ件数(Web / Lambda と同じ) */
        const val PAGE_SIZE = 8

        /** 新規地点の初期名「仮地点N」から番号を取り出す */
        private val TEMPORARY_SPOT_NAME_REGEX = Regex("""^仮地点(\d+)$""")

        /** 写真からのクイック作成で一度に選べる写真の上限(選択 UI と一致)。超過分は旅程編集で追加可 */
        const val MAX_QUICK_CREATE_PHOTOS = 40

        /** 写真からの地点推定に使う AI 呼び出しの上限枚数 */
        const val MAX_AI_PHOTOS = MAX_QUICK_CREATE_PHOTOS

        /** AI 呼び出しの同時実行数 */
        const val MAX_AI_CONCURRENCY = 3

        /** 1地点の AI 解析でまとめて送る写真の最大枚数(旅行小記の生成に使う) */
        const val AI_PHOTOS_PER_NODE = 3

        /** Web版 Constant.ts の recommendCategory / adminUsername と同じ値 */
        const val RECOMMEND_CATEGORY = "おすすめ"
        const val ADMIN_USERNAME = "admin"

        /** お知らせチャンネル。管理者のみ投稿可能(Web版 Constant.ts の cnlAnnounce と同じ) */
        const val CNL_ANNOUNCE = "announce"

        /** 機能要望・改善チャンネル(Web版 Constant.ts の cnlRequest と同じ) */
        const val CNL_REQUEST = "request"

        // Web版 TRIPPLAN_UPTYPE と同じ値
        const val UPTYPE_START = 1
        const val UPTYPE_ROUTE_ADD = 3
        const val UPTYPE_ROUTE_DEL = 4
        const val UPTYPE_SPOT_ADD = 5
        const val UPTYPE_SPOT_UPD = 6
        const val UPTYPE_SPOT_DEL = 7
        const val UPTYPE_ATTR_UPD = 8
        const val UPTYPE_END = 9
        const val UPTYPE_CTGR_ADD = 11
        const val UPTYPE_CTGR_DEL = 12
        /** 管理者による旅程の非公開化(作者へ通知)。バックエンド updateUserTripPlan の TYPE.adminHide と同一 */
        const val UPTYPE_ADMIN_HIDE = 13

        /** Web版 Constant.ts の MAX_SPOT_NAME_LENGTH と同じ値 */
        const val MAX_SPOT_NAME_LENGTH = 30
    }
}
