# 时课旧正式版 JSON 导出格式（v1.2.3 APK）

## 结论与适用范围

本文以用户指定的 app-release.apk 实际 DEX、manifest 和 APK 元数据为事实来源。APK 已下载到本机分析缓存，文件长度为 **6,935,847 字节**，与用户给出的附件大小一致。没有拿版本名推测 JSON 格式。

这是 **APK 静态反编译规格**。当前没有旧应用生成的真实导出文件可供对照；fixtures/ 中所有 JSON 均为人工构造，不得当作用户真实导出样本。导出调用链、字段名、字段来源、时间格式、摘要生成和节次配置查询均由 APK 字节码确认。文件中实际生成的属性顺序及设备上的完整落盘结果没有真实样本作运行时对照。

| 项目 | APK 实际值 |
|---|---|
| applicationId | com.wind.ggbond.classtime |
| versionName | v1.2.3-[GGBond]-[Wind]-[Release] |
| versionCode | 39 |
| minSdk / targetSdk | 26 / 34 |
| APK 内嵌源码 revision | 4f00d55247e29764235b2892dea7d9e1bed24584 |
| JSON meta.appVersion | 固定写入 1.2.1，**不是** manifest 的 versionName |
| JSON meta.exportVersion | 3.0，这是数据格式版本 |
| JSON meta.format | CourseScheduleExport，这是格式标识 |

仓库本地 v1.2.3 tag 指向 a0f150ba8e15344330882ec022a018d2518e9194，与 APK 内嵌 revision 不同；该 tag 只用来辅助理解模型，不能代替 APK。Release 日期和附件更新时间沿用任务说明中的信息，没有据此推定格式。

## 导出模式与调用链

APK 的导出枚举 K4.c 只有 JSON、ICS、CSV、TXT、HTML 五种格式。JSON 只有一个导出分支：**一次导出一个课表**。JSON 根节点不是数组，也没有“所有课表”或多课表 envelope。

静态调用链如下：

1. APK UI 协程 Y4.J2.invokeSuspend、Y4.O2.invokeSuspend 取得当前课表 ID，并把 ID 与所选 K4.c 格式传给 J4.f0.d(scheduleId, format, ...)。
2. J4.f0.d 按格式分派；JSON 分支进入 J4.f0.f(scheduleId, ...)。
3. J4.f0.f 通过 ScheduleDao.getScheduleById 读取一个课表，通过 CourseDao.getAllCoursesBySchedule(scheduleId) 读取该课表的课程，构造 LL4.c 导出根对象，再调用 Gson 序列化、写入摘要并保存 .json 文件。
4. 文件名形如 课程表_yyyyMMdd_HHmmss.json；日期使用本机 LocalDateTime.now()，文件内容以 UTF-8 写入。

因此，“多课表”只能是分别对不同课表重复导出，得到多个独立文件；APK 没有一个 JSON 文件承载多个课表的模式。其他四种导出格式不是 JSON 模式。

## 根节点与短键来源

根节点是 JSON object。APK 的导出 DTO 在 R8 混淆后字段名变为 a、b……；J4.f0 创建 Gson 时只调用 setPrettyPrinting() 与 setDateFormat("yyyy-MM-dd HH:mm:ss")，没有设置字段命名策略。导出 DTO 字段没有 @SerializedName 注解，Gson 因而直接把混淆后的字段名作为 JSON 键。

APK DEX 的根 DTO LL4.c 字段为 a:LL4.f、b:LL4.p、c:List、d:LL4.q、e:List。这些类型的 toString() 保留了 ExportDataModel、ExportMeta、ScheduleExportItem、StatisticsExportItem 等原业务名称，可用于还原短键含义。

| JSON 路径 | DEX 字段 | 业务含义 | 正常导出 |
|---|---|---|---|
| $ | LL4.c | 一个课表的 JSON 根对象 | object |
| $.a | LL4.c.a | meta | object，非 null |
| $.b | LL4.c.b | schedule | object，非 null |
| $.c | LL4.c.c | classTimes | array，可为空 |
| $.d | LL4.c.d | statistics | object，非 null |
| $.e | LL4.c.e | courses | array，可为空 |

