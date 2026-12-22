package com.wind.ggbond.classtime.widget

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRefreshHelperTest {
    @Test fun 多个实例失败彼此隔离且仍执行时钟重排再报告首个错误() = runTest {
        val targets = listOf("下节课#1", "今日课表#2", "周课表#3")
        val visited = mutableListOf<String>()
        val failures = mutableListOf<Pair<String?, Exception>>()
        var rescheduled = false
        val firstFailure = IllegalStateException("first instance failed")
        val secondFailure = IllegalArgumentException("second instance failed")

        val thrown = runCatching {
            refreshWidgetInstances(
                targets = targets,
                update = { target ->
                    visited += target
                    if (target == targets.first()) throw firstFailure
                    if (target == targets[1]) throw secondFailure
                },
                finish = { rescheduled = true },
                onFailure = { target, error -> failures += target to error },
            )
        }.exceptionOrNull()

        assertSame(firstFailure, thrown)
        assertEquals(targets, visited)
        assertTrue(rescheduled)
        assertEquals(targets.take(2), failures.map { it.first })
        assertSame(firstFailure, failures[0].second)
        assertSame(secondFailure, failures[1].second)
    }

    @Test fun 实例失败与重排失败均记录且最后抛出首个实例错误() = runTest {
        val instanceFailure = IllegalArgumentException("render failed")
        val reorderFailure = IllegalStateException("reorder failed")
        val failures = mutableListOf<Pair<String?, Exception>>()
        var rescheduled = false

        val thrown = runCatching {
            refreshWidgetInstances(
                targets = listOf("next"),
                update = { throw instanceFailure },
                finish = {
                    rescheduled = true
                    throw reorderFailure
                },
                onFailure = { target, error -> failures += target to error },
            )
        }.exceptionOrNull()

        assertSame(instanceFailure, thrown)
        assertTrue(rescheduled)
        assertEquals(listOf("next", null), failures.map { it.first })
        assertSame(instanceFailure, failures[0].second)
        assertSame(reorderFailure, failures[1].second)
    }

    @Test fun 更新取消原样传播且不吞掉取消或继续重排() = runTest {
        val cancellation = CancellationException("worker stopped")
        val visited = mutableListOf<String>()
        var rescheduled = false
        var failureHandled = false

        val thrown = try {
            refreshWidgetInstances(
                targets = listOf("first", "cancel", "never"),
                update = { target ->
                    visited += target
                    if (target == "cancel") throw cancellation
                },
                finish = { rescheduled = true },
                onFailure = { _, _ -> failureHandled = true },
            )
            null
        } catch (error: CancellationException) {
            error
        }

        assertSame(cancellation, thrown)
        assertEquals(listOf("first", "cancel"), visited)
        assertFalse(rescheduled)
        assertFalse(failureHandled)
    }

    @Test fun 重排取消也原样传播() = runTest {
        val cancellation = CancellationException("cancel during reorder")
        var failureHandled = false
        val thrown = try {
            refreshWidgetInstances(
                targets = listOf("widget"),
                update = {},
                finish = { throw cancellation },
                onFailure = { _, _ -> failureHandled = true },
            )
            null
        } catch (error: CancellationException) {
            error
        }

        assertSame(cancellation, thrown)
        assertFalse(failureHandled)
    }

    @Test fun Worker失败重试最多两次而后转为失败() {
        assertTrue(shouldRetryWidgetRefresh(runAttemptCount = 0))
        assertTrue(shouldRetryWidgetRefresh(runAttemptCount = 1))
        assertFalse(shouldRetryWidgetRefresh(runAttemptCount = 2))
        assertFalse(shouldRetryWidgetRefresh(runAttemptCount = 10))
    }
}
