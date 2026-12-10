package io.legado.app.core.host.shelfcrepidoma

import io.legado.app.core.host.shelfcrepidoma.ShelfcrepidomaHost
import io.legado.app.core.host.shelfcrepidoma.ShelfcrepidomaStats
import io.legado.app.core.host.shelfcrepidoma.CrepidomaEvent
import io.legado.app.core.host.shelfcrepidoma.CrepidomaMark
import io.legado.app.core.host.shelfcrepidoma.CrepidomaStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfcrepidoma 台基石阶状态机纯 JVM 单测。
 *
 * 判据回源派单 W-561 §A：steps 钳 [1,9]、totalHeightMm 钳 [80,1600]、
 * stepperMm 整数除法、稳固度公式、stepperMm > 220 过陡、同规格幂等、四态显式。
 * 断言按字段全等比对，改坏即红。
 */
class ShelfcrepidomaHostTest {

    private fun readyHost(): ShelfcrepidomaHost {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(3))
        host.accept(CrepidomaEvent.SetHeight(600))
        return host
    }

    // §A 初始态：未设台阶，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = ShelfcrepidomaHost()
        assertEquals(CrepidomaStage.Empty, host.stage())
        assertEquals(ShelfcrepidomaStats.Empty, host.stats())
    }

    // §A 判据①：层数低于 1 钳到 1，计 clamped。
    @Test
    fun `steps below one clamps to one`() {
        val host = ShelfcrepidomaHost()
        val result = host.accept(CrepidomaEvent.SetSteps(0))
        assertEquals(1, result.state.spec.steps)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(CrepidomaMark.CLAMPED, result.mark)
    }

    // §A 判据①：层数高于 9 钳到 9，计 clamped。
    @Test
    fun `steps above nine clamps to nine`() {
        val host = readyHost()
        val result = host.accept(CrepidomaEvent.SetSteps(20))
        assertEquals(9, result.state.spec.steps)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据②：总高低于 80 钳到 80，计 clamped。
    @Test
    fun `height below lower bound clamps to eighty`() {
        val host = ShelfcrepidomaHost()
        val result = host.accept(CrepidomaEvent.SetHeight(40))
        assertEquals(80, result.state.spec.totalHeightMm)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据②：总高于 1600 钳到 1600，计 clamped。
    @Test
    fun `height above upper bound clamps to sixteen hundred`() {
        val host = ShelfcrepidomaHost()
        val result = host.accept(CrepidomaEvent.SetHeight(3000))
        assertEquals(1600, result.state.spec.totalHeightMm)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据③：满小单阶输入稳固度封顶 1。
    @Test
    fun `steadiness reaches full mark at small stepper`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(9))
        val result = host.accept(CrepidomaEvent.SetHeight(80))
        assertEquals(1f, result.state.steadiness, 0.0001f)
        assertFalse(result.state.steep)
    }

    // §A 判据③：中值单阶 200，稳固度 160/200 = 0.8。
    @Test
    fun `steadiness follows mid formula`() {
        val host = readyHost()
        assertEquals(0.8f, host.state().steadiness, 0.0001f)
        assertFalse(host.state().steep)
    }

    // §A 判据④：单阶 300 大于 220 判过陡，计 steep。
    @Test
    fun `tall stepper marks steep`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(1))
        val result = host.accept(CrepidomaEvent.SetHeight(300))
        assertTrue(result.state.steep)
        assertEquals(1, host.stats().steep.toInt())
        assertEquals(CrepidomaMark.STEEP, result.mark)
    }

    @Test
    fun `steps dispatch after steep height does not double count steep`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetHeight(300))
        host.accept(CrepidomaEvent.SetSteps(1))
        assertEquals(1, host.stats().steep.toInt())
        host.accept(CrepidomaEvent.SetSteps(2))
        assertEquals(1, host.stats().steep.toInt())
    }

    // §A 判据④：单阶恰为 220 不过陡；221 过陡（严格大于）。
    @Test
    fun `steep boundary stays off at two twenty`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(1))
        val atLimit = host.accept(CrepidomaEvent.SetHeight(220))
        assertFalse(atLimit.state.steep)
        val above = host.accept(CrepidomaEvent.SetHeight(221))
        assertTrue(above.state.steep)
    }

    // §A 判据③：单阶 1600 时稳固度 160/1600 = 0.1。
    @Test
    fun `steadiness drops to tenth at tall stepper`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(1))
        val result = host.accept(CrepidomaEvent.SetHeight(1600))
        assertEquals(0.1f, result.state.steadiness, 0.0001f)
    }

    // §A 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(CrepidomaEvent.SetSteps(3))
        host.accept(CrepidomaEvent.SetHeight(600))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §A 判据⑥：Reset 回到未设台阶初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(CrepidomaEvent.Reset)
        assertEquals(CrepidomaStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §A 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetHeight(3000))
        host.accept(CrepidomaEvent.SetSteps(3))
        assertEquals(CrepidomaStage.Degraded, host.stage())
    }

    // §A 判据⑥：发生过陡后宿主进入 Degraded。
    @Test
    fun `steep state degrades stage`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(1))
        host.accept(CrepidomaEvent.SetHeight(300))
        assertEquals(CrepidomaStage.Degraded, host.stage())
    }

    // §A 判据⑥：规格齐全且无钳制无过陡时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(CrepidomaStage.Ready, host.stage())
    }

    // §A 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(CrepidomaEvent.SetHeight(3000))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "steep", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §A 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(3))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §A 判据⑤：次字段缺失时重复同值不计幂等。
    @Test
    fun `single repeated field is not idempotent`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(3))
        host.accept(CrepidomaEvent.SetSteps(3))
        assertEquals(0, host.stats().idempotent.toInt())
    }

    // §A 判据①：层数等于下限 1 不钳制，不计 clamped。
    @Test
    fun `steps equal lower bound clamps neither`() {
        val host = ShelfcrepidomaHost()
        val result = host.accept(CrepidomaEvent.SetSteps(1))
        assertEquals(1, result.state.spec.steps)
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §A 判据②：总高等于上限 1600mm 不钳制，不计 clamped。
    @Test
    fun `height equal upper bound clamps neither`() {
        val host = ShelfcrepidomaHost()
        host.accept(CrepidomaEvent.SetSteps(1))
        val result = host.accept(CrepidomaEvent.SetHeight(1600))
        assertEquals(1600, result.state.spec.totalHeightMm)
        assertEquals(0, host.stats().clamped.toInt())
    }
}
