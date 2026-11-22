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

class TripqotApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            Amplify.addPlugin(AWSCognitoAuthPlugin())
            val clientConfig = OkHttpConfigurator { }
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
    }
}