根 DTO 的 schedule 与 statistics 字段在 DTO 层可为空，但 APK 的 JSON 导出方法始终为两者构造非 null 对象。该 Gson builder 没有启用 serializeNulls()；遇到 null 引用时 Gson 默认会省略该键。正常导出的 v3.0 文件中，上表五个根键都写出；课程和节次配置没有记录时写 []，不是 null。

## 完整字段表

“必有”指 APK 此导出路径生成的正常文件。所有字段均直接从 DTO 或数据库行写出；**JSON 缺键没有旧 APK 定义的通用回填值**。表中“—”表示没有 wire-level 缺省值，不代表数据行一定非空。空字符串、空数组、0 和 false 是实际值，可以正常出现在文件里。

### meta：$.a（APK 类 LL4.f，原名 ExportMeta）

| JSON 路径 | 原字段 | JSON 类型 | 必有 / 可为 null | 缺省或实际值 | 含义 |
|---|---|---|---|---|---|
| $.a.a | exportTime | string | 必有 / 否 | 本机本地时间 | yyyy-MM-dd HH:mm:ss |
| $.a.b | appName | string | 必有 / 否 | 固定 课程表 | 应用显示名 |
| $.a.c | appVersion | string | 必有 / 否 | 固定 1.2.1 | 导出代码中的应用元数据常量，不等于 APK 版本 |
| $.a.d | exportVersion | string | 必有 / 否 | 固定 3.0 | JSON 格式版本 |
| $.a.e | format | string | 必有 / 否 | 固定 CourseScheduleExport | 导出内容类型标识 |
| $.a.f | checksum | string | 必有 / 否 | 哈希前原值为 ""；最终文件为 64 位小写十六进制 SHA-256 | 内容摘要，算法见下文 |

### schedule：$.b（APK 类 LL4.p，原名 ScheduleExportItem）

| JSON 路径 | 原字段 | JSON 类型 | 必有 / 可为 null | 缺省或实际值 | 含义 |
|---|---|---|---|---|---|
| $.b.a | name | string | 必有 / 否 | 数据库课表名 | 课表名称 |
| $.b.b | schoolName | string | 必有 / 否 | 数据库值，可为 "" | 课表记录的学校名称 |
| $.b.c | startDate | string | 必有 / 否 | 数据库日期 | 学期开始日期，ISO yyyy-MM-dd |
| $.b.d | endDate | string | 必有 / 否 | 数据库日期 | 学期结束日期，ISO yyyy-MM-dd |
| $.b.e | totalWeeks | number / integer | 必有 / 否 | 数据库整数 | 学期总周数 |
| $.b.f | classTimeConfigName | string | 必有 / 否 | 数据库配置名，常见 default | 课表引用的节次配置名称 |

### classTimes：$.c[]（APK 类 LL4.a，原名 ClassTimeExportItem）

| JSON 路径 | 原字段 | JSON 类型 | 必有 / 可为 null | 缺省或实际值 | 含义 |
|---|---|---|---|---|---|
| $.c[].a | sectionNumber | number / integer | 必有 / 否 | 数据库整数 | 节次号，业务上从 1 起 |
| $.c[].b | startTime | string | 必有 / 否 | LocalTime.toString() | 节次开始本地时间 |
| $.c[].c | endTime | string | 必有 / 否 | LocalTime.toString() | 节次结束本地时间 |
| $.c[].d | configName | string | 必有 / 否 | 数据库配置名 | 节次所属配置；应与 $.b.f 按字符串关联 |

### statistics：$.d（APK 类 LL4.q，原名 StatisticsExportItem）

