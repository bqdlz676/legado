package io.legado.app.ui.map.chronicle

import io.legado.app.core.host.chronoscan.ScanStage
import io.legado.app.core.host.omenread.ReadStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编年 / 谶兆查阅面板模型单测：状态流转 / 年份排序 / 桥确实被调 / 空态 / Failed reason。
 *
 * 断言经 [ChronicleModel] → [ChronicleBridge] 打到 core
 * [io.legado.app.core.host.chronoscan.ChronoscanHost] /
 * [io.legado.app.core.host.omenread.OmenreadHost]；数值按 core 真实输出手算，改坏即红。
 */
class ChronicleModelTest {

    private class FakeClock(var now: Long) : ClockPort {
        override fun nowMillis(): Long = now
    }

    private fun model(bridge: ChronicleBridge = ChronicleBridge(FakeClock(0L))) =
        ChronicleModel(bridge)

    @Test
    fun `ready chronicle sorts events by year ascending`() {
        val m = model()
        val view = m.submitChronicle(
            listOf(
                ChronicleEventInput("b", "东周", "-770"),
                ChronicleEventInput("a", "西周", "-1046"),
                ChronicleEventInput("c", "春秋", "-722"),
            ),
        )
        assertEquals(ScanStage.Ready, view.stage)
        assertEquals(listOf("西周", "东周", "春秋"), view.rows.map { it.label })
    }

    @Test
    fun `empty submission yields empty state`() {
        val m = model()
        val view = m.submitChronicle(emptyList())
        assertEquals(ScanStage.Empty, view.stage)
        assertTrue(view.rows.isEmpty())
    }

    @Test
    fun `duplicate id degrades and dedupes`() {
        val m = model()
        val view = m.submitChronicle(
            listOf(
                ChronicleEventInput("x", "甲", "-100"),
                ChronicleEventInput("x", "乙", "-99"),
            ),
        )
        assertEquals(ScanStage.Degraded, view.stage)
        assertEquals(1, view.deduped)
    }

    @Test
    fun `bridge dispatch advances chronicle event total`() {
        val bridge = ChronicleBridge(FakeClock(0L))
        val m = model(bridge)
        m.submitChronicle(listOf(ChronicleEventInput("a", "甲", "-100")))
        assertEquals(1, bridge.chronicleStats().eventTotal)
        m.submitChronicle(listOf(ChronicleEventInput("b", "乙", "-99")))
        assertEquals(2, bridge.chronicleStats().eventTotal)
    }

    @Test
    fun `omen ready hits omen word with context bonus`() {
        val m = model()
        val view = m.analyzeOmen("彗星见")
        assertEquals(ReadStage.Ready, view.stage)
        assertEquals("彗星", view.rows.first().lemma)
        assertEquals(95, view.rows.first().confidence)
        assertEquals(1, view.scoredCount)
    }

    @Test
    fun `omen empty paragraph yields empty`() {
        val m = model()
        val view = m.analyzeOmen("")
        assertEquals(ReadStage.Empty, view.stage)
        assertTrue(view.rows.isEmpty())
    }

    @Test
    fun `omen missing lexicon surfaces failed reason`() {
        val m = model()
        val view = m.omenMissing("词表缺失，无法装载")
        assertEquals(ReadStage.Failed, view.stage)
        assertTrue(view.reason?.contains("词表缺失") == true)
    }

    @Test
    fun `omen no hit yields empty`() {
        val m = model()
        val view = m.analyzeOmen("今日天气晴朗")
        assertEquals(ReadStage.Empty, view.stage)
        assertTrue(view.rows.isEmpty())
    }
}
