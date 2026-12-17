package com.wind.ggbond.classtime.service.shiguang

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class ShiguangPromptAnswerTest {
    private fun selection(options: List<String> = listOf("2026 秋季", "2027 春季")) =
        ShiguangWebSession.Prompt(1, ShiguangWebSession.Kind.Select, "选择学期", "", "", options, 0)

    @Test
    fun 选项换序后仍按已确认的学期文字匹配() {
        val saved = requireNotNull(ShiguangPromptAnswer.capture(selection(), 0))
        assertEquals(1, saved.replay(selection(listOf("2027 春季", "2026 秋季"))))
    }

    @Test
    fun 已选学期被删除或存在重复项时要求重新选择() {
        val saved = requireNotNull(ShiguangPromptAnswer.capture(selection(), 0))
        assertNull(saved.replay(selection(listOf("2027 春季"))))
        assertNull(saved.replay(selection(listOf("2026 秋季", "2026 秋季"))))
    }

    @Test
    fun 提示内容变化或类型变化不能复用旧答案() {
        val original = selection()
        val saved = requireNotNull(ShiguangPromptAnswer.capture(original, 0))
        assertTrue(saved.matches(original))
        assertFalse(saved.matches(original.copy(title = "选择校区")))
        assertFalse(saved.matches(original.copy(message = "需要重新确认")))
        assertFalse(saved.matches(original.copy(kind = ShiguangWebSession.Kind.Input)))
    }

    @Test
    fun 取消的提示和无效选项不记录为成功答案() {
        assertNull(ShiguangPromptAnswer.capture(selection(), null))
        assertNull(ShiguangPromptAnswer.capture(selection(), 10))
        assertNull(ShiguangPromptAnswer.capture(selection().copy(kind = ShiguangWebSession.Kind.Alert), false))
    }

    @Test
    fun 验证码始终由用户填写且不保存为可复用答案() {
        val prompt = selection().copy(kind = ShiguangWebSession.Kind.Input, title = "请输入验证码")
        assertNull(ShiguangPromptAnswer.capture(prompt, "123456"))
        assertFalse(ShiguangPromptAnswer(prompt.kind, prompt.title, prompt.message, "123456").matches(prompt))
    }

    @Test
    fun 旧绑定缺少新增字段仍能读取() {
        val binding = Gson().fromJson("""{"schoolId":"s","schoolName":"学校","adapterId":"a",
            "adapterName":"适配","scriptPath":"a.js","loginUrl":"https://example.edu/login",
            "pageUrl":"https://example.edu/timetable","scheduleId":1,"sourceCourseIds":{}}""",
            ShiguangSessionBinding::class.java)
        assertEquals(1L, binding.scheduleId)
        assertNull(binding.promptAnswers)
        assertNull(binding.credentials)
    }
}
