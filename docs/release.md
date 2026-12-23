# 构建与发布

## 版本与更新通道

0.x 是预览版本；Gitee Release 标题、更新说明和应用内更新弹窗都按预览版本编写。从 `1.0.0` 起再使用正式发行说明。当前版本标签为 `v0.1.01`；应用 `versionName` 按每次打包的北京时间生成，例如 `0.1.01.yyMMdd-xxxx`。`xxxx` 为四位小写字母或数字，每次打包重新生成；它不参与升级排序。

新应用包名是 `com.wind_ggbd.classtime`，Debug 包名追加 `.debug`。`versionCode` 由根目录 `release-version.properties` 管理，首个版本为 `1`；每次发布新版本时递增一次，重复构建同一版本时保持不变。

旧版 1.x 应用继续读取 Gitee 根目录 `version.json`（及 `announcement.json`），用于向 `1.0.0`–`1.2.3` 老用户发布向新独立版本迁移的提示与下载链接（打包脚本不会自动改写 `version.json`）。新应用只读取 Gitee 根目录 `version-v0.json`，并要求元数据的 `applicationId` 与新应用包名一致，下载地址必须指向该仓库的 Gitee Release。打包任务同时把 `version-v0.json` 写入项目根目录和 `app/build/distributions/<tag>/`；后者应作为 Gitee Release 附件。

## 打包

Windows 使用唯一打包入口：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\package-release.ps1
```

脚本使用 VSM 按项目版本配置选择的 Java 与 Gradle，运行 `packageClasstimeRelease` 并关闭配置缓存，使日期、随机后缀、应用内版本、导出元数据、`build-time.txt` 和更新清单在本次构建中共用同一份构建信息。APK 与 `version-v0.json` 输出到 `app/build/distributions/<tag>/`（默认 `v0.1.01`）。发布时用 `-UpdateLogFile` 指定 UTF-8 的纯文本更新说明；应用直接显示该文本。先上传 APK 和更新清单并确认 Gitee 下载可用，再更新 Gitee `main` 上的两个更新通道。

Gitee Release APK 文件名为 `classtime-<versionName>.apk`，更新地址沿用仓库当前格式：`https://gitee.com/ggbondpy/classTime/releases/download/<tag>/<apk>`。更新清单包含 APK SHA-256，应用下载器会校验清单包名、Gitee 地址、APK 包名、签名与摘要。

目前仓库没有 Gitee CI 流水线配置。CI 获准并接入后应复用 `packageClasstimeRelease` 任务；Gitee 登录与仓库流水线权限就绪前，由本地脚本构建。

## 签名与恢复

发布密钥和配置放在仓库之外的 `%USERPROFILE%\.classtime\signing\`：

- `classtime-release.jks`：新应用的 JKS 发布密钥库。
- `key.properties`：Gradle 使用的密钥库路径、别名和密码。

完整恢复包保存在 `%USERPROFILE%\Documents\Classtime-Signing-Recovery`，包含 JKS 类型、密钥库、别名、密钥库密码、密钥密码、证书信息及新电脑恢复步骤。配置中的相对 `storeFile` 路径相对于密钥配置文件所在目录解析。恢复副本须另存到独立介质；若所有私钥副本丢失，后续应用将无法用原签名身份更新。

## 迁移与发布说明

旧版 JSON 导入必须按 Gitee `v1.2.3` Release 实际 APK 导出的格式验证。格式分析清单见[旧版 JSON 分析提示词](legacy-json-analysis-prompt.md)。收到报告和脱敏真实样例后，完成数据字段、关联关系及失败回滚验证，再编写该版本对应的更新说明。
