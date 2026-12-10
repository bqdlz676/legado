package io.legado.app.core.host.prefetchbudget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预取预算分配纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class PrefetchbudgetHostTest {

    private fun allocate(freeMemKb: Int, reservedKb: Int = 0): PrefetchbudgetHost {
        val h = PrefetchbudgetHost()
        h.dispatch(AllocateEvent.Allocate(freeMemKb, reservedKb, 1000L))
        return h
    }

    @Test
    fun `abundant memory allows five chapters with no compression`() {
        val h = allocate(8192)
        assertEquals(MemTier.Abundant, h.state.tier)
        assertEquals(5, h.state.chapterCap)
        assertEquals(CompressPolicy.None, h.state.policy)
        assertEquals(AllocateStage.Ready, h.stage)
    }

    @Test
    fun `normal memory allows three chapters with light compression`() {
        val h = allocate(2048)
        assertEquals(MemTier.Normal, h.state.tier)
        assertEquals(3, h.state.chapterCap)
        assertEquals(CompressPolicy.Light, h.state.policy)
        assertEquals(AllocateStage.Ready, h.stage)
    }

    @Test
    fun `tight memory keeps one chapter and degrades`() {
        val h = allocate(512)
        assertEquals(MemTier.Tight, h.state.tier)
        assertEquals(1, h.state.chapterCap)
        assertEquals(CompressPolicy.Aggressive, h.state.policy)
        assertEquals(AllocateStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `critical memory keeps zero chapter and aggressive compression`() {
        val h = allocate(128)
        assertEquals(MemTier.Critical, h.state.tier)
        assertEquals(0, h.state.chapterCap)
        assertEquals(CompressPolicy.Aggressive, h.state.policy)
        assertEquals(AllocateStage.Degraded, h.stage)
    }

    @Test
    fun `reserved memory is subtracted before tiering`() {
        val h = allocate(2048, 1024)
        assertEquals(1024, h.state.freeKb)
        assertEquals(MemTier.Normal, h.state.tier)
        assertEquals(3, h.state.chapterCap)
    }

    @Test
    fun `negative free after reserve enters failed`() {
        val h = allocate(100, 200)
        assertEquals(AllocateStage.Failed, h.stage)
        assertEquals(AllocateMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative free memory enters failed`() {
        val h = allocate(-1, 0)
        assertEquals(AllocateStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative reserved memory enters failed`() {
        val h = allocate(1024, -1)
        assertEquals(AllocateStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `critical upper boundary two fifty five`() {
        assertEquals(MemTier.Critical, allocate(255).state.tier)
        assertEquals(MemTier.Tight, allocate(256).state.tier)
    }

    @Test
    fun `tight upper boundary one thousand twenty three`() {
        assertEquals(MemTier.Tight, allocate(1023).state.tier)
        assertEquals(MemTier.Normal, allocate(1024).state.tier)
    }

    @Test
    fun `normal upper boundary three thousand seventy one`() {
        assertEquals(MemTier.Normal, allocate(3071).state.tier)
        assertEquals(MemTier.Abundant, allocate(3072).state.tier)
    }

    @Test
    fun `reset returns to empty`() {
        val h = allocate(8192)
        h.dispatch(AllocateEvent.Reset)
        assertEquals(AllocateStage.Empty, h.stage)
        assertEquals(0, h.state.chapterCap)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = PrefetchbudgetHost()
        assertEquals(AllocateStage.Empty, h.stage)
        assertEquals(0, h.state.freeKb)
    }

    @Test
    fun `ready tier does not increment degraded count`() {
        val h = allocate(2048)
        assertEquals(0, h.stats.degradedCount)
        assertEquals(AllocateMark.PLAIN, h.lastMark)
    }

    @Test
    fun `abundant cap persists in stats`() {
        val h = allocate(4096)
        assertEquals(5, h.stats.lastCap)
        assertEquals(CompressPolicy.None, h.state.policy)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = allocate(8192)
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["allocatedCount"])
        assertEquals(5, snap["lastCap"])
    }

    @Test
    fun `zero free memory stays valid at lower bound`() {
        val h = allocate(0, 0)
        assertEquals(0, h.state.freeKb)
        assertEquals(MemTier.Critical, h.state.tier)
        assertEquals(0, h.state.chapterCap)
        assertEquals(AllocateStage.Degraded, h.stage)
    }

    @Test
    fun `reserve subtraction down to zero stays valid`() {
        val h = allocate(256, 256)
        assertEquals(0, h.state.freeKb)
        assertEquals(MemTier.Critical, h.state.tier)
        assertEquals(AllocateStage.Degraded, h.stage)
    }
}
