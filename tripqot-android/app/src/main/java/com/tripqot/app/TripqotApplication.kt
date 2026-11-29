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
import com.tripqot.app.data.TripLocalCache
import java.util.concurrent.TimeUnit

class TripqotApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        // 2週間超の旅程詳細・ルート概要キャッシュを掃除
        runCatching { TripLocalCache.prune(this) }
        try {
            Amplify.addPlugin(AWSCognitoAuthPlugin())
            // GraphQL(AppSync)呼び出しの OkHttp 待ち時間を延長する。既定の read timeout(10秒)では、
            // AI による写真解析など長時間処理と並行して実行される searchGeoCodes(Lambda)等が
            // タイムアウトし "OkHttp client request failed." になることがあるため。
            val clientConfig = OkHttpConfigurator { builder ->
                builder.connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(120, TimeUnit.SECONDS)
                    .writeTimeout(120, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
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
    }

    companion object {
        private const val TAG = "tripqot"

        @Volatile
        lateinit var instance: TripqotApplication
            private set
    }
}
