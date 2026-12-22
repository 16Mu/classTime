# v1.2.3 旧版 JSON 迁移实施说明

## 适用范围

本说明针对 APK com.wind.ggbond.classtime 的单课表 JSON：根对象中的 format 必须是 CourseScheduleExport，exportVersion 是字符串 3.0。一个文件只表示一个课表；多课表输入是多个文件。meta.appVersion 固定为 1.2.1，它既不是 APK 的 versionName，也不能用于选择 JSON schema。

短键到业务字段的完整表、静态反编译证据和边界说明见 [LEGACY_JSON_FORMAT.md](LEGACY_JSON_FORMAT.md)。当前 checkout 的 Room 实体可参考 app/src/main/java/com/wind/ggbond/classtime/data/local/entity/{Schedule,Course,ClassTime}.kt；该仓库与 APK 内嵌 revision 不同，旧格式事实以 DEX 为准。

## 导入流程

1. 以 UTF-8 读取并保留原始文件，要求根节点是 object。拒绝把数组、多课表 envelope 或其他格式当作 v3.0 单课表文件。
2. 检查 meta.format == "CourseScheduleExport"、meta.exportVersion == "3.0"。将 meta.appVersion 和 meta.exportTime 作为来源信息，不用它们推断实体版本或时区。
3. 校验必有字段和 JSON 类型。正常导出没有为缺键定义回填值；不能把缺失的课程字段静默补成空串、0 或 false。遇到缺字段、错误类型、无法解析的日期/时间或结构错误时，报告具体 JSON 路径并停止该文件导入。dayOfWeek、节次号、节次数和周次应符合业务范围；若数值本身可解析但超出范围，保留原值并标记数据告警，不截断、不取模、不丢弃。
4. 如果实现 checksum 校验，按 LEGACY_JSON_FORMAT.md 的规则把 meta.checksum 临时置为空字符串，按旧 DTO 字段顺序和 Gson pretty-print 规则序列化后对 UTF-8 字节计算 SHA-256。校验失败要作为完整性警告展示；checksum 不是签名，不能证明文件来自官方 APK。导入后不把旧 checksum 当成目标数据库 checksum。
5. 先在内存中构建该批文件的节次配置映射并检查同名冲突，再在数据库事务中创建配置、课表和课程。任何写入失败都回滚该批，避免产生只有课表或只有部分课程的结果。
6. 完成后重算课程数、学分总和和按星期计数；以课程行和节次行作为内容来源，导出的 statistics 仅用于交叉检查，不用它补造缺失课程。

## 字段映射

### 课表

| 旧 JSON 路径 | 新实体 / 处理 | 规则 |
|---|---|---|
| $.b.a name | Schedule.name | 原样保留 |
| $.b.b schoolName | Schedule.schoolName | 原样保留，允许空字符串 |
| $.b.c startDate | Schedule.startDate | 按 ISO yyyy-MM-dd 解析为本地 LocalDate，不附时区 |
| $.b.d endDate | Schedule.endDate | 同上 |
| $.b.e totalWeeks | Schedule.totalWeeks | JSON 整数，原值保留 |
| $.b.f classTimeConfigName | Schedule.classTimeConfigName | 按下文的配置关联规则映射；发生冲突时可生成目标库唯一名称 |
| 无 | Schedule.id | 新库生成；JSON 中没有旧 ID |
| 无 | Schedule.isCurrent | 旧 JSON 未导出。保留目标库当前课表；若目标库尚无当前课表，可将本次选择的第一个文件设为当前，其余设为非当前 |
| 无 | Schedule.createdAt、updatedAt、datedTimeSlotsJson | 时间戳使用目标库的迁移时刻；datedTimeSlotsJson 保持 null/目标默认值。不要把 exportTime 冒充记录更新时间 |

### 课程

对 $.e[] 中每个对象插入一条新 Course。旧数据没有课程主键或课表外键；导入时生成新 Course.id，并将 Course.scheduleId 设为本文件新建的 Schedule.id。

