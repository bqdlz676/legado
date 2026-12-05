package io.legado.app.core.a2.timer2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * timer2 三件（TimerWheel2 / SlotCursor2 / Timer2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：延时取槽、轮次整除；到期批量取出；存活任务跨轮迁移
 * 轮次减 1；空槽跳过计数；逾期 ASSUMED；轮宽兜底 CLAMPED；负编号 / 负时刻 INVALID。
 * 本层只算不调度：测试不启线程、不读系统时钟，now 全部显式带入。
 */
class Timer2Test {

    /** 正例：延时 5 落槽 5、轮次 0，PLAIN，在轮 1 条。 */
    @Test
    fun placeNearFuture() {
        val wheel = TimerWheel2(16)
        val task = wheel.place(1, deadline = 5, now = 0)
        assertEquals(5, task.slot)
        assertEquals(0, task.round)
        assertEquals(WheelMark2.PLAIN, task.mark)
        assertEquals(1, wheel.pendingCount())
    }

    /** 正例：延时 35，槽 3（35 mod 16），轮次 2（35 / 16 整除）。 */
    @Test
    fun roundComputation() {
        val wheel = TimerWheel2(16)
        val task = wheel.place(1, deadline = 35, now = 0)
        assertEquals(3, task.slot)
        assertEquals(2, task.round)
    }

    /** 正例：延时 0 落槽 0 轮次 0，出轮即取出。 */
    @Test
    fun drainExpiredTaken() {
        val wheel = TimerWheel2(16)
        wheel.place(1, deadline = 0, now = 0)
        val drain = wheel.drain()
        assertEquals(listOf(1), drain.taken)
        assertTrue(drain.migrated.isEmpty())
        assertEquals(0, drain.skippedEmpty)
    }

    /** 边界：轮次 1 的任务不到期，随出轮迁移留下；空槽先行跳过。 */
    @Test
    fun nonExpiredMigrated() {
        val wheel = TimerWheel2(16)
        wheel.place(7, deadline = 20, now = 0)
        wheel.drain() // 槽 0 空
        wheel.drain() // 槽 1 空
        wheel.drain() // 槽 2 空
        val drain = wheel.drain() // 槽 4 命中
        assertTrue(drain.taken.isEmpty())
        assertEquals(listOf(7), drain.migrated)
        assertEquals(0, wheel.inspect(7)?.round)
    }

    /** 边界：空轮出轮记一次空槽跳过，取出迁移皆空。 */
    @Test
    fun emptyBucketSkipped() {
        val wheel = TimerWheel2(16)
        val drain = wheel.drain()
        assertTrue(drain.taken.isEmpty())
        assertTrue(drain.migrated.isEmpty())
        assertEquals(1, drain.skippedEmpty)
    }

    /** 边界：游标推进满一轮回绕到 0，轮次 +1。 */
    @Test
    fun cursorWrapRoundIncrements() {
        val wheel = TimerWheel2(4)
        repeat(4) { wheel.drain() }
        assertEquals(0, wheel.cursor())
        assertEquals(1, wheel.currentRound())
    }

    /** 正例：同槽两条到期任务批量取出，保入轮次序。 */
    @Test
    fun batchDrainSameSlot() {
        val wheel = TimerWheel2(16)
        wheel.place(1, deadline = 0, now = 0)
        wheel.place(2, deadline = 0, now = 0)
        val drain = wheel.drain()
        assertEquals(listOf(1, 2), drain.taken)
        assertEquals(0, wheel.pendingCount())
    }

    /** 边界：延时恰等于轮宽 16，落槽 0、轮次 1（不记当轮到期）。 */
    @Test
    fun delayExactlySpan() {
        val wheel = TimerWheel2(16)
        val task = wheel.place(1, deadline = 16, now = 0)
        assertEquals(0, task.slot)
        assertEquals(1, task.round)
    }

