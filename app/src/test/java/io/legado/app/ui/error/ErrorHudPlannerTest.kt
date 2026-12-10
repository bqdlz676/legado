package io.legado.app.ui.error

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ErrorHudPlanner] 与 [ErrorHudState] 错误提示分级状态机单测。
 *
 * 覆盖：空列表空态、负数次数拒绝、未知码拒绝、空白消息拒绝、致命可重试双真拒绝、
 * 连续同类合并计数、同码风暴超上限拒绝、可重试警告保留入口、不可重试隐藏入口、
 * 致命升级提示条、混合级别取最高、致命压过错误、次数耗尽隐藏入口、可重试与不可重试混合
 * 隐藏入口、异码分组保序、拒绝原因留痕、首条消息保留、总数求和、边界次数可见性、幂等。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class ErrorHudPlannerTest {

    private fun entry(
        code: String,
        message: String = "操作失败，请稍后再试",
        fatal: Boolean = false,
        retryable: Boolean = false,
    ): ErrorHudEntry = ErrorHudEntry(
        code = code,
        message = message,
        fatal = fatal,
        retryable = retryable,
    )

    private fun plan(
        entries: List<ErrorHudEntry>,
        retriesUsed: Int = 0,
    ): ErrorHudPlan = ErrorHudPlanner.plan(entries, retriesUsed)

    private fun asReady(plan: ErrorHudPlan) = plan as ErrorHudPlan.Ready

    private fun asRejected(plan: ErrorHudPlan) = plan as ErrorHudPlan.Rejected

    @Test
    fun `empty entry list yields idle plan`() {
        val result = plan(emptyList<ErrorHudEntry>())

        assertTrue(result is ErrorHudPlan.Idle)
    }

    @Test
    fun `negative retries is rejected`() {
        val result = plan(listOf(entry("timeout")), retriesUsed = -1)

        val rejected = asRejected(result)
        assertEquals(ErrorHudRejectReason.NEGATIVE_RETRIES, rejected.reason)
    }

    @Test
    fun `unknown error code is rejected`() {
        val result = plan(listOf(entry("no_such_code")))

        val rejected = asRejected(result)
        assertEquals(ErrorHudRejectReason.UNMAPPED_CODE, rejected.reason)
        assertTrue(rejected.reasonText.contains("no_such_code"))
    }

    @Test
    fun `blank whitespace message is rejected`() {
        val result = plan(listOf(entry("timeout", message = "   ")))

        val rejected = asRejected(result)
        assertEquals(ErrorHudRejectReason.BLANK_MESSAGE, rejected.reason)
    }

    @Test
    fun `fatal and retryable both true is rejected`() {
        val result = plan(listOf(entry("timeout", fatal = true, retryable = true)))

        val rejected = asRejected(result)
        assertEquals(ErrorHudRejectReason.FATAL_RETRYABLE_CONFLICT, rejected.reason)
    }

    @Test
    fun `consecutive same code merges repeat count`() {
        val result = plan(
            listOf(
                entry("network_unavailable", message = "首次断网"),
                entry("network_unavailable", message = "再次断网"),
            ),
        )

        val ready = asReady(result)
        assertEquals(1, ready.groups.size)
        assertEquals("network_unavailable", ready.groups[0].code)
        assertEquals(2, ready.groups[0].repeatCount)
        assertEquals(2, ready.totalCount)
    }

    @Test
    fun `consecutive same code over cap is rejected`() {
        val storm = List(ErrorHudLimits.MAX_MERGE_COUNT + 1) { entry("timeout") }

        val result = plan(storm)

        val rejected = asRejected(result)
        assertEquals(ErrorHudRejectReason.MERGE_OVERFLOW, rejected.reason)
    }

    @Test
    fun `retryable warning keeps retry entry`() {
        val result = plan(listOf(entry("timeout")))

        val ready = asReady(result)
        assertEquals(HudLevel.WARNING, ready.level)
        assertTrue(ready.retryVisible)
        assertFalse(ready.banner)
    }

    @Test
    fun `non retryable error hides retry entry`() {
        val result = plan(listOf(entry("parse_failed")))

        val ready = asReady(result)
        assertEquals(HudLevel.ERROR, ready.level)
        assertFalse(ready.retryVisible)
        assertFalse(ready.banner)
    }

    @Test
    fun `fatal source dead hides retry and raises banner`() {
        val result = plan(listOf(entry("source_dead")))

        val ready = asReady(result)
        assertEquals(HudLevel.FATAL, ready.level)
        assertFalse(ready.retryVisible)
        assertTrue(ready.banner)
    }

    @Test
    fun `mixed levels take highest severity`() {
        val result = plan(
            listOf(
                entry("timeout"),
                entry("parse_failed"),
            ),
        )

        val ready = asReady(result)
        assertEquals(HudLevel.ERROR, ready.level)
    }

    @Test
    fun `fatal escalates banner above error`() {
        val result = plan(
            listOf(
                entry("parse_failed"),
                entry("source_dead"),
            ),
        )

        val ready = asReady(result)
        assertEquals(HudLevel.FATAL, ready.level)
        assertTrue(ready.banner)
    }

    @Test
    fun `retries exhausted hides retry entry`() {
        val result = plan(listOf(entry("timeout")), retriesUsed = ErrorHudLimits.MAX_RETRIES)

        val ready = asReady(result)
        assertFalse(ready.retryVisible)
    }

    @Test
    fun `mixed retryable and non retryable hides retry entry`() {
        val result = plan(
            listOf(
                entry("timeout"),
                entry("auth_failed"),
            ),
        )

        val ready = asReady(result)
        assertFalse(ready.retryVisible)
    }

    @Test
    fun `distinct codes keep consecutive group order`() {
        val result = plan(
            listOf(
                entry("timeout"),
                entry("network_unavailable"),
                entry("timeout"),
            ),
        )

        val ready = asReady(result)
        assertEquals(3, ready.groups.size)
        assertEquals(listOf("timeout", "network_unavailable", "timeout"),
            ready.groups.map { it.code })
    }

    @Test
    fun `group message keeps first occurrence`() {
        val result = plan(
            listOf(
                entry("network_unavailable", message = "首条说明"),
                entry("network_unavailable", message = "次条说明"),
            ),
        )

        val ready = asReady(result)
        assertEquals("首条说明", ready.groups[0].message)
    }

    @Test
    fun `total count sums group repeats`() {
        val result = plan(
            listOf(
                entry("network_unavailable"),
                entry("network_unavailable"),
                entry("rate_limited"),
            ),
        )

        val ready = asReady(result)
        assertEquals(3, ready.totalCount)
    }

    @Test
    fun `one retry below cap keeps retry entry`() {
        val result = plan(
            listOf(entry("network_unavailable")),
            retriesUsed = ErrorHudLimits.MAX_RETRIES - 1,
        )

        assertTrue(asReady(result).retryVisible)
    }

    @Test
    fun `identical inputs produce identical plan`() {
        val entries = listOf(entry("timeout"), entry("parse_failed"))

        val first = plan(entries, retriesUsed = 1)
        val second = plan(entries, retriesUsed = 1)

        assertEquals(first, second)
    }

    @Test
    fun `rate limited is retryable warning`() {
        val result = plan(listOf(entry("rate_limited")))

        val ready = asReady(result)
        assertEquals(HudLevel.WARNING, ready.level)
        assertTrue(ready.retryVisible)
    }

    @Test
    fun `content missing is non retryable error`() {
        val result = plan(listOf(entry("content_missing")))

        val ready = asReady(result)
        assertEquals(ErrorKind.NON_RETRYABLE, ready.groups[0].kind)
        assertFalse(ready.retryVisible)
    }

    @Test
    fun `empty plan carries no groups`() {
        val result = plan(emptyList<ErrorHudEntry>(), retriesUsed = 2)

        assertTrue(result is ErrorHudPlan.Idle)
    }
}
