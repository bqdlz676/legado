package io.legado.app.core.host.shelfperibolos

import io.legado.app.core.host.shelfperibolos.PeribolosEvent
import io.legado.app.core.host.shelfperibolos.PeribolosMark
import io.legado.app.core.host.shelfperibolos.PeribolosStage
import io.legado.app.core.host.shelfperibolos.ShelfperibolosHost
import io.legado.app.core.host.shelfperibolos.ShelfperibolosStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 外沿排布状态机单测：断言均为具体值——改坏行为即变红。 */
class ShelfperibolosHostTest {
    @Test
    fun `fresh host starts empty with zero columns`() {
        val h = ShelfperibolosHost()
        assertEquals(PeribolosStage.Empty, h.stage)
        assertEquals(0, h.state.columns)
        assertEquals(0f, h.state.outerMarginPx, 1e-6f)
    }
    @Test
    fun `pack three columns and split leftover equally`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(100f))
        h.dispatch(PeribolosEvent.SetSpine(20f))
        h.dispatch(PeribolosEvent.SetGap(10f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(3, h.state.columns)
        assertEquals(80f, h.state.occupiedPx, 1e-6f)
        assertEquals(10f, h.state.outerMarginPx, 1e-6f)
        assertEquals(PeribolosStage.Ready, h.stage)
    }
    @Test
    fun `partial leftover leaves two columns`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(70f))
        h.dispatch(PeribolosEvent.SetSpine(20f))
        h.dispatch(PeribolosEvent.SetGap(10f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(2, h.state.columns)
        // 占用 2×20+1×10=50，余量 70-50=20，左右均分留白 10。
        assertEquals(10f, h.state.outerMarginPx, 1e-6f)
    }
    @Test
    fun `exact fit consumes all width`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(80f))
        h.dispatch(PeribolosEvent.SetSpine(20f))
        h.dispatch(PeribolosEvent.SetGap(10f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(3, h.state.columns)
        assertEquals(0f, h.state.leftoverPx, 1e-6f)
    }
    @Test
    fun `half pixel leftover splits to twelve point five`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(105f))
        h.dispatch(PeribolosEvent.SetSpine(20f))
        h.dispatch(PeribolosEvent.SetGap(10f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(12.5f, h.state.outerMarginPx, 1e-6f)
    }
    @Test
    fun `canvas narrower than spine packs zero columns and is rejected`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(15f))
        h.dispatch(PeribolosEvent.SetSpine(20f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(0, h.state.columns)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PeribolosMark.REJECTED, h.lastMark)
    }
    @Test
    fun `negative spine clamps to one and counts clamped`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(100f))
        h.dispatch(PeribolosEvent.SetSpine(-3f))
        assertEquals(100f, h.state.occupiedPx, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PeribolosMark.CLAMPED, h.lastMark)
        assertEquals(PeribolosStage.Degraded, h.stage)
    }
    @Test
    fun `negative gap clamps to zero and packs spine only`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(100f))
        h.dispatch(PeribolosEvent.SetGap(-2f))
        h.dispatch(PeribolosEvent.Pack)
        // 未设书脊时 spine=SPINE_MIN=1，gap 钳 0；n=floor((100+0)/(1+0))=100，占用 100×1=100。
        assertEquals(100, h.state.columns)
        assertEquals(100f, h.state.occupiedPx, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }
    @Test
    fun `pack before canvas is rejected and stays empty`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(PeribolosStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }
    @Test
    fun `non finite canvas fails the host`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(Float.NaN))
        assertEquals(PeribolosStage.Failed, h.stage)
        assertEquals(PeribolosMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }
    @Test
    fun `reset keeps accumulated stats and empty snapshot baseline`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(100f))
        h.dispatch(PeribolosEvent.Pack)
        h.dispatch(PeribolosEvent.Reset)
        assertEquals(PeribolosStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(ShelfperibolosStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：书脊宽等于下限 1px 不钳制，落 10 列，不计 clamped。
    @Test
    fun `spine equal lower bound clamps neither`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(100f))
        h.dispatch(PeribolosEvent.SetSpine(1f))
        h.dispatch(PeribolosEvent.SetGap(10f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(10, h.state.columns)
        assertEquals(100f, h.state.occupiedPx, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：屏宽等于上限 4096px 不钳制，落 136 列，不计 clamped。
    @Test
    fun `canvas equal upper bound clamps neither`() {
        val h = ShelfperibolosHost()
        h.dispatch(PeribolosEvent.SetCanvas(4096f))
        h.dispatch(PeribolosEvent.SetSpine(20f))
        h.dispatch(PeribolosEvent.SetGap(10f))
        h.dispatch(PeribolosEvent.Pack)
        assertEquals(136, h.state.columns)
        assertEquals(4070f, h.state.occupiedPx, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
