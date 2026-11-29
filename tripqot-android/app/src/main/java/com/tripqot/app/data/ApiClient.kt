package com.tripqot.app.data

import android.util.Log
import com.amplifyframework.api.aws.GsonVariablesSerializer
import com.amplifyframework.api.graphql.GraphQLOperation
import com.amplifyframework.api.graphql.GraphQLRequest
import com.amplifyframework.api.graphql.GraphQLResponse
import com.amplifyframework.api.graphql.SimpleGraphQLRequest
import com.amplifyframework.core.Amplify
import com.tripqot.app.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Amplify の API カテゴリを使って任意の GraphQL ドキュメントを実行するヘルパー。
 *
 * amplifyconfiguration.json には同じ AppSync エンドポイントに対して
 * 2つの認証モードを登録している:
 *  - tripqotUserPools : AMAZON_COGNITO_USER_POOLS (ログイン済みユーザー)
 *  - tripqotIam       : AWS_IAM                     (未ログイン/公開データ)
 */
object ApiClient {

    const val API_USER_POOLS = "tripqotUserPools"
    const val API_IAM = "tripqotIam"

    private const val TAG = "tripqot.net"

    /** 一時的なネットワーク失敗(タイムアウト等)に備えた再試行回数 */
    private const val MAX_ATTEMPTS = 3

    suspend fun <T : Any> query(
        apiName: String,
        document: String,
        variables: Map<String, Any?>,
        responseType: Class<T>,
    ): T? {
        val cleanVariables: Map<String, Any> = variables
            .filterValues { it != null }
            .mapValues { it.value as Any }

        val request: GraphQLRequest<T> = SimpleGraphQLRequest(
            document,
            cleanVariables,
            responseType,
            GsonVariablesSerializer(),
        )

        if (BuildConfig.DEBUG) {
            Log.i(TAG, "query → api=$apiName doc=${document.firstLine()}")
        }

        // mutation は再実行すると二重登録になり得るため再試行しない(query のみ再試行する)
        val attempts = if (document.trimStart().startsWith("mutation")) 1 else MAX_ATTEMPTS
        var lastError: Throwable? = null
        for (attempt in 0 until attempts) {
            try {
                return execute(apiName, request)
            } catch (e: Throwable) {
                lastError = e
                if (attempt < attempts - 1) {
                    Log.w(TAG, "query retry ${attempt + 1}/$attempts api=$apiName: ${e.message}")
                    delay(800L * (attempt + 1))
                }
            }
        }
        throw lastError ?: IllegalStateException("GraphQL request failed: api=$apiName")
    }

    private suspend fun <T : Any> execute(apiName: String, request: GraphQLRequest<T>): T? {
        val response: GraphQLResponse<T> = suspendCancellableCoroutine { cont ->
            Amplify.API.query(
                apiName,
                request,
                { result -> cont.resume(result) },
                { error ->
                    Log.e(TAG, "query ✗ api=$apiName", error)
                    cont.resumeWithException(error)
                },
            )
        }
        // GraphQL エラーがあって data が空のとき、呼び出し側が原因を分かるように例外にする
        // (翻訳 Lambda 失敗などが「結果なし」とだけ見えるのを防ぐ)
        val errors = response.errors
        if (!errors.isNullOrEmpty()) {
            val msg = errors.joinToString("; ") { err ->
                err.message?.takeIf { it.isNotBlank() } ?: err.toString()
            }
            Log.w(TAG, "query GraphQL errors api=$apiName: $msg")
            if (response.data == null) {
                throw IllegalStateException(msg)
            }
        }
        return response.data
    }

    /**
     * GraphQL Subscription を開始する。戻り値の GraphQLOperation を cancel() すると購読を停止できる。
     * onData はデータ受信ごとに呼ばれる(バックグラウンドスレッドの可能性があるため、
     * 呼び出し側で UI スレッドへ切り替えること)。
     */
    fun <T : Any> subscribe(
        apiName: String,
        document: String,
        variables: Map<String, Any?>,
        responseType: Class<T>,
        onData: (T) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): GraphQLOperation<T>? {
        val cleanVariables: Map<String, Any> = variables
            .filterValues { it != null }
            .mapValues { it.value as Any }

        val request: GraphQLRequest<T> = SimpleGraphQLRequest(
            document,
            cleanVariables,
            responseType,
            GsonVariablesSerializer(),
        )

        if (BuildConfig.DEBUG) {
            Log.i(TAG, "subscribe → api=$apiName doc=${document.firstLine()}")
        }

        return Amplify.API.subscribe(
            apiName,
            request,
            { /* onSubscriptionEstablished */ },
            { response -> response.data?.let(onData) },
            { error ->
                Log.e(TAG, "subscribe ✗ api=$apiName doc=${document.firstLine()}", error)
                onError(error)
            },
            { /* onComplete */ },
        )
    }

    private fun String.firstLine(): String = lineSequence().firstOrNull()?.trim() ?: ""
}
