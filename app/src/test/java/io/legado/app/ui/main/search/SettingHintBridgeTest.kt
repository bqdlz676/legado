package io.legado.app.ui.main.search

import io.legado.app.core.host.settinghint.HintCandidate
import io.legado.app.core.host.settinghint.HintSource
import io.legado.app.core.host.settinghint.HintStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 固定时钟桩：不读系统钟。 */
private class SettingFixedClock(private val ms: Long) : ClockPort {
    override fun nowMillis(): Long = ms
}

/**
 * [SettingHintBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：混排截断上限默认取 app 既有热门档常量。
 * ② 确实走 core：候选 / 访问经桥进入 core Host，来源档位与访问计数可观测。
 * ③ 差异边界：未命中候选不进上屏；最近访问并入混排；数据缺失落 Failed。
 */
class SettingHintBridgeTest {

    private fun bridge() = SettingHintBridge(SettingFixedClock(1_000L))

    @Test
    fun `混排截断上限默认对齐 app 既有热门档常量`() {
        val b = bridge()
        assertEquals(SearchTokens.HOT_LIMIT, b.maxResults())
    }

    @Test
    fun `候选进入 core 后前缀档位与上屏序列可观测`() {
        val b = bridge()
        b.input("设置")
        b.supply(listOf(HintCandidate("设置项", "szx", "")))
        assertEquals(1, b.ranked().size)
        assertEquals(HintSource.PREFIX, b.sourceOf(b.ranked().first()))
        assertEquals(HintStage.Ready, b.stage())
    }

    @Test
    fun `最近访问并入混排并计访问次数`() {
        val b = bridge()
        b.input("设置")
        b.visit("设置项")
        b.supply(emptyList())
        assertEquals(1L, b.stats().visits)
        assertEquals(HintSource.RECENT, b.ranked().first().source)
    }

    @Test
    fun `未命中候选不进上屏清单`() {
        val b = bridge()
        b.input("设置")
        b.supply(listOf(HintCandidate("别的词", "bdc", "")))
        assertTrue(b.ranked().isEmpty())
    }

    @Test
    fun `数据缺失回执进入 Failed 态`() {
        val b = bridge()
        b.failure("no-source")
        assertEquals(HintStage.Failed, b.stage())
    }
}
