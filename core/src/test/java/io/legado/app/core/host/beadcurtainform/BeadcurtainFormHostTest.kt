package io.legado.app.core.host.beadcurtainform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 帘格包测试：正常算例、边界（0/1/极大/NaN）、非法入参、幂等、空态统计。
// 只用 JUnit4 断言；不依赖平台类型与系统时钟。

class BeadcurtainFormHostTest {

    private fun host() = BeadcurtainFormHost()

    @Test
    fun `正常规格算出单格面积与透光遮蔽`() {
        val h = host()
        val spec = BeadcurtainFormSpec(120.0, 120.0, 10, 10)
        val state = h.act(BeadcurtainFormAction.SetSpec(spec))
        assertTrue(state is BeadcurtainFormState.Computed)
        val result = (state as BeadcurtainFormState.Computed).result
        assertEquals(BeadcurtainFormErr.OK, result.err)
        // 单格 12cm × 12cm，面积 144 cm²
        assertEquals(144.0, result.cellAreaCm2, 1.0e-9)
        // 净透光口 11.7 × 11.7，透光率 136.89 / 144
        assertEquals(136.89 / 144.0, result.transparency, 1.0e-9)
        assertEquals(1.0 - 136.89 / 144.0, result.occlusion, 1.0e-9)
    }

    @Test
    fun `单格面积等于整幅面积除以总格数`() {
        val h = host()
        val spec = BeadcurtainFormSpec(100.0, 50.0, 5, 2)
        val state = h.act(BeadcurtainFormAction.SetSpec(spec))
        val result = (state as BeadcurtainFormState.Computed).result
        // 单格宽 20、高 25，面积 500 cm²
        assertEquals(500.0, result.cellAreaCm2, 1.0e-9)
    }

    @Test
    fun `透光率加遮蔽比恒为一`() {
        val h = host()
        val spec = BeadcurtainFormSpec(80.0, 160.0, 8, 16)
        val result = h.compute(spec).let { (it as BeadcurtainFormState.Computed).result }
        assertEquals(1.0, result.transparency + result.occlusion, 1.0e-9)
    }

    @Test
    fun `帘宽为零返回宽度错误码不抛异常`() {
        val h = host()
        val state = h.act(BeadcurtainFormAction.SetSpec(BeadcurtainFormSpec(0.0, 100.0, 4, 4)))
        assertTrue(state is BeadcurtainFormState.Failed)
        assertEquals(BeadcurtainFormErr.WIDTH_NON_POSITIVE, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `帘高为零返回高度错误码`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(100.0, 0.0, 4, 4))
        assertEquals(BeadcurtainFormErr.HEIGHT_NON_POSITIVE, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `横向格数为零返回列数错误码`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(100.0, 100.0, 0, 4))
        assertEquals(BeadcurtainFormErr.COLS_NON_POSITIVE, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `纵向格数为零返回行数错误码`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(100.0, 100.0, 4, 0))
        assertEquals(BeadcurtainFormErr.ROWS_NON_POSITIVE, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `负格数按非法入参拒绝`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(100.0, 100.0, -3, 4))
        assertEquals(BeadcurtainFormErr.COLS_NON_POSITIVE, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `宽为 NaN 返回脏值错误码`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(Double.NaN, 100.0, 4, 4))
        assertEquals(BeadcurtainFormErr.SIZE_NAN, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `高为无穷返回脏值错误码`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(100.0, Double.POSITIVE_INFINITY, 4, 4))
        assertEquals(BeadcurtainFormErr.SIZE_NAN, (state as BeadcurtainFormState.Failed).err)
    }

