package io.legado.app.core.host.tourstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tourstep 步骤推进状态机纯 JVM 单测。
 *
 * 判据回源 W752：前进/回退/跳过的当前步与余量逐字比对，末步给完成标记，
 * 越界步数钳位、非法步数驳回、未开始操作拦截、复位清空、统计快照键名固定。
 */
class TourstepHostTest {

    private fun hostWith(total: Int = 5): TourstepHost {
        val host = TourstepHost()
        host.accept(TourstepEvent.Begin(total))
        return host
    }

    // 正例 · Begin 5 步：停在第 0 步，余量 5，未完成。
    @Test
    fun `begin starts at first step with full remainder`() {
        val host = hostWith()
        val state = host.state()
        assertEquals(5, state.total)
        assertEquals(0, state.current)
        assertEquals(5, state.remaining)
        assertFalse(state.finished)
    }

    // 正例 · Next 一次：序号 1，余量 4。
    @Test
    fun `next advances current and shrinks remainder`() {
        val host = hostWith()
        host.accept(TourstepEvent.Next)
        assertEquals(1, host.state().current)
        assertEquals(4, host.state().remaining)
    }

    // 正例 · 走到末步：完成标记置位，余量归 0，记 completed。
    @Test
    fun `next on last step sets finished and zero remainder`() {
        val host = hostWith()
        repeat(5) { host.accept(TourstepEvent.Next) }
        val state = host.state()
        assertEquals(5, state.current)
        assertTrue(state.finished)
        assertEquals(0, state.remaining)
        assertEquals(1, host.stats().completed)
        assertEquals(TourstepStage.Ready, host.stage())
    }

    // 拦截 · 完成后再 Next：驳回，快照不变。
    @Test
    fun `next after finished rejected`() {
        val host = hostWith()
        repeat(5) { host.accept(TourstepEvent.Next) }
        val result = host.accept(TourstepEvent.Next)
        assertEquals(TourstepMark.REJECTED, result.mark)
        assertEquals(5, host.state().current)
        assertEquals(1, host.stats().rejected)
    }

    // 正例 · Back：回退一步，完成标记解除，记 backed。
    @Test
    fun `back moves previous and clears finished`() {
        val host = hostWith()
        host.accept(TourstepEvent.Next)
        host.accept(TourstepEvent.Back)
        val state = host.state()
        assertEquals(0, state.current)
        assertFalse(state.finished)
        assertTrue(state.backed)
        assertEquals(1, host.stats().backed)
    }

    // 拦截 · 首步再 Back：驳回。
    @Test
    fun `back at first step rejected`() {
        val host = hostWith()
        val result = host.accept(TourstepEvent.Back)
        assertEquals(TourstepMark.REJECTED, result.mark)
        assertEquals(0, host.state().current)
    }

    // 拦截 · 未 Begin 即 Next：驳回。
    @Test
    fun `next before begin rejected`() {
        val host = TourstepHost()
        val result = host.accept(TourstepEvent.Next)
        assertEquals(TourstepMark.REJECTED, result.mark)
        assertEquals(0, host.state().total)
    }

    // 正例 · Skip：序号落末步，完成标记置位，余量 0，记 skipped，进入 Failed。
    @Test
    fun `skip lands on last step and marks skipped`() {
        val host = hostWith()
        host.accept(TourstepEvent.Skip)
        val state = host.state()
        assertEquals(4, state.current)
        assertTrue(state.finished)
        assertEquals(0, state.remaining)
        assertEquals(1, host.stats().skipped)
        assertEquals(TourstepStage.Failed, host.stage())
    }

    // 非法 · 总步数为 0：驳回，引导未开始，计 invalid。
    @Test
    fun `zero total steps rejected invalid`() {
        val host = TourstepHost()
        val result = host.accept(TourstepEvent.Begin(0))
        assertEquals(TourstepMark.INVALID, result.mark)
        assertEquals(0, host.state().total)
        assertEquals(1, host.stats().invalid)
    }

    // 钳位 · 总步数超上界钳到 100，计 clamped，状态降为 Degraded。
    @Test
    fun `total above max clamped and degraded`() {
        val host = TourstepHost()
        host.accept(TourstepEvent.Begin(250))
        assertEquals(100, host.state().total)
        assertEquals(1, host.stats().clamped)
        assertEquals(TourstepStage.Degraded, host.stage())
    }

    // 正例 · Reset 回到未开始初始态；累计统计不清零。
    @Test
    fun `reset clears progress while stats retained`() {
        val host = hostWith()
        host.accept(TourstepEvent.Reset)
        assertEquals(0, host.state().total)
        assertEquals(TourstepStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 正例 · Skip 后 Back：完成标记解除，回退记录置位，状态回到 Ready。
    @Test
    fun `back after skip clears finished and ready`() {
        val host = hostWith()
        host.accept(TourstepEvent.Skip)
        host.accept(TourstepEvent.Back)
        assertFalse(host.state().finished)
        assertTrue(host.state().backed)
        assertEquals(TourstepStage.Ready, host.stage())
    }

    // 边界 · 两步引导：末步 Next 即完成，余量 0。
    @Test
    fun `two step guide completes on second next`() {
        val host = hostWith(2)
        host.accept(TourstepEvent.Next)
        assertFalse(host.state().finished)
        host.accept(TourstepEvent.Next)
        assertTrue(host.state().finished)
        assertEquals(0, host.state().remaining)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWith()
        val stats = host.stats()
        assertFalse(TourstepStats.Empty === stats)
        assertFalse(stats.snapshot().containsKey("current"))
        assertTrue(stats.snapshot().containsKey("skipped"))
        assertEquals(0, TourstepStats.Empty.snapshot()["completed"])
    }
}