| JSON 路径 | 原字段 | JSON 类型 | 必有 / 可为 null | 缺省或实际值 | 含义 |
|---|---|---|---|---|---|
| $.d.a | totalCourses | number / integer | 必有 / 否 | 课程行数 | courses.size，不按课程名去重 |
| $.d.b | totalCredits | number / decimal | 必有 / 否 | 逐门课程 Float 学分转 Double 后求和 | 汇总值 |
| $.d.c | coursesByDay | object：string → integer | 必有 / 否 | 固定包含七个星期键，空日为 0 | 键为 周一、周二、周三、周四、周五、周六、周日；值为相应课程行数 |

### courses：$.e[]（APK 类 LL4.b，原名 CourseExportItem）

| JSON 路径 | 原字段 | JSON 类型 | 必有 / 可为 null | 缺省或实际值 | 含义 |
|---|---|---|---|---|---|
| $.e[].a | courseName | string | 必有 / 否 | 数据库值 | 课程名称 |
| $.e[].b | courseCode | string | 必有 / 否 | 数据库值，可为 "" | 课程代码 |
| $.e[].c | teacher | string | 必有 / 否 | 数据库值，可为 "" | 教师 |
| $.e[].d | classroom | string | 必有 / 否 | 数据库值，可为 "" | 教室 |
| $.e[].e | dayOfWeek | number / integer | 必有 / 否 | 数据库整数 | 星期编号，1=周一，…，7=周日 |
| $.e[].f | dayName | string | 必有 / 否 | APK 格式化产生 | 星期显示文本：周一…周日；越界值为 未知 |
| $.e[].g | startSection | number / integer | 必有 / 否 | 数据库整数 | 起始节次，业务上从 1 起 |
| $.e[].h | sectionCount | number / integer | 必有 / 否 | 数据库整数 | 连续节次数；末节通常为 startSection + sectionCount - 1 |
| $.e[].i | weeks | array of integer | 必有 / 否 | 数据库周次列表，可为 [] | 实际上课周的显式列表；不压缩为区间或单双周枚举 |
| $.e[].j | weekExpression | string | 必有 / 否 | 数据库值，可为 "" | 面向显示的周次表达式文本；导出器原样复制 |
| $.e[].k | credit | number / decimal | 必有 / 否 | 数据库 Float | 单门课程学分 |
| $.e[].l | color | string | 必有 / 否 | 数据库值，例如 #42A5F5 | 颜色字符串；不是 JSON 数值或枚举 |
| $.e[].m | note | string | 必有 / 否 | 数据库值，可为 "" | 课程备注 |
| $.e[].n | reminderEnabled | boolean | 必有 / 否 | 数据库布尔值 | 此课程的提醒开关，JSON true / false |
| $.e[].o | reminderMinutes | number / integer | 必有 / 否 | 数据库整数 | 提前提醒分钟数 |

APK 的课程映射代码从 Course getter 逐项创建上述 DTO：课程所属课表 ID 没有进入 DTO。weeks 原样从持久化列表复制；导出器不从 weekExpression 解析周次。

## 日期、时间、星期与周次

- $.a.a：LocalDateTime.now() 按 yyyy-MM-dd HH:mm:ss 格式化，没有 UTC offset、时区名或 Z。它表示导出设备的本地墙上时间；不应擅自当作 UTC。
- $.b.c、$.b.d：数据库 LocalDate.toString()，ISO 本地日期 yyyy-MM-dd，没有时间或时区。
- $.c[].b、$.c[].c：数据库 LocalTime.toString()，是无时区的本地时间。常见为 HH:mm；非零秒或纳秒时会扩展为 HH:mm:ss 或带小数秒。不要强制所有输入固定为五个字符。
- 星期编号为 1 至 7，周一到周日。显示名和统计键来自 APK LL4.e.b(int)，依次为 周一…周日。
- startSection 和 sectionNumber 使用从 1 开始的节次编号。课程跨度由 startSection 与 sectionCount 表示；节次起止钟点在 classTimes 中按配置名与节次号查找。
- 单周、双周和不连续周次都以 weeks 的整数数组表达。例如单周 [1,3,5]，不连续周 [2,6,10]。weekExpression 是并行保留的显示文本；兼容导入应优先保存 weeks，不要用表达式重算并覆盖它。
- JSON 中没有星期或颜色枚举。color 是字符串，提醒开关是 JSON boolean；数值字段不加引号。

