package io.legado.app.core.host.sinkweightblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 兜底模块测试：六类异常各落确定分支、回填安全、幂等与统计空态。 */
class SinkweightBlankHostTest {

    private val host = SinkweightBlankHost()

    @Test
    fun `空网身归入空网身分支`() {
        val result = host.resolve(BlankSpec(0.0, 0.0, 0.0))
        assertEquals(BlankCase.EMPTY_BODY, result.case)
    }

    @Test
    fun `零网高归入零网高分支`() {
        val result = host.resolve(BlankSpec(100.0, 0.0, 10.0))
        assertEquals(BlankCase.ZERO_HEIGHT, result.case)
    }

    @Test
    fun `负网目归入负网目分支`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, -3.0))
        assertEquals(BlankCase.NEGATIVE_MESH, result.case)
    }

    @Test
    fun `参数全 NaN 归入全 NaN 分支`() {
        val result = host.resolve(BlankSpec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN, result.case)
    }

    @Test
    fun `极巨尺寸归入超巨分支`() {
        val result = host.resolve(BlankSpec(2_000_000.0, 50.0, 10.0))
        assertEquals(BlankCase.OVERSIZE, result.case)
    }

    @Test
    fun `极微目径归入过微分支`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 0.05))
        assertEquals(BlankCase.UNDERSIZE, result.case)
    }

    @Test
    fun `正常输入归入正常分支原值通过`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 10.0))
        assertEquals(BlankCase.NORMAL, result.case)
        assertEquals(100.0, result.recoveredLengthMm, 1e-9)
    }

    @Test
    fun `兜底结果字段全部有限且为正`() {
        val result = host.resolve(BlankSpec(Double.NaN, -2.0, 0.0))
        assertNotNull(result)
        assertTrue(result.recoveredLengthMm.isFinite())
        assertTrue(result.recoveredHeightMm.isFinite())
        assertTrue(result.recoveredMeshMm.isFinite())
        assertTrue(result.recoveredLengthMm > 0.0)
        assertTrue(result.recoveredHeightMm > 0.0)
        assertTrue(result.recoveredMeshMm > 0.0)
    }

    @Test
    fun `超巨回填压回上限`() {
        val result = host.resolve(BlankSpec(2_000_000.0, 999_999.0, 600.0))
        assertEquals(BlankLimits.MAX_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals(BlankLimits.MAX_MESH_MM, result.recoveredMeshMm, 1e-9)
    }

    @Test
    fun `过微回填抬到下限`() {
        val result = host.resolve(BlankSpec(0.05, 0.05, 0.05))
        assertEquals(BlankLimits.MIN_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals(BlankLimits.MIN_MESH_MM, result.recoveredMeshMm, 1e-9)
    }

    @Test
    fun `同输入两次兜底幂等一致`() {
        val spec = BlankSpec(80.0, 0.0, -1.0)
        assertEquals(host.resolve(spec), host.resolve(spec))
    }

    @Test
    fun `分类结果与结果类别一致`() {
        val spec = BlankSpec(10.0, 20.0, 30.0)
        assertEquals(host.classify(spec), host.resolve(spec).case)
    }

    @Test
    fun `单项 NaN 回填安全值不抛异常`() {
        val result = host.resolve(BlankSpec(Double.NaN, 40.0, 8.0))
        assertTrue(result.recoveredLengthMm.isFinite())
        assertTrue(host.recoveredIsSafe(result))
    }

    @Test
    fun `超粗目径归入超巨分支`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 800.0))
        assertEquals(BlankCase.OVERSIZE, result.case)
    }

    @Test
    fun `统计聚合器记录六类且空态基线非空`() {
        val accumulator = BlankStatsAccumulator()
        assertTrue(accumulator.isEmpty())
        val cases = listOf(
            BlankSpec(0.0, 0.0, 0.0),
            BlankSpec(100.0, 0.0, 10.0),
            BlankSpec(100.0, 50.0, -3.0),
            BlankSpec(Double.NaN, Double.NaN, Double.NaN),
            BlankSpec(2_000_000.0, 50.0, 10.0),
            BlankSpec(100.0, 50.0, 0.05)
        )
        cases.forEach { accumulator.record(host.resolve(it)) }
        val stats = accumulator.snapshot()
        assertEquals(6, stats.resolvedCount)
        assertEquals(1, accumulator.countOf(BlankCase.EMPTY_BODY))
        assertNotNull(BlankStats.Empty)
        assertTrue(accumulator.fallbackRatio() in 0.0..1.0)
    }
}
