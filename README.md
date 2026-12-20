# 📚 时课 - 智能校园课表管理应用

<div align="center">

![Android](https://img.shields.io/badge/Android-8.0%2B-green)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.0-blue)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-2024.10.01-blue)
![License](https://img.shields.io/badge/License-MIT-yellow)
![Version](https://img.shields.io/badge/Version-v0.1.0--preview-orange)

校园课表管理应用，支持教务导入、课表传输、课程提醒和桌面小组件。

[0.x 预览版下载](https://gitee.com/ggbondpy/classTime/releases/tag/v0.1) | [更新日志](CHANGELOG.md) | [界面预览](#界面预览) | [快速开始](#快速开始)

</div>

## 核心特性

### 独家功能亮点
- **智能课程冲突检测** - 自动识别时间冲突，支持智能调课避免重叠
- **多教室智能管理** - 同一课程不同时间可设置不同教室，解决教室变动问题
- **快速手动导入** - 独创快速导入功能，大幅降低首次导入时间，提升用户体验
- **桌面小组件** - 今日课程、下节课倒计时、周网格视图等多种小组件

### 智能课表导入
- **拾光学校适配** - 使用拾光适配仓库的学校目录和脚本
- **网页登录导入** - 在 WebView 中登录教务系统，执行适配并预览课表
- **[教务自动同步](docs/academic-auto-sync.md)** - 优先复用登录态和已确认的导入选项；保存的账号仅会在 HTTPS 登录页自动填入，HTTP 教务站可继续手动登录
- **文件导入** - 支持通用课表文件解析
- **[面对面传输](docs/face-to-face-transfer.md)** - 动态二维码自动播放、连续扫码接收，离线传递完整课表
- **适配目录更新** - 联网检查学校目录和适配脚本版本

### 课程管理
- **周视图** - 直观的课程卡片展示，支持周次切换
- **[课程卡片样式](docs/course-card-style.md)** - 周课表与列表／今日分别调整字段显隐、顺序、字号、字距、宽度、对齐、间距与圆角；列表支持自定义高度，可单独或同时恢复默认
- **课程快捷操作** - 长按卡片可调课、复制或删除；拖动四角控制点调整起止课节和卡片宽度，自动吸附课节，松手保存。菜单出现后继续按住约 0.8 秒，可拖动调课；复制后长按空白格粘贴。详见[课程卡片操作说明](docs/course-card-actions.md)。
- **课程编辑** - 完整的课程增删改查功能
- **个性化** - 主题色调、随机生成、手动选色三种配色方式
- **多学期** - 支持多学期课表管理
- **沉浸壁纸** - 选择图片后自动沉浸，可用于整个应用或仅课表
- **明暗外观** - 默认跟随系统，也可手动选择浅色／深色或设置每日深色时段

### 智能提醒
- **精准提醒** - AlarmManager 精确调度，课前提醒不错过
- **下节课倒计时** - 桌面小组件实时显示下节课信息
- **状态感知** - 自动识别上课中、即将上课等状态

### 桌面小组件
- **今日课程** - 显示当天完整课程安排
- **下节课倒计时** - 实时倒计时 + 课程状态
- **周网格视图** - 传统课程表表格形式，一目了然
- **深色模式** - 完美适配系统主题
- **自适应尺寸** - 支持多种小组件尺寸

### 高级功能
- **课表导出与分享** - 直接分享课表、面对面互传、ICS 日历导出和 JSON 课表导出
- **临时调课** - 灵活的课程时间调整
- **考试管理** - 考试安排提醒与管理
- **课程聚焦** - 收缩空白行列，突出课程内容
- **个性主题** - 支持静态图片背景，Material You 动态配色

## 界面预览

### 主要界面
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

### 课程管理功能
<div align="center">
  <img src="docs/images/创建课程.png" alt="创建课程" width="180">
  <img src="docs/images/课程详情卡片.png" alt="课程详情" width="180">
  <img src="docs/images/快速调课.png" alt="快速调课" width="180">
</div>

**创建课程** - 手动添加新课程，支持自定义时间、地点、教师信息
**课程详情** - 点击课程查看完整信息，包括周次、教室、备注等
**快速调课** - 一键调整课程时间，智能检测冲突并提供解决方案

### 批量管理与工具
<div align="center">
  <img src="docs/images/通知自定义关闭.png" alt="通知设置" width="180">
  <img src="docs/images/批量创建课表.png" alt="批量创建" width="180">
  <img src="docs/images/课表批量编辑.png" alt="批量编辑" width="180">
</div>

**批量创建** - 一次性创建多节相同课程，大幅提升录入效率
**批量编辑** - 选择多个课程同时修改，支持时间、地点等批量操作
**通知设置** - 自定义提醒规则，支持不同课程设置不同提醒时间

### 调课与工具界面
<div align="center">
  <img src="docs/images/调课记录.png" alt="调课记录" width="180">
  <img src="docs/images/工具界面.png" alt="工具界面" width="180">
  <img src="docs/images/时间编辑界面 (2).png" alt="时间编辑" width="180">
</div>

**调课记录** - 记录所有调课历史，支持回滚和查看变更轨迹
**工具界面** - 集成多种实用工具，包括数据导入导出、备份恢复等
**时间编辑** - 精确调整课程时间，支持拖拽和手动输入两种方式

## 🏗️ 技术架构

### 核心技术栈
```
Android Platform
├── Kotlin 2.1.0 - 现代化开发语言
├── Jetpack Compose - 声明式UI框架
├── Material Design 3 - 现代化设计语言
└── minSdk 26, targetSdk 34

Architecture
├── MVVM + Repository Pattern - 清晰的架构分层
├── Domain Layer (UseCase) - 业务逻辑封装
├── Hilt - 依赖注入框架
├── Room - 本地数据库
├── DataStore - 配置数据存储
└── Coroutines + Flow - 异步编程

Network & Parsing
├── OkHttp - HTTP客户端
└── WebView - 教务网页登录与拾光脚本执行

Background Processing
├── WorkManager - 后台任务调度
├── AlarmManager - 精确时间调度
└── Jetpack Glance - 桌面小组件

Media & UI
├── Coil3 - 静态图片加载
├── MaterialKolor - 动态配色
└── Palette - 颜色提取
```

### 项目结构
```
app/src/main/java/com/wind/ggbond/classtime/
├── data/                    # 数据层
│   ├── local/                  # 本地数据
│   │   ├── entity/            # 数据库实体
│   │   ├── dao/               # 数据访问对象
│   │   └── database/          # 数据库配置
│   ├── repository/            # 数据仓库 (12个实现文件)
│   └── datastore/             # DataStore管理
├── domain/                  # 领域层
│   └── usecase/               # 业务用例 (10个)
├── ui/                      # UI层
│   ├── screen/                # 页面 (11个主要模块)
│   │   ├── main/              # 主界面
│   │   ├── course/            # 课程管理
│   │   ├── coursecolor/       # 课程颜色设置
│   │   ├── settings/          # 设置页面
│   │   ├── scheduleimport/    # 课表导入
│   │   ├── reminder/          # 提醒管理
│   │   ├── adjustment/        # 调课管理
│   │   ├── tools/             # 工具页面
│   │   ├── profile/           # 个人资料
│   │   └── welcome/           # 欢迎引导
│   ├── components/            # 可复用组件
│   ├── navigation/            # 导航系统
│   └── theme/                 # 主题样式
├── di/                      # 依赖注入
├── service/                 # 服务与解析器，shiguang/ 管理教务适配
├── widget/                  # 桌面小组件 (23个 Kotlin 文件)
├── worker/                  # WorkManager任务
├── receiver/                # 广播接收器
├── util/                    # 通用工具类
└── initializer/             # 初始化器
```

## 📋 更新日志

### v1.2.2 (2026-04-11)

#### ✨ 新功能

**壁纸显示**
- 当前版本选择壁纸后自动沉浸，统一管理主题、可读性和课程配色
- 可选择应用于整个应用或仅课表，课程卡片保持独立填充色

**课程表显示模式**
- 新增"自适应一屏"与"固定高度滚动"两种显示模式
- ≤12节自动推荐自适应一屏，>12节自动推荐滚动模式

**课程颜色设置**
- 全新课程颜色设置页面，支持三种配色方式：主题色调、随机生成、手动选色

**周网格视图小组件**
- 新增网格布局小组件，类似传统课程表表格形式

#### 🔧 改进

**导入导出功能重构**
- 导出文件保存至公共下载目录
- 支持JSON/ICS/HTML/TXT四种格式
- 新增版本化导出，支持历史版本导入
- 新增智能格式检测

**壁纸系统优化**
- 优化半透明效果开关，支持独立控制
- 统一有课/无课区域透明度
- 底部导航栏支持半透明效果

#### 🐛 修复

- 修复课程表壁纸不显示的问题
- 修复桌面小组件添加功能在Android 12+的权限问题
- 修复节次数设置无法生效的问题
- 修复课程配色开关不生效的问题
- 修复半透明效果开关无效的问题
- 修复底部导航栏纯黑区域问题

<details>
<summary>查看更早版本</summary>

### v1.2.0 (2026-04-03)

#### ✨ 重磅更新

**【个性主题】** 全新自定义背景功能上线，支持静态图片背景，智能提取主色调生成 Material You 动态配色，打造专属课表风格

**【桌面组件】** 小组件全面升级，新增进度条、明日首课预览，支持紧凑列表视图与周视图概览，课表信息一目了然

**【极速创建】** 批量添加课程功能重构，全新表格化布局，分分钟搞定整学期课表

#### ⚡ 性能优化

- 启动速度大幅提升，告别白屏等待
- 设置项修改即时生效，无需重启
- 课表页面信息层级优化，倒计时更醒目
- 优化后台推送服务，降低功耗更省电

</details>

## 快速开始

### 版本与构建

当前 0.x 为预览版本。应用包名是 `com.wind_ggbd.classtime`，可以和原 1.x 应用并存。版本号、Gitee 更新通道与签名配置见[构建与发布说明](docs/release.md)。

在 Windows 上使用统一打包入口：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\package-release.ps1
```

### 环境要求
- **Android Studio** Arctic Fox 或更高版本
- **JDK** 17 或更高版本
- **Android SDK** API 26+ (Android 8.0+)

### 安装步骤

1. **克隆仓库**
   ```bash
   git clone https://github.com/yourusername/course-schedule.git
   cd course-schedule
   ```

2. **使用Android Studio打开**
   - 打开Android Studio
   - 选择 "Open an existing project"
   - 选择项目根目录

3. **同步项目**
   ```bash
   ./gradlew build
   ```

4. **运行应用**
   ```bash
   ./gradlew installDebug
   ```

### 配置说明

#### 签名配置

构建从 `%USERPROFILE%\.classtime\signing\key.properties` 读取签名配置。密钥与恢复材料保存在仓库之外，步骤见[签名与恢复](docs/release.md#签名与恢复)。

#### 学校适配
学校目录来自 [拾光适配仓库](https://github.com/ShiGuangSchedule/shiguang_warehouse)。应用内置 `app/src/main/assets/shiguang/school_index.pb` 与版本信息，并通过 GitCode 镜像或 GitHub 获取目录和适配脚本。`ShiguangUpdateWorker` 每 24 小时在联网条件下检查适配仓库更新，实际执行时间由 Android 调度。

教务入口使用 `ShiguangImportScreen`，网页交互由 `ShiguangWebSession` 和 `bridge.js` 处理，导入结果统一交给 `TimetableTransferStore` 保存。

## 使用指南

### 首次使用
1. **启动应用** - 进入引导流程
2. **选择学校** - 在工具页打开教务导入，从当前适配目录中选择
3. **登录导入** - 通过WebView登录教务系统
4. **课表预览** - 确认导入的课程信息
5. **确认保存** - 新建课表，或导入到当前课表；当前课表已有课程时，教务导入须再次确认覆盖，原课程及其调课、考试和提醒会被替换，无法撤销。可分别选择是否同步学期日期和作息；普通 JSON／扫码导入仍按课程合并。

### 日常使用
- **查看课表** - 主界面查看当前周课程
- **课程管理** - 点击课程卡片编辑详情
- **周次切换** - 左右滑动切换不同周次
- **设置提醒** - 在设置中配置课前提醒时间

### 高级功能
- **教务导入** - 需要获取最新课表时，打开教务入口重新登录并导入
- **数据导出** - 支持导出为多种格式
- **桌面小组件** - 添加小组件到桌面快速查看
- **个性主题** - 设置静态图片背景

## 开发指南

### 添加新学校支持
1. 按拾光适配仓库的格式维护学校目录和 JavaScript 脚本。
2. 在教务入口检查学校选择、网页登录、脚本交互及导入预览。
3. 验证新建、覆盖当前课表及自动同步时的课程、周次、学期日期和作息；覆盖失败必须回滚，普通文件／扫码导入仍保留合并契约。

### 数据库升级验证

数据库 21 版移除旧教务学校缓存和登录／更新日志三张表，保留课程、课表、作息、提醒、调课和考试数据。历史迁移仍用于旧版本升级；启动时取消旧后台任务，备份规则继续排除旧设备上的教务凭据文件。

Room 架构保存在 `app/schemas/`。`LegacyAcademicMigrationTest` 使用 19／20 版架构创建真实数据库，验证升级后六张业务表的全部原有字段、关联关系，以及 20 版拾光元数据。构建与验证命令：

```powershell
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
```
仪器测试在当前开发窗口单台串行运行。开始前确认设备未被占用；测试完成后关闭本窗口启动的模拟器并释放设备。

### 默认主题配色

默认浅色主题采用米白背景、浅暖灰容器和深棕文字。驼色用于品牌点缀，主要操作可以使用浅燕麦色承托。

| 用途 | Material 角色 | 默认浅色 |
| --- | --- | --- |
| 页面背景 | `background` | `#FFFBF5` |
| 普通分组、表单和搜索框 | `surfaceContainerLow` | `#F7F2EB` |
| 教务导入等重点入口 | `secondaryContainer` / `onSecondaryContainer` | `#EEE0D0` / `#3E2723` |
| 正文 | `onSurface` | `#3E2723` |
| 品牌点缀 | `primary` | `#D4A574` |
| 浅色底栏选中小字 | 导航选中前景 | `#8B5E36` |

- 组件从 `MaterialTheme.colorScheme` 取色。基础色值见 `ui/theme/Color.kt`，角色映射见 `ui/theme/Theme.kt`。静态浅色和深色主题均应显式设置 `surfaceContainer*`，避免 Material 3 默认淡紫色混入暖色容器。
- 普通文字与底色至少达到 4.5:1。驼色 `#D4A574` 在底栏 `#FFF9F0` 上仅有 2.13:1，深驼棕 `#8B5E36` 在同一背景上可达 5.35:1。壁纸动态主题使用自己的成对颜色角色。
- 工具页的普通操作用同一容器色分组。选校页的学校条目直接排在页面背景上，用搜索框、字母分组和 A–Z 跳转区分层级。

用 [Material Theme Builder](https://material-foundation.github.io/material-theme-builder/) 从 `#D4A574` 生成浅色和深色参考方案，或打开 [时课配色预览](https://www.realtimecolors.com/?colors=3e2723-fffbf5-d4a574-f7f2eb-eee0d0&fonts=Inter-Inter) 对照上述色值。文字对比度按 [WCAG 2.2](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) 检查。

### 添加新功能
1. 在 `data/local/entity/` 中定义数据模型
2. 创建对应的 DAO 和 Repository
3. 在 `domain/usecase/` 中封装业务逻辑
4. 在 `ui/screen/` 中实现界面
5. 在 `di/` 中配置依赖注入

## 项目统计

### 代码规模
- **Kotlin 源码与测试**: 覆盖 Android 主代码、JVM 单元测试与仪器测试
- **数据库实体**: 6 个
- **数据仓库实现文件**: 12 个
- **桌面小组件**: 23 个 Kotlin 文件
- **教务后台任务**: 更新拾光适配目录
- **业务用例**: 10 个

### 功能完成度
- 独家功能 (100%)
  - 智能课程冲突检测
  - 多教室智能管理
  - 快速手动导入
  - 桌面小组件
- 基础架构 (100%)
- 课表导入 (100%)
- 课程管理 (100%)
- 智能提醒 (100%)
- 数据导出 (100%)
- 个性主题 (100%)

## 贡献指南

我们欢迎所有形式的贡献！

### 贡献方式
- **报告Bug** - 在Issues中提交详细的问题描述
- **功能建议** - 提出新功能的想法和需求
- **代码贡献** - Fork项目并提交Pull Request
- **学校适配** - 帮助适配更多学校的教务系统

### 开发流程
1. Fork 项目到你的GitHub账户
2. 创建功能分支: `git checkout -b feature/amazing-feature`
3. 提交更改: `git commit -m 'Add amazing feature'`
4. 推送分支: `git push origin feature/amazing-feature`
5. 提交Pull Request

### 代码规范
- 遵循 [Kotlin编码规范](https://kotlinlang.org/docs/coding-conventions.html)
- 使用有意义的变量和函数命名
- 添加必要的注释和文档
- 确保代码通过现有测试

## 📄 许可证

本项目采用 MIT 许可证 - 查看 [LICENSE](LICENSE) 文件了解详情。

## 🙏 致谢

感谢以下开源项目：
- [Jetpack Compose](https://developer.android.com/jetpack/compose) - 现代化UI框架
- [Room](https://developer.android.com/training/data-storage/room) - 数据库持久化
- [Hilt](https://dagger.dev/hilt/) - 依赖注入框架
- [OkHttp](https://square.github.io/okhttp/) - HTTP客户端
- [Coil3](https://coil-kt.github.io/coil/) - 图片加载框架
- [MaterialKolor](https://github.com/jordond/materialkolor) - 动态配色库

---

<div align="center">

**如果这个项目对你有帮助，请给个 Star 支持一下！**

</div>
