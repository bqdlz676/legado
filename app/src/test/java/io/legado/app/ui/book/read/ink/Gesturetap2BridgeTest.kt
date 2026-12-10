package io.legado.app.ui.book.read.ink

import io.legado.app.core.host.gesturetap2.Tap2Decision
import io.legado.app.core.host.gesturetap2.Tap2Mark
import io.legado.app.core.host.gesturetap2.Tap2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Gesturetap2Bridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：可点区域口径不变；core 偏移 / 类别作并行观测。
 * ② 确实走 core：点按经桥进入 core Host，类别 / 偏移 / 区域归属可观测。
 * ③ 差异边界：偏移取 max(|dx|,|dy|)；越 slop 记误触；时长非正拒收落 Failed。
 */
class Gesturetap2BridgeTest {

    private fun bridge() = Gesturetap2Bridge()

    @Test
    fun `容差内时长达标判长按`() {
        val b = bridge()
        b.press(
            downX = 0, downY = 0, downMs = 0L,
            upX = 0, upY = 0, upMs = 500L,
            regionX = 0, regionY = 0, regionW = 100, regionH = 100,
        )
        assertEquals(Tap2Decision.LONG_PRESS, b.decision())
        assertEquals(Tap2Mark.HOLD, b.lastMark())
        assertEquals(Tap2Stage.Ready, b.stage())
    }

    @Test
    fun `容差内时长不足判单击`() {
        val b = bridge()
        b.press(
            downX = 0, downY = 0, downMs = 0L,
            upX = 0, upY = 0, upMs = 100L,
            regionX = 0, regionY = 0, regionW = 100, regionH = 100,
        )
        assertEquals(Tap2Decision.SINGLE_TAP, b.decision())
        assertEquals(Tap2Mark.PLAIN, b.lastMark())
        assertTrue(b.state().insideRegion)
    }

    @Test
    fun `偏移越 slop 判误触并落降级态`() {
        val b = bridge()
        b.press(
            downX = 0, downY = 0, downMs = 0L,
            upX = 20, upY = 0, upMs = 100L,
            regionX = 0, regionY = 0, regionW = 100, regionH = 100,
        )
        assertEquals(Tap2Decision.ACCIDENTAL, b.decision())
        assertEquals(Tap2Mark.SLID, b.lastMark())
        assertEquals(Tap2Stage.Degraded, b.stage())
        assertEquals(20, b.state().offsetPx)
    }

    @Test
    fun `时长非正被拒收落 Failed`() {
        val b = bridge()
        b.press(
            downX = 0, downY = 0, downMs = 100L,
            upX = 0, upY = 0, upMs = 100L,
            regionX = 0, regionY = 0, regionW = 100, regionH = 100,
        )
        assertEquals(Tap2Stage.Failed, b.stage())
        assertEquals(Tap2Mark.INVALID, b.lastMark())
        assertFalse(b.state().insideRegion)
    }
}