| 旧 JSON 字段 | 新实体 / 处理 | 规则 |
|---|---|---|
| a courseName | Course.courseName | 原样保留 |
| b courseCode | Course.courseCode | 原样保留，包括空字符串 |
| c teacher | Course.teacher | 原样保留 |
| d classroom | Course.classroom | 原样保留 |
| e dayOfWeek | Course.dayOfWeek | JSON 整数 1–7；1=周一，7=周日 |
| f dayName | 导入校验信息 | 是展示文本，不是当前 Course 实体字段。用 dayOfWeek 生成显示名并比对；不一致时告警并保留原始文件，不能用 dayName 覆盖数字星期 |
| g startSection | Course.startSection | JSON 整数，从 1 起 |
| h sectionCount | Course.sectionCount | JSON 整数，表示连续节次数 |
| i weeks | Course.weeks | 保留整数列表的原顺序、重复项和空列表；不得把单双周或离散周压成范围 |
| j weekExpression | Course.weekExpression | 原样保留为显示文本，不用于重算 weeks |
| k credit | Course.credit | JSON number，导入目标 Float；不转为整数。缺字段不能按 0 学分补齐 |
| l color | Course.color | 原样保留字符串，不转换为有符号 Android 整数或枚举 |
| m note | Course.note | 原样保留，包括空字符串、换行和特殊字符 |
| n reminderEnabled | Course.reminderEnabled | JSON boolean，不能按数字或字符串解析 |
| o reminderMinutes | Course.reminderMinutes | JSON 整数，原值保留 |
| 无 | Course.id | 新库生成；禁止复用别的文件、课程名或数组下标构造旧 ID |
| 无 | Course.createdAt、updatedAt | 用目标库迁移时刻或实体默认值；旧文件没有这些时间 |
| 无 | Course.courseType、customStartTime、customEndTime、creditProvided、importedColor | 旧 JSON 未包含，保持 null/目标实体默认值。不得从课程名、颜色或学分猜测 |

### 节次时间

$.c[] 中每行映射到目标 ClassTime：a → sectionNumber，b → startTime，c → endTime，d → configName。时间按无时区 LocalTime 解析，可为 HH:mm、带秒或带小数秒。新建 ClassTime.id；不存在旧节次 ID。关联键是 (configName, sectionNumber)，不是 Schedule 外键。

同一目标配置内相同 sectionNumber 不可写入两种时间。输入自身出现重复且内容冲突的复合键时，停止该批导入并报告路径，不能静默覆盖。

## 配置共享、名称冲突与 APK 导出缺陷

配置映射以 classTimeConfigName 字符串为准。多个文件里同名配置且全部节次号、开始时间、结束时间相同，可以导入为同一个目标配置；这样保留旧库可能存在的共享配置关系。不要因课表名相同而合并课表，也不要把相同课程行去重。

为每个文件按原配置名分组，并为每组建立独立映射。只有源名称和整组节次内容都相同才跨文件共用同一个目标配置。同名但时间内容不同的配置必须使用不同目标名；仅把该文件中确实引用相应配置组的课表指向该目标名。文件中存在但未被其课表引用的配置行仍可作为独立配置保存，导入记录需保留源名称与目标名称，不能自动挂到课表上。若目标库已有同名配置，只有内容完全相同才复用；内容不同则使用新的目标名，不覆盖现有配置或其他课表正在使用的节次。

每个文件都必须单独核对：schedule.classTimeConfigName 是否与该文件中某个 classTimes[].configName 相等。APK 的 J4.f0.f 在非默认配置课表上仍通过 com.wind.ggbond.classtime.data.repository.e.u 查询 default。因此可能出现课表引用 evening-v2，而文件只包含 default 节次的情况。对此：

