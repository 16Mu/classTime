package com.wind.ggbond.classtime.service.shiguang

/** 只复用成功导入时已确认的同一个问题；选择按内容匹配，避免选项换序后导入错误学期。 */
internal data class ShiguangPromptAnswer(
    val kind: ShiguangWebSession.Kind,
    val title: String,
    val message: String,
    val value: String
) {
    fun matches(prompt: ShiguangWebSession.Prompt): Boolean =
        kind == prompt.kind && title == prompt.title && message == prompt.message && !transient(prompt)

    fun replay(prompt: ShiguangWebSession.Prompt): Any? = when (kind) {
        ShiguangWebSession.Kind.Alert -> true.takeIf { value == "true" }
        ShiguangWebSession.Kind.Input -> value
        ShiguangWebSession.Kind.Select -> prompt.options.indices
            .filter { prompt.options[it] == value }.singleOrNull()
    }

    companion object {
        private val verification = Regex("验证码|动态码|短信码|captcha|\\botp\\b|one[- ]?time", RegexOption.IGNORE_CASE)

        private fun transient(prompt: ShiguangWebSession.Prompt) =
            prompt.kind == ShiguangWebSession.Kind.Input && verification.containsMatchIn(prompt.title + " " + prompt.message)

        fun capture(prompt: ShiguangWebSession.Prompt, answer: Any?): ShiguangPromptAnswer? {
            if (transient(prompt)) return null
            val value = when (prompt.kind) {
                ShiguangWebSession.Kind.Alert -> "true".takeIf { answer == true }
                ShiguangWebSession.Kind.Input -> answer as? String
                ShiguangWebSession.Kind.Select -> (answer as? Int)?.let { prompt.options.getOrNull(it) }
            } ?: return null
            return ShiguangPromptAnswer(prompt.kind, prompt.title, prompt.message, value)
        }
    }
}
