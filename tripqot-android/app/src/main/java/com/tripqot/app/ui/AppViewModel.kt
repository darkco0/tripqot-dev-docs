package com.tripqot.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amplifyframework.auth.AuthUserAttributeKey
import com.amplifyframework.auth.AuthSession
import com.amplifyframework.auth.options.AuthSignUpOptions
import com.amplifyframework.auth.result.AuthResetPasswordResult
import com.amplifyframework.auth.result.AuthSignInResult
import com.amplifyframework.auth.result.AuthSignOutResult
import com.amplifyframework.auth.result.AuthSignUpResult
import com.amplifyframework.api.graphql.GraphQLOperation
import com.amplifyframework.core.Amplify
import com.tripqot.app.data.AiChatRepository
import com.tripqot.app.data.ApiClient
import com.tripqot.app.data.GraphQLDocuments
import com.tripqot.app.data.model.AppNotification
import com.tripqot.app.data.model.BbsChannel
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.BbsTopic
import com.tripqot.app.data.model.OnCreateBbsPostData
import com.tripqot.app.data.model.OnCreateBbsTopicData
import com.tripqot.app.data.model.RouteModel
import com.tripqot.app.data.model.SpotModel
import com.tripqot.app.data.model.TripPlan
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.TripPlanPhoto
import com.tripqot.app.data.model.TranslatedNtfFromMng
import com.tripqot.app.data.model.UserComment
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserStatistics
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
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

class AppViewModel : ViewModel() {

    private val repo = AiChatRepository()

    // ---- ナビゲーション ----
    private var routeStack by mutableStateOf<List<AppRoute>>(listOf(AppRoute.Home))

    val route: AppRoute get() = routeStack.last()
    val canGoBack: Boolean get() = routeStack.size > 1

    fun navigate(r: AppRoute) {
        routeStack = routeStack + r
    }

    fun goBack() {
        if (routeStack.size > 1) routeStack = routeStack.dropLast(1)
    }

    /** 下部タブの切り替え(履歴をリセットしてそのタブのルートへ) */
    fun selectTab(r: AppRoute) {
        routeStack = listOf(r)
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
        refreshAuth()
        loadPlans()
    }

    // ---------------------------------------------------------------- 認証

    fun refreshAuth() {
        viewModelScope.launch {
            try {
                val session = fetchSession()
                username = if (session.isSignedIn) fetchCurrentUsername() else null
            } catch (e: Exception) {
                username = null
            }
            if (username != null) loadProfile() else clearProfile()
        }
    }