- 按文件中真实的 configName 保存节次行，不要把 default 行复制/改名成 evening-v2；那会把错误钟点伪装为自定义作息。
- 若文件内没有与课表引用名相符的节次组，为该课表创建一个独立的空目标配置名，例如 legacy-missing:evening-v2:1；生成时确保名称在目标数据库和本批次中唯一，并记录源名称映射。这样不会误连到目标数据库或本批其他文件中同名但无关的配置；课表状态标记为“作息时间未随旧导出提供”。
- 课程、周次、课表日期等其余数据仍可导入。要补全准确作息，需要旧数据库、另一份含该配置的可信导出或用户提供的时间表。

如果 classTimes 为空或缺少课程所需的节次号，也不得按默认作息补造时间。只要 JSON 结构和必有字段有效，就导入课表及课程，并将缺少的节次配置标记为待补全；目标应用必须清楚提示该状态。

## ID 与多文件规则

- Schedule.id、Course.id、ClassTime.id 均不在 JSON 中；所有行都获得新库 ID。
- 课程 scheduleId 不在 JSON 中。由文件根课表的范围重建外键：先插入 Schedule，取得新 ID，再将本文件 courses[] 全部写入并引用它。
- Schedule.classTimeConfigName 到 ClassTime.configName 是字符串关联；没有节次配置 ID 可以复用或映射。
- 多课表不是一个文件里的多个对象，而是多个独立文件。每个文件创建一条课表；不同文件即使名称、课程字段完全相同也默认分开，避免误合并合法重复数据。
- 格式没有跨文件 ID 或稳定实体键。不能从课表名、课程代码、数组顺序或 checksum 推出实体身份。若产品要阻止用户重复选择同一个文件，可在目标应用的导入历史中记录源文件导入记录；这只是重复文件保护，不是旧实体 ID。

## 不进入目标业务表的数据与不可恢复项

| 旧数据 / 目标字段 | 迁移处理 |
|---|---|
| meta 的导出时间、应用名、应用版本、格式版本、格式名、checksum | 作为来源/诊断信息保留；不写入 Schedule/Course/ClassTime。checksum 在导入变换后失效，不能带作目标摘要 |
| statistics | 导入后从 courses[] 重算并比较；不作为课程记录来源 |
| dayName | 从 dayOfWeek 派生；不进入当前 Course 表 |
| 旧 Schedule/Course/ClassTime ID、创建/更新时间、isCurrent | JSON 不含这些值，无法还原；按前述新库规则生成或设置 |
| Exam、独立 Reminder、CourseAdjustment、SchoolEntity、AutoUpdateLog | 旧 JSON 导出器未查询/未序列化，不能靠该文件恢复 |
| 学校教务/登录配置、偏好设置、日期覆盖 datedTimeSlotsJson、课程自定义起止时刻等新模型字段 | 旧 JSON 没有对应值；保持目标默认值或 null，不猜测 |
| 非默认节次配置实际时刻（当 APK 导出成 default） | 文件中缺失；需旧数据库或其他可信来源 |

若产品要求可追溯地保留导出中的冗余字段和来源信息，应把原始 JSON 或经验证的导入记录放入独立迁移档案；不应塞入 Course 业务字段或伪造数据库 ID。

## 导入后验收

对每个文件记录并检查：

1. 恰好创建一个 Schedule；成功写入的 Course 行数等于 $.e.length，每条 scheduleId 都指向该 Schedule。
2. 节次数按 (configName, sectionNumber) 计数；没有无提示覆盖。Schedule 引用的配置不存在时，结果标记为待补作息。
3. statistics.totalCourses 与 courses.length 比较；totalCredits 与 credit 求和比较；coursesByDay 与有效 dayOfWeek 重新计数比较。差异报告为源文件不一致，不改写课程值来迎合统计值。
4. 对课程原样核对 weeks、weekExpression、提醒字段、颜色和文本特殊字符。将 dayName 作为校验项而非存储真相。
5. 保留导入前的源 JSON，以便审计和恢复；失败时整批数据库事务回滚。

