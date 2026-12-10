package io.legado.app.core.host.sieveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/** 筛框形制宿主测试：覆盖正常、边界、非法入参、幂等与空态。 */
class SieveFrameHostTest {

    private val host = SieveFrameHost()
    private val stats = SieveFrameStats()

    private fun validInput() = SieveFrameInput(300.0, 45.0, 24.0)

    @Test
    fun `有效筛框面积为正且符合圆面积公式`() {
        val result = host.compute(validInput())
        assertTrue(result.isValid)
        val expected = PI * 150.0 * 150.0
        assertEquals(expected, result.areaMm2, 1e-6)
    }

    @Test
    fun `有效筛框篾条用量为正`() {
        val result = host.compute(validInput())
        assertTrue(result.stripCount > 0.0)
        assertTrue(result.stripLengthMm > 0.0)
        assertTrue(result.stripWeightG > 0.0)
    }

    @Test
    fun `有效筛框单位时间过筛量为正`() {
        val result = host.compute(validInput())
        assertTrue(result.throughputPerHour > 0.0)
    }

    @Test
    fun `筛径低于下限落 DIAMETER_TOO_SMALL 错误码`() {
        val result = host.compute(SieveFrameInput(30.0, 45.0, 24.0))
        assertEquals(SieveFrameErr.DIAMETER_TOO_SMALL, result.err)
        assertFalse(result.isValid)
    }

    @Test
    fun `筛径超过上限落 DIAMETER_TOO_LARGE 错误码`() {
        val result = host.compute(SieveFrameInput(1500.0, 45.0, 24.0))
        assertEquals(SieveFrameErr.DIAMETER_TOO_LARGE, result.err)
    }

    @Test
    fun `筛径恰在下限六十毫米判合法`() {
        // 主源筛径判定为 `< MIN` 才判过小、`> MAX` 才判过大，等值边界放行；
        // 下限 60.0 不小于 60.0、不大于 1200.0，筛深 45、目数 24 均在区间内，落 OK。
        val result = host.compute(SieveFrameInput(60.0, 45.0, 24.0))
        assertEquals(SieveFrameErr.OK, result.err)
        assertTrue(result.isValid)
    }

    @Test
    fun `筛径恰在上限一千二百毫米判合法`() {
        // 上限 1200.0 不大于 1200.0，闭区间含边界；其余两维 45 / 24 合法，落 OK。
        val result = host.compute(SieveFrameInput(1200.0, 45.0, 24.0))
        assertEquals(SieveFrameErr.OK, result.err)
        assertTrue(result.isValid)
    }

    @Test
    fun `筛深低于下限落 DEPTH_TOO_SMALL 错误码`() {
        val result = host.compute(SieveFrameInput(300.0, 5.0, 24.0))
        assertEquals(SieveFrameErr.DEPTH_TOO_SMALL, result.err)
    }

    @Test
    fun `筛深超过上限落 DEPTH_TOO_LARGE 错误码`() {
        val result = host.compute(SieveFrameInput(300.0, 200.0, 24.0))
        assertEquals(SieveFrameErr.DEPTH_TOO_LARGE, result.err)
    }

    @Test
    fun `目数低于下限落 MESH_TOO_SMALL 错误码`() {
        val result = host.compute(SieveFrameInput(300.0, 45.0, 2.0))
        assertEquals(SieveFrameErr.MESH_TOO_SMALL, result.err)
    }

    @Test
    fun `目数超过上限落 MESH_TOO_LARGE 错误码`() {
        val result = host.compute(SieveFrameInput(300.0, 45.0, 260.0))
        assertEquals(SieveFrameErr.MESH_TOO_LARGE, result.err)
    }

    @Test
    fun `NaN 入参落 NAN_OR_INFINITE 错误码且不抛异常`() {
        val result = host.compute(SieveFrameInput(Double.NaN, 45.0, 24.0))
        assertEquals(SieveFrameErr.NAN_OR_INFINITE, result.err)
    }

    @Test
    fun `零直径返回错误码派生量回落零值`() {
        val result = host.compute(SieveFrameInput(0.0, 45.0, 24.0))
        assertFalse(result.isValid)
        assertEquals(0.0, result.areaMm2, 1e-9)
        assertEquals(0.0, result.throughputPerHour, 1e-9)
    }

    @Test
    fun `负直径返回错误码派生量回落零值`() {
        val result = host.compute(SieveFrameInput(-80.0, 45.0, 24.0))
        assertFalse(result.isValid)
        assertEquals(0.0, result.stripWeightG, 1e-9)
    }

    @Test
    fun `同一入参连算两次结果等值即幂等`() {
        val inputs = listOf(validInput(), SieveFrameInput(120.0, 20.0, 12.0))
        assertTrue(stats.isIdempotent(host, inputs))
    }

