# Keep Gson model classes used as GraphQL response types
-keep class com.tripqot.app.data.model.** { *; }

# Amplify
-keep class com.amplifyframework.** { *; }
-dontwarn com.amplifyframework.**
