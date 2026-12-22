# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ======================== 调试信息 ========================
# 保留行号信息，便于崩溃日志定位
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ======================== Room 数据库 ========================
# 保留 Room 实体类（反射序列化）
-keep class com.wind.ggbond.classtime.data.local.entity.** { *; }
# 保留 Room DAO 接口
-keep class com.wind.ggbond.classtime.data.local.dao.** { *; }
# 保留 Room 数据库类
-keep class com.wind.ggbond.classtime.data.local.database.** { *; }
# 保留 Room TypeConverter
-keep class com.wind.ggbond.classtime.data.local.converter.** { *; }

# ======================== Gson 序列化 ========================
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# 保留所有可能被Gson反序列化的类的字段名
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# 保留数据模型类（Gson 反序列化需要字段名）
-keep class com.wind.ggbond.classtime.data.model.** { *; }
-keep class com.wind.ggbond.classtime.data.local.entity.** { *; }
# 拾光导入、日期作息和课表传输使用固定 JSON 字段名。
-keep class com.wind.ggbond.classtime.domain.transfer.TimetableTransfer { *; }
-keep class com.wind.ggbond.classtime.domain.transfer.Transfer* { *; }
-keep class com.wind.ggbond.classtime.domain.transfer.DatedTimeSlots { *; }
# 教务绑定会跨版本保存，账号、导入选项及其枚举必须保留 JSON 字段名。
-keep class com.wind.ggbond.classtime.service.shiguang.ShiguangSessionBinding { *; }
-keep class com.wind.ggbond.classtime.service.shiguang.ShiguangLoginCredentials { *; }
-keep class com.wind.ggbond.classtime.service.shiguang.ShiguangPromptAnswer { *; }
-keep class com.wind.ggbond.classtime.service.shiguang.ShiguangWebSession$Kind { *; }
# 开源致谢贡献者缓存（Gson 反序列化需要保留字段名）
-keep class com.wind.ggbond.classtime.service.contributors.RepoContributor { *; }
-keep class com.wind.ggbond.classtime.service.contributors.CachedContributors { *; }
# 批量添加课程草稿 DTO（顶层私有类，Gson 序列化/反序列化需保留字段与泛型签名）
-keep class com.wind.ggbond.classtime.ui.screen.scheduleimport.BatchDraftPayload { *; }
-keep class com.wind.ggbond.classtime.ui.screen.scheduleimport.BatchCourseDraftDto { *; }
-keep class com.wind.ggbond.classtime.ui.screen.scheduleimport.BatchTimeSlotDraftDto { *; }
# 课程通知运行态与玻璃材质偏好 DTO（Gson 序列化/反序列化）
-keep class com.wind.ggbond.classtime.service.SharedPreferencesNotificationRuntimeStore$Persisted* { *; }
-keep class com.wind.ggbond.classtime.ui.theme.glass.GlassPreferencesDto { *; }
# 特别保护Course实体的所有字段，防止被混淆
-keepclassmembers class com.wind.ggbond.classtime.data.local.entity.Course {
    *;
}

# 确保Gson能够正确创建匿名内部类（TypeToken使用）
-keep class com.google.gson.reflect.TypeToken
-keep class * extends com.google.gson.reflect.TypeToken

# ======================== Hilt 依赖注入 ========================
# Hilt 自身已包含 ProGuard 规则，通常无需额外配置
# 但保留 EntryPoint 接口以防万一
-keep @dagger.hilt.EntryPoint interface * { *; }

# 保留 Hilt 生成的类
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp
-keep class * extends dagger.hilt.android.AndroidEntryPoint
-keepclasseswithmembers class * {
    @dagger.hilt.android.AndroidEntryPoint <methods>;
}

# 保留所有 Hilt_ 前缀的生成类
-keep class com.wind.ggbond.classtime.Hilt_* { *; }

# 忽略 Hilt 生成类的警告
-dontwarn com.wind.ggbond.classtime.Hilt_CourseScheduleApp
-dontwarn com.wind.ggbond.classtime.Hilt_MainActivity
-dontwarn com.wind.ggbond.classtime.receiver.Hilt_BootReceiver

# ======================== Glance Widget ========================
# 保留桌面小组件相关类
-keep class com.wind.ggbond.classtime.widget.** { *; }

# ======================== BroadcastReceiver ========================
# 保留通过 Manifest 注册的 Receiver
-keep class com.wind.ggbond.classtime.receiver.** { *; }

# ======================== Kotlin 序列化 ========================
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**

# ======================== Compose ========================
# Compose 编译器插件已自动处理，通常无需额外规则

# ======================== Hilt 生成类保护 ========================
-keep class com.wind.ggbond.classtime.CourseScheduleApp_GeneratedInjector { *; }
-keep class com.wind.ggbond.classtime.**_GeneratedInjector { *; }
-keep class com.wind.ggbond.classtime.**_HiltModules* { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }

# ======================== 枚举方法保留 ========================
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
