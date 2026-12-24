# 构建与发布

## 版本与更新通道

0.x 是预览版本；Gitee Release 标题、更新说明和应用内更新弹窗都按预览版本编写。从 `1.0.0` 起再使用正式发行说明。当前 Gitee 版本标签为 `0.1.01`（不带 `v`，打包 `-ReleaseTag` 兼容带或不带 `v`）；应用 `versionName` 按每次打包的北京时间生成，例如 `0.1.01.yyMMdd-xxxx`。`xxxx` 为四位小写字母或数字，每次打包重新生成；升级判断优先看 `versionCode`。

新应用包名是 `com.wind_ggbd.classtime`，Debug 包名追加 `.debug`。`versionCode` 由根目录 `release-version.properties` 管理，首个版本为 `1`；每次发布新版本时递增一次，重复构建同一版本时保持不变。若覆盖已发布的同一版本 Release 且希望已安装旧包能检测到这次覆盖更新，也必须递增 `releaseVersionCode`（因为更新判断优先比较 `versionCode`）。

旧版 1.x 应用继续读取 Gitee 根目录 `version.json`（及 `announcement.json`），用于向 `1.0.0`–`1.2.3` 老用户发布向新独立版本迁移的提示与下载链接（打包脚本不会自动改写 `version.json`），这两条链接在 Gitee 上必须指向**真实存在的 Release tag**。新应用只读取 `version-v0.json`（要求元数据的 `applicationId` 与新应用包名一致，`downloadUrl` 必须指向该仓库的 Gitee Release），并使用独立的 `announcement-v0.json` 承载自己的公告与自动提醒，不再与旧版 1.x 抢 `announcement.json`。打包任务同时把 `version-v0.json` 写入项目根目录和 `app/build/distributions/<tag>/`；后者应作为 Gitee Release 附件。

### 版本与 `v` 前缀约定

- **版本比较忽略 `v`/`V`**：`0.1.01`、`v0.1.01`、`v1.2.3-[GGBond]-[Wind]-[Release]` 都按数字段比较，兼容历史格式。
- **界面标题只保留一个 `v`**：显示时统一格式化（如 `v0.1.01`），配置里写 `0.1.01` 或 `v0.1.01` 都不会出现 `vv0.1.01`。
- **链接 URL 不自动增删 `v`**：下载链接和发布页链接路径中的 tag 必须与 Gitee 上真实 `tag_name` 完全一致（例如当前 Gitee tag 为 `0.1.01`，对应 `releases/tag/0.1.01` 与 `releases/download/0.1.01/<apk>`）。发布前先建好 Gitee Release 并上传 APK 确认 200，再更新 `main` 上的 JSON。

### 新应用（0.x）更新提示与下载规则

- **启动默认无更新弹窗**：新应用启动后不自动弹 `UpdateDialog`，也不跑 24 小时自动更新检查。
- **手动检查**：仅在「我的 → 关于时课 → 检查应用更新」手动点击时才查询 `version-v0.json` 并展示更新信息。网络/HTTP/解析/校验失败如实提示「检查失败」，不会误报「已是最新版本」。拉取 JSON 优先走 Gitee API v5 `contents` 接口（留在 `gitee.com`），失败再回退 `raw` 地址。
- **下载方式（默认 1，失败用 2）**：点「下载更新」默认在应用内通过 `ApkDownloadManager` 下载 APK（显示进度、校验 SHA-256、包名与签名后调起安装）；若下载或校验失败，自动改用浏览器打开发布页（优先 `releasePageUrl`，否则从 APK 直链推导对应 tag 的 `releases/tag/<tag>`）。安装包校验失败同样回退浏览器下载。

### 新应用公告 / 多格式自动提醒（`announcement-v0.json`）

公告/提醒通道用于承载多种格式的消息，最主要的是「软件有新版本了」这类自动提醒。默认规则：

1. **当前没有更高版本时默认不自动显示**：`requireNewVersion` 默认视为 `true`；只有显式写 `"requireNewVersion": false` 的特殊消息（如临时维护通知）才会在没有更高版本时自动展示。
2. **不频繁弹、不过快连环弹**：
   - 按公告 `id` 记录关闭时间，不再按 App 版本号一刀切；
   - 每次冷启动最多自动展示**优先级最高的 1 条**，关闭后不会紧接着弹下一条；
   - `cooldownHours` 默认为 `0`：关闭即视为该 `id` 已读，之后不再自动弹；设为大于 0（如 `24`）时，冷却满对应小时后才允许再次自动提醒；
   - `publishTime` / `expireTime` 真正生效（支持 `yyyy-MM-dd` 或 `yyyy-MM-dd HH:mm:ss`），过期或未到发布时间不显示；`targetVersionMin`/`targetVersionMax` 比较同样忽略 `v`。
3. **多格式字段**（`title`、`content` 保留；扩展字段全部可选）：

