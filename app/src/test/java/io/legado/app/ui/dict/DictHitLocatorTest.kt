package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictHitLocator] 三级降级定位与边界出口单测：逐档命中、拒绝码、截断留痕、序与幂等推演。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、等级、区间下标、总数与 capped 标记，可失败。
 */
class DictHitLocatorTest {

    @Test
    fun `single exact hit reports one range`() {
        val state = DictHitLocator.locate("读者", "读者 是阅读书籍的人")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.EXACT, hit.tier)
        assertEquals(1, hit.totalCount)
        assertEquals(listOf(HitRange(0, 2)), hit.hits)
        assertFalse(hit.capped)
    }

    @Test
    fun `multiple exact hits are kept as separate ranges`() {
        val state = DictHitLocator.locate("读者", "读者 读者")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.EXACT, hit.tier)
        assertEquals(2, hit.totalCount)
        assertEquals(listOf(HitRange(0, 2), HitRange(3, 5)), hit.hits)
    }

    @Test
    fun `exact match is case insensitive`() {
        val state = DictHitLocator.locate("Book", "this book here")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.EXACT, hit.tier)
        assertEquals(listOf(HitRange(5, 9)), hit.hits)
    }

    @Test
    fun `falls back to prefix when no exact occurrence`() {
        val state = DictHitLocator.locate("阅读", "阅读者 看书")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.PREFIX, hit.tier)
        assertEquals(1, hit.totalCount)
        assertEquals(listOf(HitRange(0, 2)), hit.hits)
    }

    @Test
    fun `falls back to root when no exact or prefix`() {
        val state = DictHitLocator.locate("风景线", "风景图 很美")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.ROOT, hit.tier)
        assertEquals(1, hit.totalCount)
        assertEquals(listOf(HitRange(0, 2)), hit.hits)
    }

    @Test
    fun `root match is skipped for one character query`() {
        val state = DictHitLocator.locate("读", "词句释义 与本词无关")

        assertTrue(state is DictHitState.NoHit)
    }

    @Test
    fun `no hit at any tier returns empty result state`() {
        val state = DictHitLocator.locate("麒麟", "山水之间")

        val noHit = state as DictHitState.NoHit
        assertTrue(noHit.reason.isNotEmpty())
    }

    @Test
    fun `blank query is rejected`() {
        val state = DictHitLocator.locate("   ", "任意释义")

        assertTrue(state is DictHitState.Rejected)
        val rejected = state as DictHitState.Rejected
        assertEquals(HitRejectReason.BLANK_QUERY, rejected.reasonCode)
        assertTrue(rejected.reason.isNotEmpty())
    }

    @Test
    fun `blank definition is rejected`() {
        val state = DictHitLocator.locate("读", "")

        assertTrue(state is DictHitState.Rejected)
        assertEquals(HitRejectReason.EMPTY_DEFINITION, (state as DictHitState.Rejected).reasonCode)
    }

    @Test
    fun `whitespace definition is rejected as empty`() {
        val state = DictHitLocator.locate("读", "   \t  ")

        assertTrue(state is DictHitState.Rejected)
        assertEquals(HitRejectReason.EMPTY_DEFINITION, (state as DictHitState.Rejected).reasonCode)
    }

    @Test
    fun `definition over length limit is rejected`() {
        val tooLong = "释".repeat(DictHitLimits.MAX_DEFINITION_LENGTH + 1)
        val state = DictHitLocator.locate("读", tooLong)

        assertTrue(state is DictHitState.Rejected)
        val rejected = state as DictHitState.Rejected
        assertEquals(HitRejectReason.DEFINITION_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains(DictHitLimits.MAX_DEFINITION_LENGTH.toString()))
    }

    @Test
    fun `hit count cap truncates and reports original total`() {
        val definition = List(25) { "a" }.joinToString(" ")
        val state = DictHitLocator.locate("a", definition)

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(25, hit.totalCount)
        assertEquals(DictHitLimits.MAX_HIT_COUNT, hit.hits.size)
        assertTrue(hit.capped)
    }

    @Test
    fun `same tier ranges are sorted by position ascending`() {
        val state = DictHitLocator.locate("读", "读 读 书")

        assertTrue(state is DictHitState.Hitted)
        val hits = (state as DictHitState.Hitted).hits
        val starts = hits.map { it.start }
        assertEquals(starts.sorted(), starts)
        assertEquals(listOf(HitRange(0, 1), HitRange(2, 3)), hits)
    }

    @Test
    fun `same input produces identical result on repeated calls`() {
        val first = DictHitLocator.locate("阅读", "阅读 阅览室")
        val second = DictHitLocator.locate("阅读", "阅读 阅览室")

        assertEquals(first, second)
    }

    @Test
    fun `single character query still matches exact occurrence`() {
        val state = DictHitLocator.locate("山", "山 高")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.EXACT, hit.tier)
        assertEquals(listOf(HitRange(0, 1)), hit.hits)
    }

    @Test
    fun `mixed Chinese and English definition locates latin token`() {
        val state = DictHitLocator.locate("apple", "这是 apple 的释义")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.EXACT, hit.tier)
        assertEquals(listOf(HitRange(3, 8)), hit.hits)
    }

    @Test
    fun `exact tier wins over prefix when both are present`() {
        val state = DictHitLocator.locate("read", "read reading")

        assertTrue(state is DictHitState.Hitted)
        val hit = state as DictHitState.Hitted
        assertEquals(HitTier.EXACT, hit.tier)
        assertEquals(1, hit.totalCount)
    }

    @Test
    fun `rejected state keeps original query for echo`() {
        val state = DictHitLocator.locate("  生词  ", "")

        assertTrue(state is DictHitState.Rejected)
        assertEquals("  生词  ", (state as DictHitState.Rejected).query)
    }
}
