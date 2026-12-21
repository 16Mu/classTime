# 时课（ClassTime）

<div align="center">

![Android](https://img.shields.io/badge/Android-8.0%2B-green)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.10-blue)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-1.10-blue)
![License](https://img.shields.io/badge/License-MIT-yellow)
![Version](https://img.shields.io/badge/Version-v0.1.0--preview-orange)

面向高校学生的 Android 课程表应用，基于 Kotlin 与 Jetpack Compose 构建。

[0.x 预览版下载](https://gitee.com/ggbondpy/classTime/releases/tag/v0.1) · [更新日志](CHANGELOG.md) · [界面预览](#界面预览) · [本地构建](#本地构建)

</div>

## 功能说明

- **教务导入与课表传输**：接入[拾光适配仓库](https://github.com/ShiGuangSchedule/shiguang_warehouse)（当前上游已覆盖 **286+ 所高校**），支持 WebView 登录导入与[教务自动同步](docs/academic-auto-sync.md)；同时支持 JSON / ICS 文件导入导出与[面对面动态二维码离线互传](docs/face-to-face-transfer.md)。
- **多视图与手势排课**：提供周课表（自适应一屏 / 滚动模式）、列表与今日课表三种视图，支持多学期管理与课程聚焦。长按卡片可直接调课、复制、删除或拖动改期，拖动四角调整节次与宽度（详见[卡片操作](docs/course-card-actions.md)与[卡片样式](docs/course-card-style.md)）。
- **课程细节管理**：支持单课程多教室、时间冲突检测、临时调课记录、批量创建/编辑及考试安排管理。
- **提醒与桌面小组件**：课程提醒由全局开关与统一提前分钟数控制，基于当前课表快照即时解析上课、下课、下节课提醒与 [Android 16 实时通知](docs/live-course-notifications.md)（平台不支持时自动回落普通通知，遵守系统通知渠道，不提供闹钟界面、闹铃音或全屏抢占）；搭配 Jetpack Glance 提供的今日课程、下节课倒计时与周网格等桌面小组件，适配深色模式。
- **外观、壁纸与玻璃材质**：支持浅色 / 深色 / 定时深色主题、沉浸壁纸与 Material You 动态取色；内置**毛玻璃、磨砂玻璃与液态玻璃**三档界面材质及悬浮胶囊底栏，低版本 Android 自动降级以保证流畅度。

## 界面预览

### 主界面与课程查看

<div align="center">
  <img src="docs/images/首页.png" alt="主界面" width="200">
  <img src="docs/images/首页(2).png" alt="主界面2" width="200">
  <img src="docs/images/快捷查看课程信息.png" alt="快捷查看" width="200">
  <img src="docs/images/我的界面.png" alt="我的界面" width="200">
</div>

### 桌面小组件

<div align="center">
  <img src="docs/images/小组件2.png" alt="小组件样式2" width="180">
  <img src="docs/images/小组件1.png" alt="小组件样式1" width="180">
  <img src="docs/images/小组件3.png" alt="小组件样式3" width="180">
</div>

### 课程编辑、批量管理与工具

<div align="center">
  <img src="docs/images/创建课程.png" alt="创建课程" width="180">
  <img src="docs/images/课程详情卡片.png" alt="课程详情" width="180">
  <img src="docs/images/快速调课.png" alt="快速调课" width="180">
</div>

<div align="center">
  <img src="docs/images/批量创建课表.png" alt="批量创建" width="180">
  <img src="docs/images/课表批量编辑.png" alt="批量编辑" width="180">
  <img src="docs/images/调课记录.png" alt="调课记录" width="180">
</div>

<div align="center">
  <img src="docs/images/工具界面.png" alt="工具界面" width="180">
  <img src="docs/images/时间编辑界面 (2).png" alt="时间编辑" width="180">
</div>

## 技术栈

- **语言与界面**：Kotlin 2.3.10、Jetpack Compose 1.10、Material Design 3（`minSdk 26` / `targetSdk 34` / `compileSdk 36`）
- **数据与架构**：MVVM + Repository / UseCase、Room 2.8（`CourseDatabase` 从 `version = 1` 全新基线起步，仅保留 `schedules` / `courses` / `class_times` / `course_adjustments` / `exams` 五张表，不再维护旧版 Room 迁移脚本；开发期表结构调整采用递增版本号与破坏性重建，全局提醒与偏好设置独立存储在 DataStore）、Hilt、DataStore、Coroutines & Flow
- **小组件与后台**：Jetpack Glance、WorkManager、AlarmManager、OkHttp、WebView
- **视觉与动效**：Coil 3、MaterialKolor、Haze（毛玻璃/磨砂玻璃）、AndroidLiquidGlass（液态玻璃）

## 本地构建

### 环境要求

- Android Studio（支持 AGP `8.13.2`）
- Gradle `8.13` + **JDK 21**（仅编译期使用，应用字节码仍兼容 Java 17 / Android 8.0+）
- Android SDK `36`

### 常用命令

```bash
git clone https://github.com/16Mu/classTime.git
cd classtime

# 安装调试版
./gradlew installDebug

# 运行单元测试并构建调试包与测试包
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
```

### 发布打包与学校适配

- 当前 0.x 预览版包名为 `com.wind_ggbd.classtime`（可与旧 1.x 共存），签名文件位于仓库外的 `%USERPROFILE%\.classtime\signing\key.properties`，详细打包流程见 [docs/release.md](docs/release.md)。Windows 一键打签名包：
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\package-release.ps1
  ```
- 学校教务目录与适配脚本来源于 [ShiGuangSchedule/shiguang_warehouse](https://github.com/ShiGuangSchedule/shiguang_warehouse)，内置 `app/src/main/assets/shiguang/school_index.pb` 并通过 `ShiguangUpdateWorker` 定期检查更新。

## 致谢与许可证

感谢以下开源项目：[拾光适配仓库](https://github.com/ShiGuangSchedule/shiguang_warehouse)、[Jetpack Compose](https://developer.android.com/jetpack/compose)、[Haze](https://github.com/chrisbanes/haze)、[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)、[Coil](https://coil-kt.github.io/coil/)、[MaterialKolor](https://github.com/jordond/materialkolor)、[Room](https://developer.android.com/training/data-storage/room)、[Hilt](https://dagger.dev/hilt/)、[OkHttp](https://square.github.io/okhttp/)。

本项目基于 [MIT License](LICENSE) 开源。
