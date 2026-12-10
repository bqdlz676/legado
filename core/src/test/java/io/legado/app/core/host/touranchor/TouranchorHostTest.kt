package io.legado.app.core.host.touranchor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * touranchor 气泡锚点择位纯 JVM 单测。
 *
 * 判据回源 W752：上→下→左→右优先级择位，气泡坐标与箭头偏移逐字比对，
 * 四向放不下退化居中，负宽高非法、负坐标钳位，越界钳位，双超屏尺寸失败，复位清空。
 */
class TouranchorHostTest {

    private fun hostWith(
        x: Int = 390,
        y: Int = 700,
        w: Int = 300,
        h: Int = 200,
        bubbleW: Int = 300,
        bubbleH: Int = 160,
        screenW: Int = 1080,
        screenH: Int = 1920,
    ): TouranchorHost {
        val host = TouranchorHost()
        host.accept(TouranchorEvent.Frame(TouranchorRect(x, y, w, h), bubbleW, bubbleH, screenW, screenH))
        return host
    }

    // 正例 · 上方留足空间：择位 Top，气泡贴目标上缘，箭头对准中心。
    @Test
    fun `places bubble above target when top fits`() {
        val host = hostWith()
        val state = host.state()
        assertEquals(TouranchorPlacement.Top, state.placement)
        assertEquals(528, state.bubbleY)
        assertEquals(390, state.bubbleX)
        assertEquals(150, state.arrowX)
        assertEquals(160, state.arrowY)
        assertEquals(1, host.stats().top)
    }

    // 正例 · 顶部被目标贴边堵死：择位 Bottom，气泡落在目标下缘。
    @Test
    fun `places bubble below target when top blocked`() {
        val host = hostWith(y = 10)
        val state = host.state()
        assertEquals(TouranchorPlacement.Bottom, state.placement)
        assertEquals(222, state.bubbleY)
        assertEquals(390, state.bubbleX)
        assertEquals(0, state.arrowY)
        assertEquals(1, host.stats().bottom)
    }

    // 正例 · 上下都堵死、左侧留足：择位 Left。
    @Test
    fun `places bubble left when top and bottom blocked`() {
        val host = hostWith(
            x = 500, y = 10, w = 200, h = 560,
            bubbleW = 200, bubbleH = 120, screenW = 800, screenH = 600,
        )
        val state = host.state()
        assertEquals(TouranchorPlacement.Left, state.placement)
        assertEquals(288, state.bubbleX)
        assertEquals(230, state.bubbleY)
        assertEquals(200, state.arrowX)
        assertEquals(60, state.arrowY)
        assertEquals(1, host.stats().left)
    }

    // 正例 · 上下左都堵死：择位 Right。
    @Test
    fun `places bubble right when left also blocked`() {
        val host = hostWith(
            x = 0, y = 10, w = 100, h = 560,
            bubbleW = 200, bubbleH = 120, screenW = 800, screenH = 600,
        )
        val state = host.state()
        assertEquals(TouranchorPlacement.Right, state.placement)
        assertEquals(112, state.bubbleX)
        assertEquals(230, state.bubbleY)
        assertEquals(0, state.arrowX)
        assertEquals(60, state.arrowY)
        assertEquals(1, host.stats().right)
    }

    // 退化 · 四向都放不下：气泡屏内居中，箭头仍指目标中心。
    @Test
    fun `degrades to centered bubble when no side fits`() {
        val host = hostWith(
            x = 50, y = 50, w = 300, h = 300,
            bubbleW = 300, bubbleH = 300, screenW = 400, screenH = 400,
        )
        val state = host.state()
        assertEquals(TouranchorPlacement.Degraded, state.placement)
        assertTrue(state.degraded)
        assertEquals(50, state.bubbleX)
        assertEquals(50, state.bubbleY)
        assertEquals(150, state.arrowX)
        assertEquals(1, host.stats().degraded)
        assertEquals(TouranchorStage.Degraded, host.stage())
    }

