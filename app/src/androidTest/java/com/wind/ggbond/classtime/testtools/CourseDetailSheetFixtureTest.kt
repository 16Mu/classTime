package com.wind.ggbond.classtime.testtools

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 仅经现有界面新建 EMU-007 样例，兼容已固定的 v2 主包，不调用应用内部代码。 */
class CourseDetailSheetFixtureTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val packageName = "com.wind.ggbond.classtime.debug"
    private val evidence by lazy {
        File(instrumentation.targetContext.filesDir, "emu-007-fixture").apply { mkdirs() }
    }

    @Test
    fun importSyntheticCoursesWithExactText() {
        assertEquals("前置测试只允许使用调试包", packageName, instrumentation.targetContext.packageName)
        val sample = instrumentation.context.assets.open("emu-007-courses.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val fixture = JSONObject(sample)
        assertEquals("EMU-007 弹层高度验收", fixture.getJSONObject("schedule").getString("name"))
        assertEquals(2, fixture.getJSONArray("courses").length())
        assertEquals(20, fixture.getJSONArray("courses").getJSONObject(0)
            .getJSONObject("extras").getString("note").lines().size)

        val originalInfo = automation.serviceInfo
        val originalFlags = originalInfo.flags
        automation.serviceInfo = originalInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        try {
            val launch = requireNotNull(instrumentation.targetContext.packageManager
                .getLaunchIntentForPackage(packageName)) { "找不到固定候选的启动入口" }
            instrumentation.targetContext.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            await("应用窗口没有就绪") { nodes().isNotEmpty() }
            openJsonInput()

            val editor = nodes().single { it.isEditable && it.isVisibleToUser }
            assertTrue("无障碍接口拒绝设置 JSON 全文", editor.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, sample)
                }
            ))
            await("JSON 输入框读回内容与完整样例不一致") {
                nodes().any { it.isEditable && it.text?.toString() == sample }
            }
            File(evidence, "input-check.json").writeText(JSONObject()
                .put("expectedLength", sample.length).put("actualLength", sample.length)
                .put("exactMatch", true).put("courseCount", 2).put("noteParagraphCount", 20)
                .toString(2))
            screenshot("01-input-exact.png")

            if (automation.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            }
            clickText("预览")
            await("没有出现两门合成课程的预览") {
                hasText("EMU-007 弹层高度验收") && hasText("2 条课程") &&
                    hasText("EMU-007 数学") && hasText("EMU-007 物理")
            }
            assertTrue("预览缺少新建课表选项", hasText("导入为新课表"))
            val choices = nodes().filter { it.isCheckable && it.isVisibleToUser }
            assertEquals("预览必须只有一个新建课表选项", 1, choices.size)
            assertTrue("禁止合并到已有课表，新建课表必须已勾选", choices.single().isChecked)
            screenshot("02-preview-new-schedule.png")

            clickText("导入")
            await("未收到导入两门课程的成功提示；请检查现场，勿自动重跑", 30_000) {
                hasText("已导入 2 条课程")
            }
            screenshot("03-import-success.png")
            File(evidence, "result.json").writeText(JSONObject()
                .put("imported", true).put("schedule", "EMU-007 弹层高度验收")
                .put("courseCount", 2).put("newScheduleChecked", true).toString(2))
        } catch (error: Throwable) {
            runCatching { screenshot("failure.png") }
            throw error
        } finally {
            automation.serviceInfo = originalInfo.apply { flags = originalFlags }
        }
    }

    private fun openJsonInput() {
        if (hasText("JSON 结果")) return
        if (!hasText("粘贴 AI 解析结果") && !hasText("JSON / AI 导入")) {
            clickText("工具")
        }
        if (!hasText("粘贴 AI 解析结果")) clickText("JSON / AI 导入")
        clickText("粘贴 AI 解析结果")
        await("AI 粘贴弹窗未出现") { hasText("JSON 结果") && nodes().any { it.isEditable } }
    }

    private fun hasText(text: String): Boolean = nodes().any {
        it.isVisibleToUser && it.text?.toString() == text
    }

    private fun clickText(text: String) {
        await("界面缺少可点击项：$text") { hasText(text) }
        var node: AccessibilityNodeInfo? = nodes().first {
            it.isVisibleToUser && it.text?.toString() == text
        }
        while (node != null && !node.isClickable) node = node.parent
        assertTrue("未能点击：$text", node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        val roots = automation.windows.mapNotNull { it.root }.ifEmpty {
            listOfNotNull(automation.rootInActiveWindow)
        }
        val result = mutableListOf<AccessibilityNodeInfo>()
        fun visit(node: AccessibilityNodeInfo) {
            if (node.packageName?.toString() != packageName) return
            result += node
            repeat(node.childCount) { index -> node.getChild(index)?.let(::visit) }
        }
        roots.forEach(::visit)
        return result
    }

    private fun await(message: String, timeout: Long = 15_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeout
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(150)
        }
        throw AssertionError(message)
    }

    private fun screenshot(name: String) {
        val bitmap = checkNotNull(automation.takeScreenshot()) { "无法获取验收截图" }
        try {
            File(evidence, name).outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "截图保存失败" }
            }
        } finally {
            bitmap.recycle()
        }
    }
}
