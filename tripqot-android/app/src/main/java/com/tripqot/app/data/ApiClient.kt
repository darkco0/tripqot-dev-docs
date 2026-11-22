package com.tripqot.app.data

import android.util.Log
import com.amplifyframework.api.aws.GsonVariablesSerializer
import com.amplifyframework.api.graphql.GraphQLOperation
import com.amplifyframework.api.graphql.GraphQLRequest
import com.amplifyframework.api.graphql.GraphQLResponse
import com.amplifyframework.api.graphql.SimpleGraphQLRequest
import com.amplifyframework.core.Amplify
import com.tripqot.app.BuildConfig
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

        val response: GraphQLResponse<T> = suspendCancellableCoroutine { cont ->
            Amplify.API.query(
                apiName,
                request,
                { result -> cont.resume(result) },
                { error ->
                    Log.e(TAG, "query ✗ api=$apiName doc=${document.firstLine()}", error)
                    cont.resumeWithException(error)
                },
            )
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
