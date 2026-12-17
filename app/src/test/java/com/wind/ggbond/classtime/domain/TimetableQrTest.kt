package com.wind.ggbond.classtime.domain

import com.wind.ggbond.classtime.domain.transfer.*
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.GZIPOutputStream
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TimetableQrTest {
    @Test fun `还原课表作息颜色调课和考试`() {
        val timetable = TimetableJson.decode("""
            {"schedule":{"name":"秋季课表","startDate":"2026-09-01","totalWeeks":20},
             "classTimes":[{"number":1,"startTime":"08:00","endTime":"08:45"}],
             "datedTimeSlots":[{"startDate":"2026-10-01","endDate":"2026-10-31",
               "timeSlots":[{"number":1,"startTime":"08:10","endTime":"08:55"}]}],
             "courses":[{"name":"物理实验","weeks":[1,3,5],"slot":{"day":1,"startSection":1},
               "color":"#225599","details":{"teacher":"陈老师","location":"实验楼","credit":2.5},
               "extras":{"reminderEnabled":false,"adjustments":[{"fromWeek":1,"toWeek":2,"slot":{"day":3,"startSection":2}}],
               "exams":[{"week":18,"location":"一教","seat":"12"}]}}]}
        """.trimIndent())
        val frames = TimetableQr.frames(timetable)
        assertEquals(timetable, frames.map(TimetableQr.Receiver()::accept).last().timetable)
    }

    @Test fun `小课表保持单帧并能独立接收`() {
        val timetable = TimetableJson.decode("""{"courses":[{"name":"算法","weeks":[1],"slot":{"day":1,"startSection":1}}]}""")
        val frame = TimetableQr.frames(timetable).single()
        assertEquals(timetable, TimetableQr.Receiver().accept(frame).timetable)
    }

    @Test fun `兼容旧版每片780字符的手动二维码`() {
        val timetable = largeTimetable()
        val frames = encodedFrames(TimetableJson.encode(timetable, compact = true).toByteArray(Charsets.UTF_8))
        assertEquals(780, frames.first().substringAfterLast(':').length)
        assertEquals(timetable, frames.reversed().map(TimetableQr.Receiver()::accept).last().timetable)
        assertTrue(TimetableQr.frames(timetable).all { it.substringAfterLast(':').length <= 480 })
    }

    @Test fun `乱序重复和下一轮补帧可还原完整数据`() {
        val timetable = largeTimetable()
        val frames = TimetableQr.frames(timetable)
        assertTrue(frames.size > 3)
        val receiver = TimetableQr.Receiver()
        val missing = frames.size / 2
        val firstRound = frames.indices.filter { it != missing }.shuffled(Random(10))
        firstRound.forEachIndexed { count, index ->
            repeat(3) {
                val result = receiver.accept(frames[index])
                assertEquals(count + 1, result.progress.received)
                assertEquals(frames.size, result.progress.total)
                assertNull(result.timetable)
            }
        }
        assertEquals(timetable, receiver.accept(frames[missing]).timetable)
        assertEquals(frames.size, receiver.accept(frames.first()).progress.received)
    }

    @Test fun `缺一帧时循环多次也不能提前完成`() {
        val frames = TimetableQr.frames(largeTimetable())
        val receiver = TimetableQr.Receiver()
        repeat(4) { frames.dropLast(1).forEach { assertNull(receiver.accept(it).timetable) } }
        assertEquals(frames.size - 1, receiver.progress.received)
    }

    @Test fun `混扫其他课表不覆盖已接收片段且重置后可切换`() {
        val first = TimetableQr.frames(largeTimetable())
        val other = largeTimetable(22)
        val second = TimetableQr.frames(other)
        val receiver = TimetableQr.Receiver()
        receiver.accept(first.last())
        assertThrows(IllegalArgumentException::class.java) { receiver.accept(second.first()) }
        assertEquals(1, receiver.progress.received)
        receiver.reset()
        assertEquals(TimetableQr.Progress(), receiver.progress)
        assertEquals(other, second.map(receiver::accept).last().timetable)
    }

    @Test fun `非法编号不完整片段和普通二维码不创建接收会话`() {
        val receiver = TimetableQr.Receiver()
        listOf("https://example.com", "CT1:12345678:0/1:AAAA", "CT1:12345678:2/1:AAAA",
            "CT1:12345678:1/9999:AAAA", "CT1:12345678:1/2:AAAA", "CT1:12345678:1/0:AAAA",
            "CT1:12345678:1/1:****", "A".repeat(900)).forEach { frame ->
            assertThrows(IllegalArgumentException::class.java) { receiver.accept(frame) }
            assertEquals(TimetableQr.Progress(), receiver.progress)
        }
    }

    @Test fun `同序号不同内容不能静默覆盖`() {
        val frames = TimetableQr.frames(largeTimetable())
        val receiver = TimetableQr.Receiver()
        receiver.accept(frames.first())
        assertThrows(IllegalArgumentException::class.java) { receiver.accept(corrupt(frames.first())) }
        assertEquals(1, receiver.progress.received)
        assertNotNull(frames.drop(1).map(receiver::accept).last().timetable)
    }

    @Test fun `完整包校验失败清空接收并允许重新开始`() {
        val timetable = largeTimetable()
        val frames = TimetableQr.frames(timetable)
        val receiver = TimetableQr.Receiver()
        receiver.accept(corrupt(frames.first()))
        val error = assertThrows(IllegalArgumentException::class.java) { frames.drop(1).forEach(receiver::accept) }
        assertTrue(error.message!!.contains("校验失败"))
        assertEquals(TimetableQr.Progress(), receiver.progress)
        assertEquals(timetable, frames.map(receiver::accept).last().timetable)
    }

    @Test fun `压缩炸弹在解压大小上限处停止且不残留会话`() {
        val receiver = TimetableQr.Receiver()
        val frames = encodedFrames(ByteArray(TimetableJson.MAX_TEXT + 1) { 'A'.code.toByte() })
        val error = assertThrows(IllegalArgumentException::class.java) { frames.forEach(receiver::accept) }
        assertTrue(error.message!!.contains("超过 2 MB"))
        assertEquals(TimetableQr.Progress(), receiver.progress)
    }

    @Test fun `完整校验通过仍须拒绝无效编码或无效课表`() {
        listOf(byteArrayOf(0xC3.toByte(), 0x28), "{\"courses\":[]}".toByteArray()).forEach { bytes ->
            val receiver = TimetableQr.Receiver()
            assertThrows(IllegalArgumentException::class.java) { encodedFrames(bytes).forEach(receiver::accept) }
            assertEquals(TimetableQr.Progress(), receiver.progress)
        }
    }

    private fun corrupt(frame: String): String {
        val at = frame.lastIndexOf(':') + 12
        return frame.replaceRange(at, at + 1, if (frame[at] == 'A') "B" else "A")
    }

    private fun encodedFrames(json: ByteArray): List<String> {
        val compressed = ByteArrayOutputStream().apply { GZIPOutputStream(this).use { it.write(json) } }.toByteArray()
        val checksum = CRC32().apply { update(compressed) }.value.toString(16).padStart(8, '0')
        val parts = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed).chunked(780)
        return parts.mapIndexed { index, part -> "CT1:$checksum:${index + 1}/${parts.size}:$part" }
    }

    private fun largeTimetable(seed: Int = 11): TimetableTransfer {
        val random = Random(seed)
        return TimetableTransfer(courses = List(90) { index ->
            TransferCourse("课程 $index", listOf(1, 2, 3), TransferSlot(index % 7 + 1, 1, 2),
                extras = TransferExtras(note = buildString { repeat(100) { append(('a'.code + random.nextInt(26)).toChar()) } }))
        })
    }
}
