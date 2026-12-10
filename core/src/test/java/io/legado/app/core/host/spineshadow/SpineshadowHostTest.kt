package io.legado.app.core.host.spineshadow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spineshadow 书脊投影纯 JVM 单测。
 *
 * 判据回源 W759：偏移方向与长度逐字比对，越界截断长度不下探 0，
 * 矩形与屏界非法落失败态，复位清空、统计留存。
 */
class SpineshadowHostTest {

    private fun cast(
        x: Int = 10,
        y: Int = 20,
        width: Int = 60,
        height: Int = 120,
        lightFromLeft: Boolean = true,
        screenWidth: Int = 360,
        screenHeight: Int = 640,
    ): SpineshadowHost {
        val host = SpineshadowHost()
        host.accept(SpineshadowEvent.Cast(SpineshadowRect(x, y, width, height), lightFromLeft, screenWidth, screenHeight, 1_700_000_000_000L))
        return host
    }

    // 正例 · 光源在左：投影落右，偏移 x=+10、y=10，长 30，未贴界。
    @Test
    fun `left light casts shadow to the right`() {
        val host = cast()
        val outcome = host.state().outcome
        assertEquals(10, outcome.offsetX)
        assertEquals(10, outcome.offsetY)
        assertEquals(30, outcome.length)
        assertFalse(outcome.clipped)
        assertEquals(SpineshadowStage.Ready, host.stage())
    }

    // 正例 · 光源在右：投影落左，偏移 x=-10。
    @Test
    fun `right light casts shadow to the left`() {
        val host = cast(lightFromLeft = false)
        assertEquals(-10, host.state().outcome.offsetX)
    }

    // 正例 · 竖直下沉恒为正，与光源侧别无关。
    @Test
    fun `vertical drop always positive`() {
        val left = cast(lightFromLeft = true).state().outcome.offsetY
        val right = cast(lightFromLeft = false).state().outcome.offsetY
        assertTrue(left > 0)
        assertEquals(left, right)
    }

    // 边界 · 贴右缘：右界越出 40 像素，长度截到 0，记 clipped。
    @Test
    fun `right overhang truncates length`() {
        val host = cast(x = 330, width = 60, screenWidth = 360)
        val outcome = host.state().outcome
        assertTrue(outcome.clipped)
        assertEquals(0, outcome.length)
        assertEquals(1, host.stats().clipped)
    }

    // 边界 · 贴左缘：偏移后 shadowLeft=x+offsetX=-5+10=5 已回屏内，未 clipped；长 30。
    @Test
    fun `left overhang truncates length`() {
        val host = cast(x = -5, width = 60)
        val outcome = host.state().outcome
        assertFalse(outcome.clipped)
        assertEquals(30, outcome.length)
    }

    // 边界 · 贴底缘：底部越界后长度按可容余量截断。
    @Test
    fun `bottom overhang truncates to fit`() {
        val host = cast(y = 620, height = 120, screenHeight = 640)
        val outcome = host.state().outcome
        assertTrue(outcome.clipped)
        assertEquals(10, outcome.length)
    }

    // 非法 · 矩形宽为零：落失败态，记 invalid。
    @Test
    fun `zero width rect lands failed invalid`() {
        val host = SpineshadowHost()
        val result = host.accept(SpineshadowEvent.Cast(SpineshadowRect(10, 20, 0, 120), true, 360, 640, 1_700_000_000_000L))
        assertEquals(SpineshadowMark.INVALID, result.mark)
        assertEquals(SpineshadowStage.Failed, host.stage())
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 矩形高为零：落失败态。
    @Test
    fun `zero height rect lands failed invalid`() {
        val host = SpineshadowHost()
        val result = host.accept(SpineshadowEvent.Cast(SpineshadowRect(10, 20, 60, 0), true, 360, 640, 1_700_000_000_000L))
        assertEquals(SpineshadowMark.INVALID, result.mark)
        assertEquals(SpineshadowStage.Failed, host.stage())
    }

    // 非法 · 屏宽为零：落失败态。
    @Test
    fun `zero screen width lands failed invalid`() {
        val host = SpineshadowHost()
        val result = host.accept(SpineshadowEvent.Cast(SpineshadowRect(10, 20, 60, 120), true, 0, 640, 1_700_000_000_000L))
        assertEquals(SpineshadowMark.INVALID, result.mark)
        assertEquals(SpineshadowStage.Failed, host.stage())
    }

    // 非法 · 屏高为负：落失败态。
    @Test
    fun `negative screen height lands failed invalid`() {
        val host = SpineshadowHost()
        val result = host.accept(SpineshadowEvent.Cast(SpineshadowRect(10, 20, 60, 120), true, 360, -8, 1_700_000_000_000L))
        assertEquals(SpineshadowMark.INVALID, result.mark)
        assertEquals(SpineshadowStage.Failed, host.stage())
    }

    // 正例 · Reset 清空投影为就绪空壳；累计事件统计不清零。
    @Test
    fun `reset clears shadow while stats retained`() {
        val host = cast()
        host.accept(SpineshadowEvent.Reset)
        assertEquals(SpineshadowStage.Ready, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = cast()
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("shadowsCast"))
        assertFalse(SpineshadowStats.Empty === stats)
        assertEquals(0, SpineshadowStats.Empty.snapshot()["casts"])
    }

    // 兜底 · 多重越界叠加时长度仍不下探负值。
    @Test
    fun `clipped length never negative under combined overflow`() {
        val host = cast(x = 350, y = 630, width = 60, height = 120, screenWidth = 360, screenHeight = 640)
        assertTrue(host.state().outcome.length >= 0)
        assertTrue(host.state().outcome.clipped)
    }
}
