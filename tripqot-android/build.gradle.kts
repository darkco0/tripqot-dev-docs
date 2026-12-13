plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    // Firebase（Google Analytics）: google-services.json を処理し初期化リソースを生成する
    id("com.google.gms.google-services") version "4.4.4" apply false
    // Google Play への自動アップロード(AAB アップロード・リリースノート等)
    id("com.github.triplet.play") version "3.13.0" apply false
}