    @Test
    fun `空批次统计有效率为零且不抛异常`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.validRate(emptyList()), 1e-9)
    }

    @Test
    fun `小筛中筛大筛分档归属正确`() {
        assertEquals(SieveSizeGrade.SMALL, host.sizeGrade(120.0))
        assertEquals(SieveSizeGrade.MEDIUM, host.sizeGrade(300.0))
        assertEquals(SieveSizeGrade.LARGE, host.sizeGrade(800.0))
    }

    @Test
    fun `筛孔总数随目数增大而增多`() {
        val coarse = host.compute(SieveFrameInput(300.0, 45.0, 12.0))
        val fine = host.compute(SieveFrameInput(300.0, 45.0, 60.0))
        assertTrue(fine.holeCount > coarse.holeCount)
    }

    @Test
    fun `两框对比差值方向以 a 减 b 为准`() {
        val a = host.compute(SieveFrameInput(300.0, 45.0, 24.0))
        val b = host.compute(SieveFrameInput(120.0, 20.0, 12.0))
        val diff = host.compare(a, b)
        assertTrue(diff.areaDelta > 0.0)
    }

    @Test
    fun `统计有效率计入非法批次分母`() {
        val results = listOf(
            host.compute(validInput()),
            host.compute(SieveFrameInput(-1.0, 45.0, 24.0))
        )
        assertEquals(0.5, stats.validRate(results), 1e-9)
    }

    @Test
    fun `批量计算条数与入参一致`() {
        val inputs = listOf(validInput(), SieveFrameInput(200.0, 30.0, 18.0))
        assertEquals(2, host.computeAll(inputs).size)
    }

    @Test
    fun `面积为零时禁除零过筛量回落零`() {
        val tp = host.throughputPerHour(0.0, 24.0, 45.0)
        assertEquals(0.0, tp, 1e-9)
    }

    @Test
    fun `circumferenceMm 圆周长与零直径回落零`() {
        assertEquals(PI * 100.0, host.circumferenceMm(100.0), 1e-6)
        assertEquals(0.0, host.circumferenceMm(0.0), 1e-9)
    }

    @Test
    fun `radiusMm 半径为直径一半`() {
        assertEquals(150.0, host.compute(validInput()).radiusMm, 1e-9)
    }

    @Test
    fun `meshPerCm 每厘米孔数按二点五四换算`() {
        assertEquals(10.0, host.compute(SieveFrameInput(300.0, 45.0, 25.4)).meshPerCm, 1e-9)
    }

    @Test
    fun `openAreaRatio 有效筛在零到一之间非法回落零`() {
        val valid = host.compute(validInput())
        assertTrue(valid.openAreaRatio > 0.0 && valid.openAreaRatio < 1.0)
        val invalid = host.compute(SieveFrameInput(0.0, 45.0, 24.0))
        assertEquals(0.0, invalid.openAreaRatio, 1e-9)
    }

    @Test
    fun `laborMinutes 面积为正零面积回落零`() {
        assertTrue(host.laborMinutes(70685.8, 24.0) > 0.0)
        assertEquals(0.0, host.laborMinutes(0.0, 24.0), 1e-9)
    }

    @Test
    fun `throughputRanking 按过筛量降序空批次为空`() {
        val coarse = host.compute(SieveFrameInput(300.0, 45.0, 12.0))
        val fine = host.compute(SieveFrameInput(300.0, 45.0, 60.0))
        val ranked = stats.throughputRanking(listOf(coarse, fine))
        assertEquals(fine.throughputPerHour, ranked[0].throughputPerHour, 1e-6)
        assertEquals(emptyList<SieveFrameResult>(), stats.throughputRanking(emptyList()))
    }

    @Test
    fun `stripWidthMm 高目数压下限零目数回落基准`() {
        assertEquals(SieveFrameSpec.STRIP_MIN_WIDTH_MM, host.stripWidthMm(200.0), 1e-9)
        assertEquals(SieveFrameSpec.BASE_STRIP_WIDTH_MM, host.stripWidthMm(0.0), 1e-9)
    }

    @Test
    fun `areaMm2 圆面积与零直径回落零`() {
        assertEquals(PI * 50.0 * 50.0, host.areaMm2(100.0), 1e-6)
        assertEquals(0.0, host.areaMm2(0.0), 1e-9)
    }

    @Test
    fun `经纬篾数同口径条数一致`() {
        assertEquals(host.warpStripCount(300.0, 24.0), host.weftStripCount(300.0, 24.0), 1e-9)
        assertEquals(139.0, host.warpStripCount(300.0, 24.0), 1e-9)
    }

    @Test
    fun `stripLengthMm 经纬条数乘直径`() {
        assertEquals((139.0 + 139.0) * 300.0, host.stripLengthMm(300.0, 24.0), 1e-9)
    }

    @Test
    fun `stripWeightG 与同入参计算结果一致且为正`() {
        val width = host.stripWidthMm(24.0)
        val length = host.stripLengthMm(300.0, 24.0)
        val direct = host.stripWeightG(length, width)
        val result = host.compute(validInput())
        assertTrue(direct > 0.0)
        assertEquals(result.stripWeightG, direct, 1e-6)
    }

    @Test
    fun `sameArea 同输入等值异输入不等值`() {
        val a = host.compute(validInput())
        val b = host.compute(validInput())
        val c = host.compute(SieveFrameInput(120.0, 20.0, 12.0))
        assertTrue(stats.sameArea(a, b))
        assertFalse(stats.sameArea(a, c))
    }
}
