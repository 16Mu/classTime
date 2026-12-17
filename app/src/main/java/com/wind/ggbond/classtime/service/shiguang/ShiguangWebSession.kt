package com.wind.ggbond.classtime.service.shiguang

import android.net.Uri
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.wind.ggbond.classtime.domain.transfer.DatedTimeSlots
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TransferCourse
import com.wind.ggbond.classtime.domain.transfer.TransferSchedule
import com.wind.ggbond.classtime.domain.transfer.TransferTimeSlot
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class ShiguangWebSession(
    private val schoolName: String,
    private val onPrompt: (Prompt?) -> Unit,
    private val onPreview: (TimetableTransfer) -> Unit,
    private val onMessage: (String) -> Unit,
    private val onRunning: (Boolean) -> Unit,
    private val onFailure: (String) -> Unit = {},
    private val replayAnswers: List<ShiguangPromptAnswer> = emptyList(),
    private val onAnswers: (List<ShiguangPromptAnswer>) -> Unit = {}
) {
    data class Prompt(val id: Int, val kind: Kind, val title: String, val message: String,
        val value: String, val options: List<String>, val selected: Int)
    enum class Kind { Alert, Input, Select }

    private val gson = com.google.gson.GsonBuilder().serializeNulls().create()
    private var port: WebMessagePort? = null
    private var prompt: Prompt? = null
    private var queuedPrompts = ArrayDeque<Pair<Prompt, String?>>()
    private var activeValidator: String? = null
    private var webView: WebView? = null
    private var script: String? = null
    private var courses = emptyList<TransferCourse>()
    private var times = emptyList<TransferTimeSlot>()
    private var periods = emptyList<DatedTimeSlots>()
    private var config = TransferSchedule(schoolName = schoolName)
    private var comboSaved = false
    private val recordedAnswers = mutableListOf<ShiguangPromptAnswer>()
    private val remainingAnswers = mutableListOf<ShiguangPromptAnswer>()

    fun run(view: WebView, source: String) {
        val page = view.url?.toHttpUrlOrNull() ?: error("请先打开教务系统并登录")
        clear()
        courses = emptyList()
        times = emptyList()
        periods = emptyList()
        comboSaved = false
        recordedAnswers.clear()
        remainingAnswers.clear()
        remainingAnswers.addAll(replayAnswers)
        config = TransferSchedule(schoolName = schoolName)
        this.webView = view
        script = source
        val channel = view.createWebMessageChannel()
        port = channel[0]
        val outgoing = channel[1]
        channel[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(from: WebMessagePort, message: WebMessage) {
                if (from !== port) return
                val input = message.data ?: return
                if (input.length <= TimetableJson.MAX_TEXT) handle(input)
                else onMessage("适配返回的数据过大")
            }
        })
        val bootstrap = view.context.assets.open("shiguang/bridge.js").bufferedReader().use { it.readText() }
        val origin = Uri.parse(page.newBuilder().encodedPath("/").query(null).fragment(null).build().toString())
        onRunning(true)
        view.evaluateJavascript(bootstrap) {
            if (port === channel[0]) view.postWebMessage(WebMessage("classtime-shiguang", arrayOf(outgoing)), origin)
            else outgoing.close()
        }
    }

    fun clear() {
        port?.close()
        port = null
        prompt = null
        activeValidator = null
        queuedPrompts.clear()
        onPrompt(null)
        onRunning(false)
        webView = null
        script = null
    }

    fun answer(value: Any?, onError: (String) -> Unit = {}) {
        val active = prompt ?: return
        val validator = activeValidator?.takeIf(String::isNotBlank)
        val view = webView
        if (active.kind == Kind.Input && value is String && validator != null && view != null) {
            val validate = "window.__classTimeShiguangValidate(${gson.toJson(validator)}, ${gson.toJson(value)})"
            view.evaluateJavascript(validate) { raw ->
                if (prompt != active) return@evaluateJavascript
                if (raw == "null") finishPrompt(active.id, value)
                else onError(runCatching { JsonParser.parseString(raw).asString }.getOrDefault("输入校验失败"))
            }
        } else finishPrompt(active.id, value)
    }

    private fun finishPrompt(id: Int, value: Any?) {
        prompt?.takeIf { it.id == id }?.let { active ->
            ShiguangPromptAnswer.capture(active, value)?.let(recordedAnswers::add)
        }
        respond(id, true, value)
        prompt = null
        activeValidator = null
        showNextPrompt()
    }

    private fun handle(input: String) {
        var id: Int? = null
        try {
            val request = JsonParser.parseString(input).asJsonObject
            id = request.get("id")?.asInt
            val args = request.getAsJsonArray("args") ?: JsonArray()
            when (request.get("action").asString) {
                "ready" -> script?.let { javascript ->
                    script = null
                    webView?.evaluateJavascript(javascript, null)
                }
                "alert", "prompt", "select" -> {
                    val action = request.get("action").asString
                    val kind = when (action) { "alert" -> Kind.Alert; "prompt" -> Kind.Input; else -> Kind.Select }
                    val options = if (kind == Kind.Select) payload(args, 1).asJsonArray.take(300).map { it.asString } else emptyList()
                    val selected = if (kind == Kind.Select) args.text(2).toIntOrNull() ?: -1 else -1
                    queuedPrompts.addLast(Prompt(requireNotNull(id), kind, args.text(0), if (kind != Kind.Select) args.text(1) else "",
                        args.text(2), options, selected) to args.text(3).takeIf { kind == Kind.Input })
                    if (prompt == null) showNextPrompt()
                }
                "courses" -> { courses = TimetableJson.courses(payload(args)); respond(id, true, true) }
                "timeSlots" -> {
                    require(!comboSaved) { "组合作息已绑定，不能再次覆盖基础作息" }
                    val slots = TimetableJson.timeSlots(payload(args))
                    require(slots.isNotEmpty() && slots.map { it.number } == (1..slots.size).toList()) { "基础作息的节次须从1连续编号" }
                    times = slots
                    respond(id, true, true)
                }
                "combo" -> {
                    require(times.isNotEmpty()) { "组合作息需要基础节次时间" }
                    val numbers = times.map { it.number }.toSet()
                    periods = TimetableJson.datedSlots(payload(args).asJsonObject.get("publicSchedules"))
                        .map { it.copy(timeSlots = it.timeSlots.filter { slot -> slot.number in numbers }) }
                    comboSaved = true
                    respond(id, true, true)
                }
                "config" -> {
                    val next = TimetableJson.schedule(payload(args).asJsonObject)
                    config = config.copy(name = next.name ?: config.name, startDate = next.startDate ?: config.startDate,
                        totalWeeks = next.totalWeeks ?: config.totalWeeks)
                    respond(id, true, true)
                }
                "toast" -> onMessage(args.text(0).take(200))
                "complete" -> {
                    if (courses.isEmpty()) {
                        onFailure("适配未返回课程")
                        onMessage("适配未返回课程")
                    }
                    else {
                        onAnswers(recordedAnswers.toList())
                        onPreview(TimetableTransfer(courses = courses, schedule = config.copy(name = config.name ?: schoolName),
                            classTimes = times, datedTimeSlots = periods))
                    }
                    clear()
                }
                else -> respond(id, false, "此适配请求不受支持")
            }
        } catch (e: Exception) {
            val message = e.message?.take(140) ?: "适配返回的数据无效"
            respond(id, false, message)
            onFailure(message)
            onMessage(message)
        }
    }

    private fun showNextPrompt() {
        val next = queuedPrompts.removeFirstOrNull()
        prompt = next?.first
        activeValidator = next?.second
        val active = prompt
        if (active != null) {
            val saved = remainingAnswers.firstOrNull { it.matches(active) }
            val replayValue = saved?.replay(active)
            if (replayValue != null) {
                remainingAnswers.remove(saved)
                answer(replayValue) { onPrompt(active) }
                return
            }
        }
        onPrompt(prompt)
    }

    private fun respond(id: Int?, ok: Boolean, value: Any?) {
        if (id == null) return
        val reply = JsonObject().apply {
            addProperty("id", id)
            addProperty("ok", ok)
            add("value", gson.toJsonTree(value))
        }
        port?.postMessage(WebMessage(reply.toString()))
    }

    private fun payload(args: JsonArray, index: Int = 0): JsonElement {
        val value = args[index]
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isString) JsonParser.parseString(value.asString) else value
    }

    private fun JsonArray.text(index: Int): String = getOrNull(index)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    private fun JsonArray.getOrNull(index: Int): JsonElement? = if (index in 0 until size()) get(index) else null
}
