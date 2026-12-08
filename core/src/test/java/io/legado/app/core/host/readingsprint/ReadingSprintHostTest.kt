package io.legado.app.core.host.readingsprint

import io.legado.app.core.host.readingsprint.ReadingSprintEvent
import io.legado.app.core.host.readingsprint.ReadingSprintHost
import io.legado.app.core.host.readingsprint.ReadingSprintMark
import io.legado.app.core.host.readingsprint.ReadingSprintStage
import io.legado.app.core.host.readingsprint.ReadingSprintStats
import io.legado.app.core.host.readingsprint.SprintGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingsprint 阅读冲刺状态机纯 JVM 单测。
 *
 * 判据回源派单 W-419 §B：阶段封闭、计时累加口径、阶段推进、非正计时驳回、
 * 跳过休息门槛、双字段钳制、四态显式。断言按字段全等比对，改坏即红。
 */
class ReadingSprintHostTest {

    private fun hostWithGoal(
        rounds: Int = 2,
        minutesPerRound: Int = 5,
        breakMinutes: Int = 5,
    ): ReadingSprintHost {
        val host = ReadingSprintHost()
        host.accept(ReadingSprintEvent.Start(SprintGoal(rounds, minutesPerRound, breakMinutes)))
        return host
    }

    // §B 判据①：Start 后进入 FOCUS，第 1 轮，已耗 0。
    @Test
    fun `start begins focus round one`() {
        val host = hostWithGoal()
        assertEquals("FOCUS", host.state().phase)
        assertEquals(1, host.state().round)
        assertEquals(0L, host.state().elapsedMs)
    }

    // §B 判据②：FOCUS 态 Tick 正数累加 elapsedMs。
    @Test
    fun `tick accumulates in focus`() {
        val host = hostWithGoal()
        host.accept(ReadingSprintEvent.Tick(12_000L))
        assertEquals(12_000L, host.state().elapsedMs)
    }

    // §B 判据②：IDLE 态 Tick 被忽略，计 noop。
    @Test
    fun `tick in idle is noop`() {
        val host = ReadingSprintHost()
        val result = host.accept(ReadingSprintEvent.Tick(5_000L))
        assertEquals(ReadingSprintMark.NOOP, result.mark)
        assertEquals(1, host.stats().noop)
        assertEquals(0L, host.state().elapsedMs)
    }

    // §B 判据②：DONE 态 Tick 被忽略，计 noop。
    @Test
    fun `tick in done is noop`() {
        val host = hostWithGoal(rounds = 1, minutesPerRound = 5)
        host.accept(ReadingSprintEvent.Tick(300_000L))
        assertEquals("DONE", host.state().phase)
        val result = host.accept(ReadingSprintEvent.Tick(5_000L))
        assertEquals(ReadingSprintMark.NOOP, result.mark)
        assertEquals(1, host.stats().noop)
    }

    // §B 判据④：FOCUS 态 deltaMs ≤ 0 被拒，计时不变，计 rejected。
    @Test
    fun `tick non positive rejected`() {
        val host = hostWithGoal()
        val result = host.accept(ReadingSprintEvent.Tick(0L))
        assertEquals(ReadingSprintMark.REJECTED, result.mark)
        val negative = host.accept(ReadingSprintEvent.Tick(-3L))
        assertEquals(ReadingSprintMark.REJECTED, negative.mark)
        assertEquals(2, host.stats().rejected)
        assertEquals(0L, host.state().elapsedMs)
    }

    // §B 判据③：FOCUS 满一轮时长转入 BREAK，计 advanced。
    @Test
    fun `focus full duration transitions to break`() {
        val host = hostWithGoal(rounds = 2, minutesPerRound = 5)
        val result = host.accept(ReadingSprintEvent.Tick(300_000L))
        assertEquals(ReadingSprintMark.ADVANCED, result.mark)
        assertEquals("BREAK", host.state().phase)
        assertEquals(1, host.stats().advanced)
        assertEquals(0L, host.state().elapsedMs)
    }

    // §B 判据③：BREAK 满休息时长转入下一轮 FOCUS，轮次 +1。
    @Test
    fun `break full duration transitions to next focus`() {
        val host = hostWithGoal(rounds = 2, minutesPerRound = 5, breakMinutes = 5)
        host.accept(ReadingSprintEvent.Tick(300_000L))
        host.accept(ReadingSprintEvent.Tick(300_000L))
        assertEquals("FOCUS", host.state().phase)
        assertEquals(2, host.state().round)
    }

    // §B 判据③：最后一轮 FOCUS 结束转入 DONE。
    @Test
    fun `last focus ends to done`() {
        val host = hostWithGoal(rounds = 1, minutesPerRound = 5)
        host.accept(ReadingSprintEvent.Tick(300_000L))
        assertEquals("DONE", host.state().phase)
        assertEquals(1, host.state().round)
    }

    // §B 判据⑤：BREAK 态 SkipBreak 直接进下一轮 FOCUS。
    @Test
    fun `skip break in break advances focus`() {
        val host = hostWithGoal(rounds = 2, minutesPerRound = 5)
        host.accept(ReadingSprintEvent.Tick(300_000L))
        val result = host.accept(ReadingSprintEvent.SkipBreak)
        assertEquals(ReadingSprintMark.ADVANCED, result.mark)
        assertEquals("FOCUS", host.state().phase)
        assertEquals(2, host.state().round)
    }

