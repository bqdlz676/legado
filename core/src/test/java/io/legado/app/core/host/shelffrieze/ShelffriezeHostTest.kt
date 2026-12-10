package io.legado.app.core.host.shelffrieze

import io.legado.app.core.host.shelffrieze.FriezeSpec
import io.legado.app.core.host.shelffrieze.ShelffriezeEvent
import io.legado.app.core.host.shelffrieze.ShelffriezeHost
import io.legado.app.core.host.shelffrieze.ShelffriezeMark
import io.legado.app.core.host.shelffrieze.ShelffriezeStage
import io.legado.app.core.host.shelffrieze.ShelffriezeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐壁状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelffriezeHostTest {

    @Test
    fun `fresh host starts empty with zero narrative and no interruption`() {
        val h = ShelffriezeHost()
        assertEquals(ShelffriezeStage.Empty, h.stage)
        assertEquals(0f, h.state.narrative, 1e-4f)
        assertFalse(h.state.interrupted)
        assertEquals(40f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(1, h.state.spec.reliefBlockCount)
    }

    @Test
    fun `set height seeds condition and lands ready`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        assertEquals(ShelffriezeStage.Ready, h.stage)
        assertEquals(200f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(0.27083333f, h.state.narrative, 1e-4f)
        assertFalse(h.state.interrupted)
    }

    @Test
    fun `block count blends into narrative`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(12))
        assertEquals(0.5f, h.state.narrative, 1e-4f)
        assertTrue(h.state.interrupted)
    }

    @Test
    fun `height out of range clamps to bounds`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(10f))
        assertEquals(40f, h.state.spec.bandHeightMm, 1e-4f)
        h.dispatch(ShelffriezeEvent.SetHeight(500f))
        assertEquals(400f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelffriezeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `block count out of range clamps to bounds`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(0))
        assertEquals(1, h.state.spec.reliefBlockCount)
        h.dispatch(ShelffriezeEvent.SetBlocks(30))
        assertEquals(24, h.state.spec.reliefBlockCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `even block count flags interruption and counts it`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(4))
        assertTrue(h.state.interrupted)
        assertEquals(1, h.stats.interruptedCount)
        assertEquals(ShelffriezeMark.INTERRUPTED, h.lastMark)
        assertEquals(ShelffriezeStage.Degraded, h.stage)
    }

    @Test
    fun `odd block count does not interrupt`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(3))
        assertFalse(h.state.interrupted)
        assertEquals(0, h.stats.interruptedCount)
    }

    @Test
    fun `set blocks before height is rejected and stays empty`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetBlocks(5))
        assertEquals(ShelffriezeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffriezeMark.REJECTED, h.lastMark)
        assertEquals(1, h.state.spec.reliefBlockCount)
    }

    @Test
    fun `repeating same height and blocks is idempotent`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(6))
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(6))
        // 旧 was 为旧主件行为，当前实现已修正：两条重复事件各命中幂等（主件 ShelffriezeHost.kt:135-138、173-176），idempotentCount=2。
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelffriezeMark.IDEMPOTENT, h.lastMark)
        assertEquals(6, h.state.spec.reliefBlockCount)
    }

    @Test
    fun `resubmitting a clamped height still counts clamped not idempotent`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(10f))
        h.dispatch(ShelffriezeEvent.SetHeight(10f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `max terms reach full narrative`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(400f))
        h.dispatch(ShelffriezeEvent.SetBlocks(24))
        assertEquals(1f, h.state.narrative, 1e-4f)
        assertTrue(h.state.interrupted)
    }

    @Test
    fun `min terms keep minimal narrative`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(40f))
        h.dispatch(ShelffriezeEvent.SetBlocks(1))
        assertEquals(0.07083333f, h.state.narrative, 1e-4f)
        assertFalse(h.state.interrupted)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(100f))
        h.dispatch(ShelffriezeEvent.SetBlocks(8))
        h.dispatch(ShelffriezeEvent.Reset)
        assertEquals(ShelffriezeStage.Empty, h.stage)
        assertFalse(h.state.interrupted)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(Float.NaN))
        assertEquals(ShelffriezeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelffriezeEvent.SetBlocks(5))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffriezeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelffriezeStage.Failed, h.stage)
        h.dispatch(ShelffriezeEvent.Reset)
        assertEquals(ShelffriezeStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(10f))
        h.dispatch(ShelffriezeEvent.SetHeight(10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelffriezeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(FriezeSpec(40f, 1), h.state.spec)
    }

    // 主路径：壁高等于下限 40mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(40f))
        assertEquals(40f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(ShelffriezeMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：浮雕块数等于上限 24 块不钳制，不计 clamped。
    @Test
    fun `blocks equal upper bound clamps neither`() {
        val h = ShelffriezeHost()
        h.dispatch(ShelffriezeEvent.SetHeight(200f))
        h.dispatch(ShelffriezeEvent.SetBlocks(24))
        assertEquals(24, h.state.spec.reliefBlockCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
