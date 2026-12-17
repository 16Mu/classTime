# 开发分支与整合记录

日常开发统一使用 `develop`。2026 年 12 月 16 日，已将原 `main` 与 `codex/vnext` 两个工作区的未提交改动整合到以下开发工作树：

```text
主分支：main
开发分支：develop
目录：C:\Users\windd\.codex\worktrees\integrate-main-vnext\classtime
```

整合结果保存在该工作树的暂存区，尚未提交或推送代码，也未更新 PR。原 `main` 工作区保留原始改动；原 `codex/vnext` 工作区已转为 detached 来源副本，保留全部原始改动。后续修改请在上述 `develop` 工作树进行。

## 来源和备份

两个分支的共同 HEAD 均为 `38bf3cb077b96304e66c54219520702fb7839bd8`。本次获取远端后确认 `origin/main` 也在此提交，`origin/dev` 和 `origin/master` 均为其祖先。需要合并的内容来自工作区，普通 `git merge` 无法带入这些未提交改动。

| 来源 | 工作区 | 快照范围 |
| --- | --- | --- |
| main | `C:\Users\windd\Documents\classtime` | Git 状态 14 项，包括新增触觉辅助文件 |
| 原 codex/vnext，现为 detached 来源副本 | `C:\Users\windd\.codex\worktrees\073a\classtime` | Git 状态 635 项：修改 179、删除 261、新增 195 |
| main 被忽略的源文件 | 同上 main 工作区 | 工具页设备测试 1 份、开发文档 5 份 |

完整备份位于：

```text
C:\Users\windd\Documents\classtime\.git\integration-backups\20261216-192450
```

每个来源目录都有 `manifest.json`、`tracked.patch`、`staged.patch` 和 `untracked.zip`，分别保存来源状态、相对 HEAD 的全部已跟踪改动、原暂存改动和新增文件。`main/ignored-source.zip` 补充保存被忽略的六个源码/文档。归档清单与来源新增文件逐项对应；`delivery-source-check.json` 记录双方 HEAD、已跟踪补丁、Git 状态和新增文件内容均与快照一致。

## 重叠修改的处理

以 `codex/vnext` 的完整工作区作为整合基底，三方合入 `main` 仍适用的修改，再按新版实际入口迁移重叠行为。

| main 的改动 | 整合结果 |
| --- | --- |
| 非本周课程显示设置 | 保留 DataStore 键、初始读取、持续观察和保存逻辑；保留新版课程卡片配置 |
| 壁纸与系统栏图标对比 | 在新版 `WallpaperAppearance` 与 `MainContent` 中统一计算当前可见壁纸、明暗遮罩及底色的合成亮度；保留壁纸独立透明度、仅课表生效和定时主题 |
| 导航横向转场 | 合入默认进入、退出、返回转场；保留工具页进入学校选择页的专用转场 |
| 课程状态透明度 | 非本周、已结束、正在上课和待上课分别保留 main 的层次；与新版壁纸透明度、用户透明度相乘一次，保留新版字段、轮廓、无障碍和实时状态 |
| 深色暖炭配色及浅色三级色文字 | 合入 `Color.kt` 和 `Theme.kt`；保留新版种子色与动态主题 |
| 触觉辅助接口 | 保留 `HapticFeedbackHelper.kt` 的全部接口 |
| WebView 历史返回 | 新版 `ShiguangImportScreen` 已优先执行 `WebView.goBack()`，无历史时返回学校选择；保留此对应行为 |
| 旧导入页面的正式版错误文案 | 新版拾光流程没有旧解析器的 `debugResponse.debug` 数组拼接和调试信息段落；保留简短失败原因及新版导入流程 |
| 旧引导页、无引用欢迎弹窗及遗留代码片段清理 | 保留删除；新版 `UnifiedOnboardingScreen` 继续承担首次引导、协议和最终确认 |

`codex/vnext` 已用拾光替代旧教务解析器，因而没有恢复 `SmartImportViewModel`、`SmartWebViewImportScreen`、`WebViewLoginScreen` 及其旧依赖。main 在这些文件中增加的返回行为由新版入口承接；错误文案不再附加旧解析器的整段调试输出。上述旧文件的原始修改仍在 main 工作区与备份中。

工具页测试原先被宽泛的 `tools/` 忽略规则排除。本次恢复该测试，将规则收窄为根目录 `/tools/`。五份历史文档放在 [development-history](development-history/README.md)，新版同名操作文档保留在原位置。候选中的少量行末空格和多余结尾空行已经清理，备份保留来源原文。

## 验证

