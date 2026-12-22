# 第二轮全量排查 · 合并去重结论

> 范围：`codex/vnext` 工作区（未提交改动）。10 个新智能体分维度只读排查，其中 6 个回传有效报告（导入导出、数据层、拾光、安全、生命周期、构建卫生），提醒/领域/Compose/小组件 4 个先失败后由主控独立读码补齐并逐条复核。
> 状态：**只读审计，未修改任何源码，未执行 Git 操作，未占用模拟器。**
> 复核方式：每条均在源码中重新定位确认；标注「已复核」的为本次实际读到对应代码。

---

## P0 · 会丢数据 / 用户直接可见的错误

| # | 位置 | 问题 | 影响 | 最小修复 |
|---|---|---|---|---|
| 1 | `domain/transfer/TimetableTransferStore.kt:325-328`（`courseKey`） | 合并导入的唯一键包含 `weeks`、`customStart/End`、`classroom` | 教务同步或重复导入时，只要周次/时间/教室变化就生成新行、旧行不删 → 课表出现重复课程、提醒重复 | 匹配键去掉 `weeks`，只按「名称+星期+开始节次+节数」归并并覆盖 weeks |
| 2 | `domain/transfer/TimetableJson.kt:85-86` | 解码调课时 `require(from in weeks) { "调课的原周次没有这门课" }`，任何一条不满足即整包抛异常 | 只要有一条调课原周次被从课程周次里删掉，该课表 JSON/二维码**再也无法导入** | 降级为警告并丢弃该条调课，或在导出端过滤 |
| 3 | `service/helper/ExportFormatter.kt:61-76` | ICS 导出只用 `ClassTime` + `course.weeks`，忽略 `customStartTime/customEndTime` 与 `schedule.datedTimeSlotsJson`；找不到作息时整门课被静默跳过 | 自定义时间课程导出到外部日历时间错位；缺作息课程直接消失且无提示 | 时间取 `TimetableTimes.start/end`（含 datedTimeSlots），跳过时回传计数提示 |
| 4 | `ui/screen/settings/SettingsViewModel.kt:180-199` | 「清除所有数据」只删 schedules + DataStore + app_settings；`class_times` 无外键不被删，拾光会话/自动同步/WebView Cookie 均未清 | 旧作息残留（`default` 已存在导致不再生成默认值）；加密教务账号仍留盘并继续自动登录 | 追加清空 `class_times`、`ShiguangSessionStore.clear()`、`scheduler.cancelAll()`、`CookieManager.removeAllCookies()` |
| 5 | `data/local/dao/ScheduleDao.kt:29-34` + `BatchCourseCreateViewModel.kt:205-212` | `isCurrent` 仅普通索引，无唯一约束；「插入 isCurrent=true」与「switchCurrentSchedule」是两条独立语句、未包事务 | 中断/并发后可能出现多行 `isCurrent=1`，读到的「当前课表」取决于任意行 | 加部分唯一索引 `WHERE isCurrent=1`，并把插入/切换封装进 `@Transaction` |
| 6 | `service/UnifiedReminderScheduler.kt:57` | 重排只 `deleteRemindersBySchedule(current.id)` | 切换课表后旧课表 reminder 行永久残留，「提醒管理」列表与统计虚高 | 改为删除「不属于当前课表」的行，或 `deleteAllReminders()` 后按当前课表重建 |
| 7 | `service/helper/ExportFormatter.kt:83-95` | ICS 的 SUMMARY/LOCATION 未做 RFC5545 转义（`,` `;` `\`），无 75 字节折行 | 课程名/教室含逗号分号时外部日历字段错位或截断 | 增加 `escapeText()` + 折行 |
| 8 | `service/helper/ExportFormatter.kt:220-300` | HTML 导出把课程名/教师/教室直接拼进标签，无 HTML 转义 | 恶意课程名（来自分享二维码/剪贴板）可在导出的 HTML 中注入 `<script>` | 统一 `htmlEncode` |

## P1 · 功能不正确 / 明显性能与耗电

| # | 位置 | 问题 | 影响 | 最小修复 |
|---|---|---|---|---|
| 9 | `widget/WidgetRefreshHelper.kt:43-47` + `res/xml/next_class_widget_info.xml:18` | `startPeriodicRefresh` 只 cancel 一个从未 enqueue 的 `PERIODIC` 任务；next_class 的 `updatePeriodMillis=0` | 倒计时组件无任何周期兜底，边界闹钟一旦被 Doze/厂商清掉就永久停在旧值 | 真正 enqueue ≥15 分钟 `PeriodicWorkRequest`，或设 `updatePeriodMillis=900000` |
| 10 | `widget/WidgetRefreshHelper.kt:170-176` | Worker 任何异常都 `Result.retry()`，无次数上限；`refreshLocked:85` 会把单组件失败重新抛出 | 某组件持续失败时无限重试，长期耗电刷日志 | 按 `runAttemptCount` 限制（≥3 → failure），并设 `BackoffPolicy` |
| 11 | `widget/WidgetRefreshHelper.kt:67-71` | 下节课组件的 compose 循环不在 try/catch 内（其他 provider 有保护） | 一次异常直接跳出 `refreshLocked`，跳过第 84 行 `scheduleNextChange`，时钟永久冻结 | 每个 id 包 try/catch，或把 `scheduleNextChange` 提前 |
| 12 | `widget/WidgetRefreshHelper.kt:38` | `refreshAllWidgets` 用 `ExistingWorkPolicy.REPLACE`，而 `notifyDataChanged` 在每次数据变更都调用 | 连续变更会反复取消正在执行的刷新，刷新被饿死 | 改 `APPEND_OR_REPLACE` 或在调用点防抖 |
| 13 | `AndroidManifest.xml:144-248` + `widget/BaseWidgetReceiver.kt:14-23` | 7 个小组件 receiver `exported=true` 且 intent-filter 含自定义 `ACTION_REFRESH_*`，`BaseWidgetReceiver` 对任意来源直接查库刷新 | 任意第三方应用可反复触发 DB 读取与组件重建（耗电） | 从 intent-filter 移除自定义 action，或加 signature 级权限 |
| 14 | `receiver/BootReceiver.kt:19-31` | `exported=true` 且忽略 action，任意广播即全量重排提醒；`goAsync` 无超时、`catch(Exception)` 吞 `CancellationException` | 第三方可触发重排；开机超时可能被系统回收导致提醒未排 | 改 `exported=false`；`withTimeout` 包裹；放行 `CancellationException` |
| 15 | `ui/screen/profile/ProfileScreen.kt:37` | 注入了 `ui.viewmodel.MainViewModel` 但从未使用；默认参数在组合时即求值 | 进入「我的」新建第二个实例 → 重复 `initializeDefaultData`、全量刷新小组件、常驻提醒重排收集器 | 删除该未使用参数 |
| 16 | `ui/viewmodel/MainViewModel.kt:82-84` + `service/TimetableChangeObserver.kt:42-51` | 两处都对课表变化调 `rescheduleAllReminders()` | 每次改课表做两轮全学期重排（DB 事务 + 闹钟） | 删除 MainViewModel 中的收集器，统一由 Observer 负责 |
| 17 | `MainActivity.kt:63,97-105` + `AndroidManifest.xml:63-67` | `initState` 是普通字段，Activity 无 `configChanges` | 旋转/深色切换/分屏重建 → 重新闪屏 + 重复初始化 + 重复申请通知权限 | 状态移到 ViewModel 或按 `savedInstanceState` 跳过 |
| 18 | `initializer/AppInitializer.kt:38-42` + `MainActivity.kt:146-151` | `catch (e: Exception)` 会吞掉 `CancellationException` | Activity 销毁后初始化不真正取消，仍向已销毁界面写状态 | catch 前先 `catch (e: CancellationException) { throw e }` |
| 19 | `domain/usecase/CourseUseCase.kt:57-78` + `ui/screen/main/MainViewModel.kt:140-150` | `preloadAdjacentWeeks` 写入的缓存只有 `getCoursesForWeek` 读，而后者生产环境无调用方；`_courses.first { it.isNotEmpty() }` 对空课表用户永久挂起 | 启动期白做过滤计算；空课表用户协程常驻等待 | 删除预加载与缓存，或让周视图真正读取 |
| 20 | `service/helper/ImportParser.kt:47,73` | `RRULE` 只读入 `IcsEventData` 后无任何引用，`EXDATE` 完全未解析 | 「单条 VEVENT + RRULE:FREQ=WEEKLY;COUNT=16」导入后只剩 1 周 | 展开 RRULE(INTERVAL/COUNT/UNTIL/BYDAY) 与 EXDATE 再换算周次 |
| 21 | `service/ImportService.kt:32-74` + `di/ServiceModule.kt` | 整条 ICS 导入 / 版本迁移管线未绑定 Hilt，全仓仅测试引用；UI 只有 JSON/二维码导入，工具页只有 ICS 导出 | 用户拿到 .ics 或旧版导出 JSON 无任何入口导入；`VersionMigrator` 真机从不执行 | 在 ServiceModule 暴露并接入导入入口，或删除死代码 |
| 22 | `ui/screen/settings/ClassTimeConfigViewModel.kt:468-474` | `regenerateClassTimes` 先 `deleteAllByConfig` 再 `insertAll`，无 `@Transaction`，异常被 catch 吞掉 | 插入失败即把该 configName 作息清空，界面空白/提醒错乱且无提示 | 在 DAO 增加 `@Transaction replaceConfig(configName, list)` |
| 23 | `ui/screen/reminder/ReminderSettingsViewModel.kt:255-266` | 改默认提醒分钟时逐门课 `updateCourse` | N 门课 = N 次 UPDATE + N 次 `updatedAt` 写入 + N 次小组件刷新 | CourseDao 增加一条按 scheduleId 批量 UPDATE |
| 24 | `domain/usecase/AdjustmentUseCase.kt:125-148` | 冲突校验与写入不在同一事务，两个拖拽入口可并发通过校验 | 同一时间格出现两条调课 | `withTransaction` 包裹「读 → 校验 → 写」 |
| 25 | `service/shiguang/ShiguangWebSession.kt:64-71,117-180` | WebMessagePort 回调在主线程对最长 2MB 字符串做 `JsonParser.parseString` 并映射最多 4000 门课 | 读课表时掉帧/ANR | 回调只拷贝字符串，切 `Dispatchers.Default` 解析，回主线程 `respond` |
| 26 | `ui/screen/scheduleimport/ShiguangImportViewModel.kt:112-161` | `save()` 的 `store.save` + `sessions.save` 未取 `ShiguangAutoSyncRunCoordinator.mutex` | 周期同步抓取期间重新导入会被 Worker 用旧 binding 覆盖 | 包进同一 mutex，或 Worker 落库前校验 revision |
| 27 | `service/shiguang/ShiguangAutoSyncScheduler.kt:27-29` | 关闭自动同步时只 cancel `PERIODIC`，不 cancel 已排队的 `MANUAL`；Worker 的 manualRun 分支绕过 enabled 检查 | 用户已关闭自动同步，后台仍执行一次完整 WebView 登录抓取 | 关闭时调 `cancelAll()` |
| 28 | `worker/ShiguangAutoSyncWorker.kt:79-83` | 「绑定的课表已不存在」等永久错误被通用 catch 当瞬时错误，只 `Result.retry()` | 每周期都完整抓取一遍再失败，界面不提示重新导入 | 归入 `ShiguangNeedsUserActionException` 处理 |
| 29 | `service/shiguang/ShiguangPageNavigator.kt:112-128` + `res/xml/network_security_config.xml:10` | 自动登录只校验 scheme/host/port 一致，不要求 HTTPS；全局允许明文 | 学校登录页为 http 时账号密码明文提交 | `submitLogin` 强制 https；`base-config` 改 false，按域名放开 |
| 30 | `service/shiguang/ShiguangWarehouse.kt:132-166` | 适配脚本/索引下载后只校验 HTTPS 与 40 位 revision，无签名或哈希，随即注入已登录页面执行 | 镜像或仓库被攻破即可下发恶意脚本读取/外传 Cookie | 内置公钥验签或固定 sha256 |
| 31 | `AndroidManifest.xml:46-48` + `res/xml/data_extraction_rules.xml` | `allowBackup=true` 且 include database/file/sharedpref，未写 device-transfer | 课表库（教师/教室/学期/调课）随云备份或换机迁移离开设备，与免责声明不符 | 敏感域改 exclude 或 `allowBackup=false` |
| 32 | `res/xml/file_paths.xml:4-12` | FileProvider 暴露 `files/`、`cache/` 根目录（`path="."`）与整个 `Download/classTimeOutput/` | 范围远超分享单个导出文件所需 | 收敛为具体子路径 |

## P2 · 质量 / 死代码 / 构建卫生

| # | 位置 | 问题 | 最小修复 |
|---|---|---|---|
| 33 | `app/src/main/java/.../scheduleimport/BatchCourseCreateScreen.kt_line433` | **已被 git 跟踪的垃圾文件**（1108 字节代码片段，非 .kt 后缀） | `git rm` |
| 34 | `app/src/main/java/.../util/parser/`（TextCourseParser.kt、WeekParser.kt） | 整个包无任何 import，且与 `util/` 下在用版本逻辑已分叉（缺单双周归一化修复） | 删除整个目录 |
| 35 | `app/build.gradle.kts:48-52,80` | release 无条件绑定 `signingConfig`，但仓库无 `key.properties` | 仅在文件存在时绑定；README 签名说明与实际键名不符（写成 `local.properties`） |
| 36 | `app/build.gradle.kts:84-87` | `lint { abortOnError=false; checkReleaseBuilds=false }` | 至少恢复 `checkReleaseBuilds=true` |
| 37 | `app/build.gradle.kts:194,197` | `androidx.webkit:webkit`、`androidx.glance:glance-material3` 全仓无使用 | 删除依赖 |
| 38 | `README.md:9,13,183` / `version.json:1` / `CHANGELOG.md:3` | 文档版本 v1.2.2 / v1.2.3，实际 `versionName=0.1.0.261213` | 统一版本口径 |
| 39 | `AndroidManifest.xml:106-111` + `CourseDetailViewModel.kt:608` | `BackgroundTestReceiver` 在 main manifest，仅 DEBUG 按钮触发，类还塞在 ViewModel 文件里 | 移到 `src/debug` 或删除 |
| 40 | `ui/screen/main/components/WeekViewContainer.kt:62-63` | `allCourses` / `adjustments` 参数在函数体内完全未使用 | 删除参数及调用点实参 |
| 41 | `ui/screen/main/components/ExamBanner.kt:41-44` + `WeekViewContainer.kt:178` | Banner 过滤 `currentWeek || currentWeek+1`，但调用方只传当前周考试 → 「下周」分支永不命中 | 调用方传入当前周 + 下周考试，或去掉过滤 |
| 42 | `ui/screen/main/components/grid/WeekDayHeader.kt:33`、`EmptyCell.kt:49` | `LocalDate.now()` 直接在组合中读取 | 提升到调用方或 `remember` + 跨日刷新 |
| 43 | `ui/theme/WallpaperAppearance.kt:18` | `LocalCourseColors` 用 `staticCompositionLocalOf`，但其值随课程编辑变化 | 改 `compositionLocalOf`（按读取点失效） |
| 44 | `data/local/entity/Exam.kt:24` + `ExamDao.kt:40-67` | 仅有 courseId 索引，查询按 weekNumber 过滤/排序 | 增加 `Index("weekNumber")` |
| 45 | `domain/usecase/ReminderUseCase.kt:43-160` | `calculateReminderTime` / `calculateAdjustedReminderTime` / `calculateNextCourseReminderInfo` / `calculateClassEndReminderTime` / `findNextCourse` / `isReminderExpired` 等约 150 行生产环境零调用（已被 `CourseReminderTimeline` 取代） | 删除，仅保留 stats/filter/group/toggle |
| 46 | `ui/screen/reminder/ReminderSettingsViewModel.kt:331-469` 与 `ui/screen/settings/SettingsViewModel.kt:350-395` | 两套「测试提醒」实现重复；前者 `testCourseEndReminder` 固定回「功能正在开发中」，后者已能真正测试下课提醒 | 合并到一处，删除开发中占位 |
| 47 | `ui/screen/main/MainViewModel.kt:21` 与 `ui/screen/main/MainViewModel.kt:40`（两个同名类） | `ui.viewmodel.MainViewModel` 与 `ui.screen.main.MainViewModel` 职责割裂、同名易误注入（已发生一次） | 重命名职责分离（如 `AppStartupViewModel` / `TimetableViewModel`） |
| 48 | `widget/DayWidgetSettingsActivity.kt:36-39` | `exported=true`（APPWIDGET_CONFIGURE 需要），未校验调用方与 widget 归属 | `onCreate` 校验 `getAppWidgetInfo(id)?.provider` 属于本应用 |
| 49 | `widget/WidgetRefreshHelper.kt:53-58` | `stopNextClock` 用 `edit().clear()` 清空整个 `widget_clock` | 只 remove 已知键 |
| 50 | `widget/WidgetRefreshHelper.kt:130-133` | `scheduleNextChange` 在组件渲染后又单独查一次数据库 | `refreshLocked` 开头查一次并传递 |
| 51 | `service/shiguang/ShiguangImportViewModel.kt`（`unbind` 文案） | 解除绑定后 WebView 登录态仍保留（界面自述） | 解除时 `CookieManager.removeAllCookies()` |

## 已排除的误报（复核后不成立）

- `ExportFormatter.kt:79` 的 UID 行：实际为 `UID:${course.id}-$weekNumber@courseschedule.app`，每周唯一，合法。
- `WidgetProgressImage` 位图未 recycle：交给 RemoteViews/GC，每分钟约 56KB 且被替换，未构成泄漏。
- `ImportParser` 的 DESCRIPTION 中 `\n`：ICS 规范即要求转义换行，写法正确。
- `getReminderStats` 的统计口径：与 `IAlarmScheduler.ReminderStats` 语义一致，非缺陷。

## 未覆盖

真机/模拟器行为、Google/Outlook 等外部日历实测、Room 1→21 全量迁移链、二维码摄像头识别率、R8 产物验证、依赖 CVE。按 AGENTS.md，设备相关验证需提交协调窗口。
