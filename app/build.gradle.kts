import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Properties
import java.security.SecureRandom
import java.security.MessageDigest
import java.io.File
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
}

private val releaseApplicationId = "com.wind_ggbd.classtime"
private val buildInstant = Instant.now()
private val buildZone = ZoneId.of("Asia/Shanghai")
private val buildTimeText = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    .withZone(buildZone)
    .format(buildInstant)
private val buildTimestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT)
    .withZone(buildZone)
    .format(buildInstant)
private val buildSuffixAlphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
private val buildSuffixRandom = SecureRandom()
private val buildSuffix = buildString(4) {
    repeat(4) { append(buildSuffixAlphabet[buildSuffixRandom.nextInt(buildSuffixAlphabet.length)]) }
}
private val buildDate = DateTimeFormatter.ofPattern("yyMMdd", Locale.ROOT)
    .withZone(buildZone)
    .format(buildInstant)
private val releaseVersionBase = "0.1.01"
private val buildVersionName = "$releaseVersionBase.$buildDate-$buildSuffix"
check(buildVersionName.matches(Regex("^0\\.\\d+\\.\\d+\\.\\d{6}-[a-z0-9]{4}$"))) {
    "Generated app version does not match the 0.x build format"
}

private val releaseVersionProperties = Properties().apply {
    val file = rootProject.file("release-version.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
private val releaseVersionCode = providers.gradleProperty("releaseVersionCode").orNull?.toIntOrNull()
    ?: releaseVersionProperties.getProperty("releaseVersionCode")?.toIntOrNull()
    ?: throw GradleException("release-version.properties 中缺少有效的 releaseVersionCode")
require(releaseVersionCode in 1..2_100_000_000) {
    "releaseVersionCode 必须在 1 至 2,100,000,000 之间"
}

private val signingHome = System.getenv("USERPROFILE")?.takeIf { it.isNotBlank() }
    ?: System.getProperty("user.home")
private val externalKeystorePropertiesFile = File(signingHome, ".classtime/signing/key.properties")
private val keystorePropertiesFile = externalKeystorePropertiesFile

abstract class RecordBuildInfo : DefaultTask() {
    @get:Input abstract val applicationId: Property<String>
    @get:Input abstract val versionName: Property<String>
    @get:Input abstract val versionCode: Property<Int>
    @get:Input abstract val buildTime: Property<String>
    @get:OutputDirectory abstract val directory: DirectoryProperty

    @TaskAction fun writeBuildInfo() {
        val output = directory.get().asFile.apply { mkdirs() }
        val timestamp = buildTime.get()
        output.resolve("build-time.txt").writeText(timestamp)
        output.resolve("build-info.json").writeText(
            """
            {
              "channel": "v0",
              "packageName": "${applicationId.get()}",
              "versionName": "${versionName.get()}",
              "versionCode": ${versionCode.get()},
              "buildTime": "$timestamp"
            }
            """.trimIndent() + "\n"
        )
    }
}

val keystoreProperties = Properties()
if (keystorePropertiesFile.exists() && keystorePropertiesFile.isFile && keystorePropertiesFile.canRead()) {
    try {
        keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
    } catch (_: Exception) {
        logger.warn("无法读取外部签名配置。")
    }
}

android {
    namespace = "com.wind.ggbond.classtime"
    compileSdk = 36

    signingConfigs {
        create("release") {
            keyAlias = keystoreProperties.getProperty("keyAlias")
            keyPassword = keystoreProperties.getProperty("keyPassword")
            storeFile = keystoreProperties.getProperty("storeFile")?.let { path ->
                File(path).let { configuredFile ->
                    if (configuredFile.isAbsolute) configuredFile
                    else File(externalKeystorePropertiesFile.parentFile, path)
                }
            }
            storePassword = keystoreProperties.getProperty("storePassword")
            storeType = keystoreProperties.getProperty("storeType") ?: "JKS"
        }
    }

    defaultConfig {
        applicationId = releaseApplicationId
        minSdk = 26
        targetSdk = 34
        versionCode = releaseVersionCode
        versionName = buildVersionName
        buildConfigField("String", "RELEASE_BUILD_DATE", "\"${buildDate}\"")
        buildConfigField("String", "RELEASE_BUILD_SUFFIX", "\"${buildSuffix}\"")
        buildConfigField("String", "BUILD_TIME", "\"$buildTimestamp\"")
        buildConfigField("String", "BUILD_INSTANT", "\"$buildInstant\"")
        buildConfigField("String", "RELEASE_APPLICATION_ID", "\"$releaseApplicationId\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
    // Room v1 基线 Schema 导出目录（开发期 schema 变化采用递增版本与破坏性重建）
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
    buildFeatures {
        compose = true
        buildConfig = true  // 启用BuildConfig生成
    }
    
    // 测试配置
    testOptions {
        unitTests.isReturnDefaultValues = true  // 用于Mockk等框架
    }
    
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-opt-in=kotlin.RequiresOptIn")
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_stability_config.conf"))
}

androidComponents.onVariants { variant ->
    if (variant.name == "release") {
        variant.outputs.forEach { output -> output.versionCode.set(releaseVersionCode) }
    }
    val name = variant.name.replaceFirstChar { it.uppercaseChar() }
    val record = tasks.register<RecordBuildInfo>("record${name}BuildInfo") {
        applicationId.set(variant.applicationId)
        versionName.set(buildVersionName)
        versionCode.set(releaseVersionCode)
        buildTime.set(buildTimeText)
        directory.set(layout.buildDirectory.dir("generated/build-info/${variant.name}"))
        outputs.upToDateWhen { false }
    }
    variant.sources.assets?.addGeneratedSourceDirectory(record, RecordBuildInfo::directory)
}

tasks.register("packageClasstimeRelease") {
    group = "distribution"
    description = "构建并整理时课 0.x 预览版本签名包和 Gitee 更新信息。"
    notCompatibleWithConfigurationCache("每次打包都必须重新生成日期和随机后缀。")
    dependsOn("assembleRelease")
    doLast {
        val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        check(apk.isFile) { "未生成 Release APK：${apk.absolutePath}" }
        val releaseTag = providers.gradleProperty("releaseTag").orElse(releaseVersionBase).get()
        require(releaseTag.matches(Regex("v?\\d+\\.\\d+(?:\\.\\d+)?"))) {
            "releaseTag 必须是版本标签（可带或不带 v 前缀），例如 0.1.01 或 v0.1.01"
        }
        val releaseUpdateLog = providers.gradleProperty("releaseUpdateLogFile").orNull
            ?.let { path -> rootProject.file(path).readText(Charsets.UTF_8).trim().also { require(it.isNotBlank()) { "更新日志文件不能为空：$path" } } }
            ?: providers.gradleProperty("releaseUpdateLog")
                .orElse("时课 $releaseTag 预览版本")
                .get()
        val apkName = "classtime-$buildVersionName.apk"
        val releaseDirectory = layout.buildDirectory.dir("distributions/$releaseTag").get().asFile
            .apply { mkdirs() }
        apk.copyTo(File(releaseDirectory, apkName), overwrite = true)
        val sha256 = MessageDigest.getInstance("SHA-256").digest(apk.readBytes())
            .joinToString("") { "%02x".format(it) }
        val metadata = linkedMapOf(
            "applicationId" to releaseApplicationId,
            "latestVersion" to buildVersionName,
            "latestVersionCode" to releaseVersionCode,
            "downloadUrl" to "https://gitee.com/ggbondpy/classTime/releases/download/$releaseTag/$apkName",
            "releasePageUrl" to "https://gitee.com/ggbondpy/classTime/releases/tag/$releaseTag",
            "updateLog" to releaseUpdateLog,
            "forceUpdate" to false,
            "minSupportVersion" to "0.1.0",
            "publishTime" to buildTimeText,
            "sha256" to sha256,
        )
        val metadataJson = groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(metadata))
        File(releaseDirectory, "version-v0.json").writeText(metadataJson, Charsets.UTF_8)
        rootProject.file("version-v0.json").writeText(metadataJson, Charsets.UTF_8)
        logger.lifecycle("发布产物目录：${releaseDirectory.absolutePath}")
        logger.lifecycle("版本：$buildVersionName（$releaseVersionCode）")
        logger.lifecycle("APK：$apkName")
    }
}

dependencies {
    // Android Core
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    
    // SplashScreen API
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    
    // Compose - 更新到支持 SharedTransitionLayout 的版本
    implementation(platform("androidx.compose:compose-bom:2026.03.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")  // 确保包含动画库
    
    // Navigation - 更新到支持共享元素的版本
    implementation("androidx.navigation:navigation-compose:2.9.8")
    
    // Room
    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    
    // Hilt
    val hiltVersion = "2.58"
    implementation("com.google.dagger:hilt-android:$hiltVersion")
    ksp("com.google.dagger:hilt-android-compiler:$hiltVersion")
    implementation("androidx.hilt:hilt-navigation-compose:1.3.0")
    
    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.hilt:hilt-work:1.3.0")
    ksp("androidx.hilt:hilt-compiler:1.3.0")
    
    // OkHttp
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Gson
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.google.protobuf:protobuf-javalite:3.25.5")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    
    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    
    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    
    // Glance (桌面小组件)
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")
    
    // WebView
    implementation("androidx.webkit:webkit:1.9.0")
    
    // 静态图片加载
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    
    // Glass Materials (Haze + Liquid Glass Backdrop & Shapes)
    implementation("dev.chrisbanes.haze:haze:1.7.2")
    implementation("dev.chrisbanes.haze:haze-materials:1.7.2")
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("io.github.kyant0:shapes:1.2.0")
    
    // Palette (Color extraction from images)
    implementation("androidx.palette:palette-ktx:1.0.0")
    
    // MaterialKolor (Dynamic Material 3 Color Scheme)
    implementation("com.materialkolor:material-kolor:4.1.1")
    
    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.13.8")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.room:room-testing:$roomVersion")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.03.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
