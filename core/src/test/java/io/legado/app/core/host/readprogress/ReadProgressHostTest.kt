package io.legado.app.core.host.readprogress

import io.legado.app.core.host.readprogress.ProgressEvent
import io.legado.app.core.host.readprogress.ProgressMark
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.ReadProgressStats
import io.legado.app.core.host.readprogress.VolumePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度状态机单测：逐条对照派单 §3 判据；浮点断言一律带容差 1e-4，不用 == 比 Float。
 */
class ReadProgressHostTest {

    private val eps = 1e-4f

    private fun hostWith(vararg volumes: VolumePlan): ReadProgressHost {
        val h = ReadProgressHost()
        h.dispatch(ProgressEvent.SetPlan(volumes.toList()))
        return h
    }

    @Test
    fun `fresh plan starts at zero percent and full remaining`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.Update(0, 0))
        assertEquals(0f, h.state.percent, eps)
        assertEquals(20, h.state.remainingPages)
        assertEquals(ProgressStage.Ready, h.stage)
    }

    @Test
    fun `partial read reports weighted percent and remaining`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.Update(0, 5))
        assertEquals(0.25f, h.state.percent, eps)
        assertEquals(15, h.state.remainingPages)
    }

    @Test
    fun `zero total pages yields zero percent not NaN and empty`() {
        val h = hostWith(VolumePlan(2, 0))
        assertFalse(h.state.percent.isNaN())
        assertEquals(0f, h.state.percent, eps)
        assertEquals(0, h.state.remainingPages)
        assertEquals(ProgressStage.Empty, h.stage)
    }

    @Test
    fun `remaining never negative clamps to zero`() {
        val h = hostWith(VolumePlan(1, 10))
        h.dispatch(ProgressEvent.Update(0, 9))
        assertEquals(1, h.state.remainingPages)
        // 越过末页的页码被钳回末页，剩余不出现负值。
        h.dispatch(ProgressEvent.Update(0, 99))
        assertEquals(1, h.state.remainingPages)
        assertTrue(h.state.remainingPages >= 0)
        assertEquals(0.9f, h.state.percent, eps)
    }

    @Test
    fun `missing volume kept as minus one slot and counted`() {
        val h = hostWith(VolumePlan(2, 10), VolumePlan(2, 0))
        h.dispatch(ProgressEvent.Update(0, 0))
        assertEquals(2, h.state.perVolume.size)
        assertEquals(ReadProgressHost.MISSING_SLOT, h.state.perVolume[1], eps)
        assertEquals(1, h.stats.missingVolumeCount)
        assertEquals(ProgressStage.Degraded, h.stage)
    }

    @Test
    fun `chapter beyond total clamps to last chapter`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.Update(99, 0))
        assertEquals(ProgressMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
        // 钳到末章：已读 10 页，percent 0.5。
        assertEquals(0.5f, h.state.percent, eps)
        assertEquals(10, h.state.remainingPages)
    }

    @Test
    fun `percent stays within zero one`() {
        val h = hostWith(VolumePlan(3, 8))
        h.dispatch(ProgressEvent.Update(2, 7))
        assertTrue(h.state.percent >= 0f)
        assertTrue(h.state.percent <= 1f)
    }

    @Test
    fun `update without plan rejected invalid`() {
        val h = ReadProgressHost()
        h.dispatch(ProgressEvent.Update(0, 0))
        assertEquals(ProgressMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ProgressStage.Empty, h.stage)
    }

    @Test
    fun `two volumes report share before and after current`() {
        val h = hostWith(VolumePlan(2, 10), VolumePlan(3, 20))
        h.dispatch(ProgressEvent.Update(1, 5))
        assertEquals(1f, h.state.perVolume[0], eps)
        assertEquals(0f, h.state.perVolume[1], eps)
        assertEquals(0.1875f, h.state.percent, eps)
    }

    @Test
    fun `four stages ready degraded empty failed`() {
        val ready = hostWith(VolumePlan(2, 10))
        assertEquals(ProgressStage.Ready, ready.stage)

        val degraded = hostWith(VolumePlan(2, 10), VolumePlan(2, 0))
        assertEquals(ProgressStage.Degraded, degraded.stage)

        val empty = ReadProgressHost()
        assertEquals(ProgressStage.Empty, empty.stage)

        val failed = hostWith(VolumePlan(2, 10))
        failed.dispatch(ProgressEvent.DataMissing("卷目录源断了"))
        assertEquals(ProgressStage.Failed, failed.stage)
        assertEquals("卷目录源断了", failed.reason)
    }

    @Test
    fun `data missing after plan fails with reason`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.DataMissing("分页表丢了"))
        assertEquals(ProgressStage.Failed, h.stage)
        assertNotNull(h.reason)
    }

    @Test
    fun `update inside missing volume does not crash`() {
        val h = hostWith(VolumePlan(2, 0))
        h.dispatch(ProgressEvent.Update(0, 3))
        assertEquals(1, h.state.perVolume.size)
        assertEquals(ReadProgressHost.MISSING_SLOT, h.state.perVolume[0], eps)
        assertFalse(h.state.percent.isNaN())
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.Update(1, 4))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 构造时下发的 SetPlan 落定已计一次成功，本次 Update 合规再计一次。
        assertEquals(2, snap["successCount"])
        val empty = ReadProgressStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `negative chapter index clamps to zero`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.Update(-5, 2))
        assertEquals(ProgressMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(0.1f, h.state.percent, eps)
    }

    // 主路径：设计划 + 一次合规更新各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on plan and accepted update`() {
        val h = hostWith(VolumePlan(2, 10))
        h.dispatch(ProgressEvent.Update(0, 5))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：两卷 (2,10)+(3,20)，落到第二卷首章，已读 20、总 80，percent=0.25，剩余 60。
    @Test
    fun `second volume first chapter reports weighted share`() {
        val h = hostWith(VolumePlan(2, 10), VolumePlan(3, 20))
        h.dispatch(ProgressEvent.Update(2, 0))
        assertEquals(0.25f, h.state.percent, eps)
        assertEquals(60, h.state.remainingPages)
    }
}