    @Test
    fun `单格单列单行视为合法`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(30.0, 60.0, 1, 1))
        assertTrue(state is BeadcurtainFormState.Computed)
        val result = (state as BeadcurtainFormState.Computed).result
        assertEquals(1800.0, result.cellAreaCm2, 1.0e-9)
    }

    @Test
    fun `极巨尺寸不拒绝只标注失真`() {
        val h = host()
        val spec = BeadcurtainFormSpec(2.0e6, 2.0e6, 1000, 1000)
        val state = h.compute(spec)
        assertTrue(state is BeadcurtainFormState.Computed)
        assertTrue(h.isOversized(spec))
    }

    @Test
    fun `同一规格复算结果幂等一致`() {
        val h = host()
        val spec = BeadcurtainFormSpec(90.0, 135.0, 6, 9)
        val first = h.compute(spec).let { (it as BeadcurtainFormState.Computed).result }
        val second = h.compute(spec).let { (it as BeadcurtainFormState.Computed).result }
        assertEquals(first, second)
    }

    @Test
    fun `复位回到空态`() {
        val h = host()
        h.act(BeadcurtainFormAction.SetSpec(BeadcurtainFormSpec(60.0, 60.0, 3, 3)))
        val afterReset = h.act(BeadcurtainFormAction.Reset)
        assertTrue(afterReset is BeadcurtainFormState.Idle)
    }

    @Test
    fun `空态统计快照等于基准空值`() {
        val recorder = BeadcurtainFormStatsRecorder()
        assertEquals(BeadcurtainFormStats.Empty, recorder.snapshot())
    }

    @Test
    fun `统计折叠计入合法与非法次数`() {
        val recorder = BeadcurtainFormStatsRecorder()
        val spec = BeadcurtainFormSpec(120.0, 120.0, 10, 10)
        val h = host()
        val result = h.geometry(spec)
        recorder.recordComputed(h.totalCells(spec), result, h.isOversized(spec))
        recorder.recordFailed()
        val stats = recorder.snapshot()
        assertEquals(1, stats.computed)
        assertEquals(1, stats.failed)
        assertEquals(100L, stats.totalCells)
    }

    @Test
    fun `小于线材占位的格子透光率记零`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(0.1, 0.1, 1, 1))
        val result = (state as BeadcurtainFormState.Computed).result
        assertEquals(0.0, result.transparency, 1.0e-9)
        assertEquals(1.0, result.occlusion, 1.0e-9)
    }

    @Test
    fun `非法入参结果对象非空且带保底值`() {
        val h = host()
        val state = h.compute(BeadcurtainFormSpec(-5.0, 100.0, 4, 4))
        val failed = state as BeadcurtainFormState.Failed
        assertTrue(failed.spec.widthCm < 0.0)
        assertTrue(failed.err != BeadcurtainFormErr.OK)
    }

    @Test
    fun `validate 首项与全量校验口径`() {
        val h = host()
        val spec = BeadcurtainFormSpec(120.0, 120.0, 10, 10)
        assertEquals(BeadcurtainFormErr.OK, h.validate(spec))
        assertEquals(0, h.validateAll(spec).size)
        val bad = BeadcurtainFormSpec(0.0, 0.0, 0, 0)
        assertEquals(BeadcurtainFormErr.WIDTH_NON_POSITIVE, h.validate(bad))
        assertEquals(4, h.validateAll(bad).size)
    }

    @Test
    fun `labelFor 三档密度落档`() {
        // 笔误回正：本地工厂名为 host()，原误写成 h()；按主源实际 API 改写，未新增主源成员。
        assertEquals(BeadcurtainFormLabel.SPARSE, host().labelFor(0.01))
        assertEquals(BeadcurtainFormLabel.EVEN, host().labelFor(0.10))
        assertEquals(BeadcurtainFormLabel.DENSE, host().labelFor(0.50))
    }

    @Test
    fun `area totalCells 与注记文案`() {
        val h = host()
        val spec = BeadcurtainFormSpec(120.0, 120.0, 10, 10)
        assertEquals(14400.0, h.area(spec), 1e-9)
        assertEquals(100L, h.totalCells(spec))
        val result = h.geometry(spec)
        assertTrue(h.describe(result).contains("透光"))
    }

    @Test
    fun `统计折叠分码记录极值与均值复位`() {
        val recorder = BeadcurtainFormStatsRecorder()
        val h = host()
        val spec = BeadcurtainFormSpec(120.0, 120.0, 10, 10)
        val result = h.geometry(spec)
        recorder.recordComputed(h.totalCells(spec), result, h.isOversized(spec))
        recorder.recordFailed(BeadcurtainFormErr.WIDTH_NON_POSITIVE)
        recorder.recordFailed(BeadcurtainFormErr.COLS_NON_POSITIVE)
        val stats = recorder.snapshot()
        assertEquals(1, stats.computed)
        assertEquals(2, stats.failed)
        assertEquals(1, stats.errWidth)
        assertEquals(1, stats.errCols)
        assertEquals(144.0, stats.minCellAreaCm2, 1e-9)
        assertEquals(144.0, stats.maxCellAreaCm2, 1e-9)
        assertEquals(result.transparency, stats.averageTransparency(), 1e-9)
        recorder.reset()
        assertEquals(BeadcurtainFormStats.Empty, recorder.snapshot())
    }
}
