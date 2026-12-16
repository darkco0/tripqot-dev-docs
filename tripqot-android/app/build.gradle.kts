import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // google-services.json を読み込み、Firebase の初期化リソースを生成する
    id("com.google.gms.google-services")
    id("com.github.triplet.play")
}

// 署名情報は keystore.properties（Git 管理外）から読み込む
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.tripqot.app"
    compileSdk = 36

    defaultConfig {
        // 新包名：组织账号下重建产品版（旧 com.tripqot.app 封闭测试门槛无法直接开通产品版）
        applicationId = "com.tripqot.apk"
        minSdk = 24
        targetSdk = 36
        versionCode = 30
        versionName = "1.1.10"

        // 写真からの地点認識(OpenAI 視覚モデル)。キーは keystore.properties(Git 管理外)から
        // 読み込み、APK に埋め込む。未設定の場合は空文字となり、アプリ側で認識機能を無効化する。
        val openAiKey = keystoreProps.getProperty("OPENAI_API_KEY").orEmpty()
        buildConfigField("String", "OPENAI_API_KEY", "\"$openAiKey\"")
        val openAiVisionModel = keystoreProps.getProperty("OPENAI_VISION_MODEL") ?: "gpt-6-luna"
        buildConfigField("String", "OPENAI_VISION_MODEL", "\"$openAiVisionModel\"")
        // 地点情報をネット検索で照合する際のモデル。空なら視覚モデルを使う。
        // ネット検索対応モデル(例: gpt-4o-search-preview)を指定すると OpenAI 側の検索照合が有効になる。
        val openAiSearchModel = keystoreProps.getProperty("OPENAI_SEARCH_MODEL").orEmpty()
        buildConfigField("String", "OPENAI_SEARCH_MODEL", "\"$openAiSearchModel\"")
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // 既定の debug キーストアで署名される（そのままAPKを配布可能）
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // Play Console「難読化 0%」警告対策: R8 で最適化・難読化を有効化
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 自前の release キーストアで署名
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        // Amplify Android は Java8+ API の desugaring が必要
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Google Play への自動アップロード設定(Gradle Play Publisher)。
// 認証情報とトラックは keystore.properties(Git 管理外)から読み込む。
play {
    serviceAccountCredentials.set(
        rootProject.file(keystoreProps.getProperty("playServiceAccountJson"))
    )
    // AAB を既定のアップロード形式にする
    defaultToAppBundles.set(true)
    track.set(keystoreProps.getProperty("playTrack") ?: "internal")
}

configurations.all {
    resolutionStrategy {
        // androidx.browser 1.9.0 以降は AGP 8.9.1+ を要求する。AGP 8.5.2 のままでも
        // compileSdk 36 でビルドできるよう、動作実績のある 1.8.0 に固定する。
        force("androidx.browser:browser:1.8.0")
    }
}

dependencies {
    // ---- Android / Compose ----
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // ログイン成功後の「パスワードを保存しますか」(Google / Samsung パスワードマネージャ等)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")

    // Play ストア更新検出(In-App Updates) → ダイアログからストアへ誘導
    implementation("com.google.android.play:app-update-ktx:2.1.0")

    // ---- Firebase (Google Analytics による利用状況トラッキング) ----
    // BoM で各種 Firebase ライブラリのバージョンを揃える。Kotlin では KTX ではなく
    // 本体モジュール(firebase-analytics)を使用する。初期化は自動(ContentProvider)。
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-analytics")

    // ---- AWS Amplify (Cognito / AppSync / S3 Storage) ----
    implementation("com.amplifyframework:core:2.32.0")
    implementation("com.amplifyframework:aws-auth-cognito:2.32.0")
    implementation("com.amplifyframework:aws-api:2.32.0")
    implementation("com.amplifyframework:aws-storage-s3:2.32.0")

    // 画像読み込み（旅程サムネイル・プロフィール画像）
    implementation("io.coil-kt:coil-compose:2.6.0")

    // 写真の EXIF（撮影日時・GPS 位置情報・向き）読み取り。
    // システム標準の android.media.ExifInterface より対応形式が広く、latLong も扱いやすい。
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // GraphQL の任意ドキュメント実行に使用する変数シリアライザ
    implementation("com.google.code.gson:gson:2.11.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
