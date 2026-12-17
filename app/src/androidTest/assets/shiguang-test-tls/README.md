# 本地 HTTPS 登录测试夹具

`WebViewCookieReuseTest` 中的保存账号自动登录场景使用真实本地 HTTPS。`localhost.p12` 包含服务端私钥和证书链，口令为 `classtime-test-only`；`test-ca.pem` 是公开 CA 证书。证书覆盖 `localhost` 和 `127.0.0.1`，有效期为 2020 年 1 月 1 日至 2040 年 1 月 1 日。私有 CA 签名密钥不保留。

## Debug 网络信任范围

Debug 构建的 `network_security_config` 已将本测试 CA 限定到 `localhost` 和 `127.0.0.1`，同时保留 HTTP 明文兼容和系统证书信任。Main 与 release 配置不信任该测试 CA；设备也无需安装证书。不得将 `localhost.p12` 或 CA 移入 main/release 源集。

## 按生产契约检查三条路径

- HTTPS：失效会话用保存账号成功登录；错误密码只提交一次；验证码与跨域表单、按钮覆盖地址交由用户处理；嵌套 `service`、回调顺序、课表查询参数及片段保持完整。十次同步仍需读取每轮新课程，首次及两次会话过期恢复共提交三次。
- HTTP：提供保存账号时转人工，实际用户名和密码字段都保持空白，登录提交数为零。
- HTTP 人工登录及 Cookie 复用：显式模拟用户填写真实表单并点击，服务端收到一次提交；前台读课表后销毁 WebView，后台 WebView 沿用 Cookie 并通过 `/whoami`，不再次登录。

测试不设置忽略 TLS 错误的回调，也不拦截 HTTPS 请求伪造页面。若 HTTPS 用例报证书错误或超时，先检查上面的 debug 资源是否进入被测 APK，以及设备日期是否在证书有效期内。

## 编译与设备验收

复用 vsm 管理的 Java 与项目 Gradle Wrapper，Gradle 构建不要与其他窗口并行：

```powershell
vsm current
.\gradlew.bat :app:compileDebugAndroidTestKotlin --no-daemon
```

在已独占的 API 26 或更高测试设备上运行整类：

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest `
    "-Pandroid.testInstrumentationRunnerArguments.class=com.wind.ggbond.classtime.service.shiguang.WebViewCookieReuseTest" `
    --no-daemon
```

前置条件为安装匹配的 debug/测试 APK，并使用隔离测试数据。门户只监听设备回环地址、使用随机端口与独立 Cookie 名，不访问真实教务服务、不修改真实账号。保留 JUnit XML/HTML 报告；失败时附上断言、WebView/TLS 错误、门户请求顺序和 Android/WebView 版本。源码编译或宿主机 TLS 握手通过均不替代设备上的 WebView 验收。
