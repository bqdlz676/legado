package io.legado.app.core.host.ridgecapstep

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 铺瓦分阶测试。
 * 覆盖：四档落阶、三条边界值归属（就高）、五阶工序完整性、加固标记、
 * 边界命中、NaN/越界/负垄数、幂等与汇总。
 */
class RidgecapHostTest {

    private val host = RidgecapHost()

    /** 10° 落缓坡档。 */
    @Test
    fun `十度 落缓坡档`() {
        assertEquals(RidgeGrade.GENTLE, host.grade(10.0))
    }

    /** 边界 15.0 归高阶（中坡档），不留在缓坡。 */
    @Test
    fun `边界十五度 归中坡档`() {
        assertEquals(RidgeGrade.MEDIUM, host.grade(15.0))
    }

    /** 边界 30.0 归高阶（陡坡档）。 */
    @Test
    fun `边界三十度 归陡坡档`() {
        assertEquals(RidgeGrade.STEEP, host.grade(30.0))
    }

    /** 边界 45.0 归高阶（极陡坡档）。 */
    @Test
    fun `边界四十五度 归极陡坡档`() {
        assertEquals(RidgeGrade.PRECIPITOUS, host.grade(45.0))
    }

    /** 20° 落中坡档。 */
    @Test
    fun `二十度 落中坡档`() {
        assertEquals(RidgeGrade.MEDIUM, host.grade(20.0))
    }

    /** 35° 落陡坡档。 */
    @Test
    fun `三十五度 落陡坡档`() {
        assertEquals(RidgeGrade.STEEP, host.grade(35.0))
    }

    /** 50° 落极陡坡档。 */
    @Test
    fun `五十度 落极陡坡档`() {
        assertEquals(RidgeGrade.PRECIPITOUS, host.grade(50.0))
    }

    /** 任何一档都排全五阶，顺序固定为分中→底瓦→筒瓦→扣脊→勾缝。 */
    @Test
    fun `工序恒为五阶且顺序固定`() {
        val r = host.plan(30.0, 20)
        assertEquals(5, r.steps.size)
        assertEquals(RidgeStep.CENTER_MARK, r.steps[0])
        assertEquals(RidgeStep.LAY_UNDERTILE, r.steps[1])
        assertEquals(RidgeStep.LAY_CAP_TILE, r.steps[2])
        assertEquals(RidgeStep.RIDGE_CAP, r.steps[3])
        assertEquals(RidgeStep.GROUT, r.steps[4])
    }

    /** 缓坡不需要加固。 */
    @Test
    fun `缓坡 不加固`() {
        val r = host.plan(10.0, 20)
        assertFalse(r.reinforcement)
    }

    /** 陡坡需要加固。 */
    @Test
    fun `陡坡 加固`() {
        val r = host.plan(35.0, 20)
        assertTrue(r.reinforcement)
    }

    /** 恰在档界：标记为边界工况。 */
    @Test
    fun `十五度 标记边界命中`() {
        val r = host.plan(15.0, 20)
        assertTrue(r.boundaryHit)
    }

    /** 非边界值：不标记。 */
    @Test
    fun `十四点九度 不标记边界`() {
        val r = host.plan(14.9, 20)
        assertFalse(r.boundaryHit)
    }

    /** 坡角 NaN：归 NaN 错误。 */
    @Test
    fun `坡角 NaN 返回 ERR_NAN`() {
        val r = host.plan(Double.NaN, 20)
        assertEquals(RidgecapErr.ERR_NAN, r.err)
    }

    /** 负坡角：归坡角错误。 */
    @Test
    fun `负坡角 返回 ERR_ANGLE`() {
        val r = host.plan(-5.0, 20)
        assertEquals(RidgecapErr.ERR_ANGLE, r.err)
    }

    /** 坡角 90°：归坡角错误。 */
    @Test
    fun `坡角九十度 返回 ERR_ANGLE`() {
        val r = host.plan(90.0, 20)
        assertEquals(RidgecapErr.ERR_ANGLE, r.err)
    }

    /** 幂等：同输入排两次，结果一致。 */
    @Test
    fun `重复排程 结果一致`() {
        val a = host.plan(30.0, 20)
        val b = host.plan(30.0, 20)
        assertEquals(a, b)
    }

    /** 负垄数：归垄数错误，但工序仍给全五阶兜底。 */
    @Test
    fun `负垄数 返回 ERR_RIDGE 且工序完整`() {
        val r = host.plan(30.0, -1)
        assertEquals(RidgecapErr.ERR_RIDGE, r.err)
        assertEquals(5, r.steps.size)
    }

    /** 汇总：两档计数、加固与边界命中分别统计。 */
    @Test
    fun `汇总 档级加固边界计数`() {
        val gentle = host.plan(10.0, 10)
        val steep = host.plan(30.0, 20)
        val stats = RidgecapStatsHost().summarize(
            listOf(gentle, steep),
            listOf(10.0, 30.0)
        )
        assertEquals(2, stats.sampleCount)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.gradeBreakdown[RidgeGrade.GENTLE])
        assertEquals(1, stats.gradeBreakdown[RidgeGrade.STEEP])
        assertEquals(1, stats.reinforcementCount)
        assertEquals(1, stats.boundaryHitCount)
    }

    /** 空批汇总：全零不抛异常。 */
    @Test
    fun `空批汇总 全零`() {
        val stats = RidgecapStatsHost().summarize(emptyList(), emptyList())
        assertEquals(0, stats.sampleCount)
        assertEquals(0.0, stats.meanAngleDeg, 1e-9)
    }

    /** 下限等号：坡角 0 度、垄数 0 原样接受，工时为零，节拍合计固定 95 分钟。 */
    @Test
    fun `angle zero ridge zero sits on lower bound`() {
        val r = host.plan(0.0, 0)
        assertEquals(RidgecapErr.OK, r.err)
        assertEquals(RidgeGrade.GENTLE, r.grade)
        assertEquals(0.0, r.estimatedManHours, 1e-9)
        assertEquals(95, r.stepMinutes)
    }

    /** 上界邻近：89.4 度仍在合法开区间内，落极陡坡档，节拍合计不变。 */
    @Test
    fun `angle near upper bound stays precipitous`() {
        val r = host.plan(89.4, 1)
        assertEquals(RidgecapErr.OK, r.err)
        assertEquals(RidgeGrade.PRECIPITOUS, r.grade)
        assertEquals(95, r.stepMinutes)
    }
}