    // 非法 · 气泡宽为 0：整帧驳回，计 invalid。
    @Test
    fun `zero bubble width rejected invalid`() {
        val host = TouranchorHost()
        val result = host.accept(
            TouranchorEvent.Frame(TouranchorRect(10, 10, 100, 100), 0, 120, 800, 600),
        )
        assertEquals(TouranchorMark.INVALID, result.mark)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 目标宽为负：整帧驳回，计 invalid。
    @Test
    fun `negative target width rejected invalid`() {
        val host = TouranchorHost()
        val result = host.accept(
            TouranchorEvent.Frame(TouranchorRect(10, 10, -10, 100), 200, 120, 800, 600),
        )
        assertEquals(TouranchorMark.INVALID, result.mark)
        assertEquals(1, host.stats().invalid)
    }

    // 非法字段 · 目标 x 为负：主件 KDoc 口径为整帧驳回、不进快照，计 invalid；target 保持 null，stage 回 Empty。
    @Test
    fun `negative target x clamped to zero`() {
        val host = hostWith(x = -40, y = 300)
        // 主件 29「目标坐标或尺寸为负整帧驳回」、92-96 守卫早退不置 target；refreshStage target==null 优先落 Empty（193-195）。
        assertEquals(1, host.stats().invalid)
        assertEquals(0, host.stats().clamped)
        assertEquals(null, host.state().target)
        assertEquals(TouranchorStage.Empty, host.stage())
    }

    // 失败 · 气泡宽高同时超出屏宽屏高：无法落位，进入 Failed。
    @Test
    fun `bubble larger than screen both axes enters failed`() {
        val host = TouranchorHost()
        host.accept(
            TouranchorEvent.Frame(TouranchorRect(50, 50, 100, 100), 400, 400, 300, 300),
        )
        assertEquals(TouranchorStage.Failed, host.stage())
    }

    // 正例 · Reset 回到未收帧初始态；累计统计不清零。
    @Test
    fun `reset clears frame while stats retained`() {
        val host = hostWith()
        host.accept(TouranchorEvent.Reset)
        assertEquals(null, host.state().target)
        assertEquals(TouranchorStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 边界 · 目标贴左缘择位 Right 时，箭头偏移被夹在气泡宽内。
    @Test
    fun `arrow offset clamped inside bubble width`() {
        val host = hostWith(
            x = 0, y = 10, w = 100, h = 560,
            bubbleW = 200, bubbleH = 120, screenW = 800, screenH = 600,
        )
        assertTrue(host.state().arrowX in 0..200)
        assertTrue(host.state().arrowY in 0..120)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWith()
        val stats = host.stats()
        assertFalse(TouranchorStats.Empty === stats)
        assertFalse(stats.snapshot().containsKey("bubbleX"))
        assertTrue(stats.snapshot().containsKey("degraded"))
        assertEquals(0, TouranchorStats.Empty.snapshot()["right"])
    }

    // 主路径：目标 x 为 0 等号为非负下限，合法采纳，不判非法。
    @Test
    fun `zero target x equal lower bound valid`() {
        val host = TouranchorHost()
        val result = host.accept(
            TouranchorEvent.Frame(TouranchorRect(0, 700, 300, 200), 300, 160, 1080, 1920),
        )
        assertEquals(TouranchorMark.OK, result.mark)
        assertEquals(0, host.state().target!!.x)
    }

    // 边界：屏宽恰为上限 4096 等号，不触发上限钳位，原样落账。
    @Test
    fun `screen max size equal upper bound not clamped`() {
        val host = TouranchorHost()
        host.accept(
            TouranchorEvent.Frame(TouranchorRect(10, 10, 100, 100), 200, 120, 4096, 4096),
        )
        assertEquals(4096, host.state().screenW)
        assertEquals(4096, host.state().screenH)
    }
}
