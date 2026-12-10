package io.legado.app.core.host.shelfpediment

import io.legado.app.core.host.shelfpediment.ShelfpedimentHost
import io.legado.app.core.host.shelfpediment.ShelfpedimentStats
import io.legado.app.core.host.shelfpediment.PedimentEvent
import io.legado.app.core.host.shelfpediment.PedimentMark
import io.legado.app.core.host.shelfpediment.PedimentStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfpediment 山花楣状态机纯 JVM 单测。
 *
 * 判据回源派单 W-555 §A：楣高钳 [50,900]、坡度钳 [5,60]、收势度公式、
 * 坡度 <10 压塌、同规格幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class ShelfpedimentHostTest {

    private fun readyHost(): ShelfpedimentHost {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(450f))
        host.accept(PedimentEvent.SetPitch(30))
        return host
    }

    // §A 初始态：未设楣高，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = ShelfpedimentHost()
        assertEquals(PedimentStage.Empty, host.stage())
        assertEquals(ShelfpedimentStats.Empty, host.stats())
    }

    // §A 判据①：楣高低于 50 钳到 50，计 clamped。
    @Test
    fun `height below lower bound clamps to fifty`() {
        val host = ShelfpedimentHost()
        val result = host.accept(PedimentEvent.SetHeight(10f))
        assertEquals(50f, result.state.spec.tympanumHeightMm, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(PedimentMark.CLAMPED, result.mark)
    }

    // §A 判据①：楣高高于 900 钳到 900，计 clamped。
    @Test
    fun `height above upper bound clamps to nine hundred`() {
        val host = ShelfpedimentHost()
        val result = host.accept(PedimentEvent.SetHeight(3000f))
        assertEquals(900f, result.state.spec.tympanumHeightMm, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据②：坡度低于 5 钳到 5，计 clamped。
    @Test
    fun `pitch below five clamps to five`() {
        val host = readyHost()
        val result = host.accept(PedimentEvent.SetPitch(0))
        assertEquals(5, result.state.spec.pitchDeg)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据②：坡度高于 60 钳到 60，计 clamped。
    @Test
    fun `pitch above sixty clamps to sixty`() {
        val host = readyHost()
        val result = host.accept(PedimentEvent.SetPitch(90))
        assertEquals(60, result.state.spec.pitchDeg)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据④：坡度小于 10 判定压塌，计 crushed。
    @Test
    fun `shallow pitch marks crushed`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(450f))
        val result = host.accept(PedimentEvent.SetPitch(8))
        assertTrue(result.state.crushed)
        assertEquals(1, host.stats().crushed.toInt())
    }

    // §A 判据③：满量程输入收势度封顶 1。
    @Test
    fun `poise reaches full mark at max inputs`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(900f))
        val result = host.accept(PedimentEvent.SetPitch(60))
        assertEquals(1f, result.state.poise, 0.0001f)
        assertFalse(result.state.crushed)
    }

    // §A 判据③：中值输入按公式 0.5*0.4 + 0.5*0.6 = 0.5。
    @Test
    fun `poise follows mid formula`() {
        val host = readyHost()
        assertEquals(0.5f, host.state().poise, 0.0001f)
    }

    // §A 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(PedimentEvent.SetHeight(450f))
        host.accept(PedimentEvent.SetPitch(30))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §A 判据⑥：Reset 回到未设楣高初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(PedimentEvent.Reset)
        assertEquals(PedimentStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §A 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(3000f))
        host.accept(PedimentEvent.SetPitch(30))
        assertEquals(PedimentStage.Degraded, host.stage())
    }

    // §A 判据⑥：发生压塌后宿主进入 Degraded。
    @Test
    fun `crushed state degrades stage`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(450f))
        host.accept(PedimentEvent.SetPitch(8))
        assertEquals(PedimentStage.Degraded, host.stage())
    }

    // §A 判据⑥：规格齐全且无钳制无压塌时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(PedimentStage.Ready, host.stage())
    }

    // §A 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(PedimentEvent.SetHeight(3000f))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "crushed", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §A 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(50f))
        host.accept(PedimentEvent.SetPitch(60))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §A 判据④边界：坡度恰为 10 不判压塌（严格小于）。
    @Test
    fun `pitch exactly ten does not crush`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(450f))
        val result = host.accept(PedimentEvent.SetPitch(10))
        assertFalse(result.state.crushed)
        assertEquals(0, host.stats().crushed.toInt())
    }

    // §A 边界兜底：非有限浮点输入进 Failed，带原因；Reset 可清出。
    @Test
    fun `non finite input falls back to failed then reset clears`() {
        val host = ShelfpedimentHost()
        val result = host.accept(PedimentEvent.SetHeight(Float.NaN))
        assertEquals(PedimentStage.Failed, host.stage())
        assertEquals(PedimentMark.FAILED, result.mark)
        assertNotNull(result.reason)
        host.accept(PedimentEvent.Reset)
        assertEquals(PedimentStage.Empty, host.stage())
    }

    // 主路径：楣高等于下限 50mm 不钳制，回读规格值，不计 clamped（压塌标记按在册闸门方向，不与 OK 绑定）。
    @Test
    fun `height equal lower bound clamps neither`() {
        val host = ShelfpedimentHost()
        val result = host.accept(PedimentEvent.SetHeight(50f))
        assertEquals(50f, result.state.spec.tympanumHeightMm, 0.0001f)
        assertEquals(0, host.stats().clamped.toInt())
    }

    // 边界：坡度等于上限 60° 不钳制，回读坡度，不计 clamped。
    @Test
    fun `pitch equal upper bound clamps neither`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(450f))
        val result = host.accept(PedimentEvent.SetPitch(60))
        assertEquals(60, result.state.spec.pitchDeg)
        assertEquals(0, host.stats().clamped.toInt())
    }

    @Test
    fun `repeated height event does not re-count crushed`() {
        val host = ShelfpedimentHost()
        host.accept(PedimentEvent.SetHeight(450f))
        host.accept(PedimentEvent.SetPitch(8))
        assertTrue(host.state().crushed)
        assertEquals(1, host.stats().crushed.toInt())
        host.accept(PedimentEvent.SetHeight(460f))
        assertTrue(host.state().crushed)
        assertEquals(1, host.stats().crushed.toInt())
    }
}
