# JSON fixtures

这里的 6 个文件全部是人工构造的边界样例，不含用户真实导出或真实个人数据。它们按 APK 反编译得到的字段名、顺序、类型和关联关系构造；没有在 APK 或设备上运行导出，所以不能作为真实导出文件的运行时证据。

每个样例的 meta.checksum 都是对校验字段置空后的 pretty JSON UTF-8 内容计算的 SHA-256。六个值已用缓存中的 Gson 2.10.1 按格式规则重算并匹配；这只验证样例内部序列化与摘要相互一致，不等于动态验证旧 APK。

| 文件 | 覆盖内容 |
|---|---|
| synthetic-empty.json | 无课程、无节次行、统计为零的空课表 |
| synthetic-ordinary-course.json | 一门普通课程、完整周次、默认提醒与颜色字段 |
| synthetic-weeks-special-characters.json | 单周和离散周次、空格/引号/HTML 敏感字符/反斜杠/换行、真假提醒 |
| synthetic-custom-config-mismatch.json | 课表引用 evening-v2，但 classTimes 是 default；构造此样例用于表达 APK 静态分析发现的配置查询缺陷，不表示某台设备实际导出的内容 |
| synthetic-multischedule-a.json、synthetic-multischedule-b.json | 两个单课表文件、相同配置与节次内容、不同课程，展示多课表需要多个文件及可共享配置的关联 |

真实旧版导出样例尚缺。获得样例后应先脱敏隐私字符串，同时保留键名、类型、数组顺序、配置关联及 checksum 输入关系，并明确标成真实样例；不要用本目录样例替代。
