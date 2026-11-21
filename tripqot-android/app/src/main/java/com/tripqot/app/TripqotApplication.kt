package com.tripqot.app

import android.app.Application
import android.util.Log
import com.amplifyframework.AmplifyException
import com.amplifyframework.api.aws.AWSApiPlugin
import com.amplifyframework.auth.cognito.AWSCognitoAuthPlugin
import com.amplifyframework.core.Amplify
import com.amplifyframework.core.AmplifyConfiguration
import com.amplifyframework.api.aws.OkHttpConfigurator
import com.amplifyframework.storage.s3.AWSS3StoragePlugin
import com.tripqot.app.data.ApiClient
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

class TripqotApplication : Application() {

    @Volatile
    private var capturedAmplifyRequest: Request? = null

    override fun onCreate() {
        super.onCreate()
        try {
            Amplify.addPlugin(AWSCognitoAuthPlugin())
            val clientConfig = OkHttpConfigurator { builder ->
                if (BuildConfig.DEBUG) installDebugLogging(builder)
            }
            val apiPlugin = AWSApiPlugin.builder()
                .configureClient(ApiClient.API_USER_POOLS, clientConfig)
                .configureClient(ApiClient.API_IAM, clientConfig)
                .build()
            Amplify.addPlugin(apiPlugin)
            // S3(旅程サムネイル・プロフィール画像)用
            Amplify.addPlugin(AWSS3StoragePlugin())
            // 本番(tripqot.com / app.tripqot.com)と同じAWSバックエンドを利用
            val config = AmplifyConfiguration.fromConfigFile(
                applicationContext,
                R.raw.amplifyconfiguration,
            )
            Amplify.configure(config, applicationContext)
            Log.i(TAG, "Amplify configured successfully")
        } catch (e: AmplifyException) {
            Log.e(TAG, "Could not configure Amplify", e)
        }
        if (BuildConfig.DEBUG) probe()
    }

    /** OkHttp の各フェーズをログに出し、どこで止まるかを特定する（debug のみ）。 */
    private fun installDebugLogging(builder: OkHttpClient.Builder) {
        builder.eventListenerFactory { _ -> newEventListener() }
    }

    private fun newEventListener() = object : EventListener() {
        override fun callStart(call: Call) {
            Log.i(TAGNET, "callStart ${call.request().url}")
        }

        override fun dnsEnd(call: Call, domainName: String, addrs: List<InetAddress>) {
            Log.i(TAGNET, "dnsEnd $domainName -> $addrs")
        }

        override fun connectStart(call: Call, addr: InetSocketAddress, proxy: Proxy) {
            Log.i(TAGNET, "connectStart $addr proxy=$proxy")
        }

        override fun secureConnectStart(call: Call) {
            Log.i(TAGNET, "secureConnectStart")
        }

        override fun secureConnectEnd(call: Call, handshake: Handshake?) {
            Log.i(TAGNET, "secureConnectEnd tls=${handshake?.tlsVersion} cipher=${handshake?.cipherSuite}")
        }

        override fun requestHeadersStart(call: Call) {
            Log.i(TAGNET, "requestHeadersStart")
        }

        override fun requestHeadersEnd(call: Call, request: Request) {
            Log.i(TAGNET, "requestHeadersEnd ${request.method} headers=${request.headers}")
            // Amplify が送った実リクエストを捕まえて後で丸ごと再送する
            val ua = request.header("User-Agent") ?: ""
            if (request.url.toString().contains("appsync") && ua.startsWith("amplify")) {
                capturedAmplifyRequest = request
                Log.i(TAGNET, "capturedAmplifyRequest body=${request.body?.contentLength()} type=${request.body?.javaClass?.name}")
            }
        }

        override fun requestBodyEnd(call: Call, byteCount: Long) {
            Log.i(TAGNET, "requestBodyEnd $byteCount bytes")
        }

        override fun responseHeadersStart(call: Call) {
            Log.i(TAGNET, "responseHeadersStart")
        }

        override fun responseHeadersEnd(call: Call, response: Response) {
            Log.i(TAGNET, "responseHeadersEnd code=${response.code} proto=${response.protocol}")
        }

        override fun callFailed(call: Call, ioe: IOException) {
            Log.e(TAGNET, "callFailed ${ioe.message} @ ${call.request().url}", ioe)
        }
    }

