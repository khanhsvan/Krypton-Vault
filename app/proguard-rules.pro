# ProGuard / R8 release rules for Krypton Vault
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Moshi generated adapters and encrypted vault models intact in release builds
-keep class com.example.model.** { *; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keepnames class com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
