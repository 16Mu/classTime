package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.domain.transfer.TransferCourse
import com.wind.ggbond.classtime.domain.transfer.TransferSlot
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AcademicPreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 选择已有课表取消后保持预览再次确认只提交一次() {
        val draft = TimetableTransfer(courses = listOf(TransferCourse("数学", listOf(1), TransferSlot(1, 1, 2))))
        val target = TimetableTransferStore.ImportTarget(true, Schedule(id = 9, name = "大二上"), emptyList())
        val saved = mutableListOf<TimetableTransferStore.ImportOptions>()
        compose.setContent {
            CourseScheduleTheme {
                TransferPreviewDialog(draft, true, false, {}, { fail("不应走文件导入") },
                    target = target, onSaveOptions = { saved.add(it) })
            }
        }
        compose.onNodeWithText("覆盖当前课表").performScrollTo().performClick()
        compose.onNodeWithText("覆盖导入").performClick()
        compose.onNodeWithText("覆盖「大二上」？").assertIsDisplayed()
        compose.onNodeWithText("无法撤销", substring = true).assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertTrue(saved.isEmpty()) }
        compose.onNodeWithText("覆盖导入").performClick()
        compose.onNodeWithText("确认覆盖").performClick()
        compose.runOnIdle { assertEquals(listOf(TimetableTransferStore.ImportOptions(false)), saved) }
    }
}
