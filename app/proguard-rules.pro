# Preserve line numbers in crash stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firebase
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Kotlin serialization / reflection
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# OkHttp (used internally by Firebase)
-dontwarn okhttp3.**
-dontwarn okio.**

# WorkManager & app data models
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class com.splashcontroll.v2.data.TeamShareSyncWorker { *; }
-keep class com.splashcontroll.v2.data.** { *; }
-keep class com.splashcontroll.v2.update.AppUpdateInstallReceiver { *; }
