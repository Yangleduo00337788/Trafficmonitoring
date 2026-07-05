package com.yangleduo.trafficmonitoring.data.model

import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager

enum class StatsRange(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月"),
    CYCLE("账期")
}

enum class NetworkType(val label: String, val connectivityType: Int) {
    ALL("全部", -1),
    MOBILE("移动数据", ConnectivityManager.TYPE_MOBILE),
    WIFI("WiFi", ConnectivityManager.TYPE_WIFI)
}

enum class TrafficCategory(
    val label: String,
    val keywords: List<String>,
    val appCategories: List<Int>
) {
    VIDEO_WEB(
        "视频与网页",
        listOf(
            // 通用
            "video", "browser", "chrome", "webview", "news",
            // 国际
            "youtube", "netflix", "tiktok", "instagram", "facebook",
            "disney", "hulu", "primevideo", "hbo", "twitch",
            // 国内视频包名/应用名
            "douyin", "抖音", "aweme", "ss.android",
            "bilibili", "哔哩哔哩", "哔哩",
            "kuaishou", "快手", "gifmaker", "smile",
            "youku", "优酷",
            "iqiyi", "爱奇艺",
            "qqlive", "腾讯视频",
            "mgtv", "芒果tv",
            "letv", "乐视",
            "pptv", "sohu", "搜狐视频",
            "douyu", "斗鱼",
            "huya", "虎牙",
            "ximalaya", "喜马拉雅",
            "qingting", "蜻蜓",
            "lizhi", "荔枝",
            "netease.cloudmusic", "网易云音乐",
            "qqmusic", "QQ音乐",
            "kugou", "酷狗",
            "kuwo", "酷我",
            "moji", "网易云音乐",
            // 浏览器
            "ucbrowser", "uc浏览器",
            "qqbrowser", "QQ浏览器",
            "baidu.browser", "百度浏览器",
            "quark", "夸克",
            "firefox", "edge", "opera", "samsung.internet",
            "sogou", "ifeng", "凤凰",
            "zhihu", "知乎",
            "toutiao", "今日头条",
            "bbc", "cnn", "reddit"
        ),
        listOf(ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_NEWS)
    ),
    SOCIAL(
        "社交媒体",
        listOf(
            // 国际
            "instagram", "facebook", "twitter", "x.client",
            "whatsapp", "telegram", "snapchat", "linkedin", "discord",
            "line", "kakao", "signal", "viber", "wechat",
            // 国内包名/应用名
            "tencent.mm", "微信", "WeChat",
            "tencent.mobileqq", "QQ",
            "sina.weibo", "微博",
            "xiaohongshu", "小红书", "xingin",
            "zhihu", "知乎",
            "tieba", "贴吧",
            "momo", "陌陌",
            "soul",
            "jike", "即刻",
            "douban", "豆瓣",
            "qq.qzone", "QQ空间",
            "tencent.wework", "企业微信",
            "feishu", "飞书",
            "dingtalk", "钉钉",
            "larksuite"
        ),
        listOf(ApplicationInfo.CATEGORY_SOCIAL)
    ),
    INTERACTION(
        "应用交互",
        listOf(
            // 地图导航
            "map", "navigation", "amap", "高德", "autonavi",
            "baidu.map", "百度地图",
            "tencent.map", "腾讯地图",
            // 出行
            "didi", "滴滴",
            "ctrip", "携程",
            "qunar", "去哪儿",
            "fliggy", "飞猪",
            "trip", "出行",
            "ride", "taxi", "hotel",
            "12306", "铁路",
            // 生活服务
            "meituan", "美团",
            "ele.me", "饿了么",
            "dianping", "大众点评",
            "damai", "大麦",
            "ke", "贝壳", "lianjia", "链家",
            "waimai", "外卖",
            // 购物
            "taobao", "淘宝",
            "tmall", "天猫",
            "jd", "京东",
            "pinduoduo", "拼多多",
            "vip", "唯品会",
            "suning", "苏宁",
            // 支付金融
            "alipay", "支付宝",
            "eg.android",
            "unionpay", "云闪付",
            "bank", "wallet", "pay",
            "cmbchina", "招商银行",
            "icbc", "工商银行",
            "cgb", "广发"
        ),
        listOf(
            ApplicationInfo.CATEGORY_MAPS,
            ApplicationInfo.CATEGORY_PRODUCTIVITY
        )
    ),
    SYSTEM(
        "系统与服务",
        listOf(
            "system", "android", "google", "com.android", "services",
            "launcher", "settings", "inputmethod", "keyboard",
            "packageinstaller", "shell", "media", "drm", "nfc",
            "bluetooth", "wifi", "telecom", "phone", "provider",
            "backup", "storage", "permission", "config", "security",
            "stats", "notification", "activity", "content",
            "ext.services", "ext.shared", "gmsservices",
            "google.android.gms", "google.android.partnersetup",
            "incallui", "contacts", "dialer", "mms", "messaging",
            "wallpaper", "theme", "font", "language", "location",
            "accounts", "sync", "update", "upgrade", "setup"
        ),
        emptyList()
    ),
    DOWNLOAD(
        "下载与文件传输",
        listOf(
            "download", "torrent", "ftp", "transfer", "file",
            "cloud", "drive", "pan", "netdisk", "网盘",
            "dropbox", "onedrive", "baidu.netdisk", "百度网盘",
            "weiyun", "微云", "aliyundrive", "阿里云盘",
            "quark", "夸克网盘", "xunlei", "迅雷",
            "thunder", "smb", "send", "share",
            "wps", "office", "document", "pdf",
            "es.file", "mt.manager", "root.explorer"
        ),
        emptyList()
    ),
    OTHER(
        "其他",
        emptyList(),
        emptyList()
    );

    companion object {
        fun fromName(name: String): TrafficCategory {
            return entries.find { it.name == name } ?: OTHER
        }
    }
}

data class CategoryAggregate(
    val category: TrafficCategory,
    val rxBytes: Long,
    val txBytes: Long
) {
    val totalBytes: Long
        get() = rxBytes + txBytes
}

data class TrafficPoint(
    val label: String,
    val totalBytes: Long
)

data class AppUsageSummary(
    val packageName: String,
    val appName: String,
    val rxBytes: Long,
    val txBytes: Long,
    val category: TrafficCategory = TrafficCategory.OTHER
) {
    val totalBytes: Long
        get() = rxBytes + txBytes
}

data class TrafficOverview(
    val range: StatsRange,
    val networkType: NetworkType,
    val totalBytes: Long,
    val rxBytes: Long,
    val txBytes: Long,
    val points: List<TrafficPoint>,
    val ranking: List<AppUsageSummary>,
    val todayBytes: Long,
    val cycleBytes: Long,
    val categoryStats: List<CategoryAggregate> = emptyList()
)

data class QuotaSettings(
    val cycleDay: Int = 1,
    val dailyLimitBytes: Long = 2L * 1024 * 1024 * 1024,
    val monthlyLimitBytes: Long = 30L * 1024 * 1024 * 1024,
    val warningPercent: Int = 80,
    val notificationsEnabled: Boolean = true,
    // 0 表示不限制通知次数，>0 表示每个周期内每种预警最多通知次数
    val notificationLimit: Int = 0
)

data class ReportExport(
    val fileName: String,
    val uriString: String
)
