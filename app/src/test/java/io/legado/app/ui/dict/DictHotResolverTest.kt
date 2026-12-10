package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictHotResolver] 三档回落纯函数单测：高频档 / 历史回流 / 精选兜底 / 防御空态与去重。
 * 纯 JVM，不引平台 / 视图类型；断言打到来源档位、词面序列与非空兜底。
 */
class DictHotResolverTest {

    @Test
    fun `usage keywords resolve as USAGE and drop history duplicates`() {
        val hot = DictHotResolver.resolve(
            usage = listOf("史记", "左传"),
            history = listOf("史记"),
        )

        assertEquals(DictHotSource.USAGE, hot.source)
        assertEquals(listOf("左传"), hot.keys)
    }

    @Test
    fun `empty usage falls back to recent history with HISTORY source`() {
        val hot = DictHotResolver.resolve(
            usage = emptyList(),
            history = listOf("史记", "左传"),
        )

        assertEquals(DictHotSource.HISTORY, hot.source)
        assertEquals(listOf("史记", "左传"), hot.keys)
    }

    @Test
    fun `empty usage and history fall back to seed marked as fallback`() {
        val hot = DictHotResolver.resolve(usage = null, history = null)

        assertEquals(DictHotSource.SEED, hot.source)
        assertTrue(hot.keys.isNotEmpty())
        assertEquals(DictHotResolver.SEED_KEYS.take(DictLookupLimits.HOT_LIMIT), hot.keys)
    }

    @Test
    fun `usage fully duplicated by history falls through to history tier`() {
        val hot = DictHotResolver.resolve(
            usage = listOf("史记"),
            history = listOf("史记"),
        )

        assertEquals(DictHotSource.HISTORY, hot.source)
        assertEquals(listOf("史记"), hot.keys)
    }

    @Test
    fun `blank only usage and history resolve to non empty seed`() {
        val hot = DictHotResolver.resolve(
            usage = listOf("   ", "\u200B"),
            history = listOf("", "　"),
        )

        assertEquals(DictHotSource.SEED, hot.source)
        assertTrue(hot.keys.isNotEmpty())
    }

    @Test
    fun `seed keys are deduped within hot limit and order preserved`() {
        val hot = DictHotResolver.resolve(usage = emptyList(), history = emptyList(), limit = 5)

        assertEquals(DictHotSource.SEED, hot.source)
        assertEquals(5, hot.keys.size)
        assertEquals(DictHotResolver.SEED_KEYS.take(5), hot.keys)
        assertEquals(hot.keys.distinct(), hot.keys)
    }
}
