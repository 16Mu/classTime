param(
    [ValidatePattern('^v\d+\.\d+(?:\.\d+)?$')]
    [string]$ReleaseTag = 'v0.1.01',
    [string]$UpdateLogFile = ''
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$javaHomeWasSet = Test-Path Env:JAVA_HOME
$previousJavaHome = $env:JAVA_HOME
Push-Location $repositoryRoot
try {
    $javaPath = (& vsm which java | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $javaPath)) {
        throw '无法解析 VSM 当前 Java。'
    }
    $env:JAVA_HOME = Split-Path (Split-Path $javaPath -Parent) -Parent

    $gradlePath = (& vsm which gradle | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $gradlePath)) {
        throw '无法解析 VSM 当前 Gradle。'
    }

    $gradleLocation = Get-Item -LiteralPath (Split-Path $gradlePath -Parent) -Force
    $gradleBin = $gradleLocation.Target
    if ([string]::IsNullOrWhiteSpace($gradleBin)) {
        $gradleBin = $gradleLocation.FullName
    }
    $gradleLauncher = Join-Path $gradleBin 'gradle.bat'
    if (-not (Test-Path -LiteralPath $gradleLauncher)) {
        throw 'VSM 当前 Gradle 的启动文件不存在。'
    }

    # VSM Windows 版本目录是指向 Gradle bin 的联接，直接调用目标文件可正确解析 APP_HOME。
    $gradleArgs = @('--no-configuration-cache', 'packageClasstimeRelease', "-PreleaseTag=$ReleaseTag")
    if (-not [string]::IsNullOrWhiteSpace($UpdateLogFile)) {
        $gradleArgs += "-PreleaseUpdateLogFile=$UpdateLogFile"
    }
    & $gradleLauncher @gradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "打包失败，Gradle 退出代码：$LASTEXITCODE"
    }
}
finally {
    if ($javaHomeWasSet) {
        $env:JAVA_HOME = $previousJavaHome
    }
    else {
        Remove-Item Env:JAVA_HOME -ErrorAction SilentlyContinue
    }
    Pop-Location
}
