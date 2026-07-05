<div align="center">

# 知流 · 流量监控

![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF?style=flat-square&logo=kotlin)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-1.7-4285F4?style=flat-square&logo=jetpackcompose)
![Material 3](https://img.shields.io/badge/Material%203-1.3-757575?style=flat-square&logo=materialdesign)
![Android 15](https://img.shields.io/badge/Android-15%20(API%2035)-3DDC84?style=flat-square&logo=android)
![Gradle](https://img.shields.io/badge/Gradle-8.9-02303A?style=flat-square&logo=gradle)
![Room](https://img.shields.io/badge/Room-2.6-34A853?style=flat-square&logo=google)
![Min SDK](https://img.shields.io/badge/Min%20SDK-29%20(Android%2010)-FF6F00?style=flat-square)
![Version](https://img.shields.io/badge/Version-v1.9.0-blue?style=flat-square)
![License](https://img.shields.io/badge/License-Apache%202.0-yellow?style=flat-square)

**基于 Android 系统 API 的轻量级流量监控应用 · 无需 Root · 覆盖全部应用**

</div>

---

## 一、项目简介

**知流**（TrafficMonitoring）是一款基于 Android 系统 API 的轻量级流量监控应用，无需 Root，即可统计所有应用的移动数据与 WiFi 流量。采用系统提供的 `TrafficStats` 与 `NetworkStatsManager` 双数据源采集策略，可精准统计第三方应用（微信、抖音、QQ、淘宝等）的上下行流量，支持今日 / 本周 / 本月 / 账期多维度统计、应用排行、分类构成分析、限额预警与数据导出。

---

## 二、真机运行截图

<div align="center">

| 开屏页 | 总览首页 |
| :---: | :---: |
| <img src="screenshots/370405f408e361b6ad9e2ca7de632043.jpg" width="280"/> | <img src="screenshots/bb0582103ab869381d58b92c5e1fad48.jpg" width="280"/> |

| 趋势分析 | 应用排行 |
| :---: | :---: |
| <img src="screenshots/a4068f480dd8d7f14c5336f6c345e55a.jpg" width="280"/> | <img src="screenshots/e7973344ad0a62cd102164e8bff1f8d6.jpg" width="280"/> |

| 设置页 | |
| :---: | :---: |
| <img src="screenshots/de48f2fcbef5ddb308570d5551bf8a6d.jpg" width="280"/> | &nbsp; |

</div>

---

## 三、版本信息

| 项目 | 值 |
| --- | --- |
| 应用名称 | 知流 |
| 应用包名 | com.yangleduo.trafficmonitoring |
| 当前版本 | v1.9.0 |
| 版本号 | 17 |
| 最低系统 | Android 10 (API 29) |
| 目标系统 | Android 15 (API 35) |
| 编译 SDK | 35 |
| 开发语言 | Kotlin |
| UI 框架 | Jetpack Compose + Material3 |
| 构建工具 | Gradle 8.9 |
| 构建插件 | Android Gradle Plugin + KSP |
| 签名方式 | release 签名（keystore.properties 配置） |
| 代码混淆 | 已开启 R8 + 资源压缩 |
| 应用大小 | 约 6 MB（release APK） |
| 发布日期 | 2026-07-05 |

---

## 四、功能特性

| 模块 | 能力说明 |
| --- | --- |
| 流量采集 | 系统双数据源采集，无需 Root，覆盖全部已安装应用 |
| 网络类型 | 支持「全部 / 移动数据 / WiFi」三种筛选视图 |
| 时间维度 | 今日、本周、本月、账期（按月结日）四种统计周期 |
| 总览首页 | 流量用量、配额进度、上下行分布一屏概览 |
| 趋势分析 | 上下行饼图、分类构成、应用占比可视化图表 |
| 应用排行 | 按流量降序排列，支持视频 / 社交 / 系统 等分类筛选 |
| 限额预警 | 自定义日限额 / 月限额 / 预警阈值，状态栏通知提醒 |
| 后台保活 | 前台服务 + WakeLock + 开机自启，采集不中断 |
| 数据导出 | 一键导出 CSV 报表，便于归档与二次分析 |
| 数据清理 | 30 天保留期，每 4 小时自动清理过期数据 |

---

## 五、技术栈

| 分类 | 选型 |
| --- | --- |
| 开发语言 | Kotlin 2.x |
| UI 框架 | Jetpack Compose + Material3 |
| 架构组件 | ViewModel + Flow + Lifecycle |
| 数据存储 | Room + DataStore |
| 后台任务 | ForegroundService + WorkManager |
| 流量采集 | TrafficStats + NetworkStatsManager |
| 构建工具 | Gradle 8.9 + KSP |
| 最低版本 | Android 10 (API 29) |
| 目标版本 | Android 15 (API 35) |

---

## 六、系统架构

```
┌─────────────────────────────────────────────────────┐
│                    UI 层 (Compose)                    │
│  SplashScreen / HomeScreen / TrendScreen             │
│       RankScreen / SettingsScreen                    │
└───────────────────────┬─────────────────────────────┘
                        │ State
┌───────────────────────▼─────────────────────────────┐
│              ViewModel (TrafficViewModel)            │
└───────────────────────┬─────────────────────────────┘
                        │
┌───────────────────────▼─────────────────────────────┐
│                  业务服务层 (Service)                 │
│  TrafficCollector   流量采集器（按网络类型）          │
│  TrafficStatsPoller TrafficStats 增量轮询            │
│  TrafficForegroundService  前台保活服务              │
│  CategoryClassifier  应用分类                        │
│  ReportExporter      CSV 导出                        │
└───────────────────────┬─────────────────────────────┘
                        │
┌───────────────────────▼─────────────────────────────┐
│                  数据层 (Data)                       │
│  Room (TrafficUsageDao / AppDatabase)               │
│  Repository (TrafficRepository / SyncPreferences)   │
└─────────────────────────────────────────────────────┘
```

---

## 七、项目结构

```
app/src/main/java/com/yangleduo/trafficmonitoring/
├── MainActivity.kt                     入口 Activity
├── TrafficMonitorApplication.kt        Application 初始化
├── common/
│   └── Formatters.kt                   流量/时间格式化工具
├── data/
│   ├── db/
│   │   ├── AppDatabase.kt              Room 数据库
│   │   ├── dao/TrafficUsageDao.kt      流量数据 DAO
│   │   └── entity/                     实体类
│   ├── model/TrafficModels.kt          领域模型
│   └── repository/                     数据仓库
├── notification/
│   └── NotificationHelper.kt           限额预警通知
├── service/
│   ├── CategoryClassifier.kt           应用分类
│   ├── ReportExporter.kt               CSV 报表导出
│   ├── TrafficCollector.kt             流量采集器
│   ├── TrafficForegroundService.kt     前台保活服务
│   └── TrafficStatsPoller.kt           增量轮询器
├── ui/
│   ├── TrafficViewModel.kt             视图模型
│   ├── theme/Theme.kt                  主题配色
│   └── screen/                         各页面 Composable
└── worker/
    ├── BootCompletedReceiver.kt        开机自启
    └── TrafficSyncWorker.kt            后台同步任务
```

---

## 八、环境要求

- Android Studio Ladybug 及以上
- JDK 21
- Android SDK 35
- Gradle 8.9

---

## 九、快速开始

### 1. 克隆仓库

```bash
# Gitee（国内推荐）
git clone git@gitee.com:yangleduo7788/trafficmonitoring.git
# GitHub
git clone https://github.com/Yangleduo00337788/zhiliu-traffic-test.git
cd trafficmonitoring
```

### 2. 打开项目

使用 Android Studio 打开项目根目录，等待 Gradle 同步完成。

### 3. 运行应用

连接真机（推荐 Android 10 及以上），点击 `Run 'app'` 即可。

### 4. 授权使用

首次启动后，请在「设置 → 权限管理」中授予以下权限：

- **使用情况访问权限**：读取各应用流量（必须）
- **电话权限**：读取移动数据流量（必须）
- **通知权限**：接收限额预警（可选）

---

## 十、核心模块说明

### 10.1 双数据源采集策略

| 数据源 | 网络类型 | 采集方式 | 是否覆盖删除 |
| --- | --- | --- | --- |
| NetworkStatsManager | MOBILE / WIFI | 按类型删除后重新插入 | 是 |
| TrafficStats | ALL | 增量轮询，不删除 | 否 |

两数据源互不干扰，默认展示 `ALL` 聚合视图，可切换至 `MOBILE` 或 `WIFI` 查看分类明细。

### 10.2 前台服务保活

- 启动模式：`START_STICKY`
- 唤醒锁：`PARTIAL_WAKE_LOCK`
- 采集频率：每 15 秒一次
- 数据清理：每 4 小时一次
- 开机自启：`BootCompletedReceiver`

### 10.3 设备重启检测

通过监测 `TrafficStats.getTotalRxBytes()` 是否突然变小来判断设备重启，重启后清空快照重建基线，避免计数器归零导致的统计数据异常。

---

<<<<<<< HEAD
## 九、真机运行截图

> 以下截图为真机运行效果，点击可放大查看。

### 9.1 开屏页

<!-- 截图位置：开屏页 -->
![开屏页](screenshots/370405f408e361b6ad9e2ca7de632043.jpg)

### 9.2 总览首页

<!-- 截图位置：首页总览 -->
![总览首页](screenshots/bb0582103ab869381d58b92c5e1fad48.jpg)

### 9.3 趋势分析

<!-- 截图位置：趋势页饼图 -->
![趋势分析](screenshots/a4068f480dd8d7f14c5336f6c345e55a.jpg)

### 9.4 应用排行

<!-- 截图位置：应用排行页 -->
![应用排行](screenshots/e7973344ad0a62cd102164e8bff1f8d6.jpg)

### 9.5 设置页

<!-- 截图位置：设置页 -->
![设置页](screenshots/de48f2fcbef5ddb308570d5551bf8a6d.jpg)

---

## 十、版本记录
=======
## 十一、版本记录
>>>>>>> 48985b9 (docs: README 优化截图布局)

| 版本 | 日期 | 说明 |
| --- | --- | --- |
| v1.9.0 | 2026-07-05 | 全页面 UI 美化，更换「知流」品牌与信号波纹 Logo |
| v1.8.0 | 2026-07-04 | 双数据源采集策略，修复第三方应用流量无法获取问题 |
| v1.5.0 | 2026-07-03 | 前台服务保活、数据清理策略、设备重启检测 |
| v1.0.0 | 2026-07-01 | 首版发布，基础流量统计功能 |

---

## 十二、常见问题

**Q1：为什么统计不到第三方应用流量？**

请检查是否已授予「使用情况访问权限」。该权限为系统级权限，未授权时系统不允许任何应用读取流量数据。

**Q2：为什么 WiFi 流量为 0 但移动数据正常？**

部分国产 ROM（如 MIUI、EMUI）限制了后台读取 WiFi 流量的权限。请将应用加入「自启动白名单」与「省电策略白名单」。

**Q3：重启手机后流量数据会丢失吗？**

不会。应用通过检测 `TrafficStats` 总量变化来判断重启，重启后会清空快照并重建基线，历史数据仍保留在 Room 数据库中。

**Q4：耗电情况如何？**

采集间隔为 15 秒，仅读取系统轻量 API，未使用网络请求，耗电极低。前台服务常驻通知栏，便于用户感知。

---

## 十三、开源协议

本项目仅供学习交流使用，未经授权不得用于商业用途。

---

## 十四、致谢

感谢以下开源项目为本应用提供基础能力：

- [Jetpack Compose](https://developer.android.com/jetpack/compose)
- [Material 3](https://m3.material.io/)
- [Room](https://developer.android.com/training/data-storage/room)
- [WorkManager](https://developer.android.com/topic/libraries/architecture/workmanager)

---

> 项目地址：
> - Gitee：[https://gitee.com/yangleduo7788/trafficmonitoring](https://gitee.com/yangleduo7788/trafficmonitoring)
> - GitHub：[https://github.com/Yangleduo00337788/zhiliu-traffic-test](https://github.com/Yangleduo00337788/zhiliu-traffic-test)
