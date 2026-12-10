package io.legado.app.core.host.bamboolatticestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 分阶包测试：覆盖五阶正例、四档边界归属、非法入参、幂等、空态与状态迁移。

class BamboolatticestepHostTest {

    private val host = BamboolatticestepHost()

    // 小径落劈篾阶。
    @Test
    fun `小径落劈篾`() {
        val r = host.assign(LatticeInput(3.0))
        assertEquals(LatticeStage.STRIP, (r as LatticeResult.Assigned).stage)
    }

    // 编底段内部尺寸落编底阶。
    @Test
    fun `中段落编底`() {
        val r = host.assign(LatticeInput(9.0))
        assertEquals(LatticeStage.BOTTOM, (r as LatticeResult.Assigned).stage)
    }

    // 围圈段内部尺寸落围圈阶。
    @Test
    fun `中段落围圈`() {
        val r = host.assign(LatticeInput(16.0))
        assertEquals(LatticeStage.RING, (r as LatticeResult.Assigned).stage)
    }

    // 装屉段内部尺寸落装屉阶。
    @Test
    fun `中段落装屉`() {
        val r = host.assign(LatticeInput(26.0))
        assertEquals(LatticeStage.TRAY, (r as LatticeResult.Assigned).stage)
    }

    // 大径落上盖阶。
    @Test
    fun `大径落上盖`() {
        val r = host.assign(LatticeInput(40.0))
        assertEquals(LatticeStage.LID, (r as LatticeResult.Assigned).stage)
    }

    // 边界 6.0 闭下界归高阶：落编底，不落劈篾。
    @Test
    fun `边界六归编底`() {
        val r = host.assign(LatticeInput(6.0))
        assertEquals(LatticeStage.BOTTOM, (r as LatticeResult.Assigned).stage)
    }

    // 边界 12.0 归高阶：落围圈。
    @Test
    fun `边界十二归围圈`() {
        val r = host.assign(LatticeInput(12.0))
        assertEquals(LatticeStage.RING, (r as LatticeResult.Assigned).stage)
    }

    // 边界 20.0 归高阶：落装屉。
    @Test
    fun `边界二十归装屉`() {
        val r = host.assign(LatticeInput(20.0))
        assertEquals(LatticeStage.TRAY, (r as LatticeResult.Assigned).stage)
    }

    // 边界 32.0 归高阶：落上盖。
    @Test
    fun `边界三十二归上盖`() {
        val r = host.assign(LatticeInput(32.0))
        assertEquals(LatticeStage.LID, (r as LatticeResult.Assigned).stage)
    }

    // 边界下侧紧邻值仍归低阶：5.99 落劈篾，与 6.0 形成对照。
    @Test
    fun `边界下侧紧邻归低阶`() {
        val r = host.assign(LatticeInput(5.99))
        assertEquals(LatticeStage.STRIP, (r as LatticeResult.Assigned).stage)
    }

    // 笼径 NaN：记非数值错，不抛异常。
    @Test
    fun `笼径 NaN 判非法`() {
        val r = host.assign(LatticeInput(Double.NaN))
        assertEquals(LatticeErrorCode.DIAMETER_NOT_A_NUMBER, (r as LatticeResult.Invalid).errorCode)
    }

    // 负笼径：记负径错。
    @Test
    fun `负笼径判非法`() {
        val r = host.assign(LatticeInput(-4.0))
        assertEquals(LatticeErrorCode.DIAMETER_NEGATIVE, (r as LatticeResult.Invalid).errorCode)
    }

    // 极巨笼径：记范围错。
    @Test
    fun `极巨笼径判非法`() {
        val r = host.assign(LatticeInput(200.0))
        assertEquals(LatticeErrorCode.DIAMETER_OUT_OF_RANGE, (r as LatticeResult.Invalid).errorCode)
    }

    // 极微笼径：记范围错。
    @Test
    fun `极微笼径判非法`() {
        val r = host.assign(LatticeInput(0.01))
        assertEquals(LatticeErrorCode.DIAMETER_OUT_OF_RANGE, (r as LatticeResult.Invalid).errorCode)
    }

    // 幂等：同一入参两次结果逐字相等。
    @Test
    fun `同一入参两次结果一致`() {
        val a = host.assign(LatticeInput(16.0))
        val b = host.assign(LatticeInput(16.0))
        assertEquals(a, b)
    }

