package io.legado.app.ui.map.inspect

import io.legado.app.core.host.astromark.MarkStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 星等外观对照面板模型单测：状态流转 / 6.5 阈值边界 / 桥确实被调 / 空态 / Failed reason。
 *
 * 断言经 [MarkInspectModel] → [MarkInspectBridge] 打到 core [io.legado.app.core.host.astromark.AstromarkHost]；
 * 数值按 core 真实输出手算，改坏即红。本类不证明壳层既有 `SkyParams` 公式等价。
 */
class MarkInspectModelTest {

    private fun model(bridge: MarkInspectBridge = MarkInspectBridge()) = MarkInspectModel(bridge)

    @Test
    fun `ready mapping matches core radius opacity visibility`() {
        val m = model()
        val view = m.submit(listOf(StarInput("vega", "0.0")))
        assertEquals(MarkStage.Ready, view.stage)
        assertEquals(1, view.rows.size)
        val row = view.rows.first()
        assertEquals(14, row.radius)
        assertEquals(100, row.opacity)
        assertTrue(row.visible)
        assertNull(view.reason)
    }

    @Test
    fun `six point five visible limit boundary`() {
        val m = model()
        val view = m.submit(listOf(StarInput("limit", "6.5")))
        assertEquals(MarkStage.Ready, view.stage)
        assertTrue(view.rows.first().visible)
        assertEquals(1, view.visibleCount)
    }

    @Test
    fun `six point six falls invisible and empties when alone`() {
        val m = model()
        val view = m.submit(listOf(StarInput("dark", "6.6")))
        assertEquals(MarkStage.Empty, view.stage)
        assertFalse(view.rows.first().visible)
        assertEquals(1, view.invisibleCount)
    }

    @Test
    fun `bridge dispatch advances event total`() {
        val bridge = MarkInspectBridge()
        val m = model(bridge)
        assertEquals(0, bridge.stats().eventTotal)
        m.submit(listOf(StarInput("a", "2.0")))
        assertEquals(1, bridge.stats().eventTotal)
        m.submit(listOf(StarInput("b", "3.0")))
        assertEquals(2, bridge.stats().eventTotal)
    }

    @Test
    fun `empty submission yields empty state`() {
        val m = model()
        val view = m.submit(emptyList())
        assertEquals(MarkStage.Empty, view.stage)
        assertTrue(view.rows.isEmpty())
    }

    @Test
    fun `missing source surfaces failed reason`() {
        val m = model()
        val view = m.missing("星表缺失，无法装载")
        assertEquals(MarkStage.Failed, view.stage)
        assertTrue(view.reason?.contains("星表缺失") == true)
    }

    @Test
    fun `unparsable magnitude fails with reason`() {
        val m = model()
        val view = m.submit(listOf(StarInput("x", "abc")))
        assertEquals(MarkStage.Failed, view.stage)
        assertTrue(view.reason?.contains("星等无法解析") == true)
    }
}