    // §B 判据⑤：非 BREAK 态 SkipBreak 被拒，计 rejected。
    @Test
    fun `skip break outside break rejected`() {
        val host = ReadingSprintHost()
        val result = host.accept(ReadingSprintEvent.SkipBreak)
        assertEquals(ReadingSprintMark.REJECTED, result.mark)
        assertEquals(1, host.stats().rejected)
    }

    // §B 判据⑥：rounds 低于 1 钳到 1，高于 12 钳到 12，计 clamped。
    @Test
    fun `rounds clamped to range`() {
        val low = ReadingSprintHost()
        low.accept(ReadingSprintEvent.Start(SprintGoal(0, 5, 5)))
        assertEquals(1, low.state().goal!!.rounds)
        val high = ReadingSprintHost()
        high.accept(ReadingSprintEvent.Start(SprintGoal(99, 5, 5)))
        assertEquals(12, high.state().goal!!.rounds)
        // 一次 Start 事件双字段钳制只计一次 clamped（非每越界字段各计一次）；仅 rounds 99 越界，故 clamped=1。
        assertEquals(1, high.stats().clamped)
    }

    // §B 判据⑥：minutesPerRound 低于 5 钳到 5，高于 90 钳到 90，计 clamped。
    @Test
    fun `minutes per round clamped to range`() {
        val low = ReadingSprintHost()
        low.accept(ReadingSprintEvent.Start(SprintGoal(2, 1, 5)))
        assertEquals(5, low.state().goal!!.minutesPerRound)
        val high = ReadingSprintHost()
        high.accept(ReadingSprintEvent.Start(SprintGoal(2, 120, 5)))
        assertEquals(90, high.state().goal!!.minutesPerRound)
    }

    // §B 判据⑦：未开始 Empty；正常进行 Ready；发生钳制 Degraded。
    @Test
    fun `stage empty ready and degraded`() {
        val fresh = ReadingSprintHost()
        assertEquals(ReadingSprintStage.Empty, fresh.stage())
        val ready = hostWithGoal()
        assertEquals(ReadingSprintStage.Ready, ready.stage())
        val degraded = ReadingSprintHost()
        degraded.accept(ReadingSprintEvent.Start(SprintGoal(99, 120, 5)))
        assertEquals(ReadingSprintStage.Degraded, degraded.stage())
    }

    // §B 判据⑦：Stop 结束本次冲刺，回到 Empty。
    @Test
    fun `stop returns to empty`() {
        val host = hostWithGoal()
        host.accept(ReadingSprintEvent.Stop)
        assertEquals(ReadingSprintStage.Empty, host.stage())
        assertTrue(host.state().goal == null)
        assertEquals("IDLE", host.state().phase)
    }

    // 运行中重复 Start 被拒。
    @Test
    fun `start while running rejected`() {
        val host = hostWithGoal()
        val result = host.accept(ReadingSprintEvent.Start(SprintGoal(3, 5, 5)))
        assertEquals(ReadingSprintMark.REJECTED, result.mark)
        assertEquals(1, host.stats().rejected)
    }

    // Reset 回到未开始快照；累计统计不清零。
    @Test
    fun `reset clears session while stats retained`() {
        val host = hostWithGoal()
        host.accept(ReadingSprintEvent.Tick(10_000L))
        host.accept(ReadingSprintEvent.Reset)
        assertEquals("IDLE", host.state().phase)
        assertTrue(host.state().goal == null)
        assertTrue(host.stats().events >= 2)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWithGoal()
        val stats = host.stats()
        assertFalse(ReadingSprintStats.Empty === stats)
        assertEquals(0, ReadingSprintStats.Empty.snapshot()["clamped"])
        assertTrue(stats.snapshot().containsKey("noop"))
        assertTrue(stats.snapshot().containsKey("advanced"))
    }

    // 主路径：Start + 一次正数 Tick 共两条事件，回执 OK，阶段内累计 12_000ms。
    @Test
    fun `start and positive tick count two events with ok mark`() {
        val host = ReadingSprintHost()
        val start = host.accept(ReadingSprintEvent.Start(SprintGoal(2, 5, 5)))
        assertEquals(ReadingSprintMark.OK, start.mark)
        val tick = host.accept(ReadingSprintEvent.Tick(12_000L))
        assertEquals(ReadingSprintMark.OK, tick.mark)
        assertEquals(2, host.stats().events)
        assertEquals(12_000L, host.state().elapsedMs)
    }

    // 边界：零休息目标，FOCUS 满一轮时长后 BREAK 零时长直接进第 2 轮 FOCUS，本拍推进两段。
    @Test
    fun `zero break transitions straight to next focus in one tick`() {
        val host = hostWithGoal(rounds = 2, minutesPerRound = 5, breakMinutes = 0)
        val result = host.accept(ReadingSprintEvent.Tick(300_000L))
        assertEquals(ReadingSprintMark.ADVANCED, result.mark)
        assertEquals("FOCUS", host.state().phase)
        assertEquals(2, host.state().round)
        assertEquals(2, host.stats().advanced)
        assertEquals(0L, host.state().elapsedMs)
    }
}
