plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    // Google Play への自動アップロード(AAB アップロード・リリースノート等)
    id("com.github.triplet.play") version "3.13.0" apply false
}
