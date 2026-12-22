package com.wind.ggbond.classtime.domain.transfer

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

internal object TimetableQr {
    // 限制新帧密度，避免 ZXing 对高版本二维码在部分显示尺寸下漏识别。
    private const val PART_SIZE = 480
    private const val LEGACY_PART_SIZE = 780
    private const val MAX_ENCODED_SIZE = ((TimetableJson.MAX_TEXT + 8192 + 2) / 3) * 4
    private const val MAX_PARTS = (MAX_ENCODED_SIZE + PART_SIZE - 1) / PART_SIZE
    private val pattern = Regex("CT1:([0-9a-fA-F]{8}):([0-9]{1,4})/([0-9]{1,4}):([A-Za-z0-9_-]{1,$LEGACY_PART_SIZE})")

    // CT1:<整包 CRC32>:<序号>/<总数>:<Base64url 分片>，序号从 1 开始。
    fun frames(transfer: TimetableTransfer): List<String> {
        val json = TimetableJson.encode(transfer, compact = true).toByteArray(Charsets.UTF_8)
        require(json.size <= TimetableJson.MAX_TEXT) { "课表超过 2 MB，请使用文件导出" }
        val compressed = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write(json) }
        }.toByteArray()
        val crc = checksum(compressed)
        val parts = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed).chunked(PART_SIZE)
        return parts.mapIndexed { index, part -> "CT1:$crc:${index + 1}/${parts.size}:$part" }
    }

    data class Progress(val received: Int = 0, val total: Int = 0)
    data class Received(val progress: Progress, val timetable: TimetableTransfer? = null)

    /** 接收任意顺序的循环帧；重复帧不计数，第一张有效帧锁定本次课表。 */
    class Receiver {
        private var crc: String? = null
        private var total = 0
        private val parts = mutableMapOf<Int, String>()
        private var encodedSize = 0
        private var completed: TimetableTransfer? = null
        val progress: Progress get() = Progress(parts.size, total)

        fun reset() {
            crc = null
            total = 0
            parts.clear()
            encodedSize = 0
            completed = null
        }

        fun accept(text: String): Received {
            require(text.length <= LEGACY_PART_SIZE + 32) { "二维码内容过长" }
            val match = pattern.matchEntire(text) ?: throw IllegalArgumentException("请扫描时课的面对面二维码")
            val incomingCrc = match.groupValues[1].lowercase()
            val index = match.groupValues[2].toInt()
            val count = match.groupValues[3].toInt()
            val part = match.groupValues[4]
            require(count in 1..MAX_PARTS && index in 1..count) { "二维码分片编号无效" }
            require(index == count || part.length == PART_SIZE || part.length == LEGACY_PART_SIZE) { "二维码分片不完整" }
            require(crc == null || (crc == incomingCrc && total == count)) {
                "正在接收另一份课表，点重新扫描可切换"
            }
            val previous = parts[index]
            require(previous == null || previous == part) { "二维码分片冲突，请重新扫描" }
            if (previous == null) {
                if (encodedSize + part.length > MAX_ENCODED_SIZE) {
                    reset()
                    throw IllegalArgumentException("课表数据过大，请分开传输")
                }
                encodedSize += part.length
            }
            crc = incomingCrc
            total = count
            parts[index] = part
            if (parts.size < total) return Received(progress)
            completed?.let { return Received(progress, it) }

            try {
                val encoded = (1..total).joinToString("") { parts.getValue(it) }
                require(encoded.length <= MAX_ENCODED_SIZE) { "课表超过 2 MB" }
                require(encoded.length % 4 != 1) { "二维码分片编码无效，请重新扫描" }
                val compressed = Base64.getUrlDecoder().decode(encoded)
                require(checksum(compressed) == crc) { "课表校验失败，请重新扫描" }
                val json = GZIPInputStream(compressed.inputStream()).use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val size = input.read(buffer)
                        if (size < 0) break
                        require(output.size() + size <= TimetableJson.MAX_TEXT) { "解压后的课表超过 2 MB" }
                        output.write(buffer, 0, size)
                    }
                    output.toByteArray().decodeToString(throwOnInvalidSequence = true)
                }
                val transfer = TimetableJson.decode(json)
                completed = transfer
                return Received(progress, transfer)
            } catch (error: java.io.IOException) {
                reset()
                throw IllegalArgumentException("二维码数据损坏，请重新扫描", error)
            } catch (error: Exception) {
                reset()
                throw IllegalArgumentException(error.message ?: "无法读取课表，请重新扫描", error)
            }
        }
    }

    private fun checksum(bytes: ByteArray): String =
        CRC32().apply { update(bytes) }.value.toString(16).padStart(8, '0')
}