    // 批次汇总：五阶与非法分别落位，顺序不影响计数。
    @Test
    fun `批次汇总按阶计数`() {
        val inputs = listOf(
            LatticeInput(3.0), LatticeInput(9.0), LatticeInput(16.0),
            LatticeInput(26.0), LatticeInput(40.0), LatticeInput(-1.0),
        )
        val sum = host.summarizeAll(inputs)
        assertEquals(1, sum.strip)
        assertEquals(1, sum.bottom)
        assertEquals(1, sum.ring)
        assertEquals(1, sum.tray)
        assertEquals(1, sum.lid)
        assertEquals(1, sum.invalid)
    }

    // 事件驱动：合法入参迁移到 Assigned，Reset 回到 Idle。
    @Test
    fun `事件迁移 Assigned 后复位 Idle`() {
        val s1 = host.handle(LatticeHostEvent.AssignRequested(LatticeInput(16.0), 1000L))
        assertTrue(s1 is LatticeState.Assigned)
        val s2 = host.handle(LatticeHostEvent.Reset)
        assertTrue(s2 is LatticeState.Idle)
    }

    // 统计累计：一条落阶一条非法，最近工序名与错误码分别落位。
    @Test
    fun `统计累计落阶与非法`() {
        val acc = StepStatsAccumulator()
        acc.record(host.assign(LatticeInput(16.0)))
        acc.record(host.assign(LatticeInput(-1.0)))
        val snap = acc.snapshot()
        assertEquals(1, snap.ringCount)
        assertEquals(1, snap.invalidCount)
        assertEquals("围圈", snap.lastStageLabel)
        assertEquals("S-D-NEG", snap.lastErrorCode)
    }

    // assignAll 保持入参顺序，单项非法不影响其余条目。
    @Test
    fun `批量落阶保持顺序`() {
        val results = host.assignAll(listOf(LatticeInput(3.0), LatticeInput(-1.0)))
        assertEquals(2, results.size)
        assertTrue(results[0] is LatticeResult.Assigned)
        assertTrue(results[1] is LatticeResult.Invalid)
    }

    // 分组只收已落阶件，非法项不进入任何工序清单。
    @Test
    fun `分组按阶归集非法项排除`() {
        val groups = host.assignGrouped(
            listOf(LatticeInput(3.0), LatticeInput(9.0), LatticeInput(16.0), LatticeInput(-1.0))
        )
        assertEquals(1, groups[LatticeStage.STRIP]!!.size)
        assertEquals(1, groups[LatticeStage.BOTTOM]!!.size)
        assertEquals(1, groups[LatticeStage.RING]!!.size)
        assertEquals(3, groups.size)
    }

    // 边界目录按数值命中边界，非档位值回落 null。
    @Test
    fun `边界目录命中与未命中`() {
        val hit = StageCatalog.boundaryAt(StepBounds.BOUNDARY_1)
        assertEquals(LatticeStage.STRIP, hit!!.lowStage)
        assertEquals(LatticeStage.BOTTOM, hit.highStage)
        assertTrue(StageCatalog.boundaryAt(7.0) == null)
    }

    // 已落阶总数五阶相加不含非法件。
    @Test
    fun `批次已落阶总数不含非法`() {
        val inputs = listOf(
            LatticeInput(3.0), LatticeInput(9.0), LatticeInput(16.0),
            LatticeInput(26.0), LatticeInput(40.0), LatticeInput(-1.0),
        )
        assertEquals(5, host.summarizeAll(inputs).assignedTotal())
        assertEquals(StepStageCount.Empty, StepStageCount.Empty)
    }

    // 累计器批量记录、落阶率、按阶计数、峰值工序与复位归零。
    @Test
    fun `累计器批量落位落阶率峰值复位`() {
        val inputs = listOf(
            LatticeInput(3.0), LatticeInput(9.0), LatticeInput(16.0),
            LatticeInput(26.0), LatticeInput(40.0), LatticeInput(-1.0),
        )
        val acc = StepStatsAccumulator()
        acc.recordAll(inputs.map { host.assign(it) })
        assertEquals(5, acc.assignedTotal())
        assertEquals(1, acc.countOf(LatticeStage.RING))
        assertEquals(5.0 / 6.0, acc.assignedRatio(), 1e-12)
        assertEquals(LatticeStage.STRIP, acc.peakStage())
        acc.reset()
        assertEquals(0, acc.assignedTotal())
        assertEquals(0.0, acc.assignedRatio(), 1e-12)
        assertTrue(acc.peakStage() == null)
    }
}
