package io.legado.app.core.host.tourmask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tourmask 遮罩挖孔状态机纯 JVM 单测。
 *
 * 判据回源 W752：四块遮罩带按屏减目标逐字对齐，圆角取短边一半封顶 24，
 * 越界钳位、负字段非法、零面积退化、复位清空、统计快照键名固定。
 * 断言按字段全等比对，改坏即红。
 */
class TourmaskHostTest {

    private fun hostWith(
        x: Int = 200,
        y: Int = 400,
        w: Int = 600,
        h: Int = 300,
        screenW: Int = 1080,
        screenH: Int = 1920,
    ): TourmaskHost {
        val host = TourmaskHost()
        host.accept(TourmaskEvent.Frame(TourmaskRect(x, y, w, h), screenW, screenH))
        return host
    }

    // 正例 · 居中目标：上下左右四块遮罩带逐字对齐，圆角封顶 24。
    @Test
    fun `frame splits four bands around centered target`() {
        val host = hostWith()
        val state = host.state()
        assertEquals(TourmaskBand(0, 0, 1080, 400), state.top)
        assertEquals(TourmaskBand(0, 700, 1080, 1220), state.bottom)
        assertEquals(TourmaskBand(0, 400, 200, 300), state.left)
        assertEquals(TourmaskBand(800, 400, 280, 300), state.right)
        assertEquals(24, state.cornerRadius)
        assertEquals(TourmaskStage.Ready, host.stage())
    }

    // 正例 · 短边 40：圆角取一半 20，未触封顶。
    @Test
    fun `radius half short side under cap`() {
        val host = hostWith(w = 80, h = 40, screenW = 800, screenH = 600)
        assertEquals(20, host.state().cornerRadius)
    }

    // 边界 · 目标贴左上角：上带与左带为零，下带右带补齐屏面。
    @Test
    fun `target at origin zeroes top and left bands`() {
        val host = hostWith(x = 0, y = 0, w = 300, h = 200, screenW = 800, screenH = 600)
        val state = host.state()
        assertEquals(0, state.top.height)
        assertEquals(0, state.left.width)
        assertEquals(TourmaskBand(0, 200, 800, 400), state.bottom)
        assertEquals(TourmaskBand(300, 0, 500, 200), state.right)
    }

    // 边界 · 目标占满整屏：四块遮罩带全部为零。
    @Test
    fun `full screen target leaves empty bands`() {
        val host = hostWith(x = 0, y = 0, w = 800, h = 600, screenW = 800, screenH = 600)
        val state = host.state()
        assertEquals(0, state.top.height)
        assertEquals(0, state.bottom.height)
        assertEquals(0, state.left.width)
        assertEquals(0, state.right.width)
    }

    // 边界 · 目标贴右缘：右带宽度为零。
    @Test
    fun `target touching right edge zeroes right band`() {
        val host = hostWith(x = 500, y = 100, w = 300, h = 200, screenW = 800, screenH = 600)
        assertEquals(0, host.state().right.width)
    }

    // 非法字段 · x 为负：主件 KDoc 口径为整帧驳回、不进快照，计 invalid；target 保持 null，stage 回 Empty。
    @Test
    fun `negative x clamped to zero`() {
        val host = hostWith(x = -50, y = 100, w = 200, h = 150, screenW = 800, screenH = 600)
        // 主件 29「目标坐标或尺寸为负整帧驳回」、80-84 守卫早退不置 target；refreshStage target==null 优先落 Empty（136-137）。
        assertEquals(1, host.stats().invalid)
        assertEquals(0, host.stats().clamped)
        assertEquals(null, host.state().target)
        assertEquals(TourmaskStage.Empty, host.stage())
    }

    // 钳位 · 右缘溢出：宽按剩余屏宽收窄到 100。
    @Test
    fun `right overflow trimmed to remaining width`() {
        val host = hostWith(x = 700, y = 100, w = 300, h = 150, screenW = 800, screenH = 600)
        assertEquals(100, host.state().target!!.width)
        assertEquals(0, host.state().right.width)
    }

    // 钳位 · 下缘溢出：高按剩余屏高收窄到 50。
    @Test
    fun `bottom overflow trimmed to remaining height`() {
        val host = hostWith(x = 100, y = 550, w = 200, h = 150, screenW = 800, screenH = 600)
        assertEquals(50, host.state().target!!.height)
        assertEquals(0, host.state().bottom.height)
    }

    // 非法 · 屏宽为 0：整帧驳回，快照保持 null，计 invalid。
    @Test
    fun `zero screen width rejected invalid`() {
        val host = TourmaskHost()
        val result = host.accept(TourmaskEvent.Frame(TourmaskRect(10, 10, 100, 100), 0, 600))
        assertEquals(TourmaskMark.INVALID, result.mark)
        assertNull(host.state().target)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 目标宽为负：整帧驳回，计 invalid。
    @Test
    fun `negative target width rejected invalid`() {
        val host = TourmaskHost()
        val result = host.accept(TourmaskEvent.Frame(TourmaskRect(10, 10, -10, 100), 800, 600))
        assertEquals(TourmaskMark.INVALID, result.mark)
        assertNull(host.state().target)
        assertEquals(1, host.stats().invalid)
    }

    // 退化 · 钳位后宽为 0：挖孔零面积，进入 Failed。
    @Test
    fun `zero area after clamp enters failed`() {
        val host = hostWith(x = 800, y = 100, w = 100, h = 150, screenW = 800, screenH = 600)
        assertEquals(0, host.state().target!!.width)
        assertEquals(TourmaskStage.Failed, host.stage())
        assertEquals(0, host.state().cornerRadius)
    }

    // 正例 · Reset 回到未收帧初始态；累计统计不清零。
    @Test
    fun `reset clears frame while stats retained`() {
        val host = hostWith()
        host.accept(TourmaskEvent.Reset)
        assertNull(host.state().target)
        assertEquals(TourmaskStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 非法 · 屏高为负：驳回并计 invalid。
    @Test
    fun `negative screen height rejected invalid`() {
        val host = TourmaskHost()
        val result = host.accept(TourmaskEvent.Frame(TourmaskRect(10, 10, 100, 100), 800, -6))
        assertEquals(TourmaskMark.INVALID, result.mark)
        assertEquals(1, host.stats().invalid)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWith()
        val stats = host.stats()
        assertFalse(TourmaskStats.Empty === stats)
        assertFalse(stats.snapshot().containsKey("top"))
        assertTrue(stats.snapshot().containsKey("bands"))
        assertEquals(0, TourmaskStats.Empty.snapshot()["rounded"])
    }

    // 主路径：屏尺寸恰为下限 1 等号，合法采纳，不判非法。
    @Test
    fun `screen min size equal lower bound valid`() {
        val host = TourmaskHost()
        val result = host.accept(TourmaskEvent.Frame(TourmaskRect(0, 0, 1, 1), 1, 1))
        assertEquals(TourmaskMark.OK, result.mark)
        assertTrue(host.state().target != null)
    }

    // 边界：屏宽恰为上限 4096 等号，不触发上限钳位，原样落账。
    @Test
    fun `screen max size equal upper bound not clamped`() {
        val host = TourmaskHost()
        host.accept(TourmaskEvent.Frame(TourmaskRect(10, 10, 100, 100), 4096, 4096))
        assertEquals(4096, host.state().screenW)
        assertEquals(4096, host.state().screenH)
    }
}