本机运行时先经 `vsm current` 和已装版本检查，使用 JDK 17 及项目既有 Gradle 8.11 Wrapper。全局 Gradle shim 的入口缺少 instrumentation agent，直接运行失败；同版本项目 Wrapper 可以正常完成构建。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --console=plain
```

- 636 项 JVM 测试通过，失败、错误和跳过均为 0。
- Debug 应用与设备测试 APK 均构建成功。
- 本次补充系统栏亮度的 3 项 JVM 回归，以及非本周课程显示设置的持久化和双实例同步回归；均包含在上述 636 项中。
- 设备回归共 31 项通过：主题切换与壁纸 5 项、课程卡片/课表渲染 7 项、课程卡片样式 2 项、工具页 3 项、导入入口 8 项、首次引导 4 项、课程卡片无障碍 2 项。
- 设备测试过程中发现 `WallpaperRenderingTest` 仍断言旧版完全不透明颜色；已将断言改为检查整合后“课程色 × 状态透明度 × 壁纸透明度”与壁纸底色的合成结果，随后 7 项全部通过。该修正只更新了过时的测试前提，没有撤销主分支的状态层次或新版壁纸表现。
- 设备实际截图已查看：课表保留课程分色、节次层次和圆角壁纸透出；工具页保留导入/导出双列、课程管理和小组件分组，在浅色主题下层次清楚。

产物与证据均在整合工作树：

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
app/build/reports/tests/testDebugUnitTest/index.html
build/integration-review/build-wrapper.log
build/integration-review/device-tests-final.log
build/integration-review/screenshots-run-*/
```

代码理解选用 CodeGraph。原仓库根目录正确，但索引日期为 12 月 14 日，仅覆盖 371 个文件，当前待更新新增 232、修改 135、删除 177；因此只作有限源码补证，未把旧调用边当作当前事实。整合工作树没有创建新图谱，后续维护需针对该工作树选择并更新一个索引。

## 需要恢复来源快照时

优先查看原工作区及备份中的 `manifest.json`。如需独立恢复，在新目录创建对应共同 HEAD 的工作树，在该新目录应用指定来源的 `tracked.patch`，再解压同来源的 `untracked.zip`。原暂存区另见 `staged.patch`；本次两个来源的该文件均为空。被忽略的六个文件可从 `main/ignored-source.zip` 单独恢复。不要把来源补丁直接覆盖应用到已有改动的目录。

## 分支整理

本地只保留 `main`、`develop`。原整合分支 `codex/integrate-main-vnext` 已更名为 `develop`；旧 `codex/vnext` 与 `ridgehead` 已删除，二者均无独有提交。两个目录已不存在的 Orca 工作树登记也已清理。原始来源工作区与有效的 detached 工作树继续保留。

远端仍有 `origin/dev`、`origin/master`，两者的提交历史都已被 `main` 包含。本次删除远端引用时 GitHub 要求重新登录；由于登录未完成，没有更改任何远端分支。远端默认分支仍为 `main`。

清理前的分支历史、工作树登记和三个工作区补丁另存于：

```text
C:\Users\windd\Documents\classtime\.git\branch-cleanup-backups\20261216-215625
```

其中 `refs-before.bundle` 保存清理前的全部引用及其完整历史，`worktree-metadata` 保存清理前的工作树登记，`main`、`vnext-source`、`integration` 分别保存对应工作区的状态、全部已跟踪修改和暂存补丁。原始新增文件仍可从前述整合备份恢复。

## 本地开发、审查与合并流程

本项目当前只在本机使用以下三个分支：

| 分支 | 作用 | 工作树 |
| --- | --- | --- |
| `main` | 稳定主线，只接收审查通过的版本 | `C:\Users\windd\Documents\classtime` |
| `develop` | 分支 C，日常开发、调试和功能验收 | `C:\Users\windd\.codex\worktrees\integrate-main-vnext\classtime` |
| `review` | 分支 B，集中接收已验收成果，供另一个智能体审查 | `C:\Users\windd\.codex\worktrees\review\classtime` |

执行顺序：

1. 在 `develop` 开发并完成必要测试。
2. 由用户验收功能；未通过时继续留在 `develop` 修正。
3. 用户明确允许后，在本地提交已验收的 `develop` 成果，再将 `develop` 合并到 `review`。没有明确授权时不创建提交。
4. 另一个智能体只审查 `review`，反馈问题回到 `develop` 修复；修复后重新验收，并再次更新 `review`。
5. `review` 审查通过后，经用户确认，在本地将 `review` 合并到 `main`。

上述过程不执行 `push`、不创建或更新 PR，也不依赖云端分支。当前 `develop` 的整合成果仍是未提交的本地改动；`review` 当前为空，基于 `main` 的共同提交建立。
