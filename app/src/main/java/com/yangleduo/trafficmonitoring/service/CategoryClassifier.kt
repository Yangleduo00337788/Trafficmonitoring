package com.yangleduo.trafficmonitoring.service

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.yangleduo.trafficmonitoring.data.model.TrafficCategory

/**
 * 根据应用包名、应用名及系统类别对流量使用进行分类。
 * 按枚举声明顺序优先级匹配，首个命中的分类生效。
 */
class CategoryClassifier(private val packageManager: PackageManager) {

    fun classify(packageName: String, appName: String): TrafficCategory {
        val lowerPackage = packageName.lowercase()
        val lowerAppName = appName.lowercase()
        val combined = "$lowerPackage $lowerAppName"

        // 先按关键词匹配（优先级最高，关键词更精准）
        TrafficCategory.entries.forEach { category ->
            if (category == TrafficCategory.OTHER) return@forEach
            if (matchesKeywords(combined, category)) {
                return category
            }
        }

        // 再按系统类别判断（Android 8.0+）作为兜底
        val appCategory = resolveAppCategory(packageName)
        if (appCategory != null && appCategory != 0) {
            TrafficCategory.entries.forEach { category ->
                if (category == TrafficCategory.OTHER) return@forEach
                if (category.appCategories.contains(appCategory)) {
                    return category
                }
            }
        }
        return TrafficCategory.OTHER
    }

    private fun resolveAppCategory(packageName: String): Int? {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                info.category
            } else null
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun matchesKeywords(text: String, category: TrafficCategory): Boolean {
        return category.keywords.any { text.contains(it) }
    }
}