    fun signIn(user: String, password: String) {
        val name = user.trim()
        if (name.isBlank() || password.isBlank()) {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        authBusy = true
        authMessage = null
        viewModelScope.launch {
            try {
                val result = doSignIn(name, password)
                if (result.isSignedIn) {
                    username = fetchCurrentUsername() ?: name
                    authMessage = "ログインしました"
                    needConfirm = false
                    loadPlans()
                    loadProfile()
                } else {
                    authMessage = "追加の確認が必要です"
                }
            } catch (e: Exception) {
                authMessage = friendlyAuthError(e)
            } finally {
                authBusy = false
            }
        }
    }

    /** authMessage を消す(スナックバー表示後に呼ばれる) */
    fun clearAuthMessage() {
        authMessage = null
    }

    /** Cognito のエラーを利用者向けの日本語メッセージに変換する */
    private fun friendlyAuthError(e: Exception): String {
        val text = e.message ?: ""
        return when {
            text.contains("NotAuthorizedException", ignoreCase = true) ||
                text.contains("Incorrect username or password", ignoreCase = true) ->
                "ユーザー名またはパスワードが正しくありません"
            // Cognito が「ユーザー不在」を隠すために返す汎用メッセージ
            text.contains("not authorized", ignoreCase = true) ->
                "ユーザー名またはパスワードが正しくありません"
            text.contains("UserNotFoundException", ignoreCase = true) -> "ユーザーが見つかりません"
            text.contains("InvalidPasswordException") -> "パスワードの形式が正しくありません"
            text.contains("UsernameExistsException") -> "このユーザー名は既に登録されています"
            text.contains("CodeMismatchException") -> "確認コードが正しくありません"
            text.contains("LimitExceededException") -> "試行回数が上限に達しました。しばらくしてからお試しください"
            text.contains("UserNotConfirmedException") -> "メールの確認が完了していません"
            text.contains("PasswordResetRequiredException") -> "パスワードの再設定が必要です"
            text.isNotBlank() -> text
            else -> "処理に失敗しました"
        }
    }

    fun signUp(user: String, password: String, email: String) {
        val name = user.trim()
        if (name.isBlank() || password.isBlank()) {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        authBusy = true
        authMessage = null
        viewModelScope.launch {
            try {
                val result = doSignUp(name, password, email.trim().ifBlank { name })
                if (result.isSignUpComplete) {
                    authMessage = "登録が完了しました。ログインしてください。"
                    needConfirm = false
                } else {
                    needConfirm = true
                    authMessage = "確認コードを入力してください"
                }
            } catch (e: Exception) {
                authMessage = friendlyAuthError(e)
            } finally {
                authBusy = false
            }
        }
    }

    fun confirmSignUp(user: String, code: String) {
        authBusy = true
        viewModelScope.launch {
            try {
                val result = doConfirm(user.trim(), code.trim())
                needConfirm = !result.isSignUpComplete
                authMessage = if (result.isSignUpComplete) "確認が完了しました。ログインしてください。" else "確認コードが正しくありません"
            } catch (e: Exception) {
                authMessage = friendlyAuthError(e)
            } finally {
                authBusy = false
            }
        }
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
        if (name.isBlank() || code.isBlank() || newPassword.isBlank()) {
            resetMessage = "確認コードと新しいパスワードを入力してください"
            return
        }
        resetBusy = true
        resetMessage = null
        viewModelScope.launch {
            try {
                doConfirmResetPassword(name, newPassword, code.trim())
                // 再設定後はそのままログインする
                val result = doSignIn(name, newPassword)
                if (result.isSignedIn) {
                    username = fetchCurrentUsername() ?: name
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

    /** タイムラインの並び順(新着=firstPublishedOn / いいね順=likedCount / 引用順=quotedCount) */
    var plansOrderBy by mutableStateOf("firstPublishedOn")
        private set

    /** 先頭ページから読み込み直す */
    fun loadPlans() {
        plansBusy = true
        plansError = null
        plansPage = 1
        viewModelScope.launch {
            try {
                val result = repo.listPublishedTripPlansPage(page = 1, orderBy = plansOrderBy)
                val items = result?.tripPlanOverviews ?: emptyList()
                plans = items
                plansTotal = result?.count ?: items.size
                plansHasMore = items.isNotEmpty() && plans.size < plansTotal
            } catch (e: Exception) {
                plansError = e.message ?: "読み込みに失敗しました"
            } finally {
                plansBusy = false
            }
        }
    }

    /** 下端到達時に次ページを追記読み込みする */
    fun loadMorePlans() {
        if (plansBusy || plansLoadingMore || !plansHasMore) return
        plansLoadingMore = true
        val next = plansPage + 1
        viewModelScope.launch {
            try {
                val result = repo.listPublishedTripPlansPage(page = next, orderBy = plansOrderBy)
                val items = result?.tripPlanOverviews ?: emptyList()
                if (items.isEmpty()) {
                    plansHasMore = false
                } else {
                    plans = plans + items
                    plansPage = next
                    result?.count?.let { plansTotal = it }
                    plansHasMore = plans.size < plansTotal
                }
            } catch (e: Exception) {
                plansError = e.message ?: "追加読み込みに失敗しました"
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

    /** Web版個人ページと同じ内容(ユーザ情報・統計・自分の公開旅程・アイコン)を取得 */
    fun loadProfile() {
        val user = username ?: return
        profileBusy = true
        profileError = null
        viewModelScope.launch {
            try {
                val p = repo.getUser(user)
                profile = p
                statistics = repo.getUserStatistics(user)
                myPlans = repo.listUserTripPlans(user)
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
        detailPlan = null
        detailError = null
        detailMessage = null
        detailAccessCode = accessCode
        detailBusy = true
        clearTranslation()
        closeSpotComments()
        viewModelScope.launch {
            try {
                detailPlan = if (owner == username) {
                    repo.getTripPlan(owner, planId)
                } else {
                    repo.getPublishedTripPlan(owner, planId, accessCode)
                }
                if (detailPlan != null) loadSpotCommentCounts(owner, planId)
            } catch (e: Exception) {
                detailError = e.message ?: "旅程の読み込みに失敗しました"
            } finally {
                detailBusy = false
            }
        }
    }

    fun isMyPlan(plan: TripPlan?): Boolean =
        plan?.username != null && plan.username == username

    fun isLiked(plan: TripPlan?): Boolean =
        plan?.likedUsernames?.contains(username) == true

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

    /** 公開旅程を指定言語へ翻訳する(target: ja / en / zh-CN / zh-TW / ko) */
    fun translatePlan(owner: String, planId: String, accessCode: String?, target: String) {
        translateBusy = true
        translateError = null
        translateTarget = target
        viewModelScope.launch {
            try {
                translatedPlan = repo.getTranslatedTripPlan(owner, planId, accessCode, target)
                    ?: throw IllegalStateException("翻訳結果を取得できませんでした")
            } catch (e: Exception) {
                translateError = e.message ?: "翻訳に失敗しました"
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

    /** 他人(または自分)のプロフィール・統計・公開旅程を読み込む */
    fun openUserPage(username: String) {
        if (username.isBlank()) return
        userPageBusy = true
        userPageError = null
        userPageUser = null
        userPageStatistics = null
        userPagePlans = emptyList()
        userPageAvatar = null
        viewModelScope.launch {
            try {
                val u = repo.getUser(username)
                    ?: throw IllegalStateException("ユーザーが見つかりません")
                userPageUser = u
                userPageStatistics = repo.getUserStatistics(username)
                userPagePlans = repo.listUserTripPlans(username)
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
                val me = profile ?: repo.getUser(user).also { profile = it }
                if (me?.identityID.isNullOrBlank()) {
                    throw IllegalStateException("ユーザー情報の取得に失敗しました。再度ログインしてください。")
                }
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
                if (updated != null) editPlan = updated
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
                if (updated != null) editPlan = updated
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

    fun addRoute(routeIndex: Int) {
        val plan = editPlan ?: return
        if ((plan.routes?.size ?: 0) > MAX_DAY_NUM) {
            editMessage = "日程は最大${MAX_DAY_NUM + 1}日まで追加できます"
            return
        }
        applyEdit(plan, type = UPTYPE_ROUTE_ADD, route = mapOf("routeIndex" to routeIndex, "routeID" to repo.newId()))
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
        applyEdit(
            plan,
            type = UPTYPE_SPOT_ADD,
            route = mapOf("routeIndex" to routeIndex, "routeID" to route.routeID),
            spot = mapOf("spotIndex" to spotIndex, "spotId" to repo.newId()),
        )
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
                if (updated != null) editPlan = updated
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
        val plan = editPlan ?: return
        val owner = plan.username ?: return
        val planId = plan.tripPlanID ?: return
        editBusy = true
        editError = null
        editMessage = null
        viewModelScope.launch {
            try {
                val added = mutableListOf<TripPlanPhoto>()
                files.forEach { file ->
                    val photoId = repo.newId()
                    repo.uploadImage("$planId/$photoId", file)
                    added.add(
                        TripPlanPhoto(
                            photoID = photoId,
                            note = "",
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
                if (updated != null) editPlan = updated
                editMessage = "写真を追加しました"
            } catch (e: Exception) {
                editError = e.message ?: "写真の追加に失敗しました"
            } finally {
                editBusy = false
            }
        }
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
                if (updated != null) editPlan = updated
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
                    if (p.photoID == photoID) p.copy(note = note) else p
                } ?: return@launch
                val updated = repo.updateUserTripPlan(
                    username = owner,
                    tripPlanID = planId,
                    accessCode = plan.accessCode,
                    type = UPTYPE_ATTR_UPD,
                    attributes = mapOf("tripPlanPhotoList" to updatedList.map { photoToMap(it) }),
                )
                if (updated != null) editPlan = updated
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
                if (updated != null) editPlan = updated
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
                if (editPlan != null) editPlan = updated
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

    /** 通知一覧を既読にする */
    fun markNotificationsRead() {
        val user = username ?: return
        val latest = notifications.firstOrNull()?.notifiedOn
        if (latest == null) {
            hasUnreadNotifications = false
            return
        }
        viewModelScope.launch {
            try {
                repo.markNotificationsRead(
                    username = user,
                    readNotifications = profile?.readNotifications ?: emptyList(),
                    checkedLastNoticeOn = latest,
                )
                profile = profile?.copy(checkedLastNoticeOn = latest)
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
        if (title.isBlank() || content.isBlank()) {
            bbsPostMessage = "タイトルと本文を入力してください"
            return
        }
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                repo.postBbs(
                    channelId = channelId,
                    topic = title.trim(),
                    content = content,
                    askAI = askAI,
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
        plansOrderBy = orderBy
        // "recommend" / "my" は別APIを使うためここでは再読み込みしない
        if (orderBy != "recommend" && orderBy != "my") loadPlans()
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
                recommendPlans = repo.listCategorizedTripPlans(categoryName = RECOMMEND_CATEGORY)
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

    var appLanguage by mutableStateOf("ja")
        private set

    fun changeAppLanguage(code: String) {
        appLanguage = code
        publishedCountries = emptyList()
    }

    var featureRequestBusy by mutableStateOf(false)
        private set
    var featureRequestMessage by mutableStateOf<String?>(null)
        private set

    /** 機能要望/お問い合わせを送信(Web版 feature-request.tsx) */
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
                repo.createUserRequest(
                    mapOf(
                        "username" to user,
                        "requestID" to repo.newId(),
                        "abstract" to abstract.trim(),
                        "detail" to detail.trim(),
                    ),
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
                withdrawalMessage = "退会リクエストを受け付けました。"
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

    var notices by mutableStateOf<List<TranslatedNtfFromMng>>(emptyList())
        private set
    var noticesBusy by mutableStateOf(false)
        private set
    var noticesError by mutableStateOf<String?>(null)
        private set

    /** 運営からのお知らせ一覧を取得(Web版 notification-list.tsx) */
    fun loadNotices() {
        noticesBusy = true
        noticesError = null
        viewModelScope.launch {
            try {
                notices = repo.listTranslatedNtfsFromMng(target = appLanguage)
            } catch (e: Exception) {
                noticesError = e.message ?: "お知らせの読み込みに失敗しました"
            } finally {
                noticesBusy = false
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
                repo.postBbs(postId = postId)
                bbsPostMessage = "投稿を削除しました"
                loadTopicPosts(ownername, topicId)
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

    /** 投稿を通報する(Web版 reportInappropriate) */
    fun reportBbsPost(ownername: String?, postId: String) {
        val owner = ownername ?: return
        bbsPostBusy = true
        bbsPostMessage = null
        viewModelScope.launch {
            try {
                repo.reportInappropriate(ownername = owner, postId = postId)
                bbsPostMessage = "通報しました。ご協力ありがとうございます。"
            } catch (e: Exception) {
                bbsPostMessage = e.message ?: "通報に失敗しました"
            } finally {
                bbsPostBusy = false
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
        const val MAX_SPOT_NUM = 10
        const val MAX_SPOT_PHOTO_NUM = 10
        const val NOTIFICATIONS_LIMIT = 20

        /** Web版 Constant.ts の recommendCategory と同じ値 */
        const val RECOMMEND_CATEGORY = "おすすめ"

        // Web版 TRIPPLAN_UPTYPE と同じ値
        const val UPTYPE_START = 1
        const val UPTYPE_ROUTE_ADD = 3
        const val UPTYPE_ROUTE_DEL = 4
        const val UPTYPE_SPOT_ADD = 5
        const val UPTYPE_SPOT_UPD = 6
        const val UPTYPE_SPOT_DEL = 7
        const val UPTYPE_ATTR_UPD = 8
        const val UPTYPE_END = 9
    }
}
