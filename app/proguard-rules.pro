# Experiment OS 2.0 Production R8 / ProGuard Rules

# Preserve line numbers for safe local crash diagnostics without exposing original source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin Coroutines & Serialization / Reflection
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Moshi / JSON models
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep class com.example.core.** { *; }

# Firebase & Google Auth / App Check
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**

# Android WebView / AssetLoader sandboxed web apps
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class androidx.webkit.** { *; }
-dontwarn androidx.webkit.**

# Keep OS Services, BroadcastReceivers, and Entry Activity
-keep public class com.example.MainActivity
-keep public class com.example.core.ExperimentOsVpnService
-keep public class com.example.core.ExperimentOsAccessibilityService
-keep public class com.example.core.ExperimentOsBackBarService
-keep public class com.example.core.ExperimentOsImeService
-keep public class com.example.core.ExperimentOsBootReceiver
