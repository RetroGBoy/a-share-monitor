# ===== A股全景监测 混淆保留规则 =====
# 项目大量使用 Gson 反射、Compose、WorkManager、ML Kit、通知/OTA，需保留相关类成员。

# --- Gson 数据模型：保留所有字段名与构造器，避免反射反序列化失效 ---
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.workbuddy.ashare.monitor.core.model.** { *; }
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# --- Kotlin data class / 反射 ---
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$$serializer { *; }

# --- Compose ---
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# --- WorkManager（按类名反射实例化 Worker）---
-keep class * extends androidx.work.Worker { <init>(...); }
-keep class * extends androidx.work.CoroutineWorker { <init>(...); }
-keep class com.workbuddy.ashare.monitor.ota.** { *; }

# --- ML Kit ---
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# --- OkHttp / coroutines ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlinx.coroutines.**

# --- 保留行号便于崩溃排查 ---
-keepattributes SourceFile,LineNumberTable