## 节次配置关联和已确认的数据缺口

关系由三个不同机制组成：

1. 一份文件只有一个 schedule。导出器以这个课表的数据库 id 查询课程；courses 数组中的每一行都隐式属于该根课表，没有课程级 scheduleId。
2. schedule.classTimeConfigName 与 classTimes[].configName 以配置名字符串关联；节次行用 configName + sectionNumber 区分。它不是数据库 ID 外键。
3. **v1.2.3 APK 的导出器没有把所选课表的配置名传给节次查询。** J4.f0.f 调用混淆仓库 com.wind.ggbond.classtime.data.repository.e.u(repository, continuation)；APK 中这个方法固定以字符串 default 调用 ClassTimeDao.getClassTimesByConfigSync(configName)。但同一个导出方法会把所选课表真实的 classTimeConfigName 写入 $.b.f。因此非 default 课表可能导出 $.b.f="evening"，同时 $.c 只有 configName="default" 的行；该文件无法还原原自定义节次时间。此为 APK 静态代码确认的导出缺陷，不是推测。

多个课表可以在数据库引用同名节次配置；单个 JSON 没有配置 ID 或共享配置清单。多份文件可能重复携带同名节次行。导入时可以按名称及节次号识别潜在共享关系，但若同名配置内容冲突，文件中没有来源 ID 可消歧。自定义配置缺失时也无法从课程的节次号推回具体钟点。

## ID、数据边界与未导出内容

JSON 不包含 Schedule.id、Course.id、Course.scheduleId、ClassTime.id、创建/更新时间戳，也不包含课表 isCurrent 状态。新库必须生成自己的 ID：先插入一个课表并取得新 ID，再让该文件内所有课程指向这个新课表 ID；不要把任何缺失或推测的旧 ID 写入新库。节次配置用字符串名及节次号关联，目标库的节次行 ID（若有）也应新建。

可从文件迁移的数据是：课表导出字段、课程 15 个字段、**实际存在于 $.c 的节次行**、以及 meta 与统计摘要。统计量可以重算；同时可用其检查课程列表是否读全。

APK 的数据模型中还存在 Exam、独立 Reminder、CourseAdjustment、SchoolEntity、AutoUpdateLog 等实体，但 JSON 导出 DTO 没有对应字段，J4.f0.f 也没有读取这些记录。课程自己的提醒开关与分钟数已随课程导出；这不等于独立提醒记录也已导出。schoolName 只保留课表上的学校名称，不包含 SchoolEntity 的教务/登录配置。课表 isCurrent、课程创建/修改时间和应用偏好也不在文件中。这些数据无法从旧版 JSON 无损恢复。

## 摘要 checksum

APK 先构造 ExportMeta.checksum = "" 的完整数据对象，用同一个 pretty-print Gson 序列化成字符串；随后对该字符串的 UTF-8 字节计算 SHA-256，编码为小写十六进制；最后把摘要填入 meta 并再次用 Gson 序列化、写文件。因此：

- 哈希输入包含根对象全部内容、字段和 pretty-print 格式，其中 $.a.f 是空字符串 ""，不是删除该键。
- 最终文件里的 $.a.f 是 64 个小写十六进制字符。
- APK J4.f0.<init> 设置 setPrettyPrinting()，未改 Gson 字段命名；写文件前没有添加换行的代码。
- 对非 ASCII、HTML 敏感字符和字段顺序敏感。实现验证时应重建 DTO 字段顺序并用相同 Gson 序列化规则；不能直接对当前文件原始字节求 hash 并与 checksum 比较，因为当前文件中的值已经是摘要而非空字符串。
- 这是内容摘要，不是来源签名。若目标应用不需要兼容旧版校验，可将它用于诊断，不应将其作为文件来源认证。