    /** OkHttp(Conscrypt) 単体で HTTPS が通るかを確認する対照テスト（debug のみ）。 */
    private fun probe() {
        Thread {
            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .eventListenerFactory { _ -> newEventListener() }
                .build()
            val json = "application/json; charset=utf-8".toMediaType()
            val endpoint =
                "https://wy54snnpp5e4xbbhtagiavpz64.appsync-api.ap-northeast-1.amazonaws.com/graphql"

            val small = "{\"query\":\"{__typename}\"}".toRequestBody(json)
            val pad = "x".repeat(560)
            val big = "{\"query\":\"{listPublishedTripPlans{items{id}}}\",\"pad\":\"$pad\"}".toRequestBody(json)

            val token = "A".repeat(1400)
            val auth = "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20261121/ap-northeast-1/appsync/aws4_request, SignedHeaders=accept;content-type;host;x-amz-date, Signature=" + "a".repeat(64)

            // 1) コントロール: 既知の成功ケース
            run(client, Request.Builder().url("https://example.com/").build(), "GET example")

            // 2) コントロール: 小さな POST（期待 401）
            run(client, Request.Builder().url(endpoint).post(small).build(), "POST appsync small")

            // 3) 大きなヘッダ + 654B ボディ（Amplify 実リクエストの再現）
            run(
                client,
                Request.Builder().url(endpoint)
                    .header("x-amz-date", "20261121T115021Z")
                    .header("x-amz-content-sha256", "e20dbd573b16efd7919ed24dfe25aa41645598e1109809d3d5a33d44f7e0e3c2")
                    .header("x-amz-security-token", token)
                    .header("authorization", auth)
                    .post(big).build(),
                "POST appsync bigheaders+654B",
            )

            // 4) ボディのみ 654B（ヘッダ小）
            run(client, Request.Builder().url(endpoint).post(big).build(), "POST appsync 654B only")

            // 5) 大きなヘッダのみ + 24B ボディ
            run(
                client,
                Request.Builder().url(endpoint)
                    .header("x-amz-security-token", token)
                    .header("authorization", auth)
                    .post(small).build(),
                "POST appsync bigheaders+24B",
            )

            // 6) Amplify が実際に送ったリクエストを丸ごと再送する（決定的テスト）
            Thread.sleep(6000)
            val cap = capturedAmplifyRequest
            if (cap == null) {
                Log.w(TAGNET, "PROBE replay: Amplify リクエストを捕捉できず")
            } else {
                Log.i(TAGNET, "PROBE replay: bodyLen=${cap.body?.contentLength()} headers=${cap.headers.size}")
                val replayClient = client.newBuilder()
                    .readTimeout(20, TimeUnit.SECONDS)
                    .eventListenerFactory { _ -> newEventListener() }
                    .build()
                run(replayClient, cap, "REPLAY captured Amplify request")
                // 認証ヘッダだけ剥がした変種（サイズ同一で署名だけ違う）
                val stripped = cap.newBuilder()
                    .removeHeader("authorization")
                    .removeHeader("x-amz-security-token")
                    .removeHeader("x-amz-date")
                    .removeHeader("x-amz-content-sha256")
                    .build()
                run(replayClient, stripped, "REPLAY captured minus-auth")
            }
        }.start()
    }

    private fun run(client: OkHttpClient, request: Request, label: String) {
        try {
            client.newCall(request).execute().use { r ->
                Log.i(TAGNET, "PROBE ok [$label] ${r.code} proto=${r.protocol}")
            }
        } catch (e: Exception) {
            Log.e(TAGNET, "PROBE fail [$label]", e)
        }
    }

    companion object {
        private const val TAG = "tripqot"
        private const val TAGNET = "tripqot.net"
    }
}
