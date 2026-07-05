# ====================================
# 流量监控管家 ProGuard 规则
# ====================================

# ---------- Kotlin ----------
-dontwarn kotlin.**
-keepclassmembers class kotlin.Metadata { *; }

# ---------- Kotlin Coroutines ----------
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# ---------- Room ----------
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-dontwarn androidx.room.**

# ---------- Compose ----------
-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }

# ---------- WorkManager ----------
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }
-keep class androidx.work.ListenableWorker$* { *; }
-dontwarn androidx.work.**

# ---------- DataStore ----------
-keep class androidx.datastore.** { *; }
-dontwarn androidx.datastore.**

# ---------- FileProvider ----------
-keep class androidx.core.content.FileProvider { *; }

# ---------- 应用自身实体与 DAO ----------
-keep class com.yangleduo.trafficmonitoring.data.db.entity.** { *; }
-keep class com.yangleduo.trafficmonitoring.data.db.dao.** { *; }
-keep class com.yangleduo.trafficmonitoring.data.model.** { *; }

# ---------- 应用自身 Worker / Receiver ----------
-keep class com.yangleduo.trafficmonitoring.worker.** { *; }
-keep class com.yangleduo.trafficmonitoring.BootCompletedReceiver { *; }

# ---------- 保留反射调用的类 ----------
-keep class com.yangleduo.trafficmonitoring.TrafficMonitorApplication { *; }
-keep class com.yangleduo.trafficmonitoring.MainActivity { *; }