## APK 证据索引

下列类名和方法名来自已下载 APK 的 DEX 反汇编；类描述符中的短名是 R8 结果。无需依赖仓库 tag 才能恢复格式。

| APK 类 / 方法 | 证据内容 |
|---|---|
| manifest | apkanalyzer manifest application-id/version-name/version-code：包名、版本名与版本码 |
| J4.f0.<init> | GsonBuilder.setPrettyPrinting()、setDateFormat("yyyy-MM-dd HH:mm:ss")、create() |
| K4.c.<clinit> | 枚举常量 JSON, ICS, CSV, TXT, HTML，JSON 为 ordinal 0 |
| J4.f0.d | 根据枚举分派；JSON 分支调用 J4.f0.f |
| Y4.J2.invokeSuspend、Y4.O2.invokeSuspend | 从当前课表取 ID，调用 J4.f0.d(id, format, ...) |
| J4.f0.f | 单课表/课程 DAO 查询，构造根 DTO，写 JSON、checksum 和 .json 文件 |
| J4.f0.a、J4.f0.b、J4.f0.c | 分别映射节次、课程、统计 DTO |
| LL4.c、LL4.f、LL4.p、LL4.a、LL4.q、LL4.b 的字段与 toString() | 根/嵌套 DTO 短键及原业务字段名 |
| com.wind.ggbond.classtime.data.repository.e.u | 固定把 default 传给 ClassTimeDao.getClassTimesByConfigSync |
| LL4.e.b(int) | dayOfWeek 到 周一…周日 的映射，越界时 未知 |

关键 DEX 证据的短摘录（保留 APK 中字符串和值）：

~~~smali
# J4.f0.<init>
GsonBuilder.setPrettyPrinting()
GsonBuilder.setDateFormat("yyyy-MM-dd HH:mm:ss")

# J4.f0.f：构造导出 meta
const-string ..., "1.2.1"
const-string ..., "3.0"
const-string ..., "CourseScheduleExport"
const-string ..., ""

# J4.f0.f：构造 LL4.c 后
Gson.toJson(exportData)
MessageDigest.getInstance("SHA-256")
digest(json.getBytes(UTF_8))
# 创建带 checksum 的 meta/root，再 Gson.toJson(finalData)
~~~

反混淆字段映射由 DEX 中的 DTO toString() 标签恢复，例如 LL4.b.toString() 依序写出 CourseExportItem(courseName=..., courseCode=..., ... reminderMinutes=...)，而该类实例字段实际名为 a 至 o；同类中没有 SerializedName 注解。LL4.c.toString() 依序标识 ExportDataModel(meta=..., schedule=..., classTimes=..., statistics=..., courses=...)。

仓库辅助位置（当前 checkout，和 APK 内嵌 revision 不同）：app/src/main/java/com/wind/ggbond/classtime/data/local/entity/{Course,Schedule,ClassTime}.kt 与 app/src/main/java/com/wind/ggbond/classtime/data/repository/ClassTimeRepository.kt。它们只辅助说明当前实体字段、课程外键和配置名关联；当前仓库导出实现已变化，不能拿它替代旧 APK 的导出链。本文的 JSON 键、旧导出分支和默认配置查询均以 APK DEX 为准。

## 尚未确认

- 没有真实旧版导出文件，不能确认某个真实账号数据的导出结果、字段顺序、Gson 运行时行为或用户是否会遇到特殊值；fixtures/ 不能替代这项证据。
- 没有用设备运行 APK 导出。用户要求直接反编译分析后，本次将范围保持为离线 DEX；本文把这些结论标为静态分析。
- 自定义 classTimeConfigName != default 的节次内容因固定查询默认配置而未被证实能够导出；代码路径反而表明会缺失。要恢复它，需要旧库或用户保留的原配置数据。
- 需要把人工样例升级为真实回归样例时，应由用户提供一个脱敏前的旧版导出；保留键、类型、顺序、checksum 关系和配置关联，仅替换隐私字符串。