    /** 推定：截止早于当前时刻，标 ASSUMED、轮次 -1，下次出轮即取。 */
    @Test
    fun overdueAssumed() {
        val wheel = TimerWheel2(16)
        val task = wheel.place(1, deadline = 5, now = 10)
        assertEquals(WheelMark2.ASSUMED, task.mark)
        assertEquals(-1, task.round)
        val drain = wheel.drain()
        assertEquals(listOf(1), drain.taken)
        assertEquals(WheelMark2.ASSUMED, drain.mark)
    }

    /** 钳制：轮宽 ≤0 夹回 16 槽，形态回执 clamped，入轮回执标 CLAMPED。 */
    @Test
    fun spanClamped() {
        val wheel = TimerWheel2(0)
        assertEquals(16, wheel.shape().span)
        assertTrue(wheel.shape().clamped)
        val task = wheel.place(1, deadline = 5, now = 0)
        assertEquals(WheelMark2.CLAMPED, task.mark)
    }

    /** 边界：逾期任务落当前游标槽，不出现负槽号。 */
    @Test
    fun overdueSlotNonNegative() {
        val wheel = TimerWheel2(16)
        wheel.drain() // 游标推进到 1
        val task = wheel.place(2, deadline = 1, now = 4)
        assertTrue(task.slot >= 0)
        assertEquals(1, task.slot)
    }

    /** 非法：编号 <0 标 INVALID，不入轮。 */
    @Test
    fun negativeIdInvalid() {
        val wheel = TimerWheel2(16)
        val task = wheel.place(-1, deadline = 5, now = 0)
        assertEquals(WheelMark2.INVALID, task.mark)
        assertEquals(0, wheel.pendingCount())
        assertNull(wheel.inspect(-1))
    }

    /** 非法：截止时刻 <0 标 INVALID，不入轮。 */
    @Test
    fun negativeDeadlineInvalid() {
        val wheel = TimerWheel2(16)
        val task = wheel.place(1, deadline = -5, now = 0)
        assertEquals(WheelMark2.INVALID, task.mark)
        assertEquals(0, wheel.pendingCount())
    }

    /** 跨轮：轮次 2 的任务迁移后轮次减 1，再经一轮才到期取出。 */
    @Test
    fun migratedRoundDecrement() {
        val wheel = TimerWheel2(16)
        wheel.place(9, deadline = 40, now = 0) // 槽 8，轮次 2
        repeat(8) { wheel.drain() } // 空槽推进到槽 8
        val first = wheel.drain()
        assertEquals(listOf(9), first.migrated)
        assertEquals(1, wheel.inspect(9)?.round)
        repeat(15) { wheel.drain() } // 槽 9..15 回绕到槽 8，当前轮次 1
        val second = wheel.drain() // 再到槽 8，到期取出
        assertEquals(listOf(9), second.taken)
    }

    /** 统计快照三态分桶对账：入轮 PLAIN / ASSUMED / INVALID / CLAMPED 与出轮照计。 */
    @Test
    fun statsSnapshotBuckets() {
        val wheel = TimerWheel2(0)
        val recorder = Timer2Stats2Recorder()
        recorder.recordPlace(wheel.place(1, deadline = 5, now = 0))
        recorder.recordPlace(wheel.place(2, deadline = 1, now = 4))
        recorder.recordPlace(wheel.place(-3, deadline = 5, now = 0))
        recorder.recordPlace(wheel.place(4, deadline = 0, now = 0))
        recorder.recordDrain(wheel.drain())
        recorder.recordDrain(TimerWheel2(16).drain())
        val snap = recorder.snapshot()
        assertEquals(6, snap.rounds)
        assertEquals(4, snap.placeCount)
        assertEquals(2, snap.drainCount)
        assertEquals(2, snap.takenCount)
        assertEquals(0, snap.migratedCount)
        assertEquals(1, snap.skippedEmptyCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(3, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
    }
}
