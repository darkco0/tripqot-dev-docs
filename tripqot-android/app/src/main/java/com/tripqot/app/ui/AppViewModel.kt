package com.tripqot.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amplifyframework.auth.AuthUserAttributeKey
import com.amplifyframework.auth.AuthSession
import com.amplifyframework.auth.options.AuthSignUpOptions
import com.amplifyframework.auth.result.AuthSignInResult
import com.amplifyframework.auth.result.AuthSignOutResult
import com.amplifyframework.auth.result.AuthSignUpResult
import com.amplifyframework.core.Amplify
import com.tripqot.app.data.AiChatRepository
import com.tripqot.app.data.ApiClient
import com.tripqot.app.data.FirstQuestion
import com.tripqot.app.data.model.TripPlanOverview
import com.tripqot.app.data.model.UserProfile
import com.tripqot.app.data.model.UserStatistics
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ChatMessage(val fromUser: Boolean, val text: String)

class AppViewModel : ViewModel() {

    private val repo = AiChatRepository()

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
    var plansError by mutableStateOf<String?>(null)
        private set

    // ---- プロフィール(個人画面) ----
    var profile by mutableStateOf<UserProfile?>(null)
        private set
    var statistics by mutableStateOf<UserStatistics?>(null)
        private set
    var avatarUrl by mutableStateOf<String?>(null)
        private set
    var myPlans by mutableStateOf<List<TripPlanOverview>>(emptyList())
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

    private var conversationId: String? = null

    init {
        refreshAuth()
        loadPlans()
    }

    private fun apiName(): String =
        if (username != null) ApiClient.API_USER_POOLS else ApiClient.API_IAM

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
        if (user.isBlank() || password.isBlank()) {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        authBusy = true
        authMessage = null
        viewModelScope.launch {
            try {
                val result = doSignIn(user, password)
                if (result.isSignedIn) {
                    username = user
                    authMessage = "ログインしました"
                    needConfirm = false
                    loadPlans()
                    loadProfile()
                } else {
                    authMessage = "追加の確認が必要です"
                }
            } catch (e: Exception) {
                authMessage = e.message ?: "ログインに失敗しました"
            } finally {
                authBusy = false
            }
        }
    }

    fun signUp(user: String, password: String, email: String) {
        if (user.isBlank() || password.isBlank()) {
            authMessage = "ユーザー名とパスワードを入力してください"
            return
        }
        authBusy = true
        authMessage = null
        viewModelScope.launch {
            try {
                val result = doSignUp(user, password, email.ifBlank { user })
                if (result.isSignUpComplete) {
                    authMessage = "登録が完了しました。ログインしてください。"
                    needConfirm = false
                } else {
                    needConfirm = true
                    authMessage = "確認コードを入力してください"
                }
            } catch (e: Exception) {
                authMessage = e.message ?: "登録に失敗しました"
            } finally {
                authBusy = false
            }
        }
    }

    fun confirmSignUp(user: String, code: String) {
        authBusy = true
        viewModelScope.launch {
            try {
                val result = doConfirm(user, code)
                needConfirm = !result.isSignUpComplete
                authMessage = if (result.isSignUpComplete) "確認が完了しました。ログインしてください。" else "確認コードが正しくありません"
            } catch (e: Exception) {
                authMessage = e.message ?: "確認に失敗しました"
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
                authBusy = false
                authMessage = "ログアウトしました"
            }
        }
    }

    // ------------------------------------------------------------ タイムライン

    /** S3(protected)の画像URLを取得(失敗時はnull) */
    suspend fun imageUrl(key: String, identityId: String? = null): String? =
        try {
            repo.getImageUrl(key, identityId)
        } catch (_: Exception) {
            null
        }

    // ------------------------------------------------------------ プロフィール

    private fun clearProfile() {
        profile = null
        statistics = null
        avatarUrl = null
        myPlans = emptyList()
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
                avatarUrl = if (p?.hasProfileImage == true) {
                    try {
                        repo.getImageUrl("profile", p.identityID)
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
            } catch (e: Exception) {
                profileError = e.message ?: "プロフィールの読み込みに失敗しました"
            } finally {
                profileBusy = false
            }
        }
    }

    fun loadPlans() {
        plansBusy = true
        plansError = null
        viewModelScope.launch {
            try {
                plans = repo.listPublishedTripPlans(page = 1, orderBy = "firstPublishedOn")
            } catch (e: Exception) {
                plansError = e.message ?: "読み込みに失敗しました"
            } finally {
                plansBusy = false
            }
        }
    }

    // ------------------------------------------------------------------ AI

    fun resetChat() {
        messages = emptyList()
        chatError = null
        conversationId = null
    }

    fun askFirst(destination: String, purpose: String) {
        if (destination.isBlank() || purpose.isBlank()) {
            chatError = "行き先と目的を入力してください"
            return
        }
        startAsk(
            userText = "行き先: $destination\n目的: $purpose",
            prompt = null,
            firstQuestion = FirstQuestion(destination.trim(), purpose.trim()),
        )
    }

    fun askFollowUp(prompt: String) {
        if (prompt.isBlank()) return
        startAsk(userText = prompt, prompt = prompt, firstQuestion = null)
    }

    private fun startAsk(userText: String, prompt: String?, firstQuestion: FirstQuestion?) {
        chatBusy = true
        chatError = null
        messages = messages + ChatMessage(fromUser = true, text = userText)
        viewModelScope.launch {
            try {
                val convId = conversationId ?: repo.newId().also { conversationId = it }
                val queryId = repo.newId()
                val choices = repo.ask(
                    apiName = apiName(),
                    language = "ja",
                    conversationId = convId,
                    queryId = queryId,
                    username = username,
                    prompt = prompt,
                    firstQuestion = firstQuestion,
                )
                messages = messages + ChatMessage(fromUser = false, text = choices.joinToString("\n\n"))
            } catch (e: Exception) {
                chatError = e.message ?: "エラーが発生しました"
            } finally {
                chatBusy = false
            }
        }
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
}
