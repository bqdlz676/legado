package io.legado.app.core.host.shelfspicatum

import io.legado.app.core.host.shelfspicatum.ShelfspicatumEvent
import io.legado.app.core.host.shelfspicatum.ShelfspicatumHost
import io.legado.app.core.host.shelfspicatum.ShelfspicatumMark
import io.legado.app.core.host.shelfspicatum.ShelfspicatumStage
import io.legado.app.core.host.shelfspicatum.ShelfspicatumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 麦穗饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfspicatumHostTest {

    @Test
    fun `fresh host starts empty with zero fullness and not sparse`() {
        val h = ShelfspicatumHost()
        assertEquals(ShelfspicatumStage.Empty, h.stage)
        assertEquals(0f, h.state.fullness, 1e-6f)
        assertFalse(h.state.sparse)
    }

    @Test
    fun `full ears and longest stalk computes full fullness`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(16))
        h.dispatch(ShelfspicatumEvent.SetStalk(800))
        assertEquals(1f, h.state.fullness, 1e-6f)
        assertEquals(ShelfspicatumStage.Ready, h.stage)
    }

    @Test
    fun `single ear and shortest stalk computes low fullness`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(1))
        h.dispatch(ShelfspicatumEvent.SetStalk(100))
        assertEquals(0.0813f, h.state.fullness, 1e-3f)
    }

    @Test
    fun `mid ears and mid stalk computes mid fullness`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        h.dispatch(ShelfspicatumEvent.SetStalk(450))
        assertEquals(0.5188f, h.state.fullness, 1e-3f)
    }

    @Test
    fun `ears three marks sparse and counts`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(3))
        assertTrue(h.state.sparse)
        assertEquals(1, h.stats.sparseCount)
        assertEquals(ShelfspicatumMark.SPARSE, h.lastMark)
        assertEquals(ShelfspicatumStage.Degraded, h.stage)
    }

    @Test
    fun `stalk event keeps sparse mark without double count`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(3))
        assertTrue(h.state.sparse)
        h.dispatch(ShelfspicatumEvent.SetStalk(400))
        assertTrue(h.state.sparse)
        assertEquals(1, h.stats.sparseCount)
    }

    @Test
    fun `ears four stays not sparse`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(4))
        assertFalse(h.state.sparse)
        assertEquals(0, h.stats.sparseCount)
    }

    @Test
    fun `ears below one clamps to one`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(0))
        assertEquals(1, h.state.spec.ears)
        assertEquals(1, h.stats.clampedCount)
        // clamp 到 1 后 ears<4 判 sparse，mark 优先级 sparse 先于 clamped。
        assertEquals(ShelfspicatumMark.SPARSE, h.lastMark)
        assertEquals(ShelfspicatumStage.Degraded, h.stage)
    }

    @Test
    fun `ears above sixteen clamps to sixteen`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(22))
        assertEquals(16, h.state.spec.ears)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stalk below one hundred clamps to one hundred`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        h.dispatch(ShelfspicatumEvent.SetStalk(60))
        assertEquals(100, h.state.spec.stalkMm)
        // 60 clamp 到下限 100，撞 stalk 初始值 100，幂等早退不计 clamped。
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `stalk above eight hundred clamps to eight hundred`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        h.dispatch(ShelfspicatumEvent.SetStalk(950))
        assertEquals(800, h.state.spec.stalkMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting stalk before ears stays empty and rejected`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetStalk(450))
        assertEquals(ShelfspicatumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfspicatumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical ears is idempotent`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        h.dispatch(ShelfspicatumEvent.SetStalk(450))
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfspicatumMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical stalk is idempotent`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        h.dispatch(ShelfspicatumEvent.SetStalk(450))
        h.dispatch(ShelfspicatumEvent.SetStalk(450))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfspicatumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(0))
        h.dispatch(ShelfspicatumEvent.SetStalk(950))
        h.dispatch(ShelfspicatumEvent.Reset)
        assertEquals(ShelfspicatumStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(22))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfspicatumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：穗数等于下限 1 不钳制，回读穗数，不计 clamped。
    @Test
    fun `ears equal lower bound clamps neither`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(1))
        assertEquals(1, h.state.spec.ears)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：秆长等于上限 800mm 不钳制，回读秆长，不计 clamped。
    @Test
    fun `stalk equal upper bound clamps neither`() {
        val h = ShelfspicatumHost()
        h.dispatch(ShelfspicatumEvent.SetEars(8))
        h.dispatch(ShelfspicatumEvent.SetStalk(800))
        assertEquals(800, h.state.spec.stalkMm)
        assertEquals(0, h.stats.clampedCount)
    }
}
