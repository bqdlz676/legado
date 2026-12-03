package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RssBadgeFormatter] 与 [RssBadgeState] 未读角标展示裁决纯函数单测。
 *
 * 覆盖六类语义边界：负数拒绝、零未读隐藏、恰等于上限展示原值、超上限截断 99+、
 * 多源合计溢出 Int 拒绝、单源计数缺失拒绝；另加上限非法、多源合计、空列表、守卫顺序、
 * 同输入幂等。每个 sealed 分支与每条拒绝码至少一条断言。本件不跑编译，红绿只认云端 CI；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class RssBadgeFormatterTest {

    // —— 单源 [RssBadgeFormatter.format] ——

    @Test
    fun `zero count yields hidden badge`() {
        val state = RssBadgeFormatter.format(0)
        assertTrue(state is RssBadgeState.Hidden)
    }

    @Test
    fun `negative count rejected as NEGATIVE_COUNT`() {
        val state = RssBadgeFormatter.format(-1)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.NEGATIVE_COUNT, rejected.kind)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `one within limit shown with plain label`() {
        val state = RssBadgeFormatter.format(1, limit = 99)
        val shown = state as RssBadgeState.Shown
        assertEquals(1, shown.count)
        assertEquals(99, shown.limit)
        assertEquals("1", shown.label)
    }

    @Test
    fun `count equal to limit shown without plus`() {
        val state = RssBadgeFormatter.format(99, limit = 99)
        val shown = state as RssBadgeState.Shown
        assertEquals(99, shown.count)
        assertEquals("99", shown.label)
    }

    @Test
    fun `count one above limit capped with plus label`() {
        val state = RssBadgeFormatter.format(100, limit = 99)
        val capped = state as RssBadgeState.Capped
        assertEquals(100, capped.total)
        assertEquals(99, capped.limit)
        assertEquals("99+", capped.label)
    }

    @Test
    fun `well above limit capped retains full total`() {
        val state = RssBadgeFormatter.format(537, limit = 99)
        val capped = state as RssBadgeState.Capped
        assertEquals(537, capped.total)
        assertEquals("99+", capped.label)
    }

    @Test
    fun `shown label matches decimal string of count`() {
        val state = RssBadgeFormatter.format(42, limit = 50)
        val shown = state as RssBadgeState.Shown
        assertEquals(42.toString(), shown.label)
    }

    @Test
    fun `limit zero rejected as LIMIT_NON_POSITIVE`() {
        val state = RssBadgeFormatter.format(1, limit = 0)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.LIMIT_NON_POSITIVE, rejected.kind)
    }

    @Test
    fun `negative limit rejected as LIMIT_NON_POSITIVE`() {
        val state = RssBadgeFormatter.format(1, limit = -10)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.LIMIT_NON_POSITIVE, rejected.kind)
    }

    // —— 多源 [RssBadgeFormatter.aggregate] ——

    @Test
    fun `multiple positive sources summed into shown total`() {
        val state = RssBadgeFormatter.aggregate(listOf(12, 20, 8), limit = 99)
        val shown = state as RssBadgeState.Shown
        assertEquals(40, shown.count)
        assertEquals("40", shown.label)
    }

    @Test
    fun `all zero sources hidden`() {
        val state = RssBadgeFormatter.aggregate(listOf(0, 0, 0), limit = 99)
        assertTrue(state is RssBadgeState.Hidden)
    }

    @Test
    fun `empty source list hidden`() {
        val state = RssBadgeFormatter.aggregate(emptyList(), limit = 99)
        assertTrue(state is RssBadgeState.Hidden)
    }

    @Test
    fun `null source rejected as MISSING_SOURCE_COUNT`() {
        val state = RssBadgeFormatter.aggregate(listOf(5, null, 7), limit = 99)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.MISSING_SOURCE_COUNT, rejected.kind)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `negative source rejected as NEGATIVE_COUNT`() {
        val state = RssBadgeFormatter.aggregate(listOf(2, -3), limit = 99)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.NEGATIVE_COUNT, rejected.kind)
    }

    @Test
    fun `sum exceeding Int range rejected as INT_OVERFLOW`() {
        val state = RssBadgeFormatter.aggregate(listOf(Int.MAX_VALUE, 1), limit = 99)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.INT_OVERFLOW, rejected.kind)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `sum above limit capped with merged total`() {
        val state = RssBadgeFormatter.aggregate(listOf(60, 40), limit = 99)
        val capped = state as RssBadgeState.Capped
        assertEquals(100, capped.total)
        assertEquals("99+", capped.label)
    }

    @Test
    fun `aggregate rejects non-positive limit before source checks`() {
        val state = RssBadgeFormatter.aggregate(listOf(1, 2), limit = 0)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.LIMIT_NON_POSITIVE, rejected.kind)
    }

    @Test
    fun `missing count takes precedence over negative value`() {
        val state = RssBadgeFormatter.aggregate(listOf(null, -1), limit = 99)
        val rejected = state as RssBadgeState.Rejected
        assertEquals(RssBadgeRejectKind.MISSING_SOURCE_COUNT, rejected.kind)
    }

    @Test
    fun `capped label uses configured limit instead of default`() {
        val state = RssBadgeFormatter.format(31, limit = 30)
        val capped = state as RssBadgeState.Capped
        assertEquals("30+", capped.label)
    }

    @Test
    fun `same input twice produces equal state`() {
        val first = RssBadgeFormatter.aggregate(listOf(17, 25, 3), limit = 99)
        val second = RssBadgeFormatter.aggregate(listOf(17, 25, 3), limit = 99)
        assertEquals(first, second)
    }
}
