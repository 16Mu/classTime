package com.wind.ggbond.classtime.domain

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableQr
import com.wind.ggbond.classtime.service.shiguang.WarehouseIndex
import com.wind.ggbond.classtime.ui.theme.WallpaperCourseTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.zip.GZIPInputStream

class TimetableTransferContractTest {
    @Test
    fun `直接读取随 APK 打包的拾光索引`() {
        val assets = File("src/main/assets/shiguang")
        val index = WarehouseIndex.decode(assets.resolve("school_index.pb").readBytes())
        assertTrue(index.version.startsWith("TIME_"))
        assertTrue(index.schools.size > 200)
        val adapter = index.schools.single { it.id == "BJTU" }.adapters.first()
        assertTrue(adapter.loginUrl.startsWith("https://") || adapter.loginUrl.startsWith("http://"))
        assertTrue(adapter.scriptPath.startsWith("resources/BJTU/"))
        assertTrue(assets.resolve("bridge.js").readText().contains("saveImportedCourses"))
    }

    @Test
    fun `AI 结果只写名称周次和节次也能导入`() {
        val result = TimetableJson.decode("""
            ```json
            {"courses":[{"name":"算法","weeks":[3,1,3],"slot":{"day":2,"startSection":3,"endSection":4}}]}
            ```
        """.trimIndent()).courses.single()
        assertEquals("算法", result.name)
        assertEquals(listOf(1, 3), result.weeks)
        assertEquals(2, result.slot.day)
        assertEquals(4, result.slot.endSection)
        assertNull(result.details)
        assertNull(result.color)
        assertNull(result.extras)
    }

    @Test
    fun `旧版导出的扁平课程与扩展字段仍能导入`() {
        val result = TimetableJson.decode("""
            {"meta":{"exportVersion":"3.0"},"courses":[
            {"courseName":"线性代数","dayOfWeek":1,"startSection":3,"sectionCount":2,
             "weeks":[1,2],"teacher":"李老师","classroom":"图书馆","credit":2.5,"color":"#1A2B3C","note":"自带教材"}]}
        """.trimIndent()).courses.single()
        assertEquals(4, result.slot.endSection)
        assertEquals("李老师", result.details?.teacher)
        assertEquals("图书馆", result.details?.location)
        assertEquals(2.5f, result.details?.credit)
        assertEquals("#1A2B3C", result.color)
        assertEquals("自带教材", result.extras?.note)
    }

    @Test
    fun `面对面二维码分片还原课表以及调课考试信息`() {
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"大学物理","weeks":[1,2],"slot":{"day":2,"startSection":3},
              "details":{"type":"选修"},"extras":{"adjustments":[{"fromWeek":1,"toWeek":2,"slot":{"day":4,"startSection":5}}],
              "exams":[{"week":2,"location":"实验楼"}]}}]}
        """.trimIndent())
        val frames = TimetableQr.frames(transfer)
        assertEquals("CT1", frames.first().substringBefore(':'))
        val compressed = Base64.getUrlDecoder().decode(frames.joinToString("") { it.substringAfterLast(':') })
        val json = GZIPInputStream(compressed.inputStream()).bufferedReader().use { it.readText() }
        assertEquals(transfer, TimetableJson.decode(json))
    }

    @Test
    fun `调课原周次不在课程周次内时仍可导入`() {
        // 课程周次被编辑后，历史调课记录的 fromWeek 可能已不在 weeks 内；
        // 这种课表此前会整包解码失败，现在应保留调课并正常导入。
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"数据结构","weeks":[2,3],"slot":{"day":1,"startSection":1},
              "extras":{"adjustments":[{"fromWeek":1,"toWeek":5,"slot":{"day":3,"startSection":5}}]}}]}
        """.trimIndent())
        val course = transfer.courses.single()
        assertEquals(listOf(2, 3), course.weeks)
        assertEquals(1, course.extras?.adjustments?.single()?.fromWeek)
    }

    @Test
    fun `手动颜色优先于导入颜色并为其他课程派生不同颜色`() {
        val imported = Course(courseName = "A", dayOfWeek = 1, startSection = 1, importedColor = "#2273B9")
        val manual = Course(courseName = "B", dayOfWeek = 2, startSection = 1)
        val third = Course(courseName = "C", dayOfWeek = 3, startSection = 1)
        val colors = WallpaperCoursePalette.colors(listOf(imported, manual, third), WallpaperCourseTheme(0xFF2B9E82.toInt(),
            mapOf("B" to "#2273B9"), false))
        assertEquals("#2273B9", colors["B"])
        assertEquals(3, colors.values.toSet().size)
        assertFalse(WallpaperCoursePalette.tooClose(colors.getValue("A"), colors.getValue("B")))
        assertTrue(WallpaperCoursePalette.tooClose("#2273B9", "#2274B9"))
    }
}