| 字段 | 取值 / 说明 |
| --- | --- |
| `kind` | `notice`（普通公告，默认）、`update`（新版本提醒）、`migrate`（迁移提示）、`alert`（重要提醒）；兼容旧 `type`（`normal`/`important`/`force`） |
| `format` | `text`（默认）或 `markdown`（标题、加粗、列表、可点击超链接） |
| `imageUrl` | 可选配图地址（Coil 加载） |
| `url` | 旧版「查看详情」链接（未写 `actions` 时生效） |
| `actions` | 多按钮数组：`[{"text":"立即下载","action":"downloadApk"},{"text":"发布页详情","action":"openUrl","url":"…"},{"text":"稍后","action":"dismiss"}]`；`action` 支持 `downloadApk`（应用内下载，失败回退浏览器）、`openUrl`（浏览器打开 `url`）、`openPage`（跳应用内路由 `url`）、`dismiss`（关闭） |
| `version` | 可选版本卡片对象：`versionName`（或 `latestVersion`）、`versionCode`、`updateLog`、`apkUrl`（或 `downloadUrl`）、`sha256`、`releasePageUrl` |
| `autoShow` | 是否允许自动弹出（默认 `true`；`false` 表示不自动弹） |
| `requireNewVersion` | 为 `true` 时仅在有更高版本时显示（默认 `true`） |
| `cooldownHours` | 关闭后多少小时可再次自动提醒（默认 `0` = 关闭后不再自动弹） |

示例（`announcement-v0.json`）：

```json
{
  "announcements": [
    {
      "id": "release-0.1.02",
      "kind": "update",
      "format": "markdown",
      "title": "时课有新版本了",
      "content": "本次带来**教务同步修复**与主题优化。",
      "version": {
        "versionName": "0.1.02",
        "versionCode": 3,
        "updateLog": "• 修复教务同步偶发失败\n• 优化玻璃主题预览",
        "apkUrl": "https://gitee.com/ggbondpy/classTime/releases/download/v0.1.02/classtime-0.1.02.xxxxxx-abcd.apk",
        "releasePageUrl": "https://gitee.com/ggbondpy/classTime/releases/tag/v0.1.02",
        "sha256": ""
      },
      "actions": [
        { "text": "立即下载", "action": "downloadApk" },
        { "text": "发布页详情", "action": "openUrl", "url": "https://gitee.com/ggbondpy/classTime/releases/tag/v0.1.02" },
        { "text": "稍后", "action": "dismiss" }
      ],
      "autoShow": true,
      "requireNewVersion": true,
      "cooldownHours": 0,
      "priority": 20
    }
  ]
}
```

## 打包

Windows 使用唯一打包入口：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\package-release.ps1
```

脚本使用 VSM 按项目版本配置选择的 Java 与 Gradle，运行 `packageClasstimeRelease` 并关闭配置缓存，使日期、随机后缀、应用内版本、导出元数据、`build-time.txt` 和更新清单在本次构建中共用同一份构建信息。APK 与 `version-v0.json` 输出到 `app/build/distributions/<tag>/`（默认 `0.1.01`，可传 `-ReleaseTag v0.1.01` 使用带 `v` 的 tag，链接按传入 tag 原样生成）。发布时用 `-UpdateLogFile` 指定 UTF-8 的纯文本更新说明；应用直接显示该文本。先上传 APK 和更新清单并确认 Gitee 下载可用，再更新 Gitee `main` 上的两个更新通道。

Gitee Release APK 文件名为 `classtime-<versionName>.apk`，更新地址沿用仓库当前格式：`https://gitee.com/ggbondpy/classTime/releases/download/<tag>/<apk>`。更新清单包含 APK SHA-256，应用下载器会校验清单包名、Gitee 地址、APK 包名、签名与摘要。

目前仓库没有 Gitee CI 流水线配置。CI 获准并接入后应复用 `packageClasstimeRelease` 任务；Gitee 登录与仓库流水线权限就绪前，由本地脚本构建。

## 签名与恢复

发布密钥和配置放在仓库之外的 `%USERPROFILE%\.classtime\signing\`：

- `classtime-release.jks`：新应用的 JKS 发布密钥库。
- `key.properties`：Gradle 使用的密钥库路径、别名和密码。

完整恢复包保存在 `%USERPROFILE%\Documents\Classtime-Signing-Recovery`，包含 JKS 类型、密钥库、别名、密钥库密码、密钥密码、证书信息及新电脑恢复步骤。配置中的相对 `storeFile` 路径相对于密钥配置文件所在目录解析。恢复副本须另存到独立介质；若所有私钥副本丢失，后续应用将无法用原签名身份更新。

## 迁移与发布说明

旧版 JSON 导入必须按 Gitee `v1.2.3` Release 实际 APK 导出的格式验证。格式分析清单见[旧版 JSON 分析提示词](legacy-json-analysis-prompt.md)。收到报告和脱敏真实样例后，完成数据字段、关联关系及失败回滚验证，再编写该版本对应的更新说明。
