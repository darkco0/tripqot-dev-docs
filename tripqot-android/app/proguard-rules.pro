# ---- tripqot release R8 ----

# Keep Gson / GraphQL model classes
-keep class com.tripqot.app.data.model.** { *; }
-keepclassmembers class com.tripqot.app.data.model.** { *; }

# Amplify
-keep class com.amplifyframework.** { *; }
-dontwarn com.amplifyframework.**
-dontwarn com.amazonaws.**
-keep class com.amazonaws.** { *; }

# Gson
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses
-dontwarn sun.misc.**
-keep class com.google.gson.** { *; }
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

# Credentials / Play services
-dontwarn com.google.android.gms.**
-keep class com.google.android.gms.** { *; }
-keep class androidx.credentials.** { *; }

# Coil
-dontwarn coil.**

# Kotlin / Coroutines
-dontwarn kotlinx.coroutines.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Keep BuildConfig fields used reflectively if any
-keep class com.tripqot.app.BuildConfig { *; }

# Enums used with Gson / Amplify
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Native methods
-keepclasseswithmembernames class * {
    native <methods>;
}
