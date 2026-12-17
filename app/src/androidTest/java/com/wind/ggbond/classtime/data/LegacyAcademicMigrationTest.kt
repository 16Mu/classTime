package com.wind.ggbond.classtime.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.database.Migrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LegacyAcademicMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CourseDatabase::class.java
    )

    @Test
    fun 从19版升级保留课表数据并移除旧教务表() = verifyMigration(19)

    @Test
    fun 从20版升级保留拾光元数据及关联记录() = verifyMigration(20)

    private fun verifyMigration(version: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "legacy-academic-migration-$version"
        val tables = listOf("schedules", "courses", "class_times", "reminders", "course_adjustments", "exams")
        context.deleteDatabase(name)
        try {
            val before = helper.createDatabase(name, version).use { db ->
                seed(db, version)
                tables.associateWith { table -> readRows(db, table) }
            }
            helper.runMigrationsAndValidate(name, 21, true, *Migrations.getAllMigrations()).use { db ->
                before.forEach { (table, snapshot) ->
                    assertEquals("$table 的所有原有字段和记录应保留", snapshot, readRows(db, table, snapshot.columns))
                    assertEquals("$table 应保留测试记录", 1, snapshot.rows.size)
                }
                db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
                    val names = buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
                    listOf("schools", "auto_update_logs", "auto_login_logs").forEach {
                        assertFalse("旧教务表 $it 应已移除", it in names)
                    }
                    assertTrue("当前业务表应全部保留", names.containsAll(tables))
                }
                db.query("PRAGMA foreign_key_check").use { cursor ->
                    assertFalse("迁移不能破坏课程、提醒、调课和考试的关联", cursor.moveToFirst())
                }
                if (version == 19) {
                    db.query("SELECT courseType, customStartTime, customEndTime, creditProvided, importedColor FROM courses").use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        (0 until cursor.columnCount).forEach { assertTrue("新增元数据应为空", cursor.isNull(it)) }
                    }
                }
            }
            val reopened = Room.databaseBuilder(context, CourseDatabase::class.java, name)
                .addMigrations(*Migrations.getAllMigrations())
                .build()
            try {
                assertEquals("当前 Room 数据库应能重新打开迁移结果", 21, reopened.openHelper.writableDatabase.version)
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private fun seed(db: SupportSQLiteDatabase, version: Int) {
        db.execSQL("""
            INSERT INTO schedules
            (id, name, schoolName, startDate, endDate, totalWeeks, isCurrent, classTimeConfigName, createdAt, updatedAt)
            VALUES (7, '原有课表', '原学校', '2026-09-01', '2027-01-18', 20, 1, '秋季作息', 100, 200)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO courses
            (id, courseName, teacher, classroom, dayOfWeek, startSection, sectionCount, weeks, weekExpression,
             scheduleId, credit, courseCode, note, color, reminderEnabled, reminderMinutes, createdAt, updatedAt)
            VALUES (11, '高等数学', '王老师', '教学楼301', 2, 3, 2, '[1,3,5]', '1-5单周',
                    7, 3.5, 'MATH101', '保留备注', '#123456', 1, 15, 101, 201)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO class_times (id, sectionNumber, startTime, endTime, configName, createdAt)
            VALUES (13, 3, '10:00', '10:45', '秋季作息', 102)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO reminders
            (id, courseId, minutesBefore, isEnabled, weekNumber, dayOfWeek, triggerTime, workRequestId, createdAt)
            VALUES (17, 11, 15, 1, 3, 2, 1800000000000, '原提醒任务', 103)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO course_adjustments
            (id, originalCourseId, scheduleId, originalWeekNumber, originalDayOfWeek, originalStartSection,
             originalSectionCount, newWeekNumber, newDayOfWeek, newStartSection, newSectionCount,
             newClassroom, reason, createdAt, updatedAt)
            VALUES (19, 11, 7, 3, 2, 3, 2, 3, 4, 5, 2, '教学楼502', '临时调课', 104, 204)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO exams
            (id, courseId, courseName, examType, weekNumber, dayOfWeek, startSection, sectionCount, examTime,
             location, seat, reminderEnabled, reminderDays, note, createdAt, updatedAt)
            VALUES (23, 11, '高等数学', '期末考试', 18, 3, 1, 2, '08:00', '考场201', '8', 1, 3, '带证件', 105, 205)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO schools
            (id, name, shortName, province, systemType, loginUrl, scheduleUrl, scheduleMethod, scheduleParams,
             dataFormat, needCsrfToken, csrfTokenName, jsonMapping, description, tips, isEnabled, createdAt)
            VALUES ('old-school', '旧学校配置', '旧校', '测试省', '旧系统', 'https://example.invalid/login',
                    'https://example.invalid/schedule', 'GET', '{}', 'JSON', 0, '', '{}', '', '', 1, 106)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO auto_update_logs (id, timestamp, triggerEvent, result, scheduleId, durationMs)
            VALUES (29, 107, 'MANUAL', 'SUCCESS', 7, 500)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO auto_login_logs (id, timestamp, resultCode, resultMessage, durationMs, success)
            VALUES (31, 108, 'OK', '旧登录日志', 400, 1)
        """.trimIndent())
        if (version >= 20) {
            db.execSQL("""
                UPDATE courses SET courseType = '必修', customStartTime = '10:15', customEndTime = '11:45',
                    creditProvided = 1, importedColor = '#ABCDEF' WHERE id = 11
            """.trimIndent())
            db.execSQL("UPDATE schedules SET datedTimeSlotsJson = ? WHERE id = 7", arrayOf(
                """[{"startDate":"2026-10-01","endDate":"2026-10-07","timeSlots":[{"number":3,"startTime":"10:15","endTime":"11:00"}]}]"""
            ))
        }
    }

    private data class Rows(val columns: List<String>, val rows: List<List<String?>>)

    private fun readRows(db: SupportSQLiteDatabase, table: String, columns: List<String>? = null): Rows {
        val selection = columns?.joinToString(",") { "`$it`" } ?: "*"
        return db.query("SELECT $selection FROM `$table` ORDER BY id").use { cursor ->
            Rows(cursor.columnNames.toList(), buildList {
                while (cursor.moveToNext()) add((0 until cursor.columnCount).map {
                    if (cursor.isNull(it)) null else cursor.getString(it)
                })
            })
        }
    }
}
