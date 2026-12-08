package io.legado.app.core.host.tilebreakblank

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/**
 * 六种兜底工况测试。
 * 覆盖：空屋面、零坡角、负垄距、全 NaN、极巨、极微、正常态，
 * 以及钳制边界、恢复标记、空态出量、批量不坏、幂等与汇总。
 */
class TilebreakHostTest {

    private val host = TilebreakHost()

    /** 空屋面（长为零）：归空态，面积垄数归零。 */
    @Test
    fun `空屋面 归 EMPTY_ROOF 零面积`() {
        val r = host.resolve(0.0, 6.0, 30.0, 0.3)
        assertEquals(BlankCase.EMPTY_ROOF, r.case)
        assertEquals(0.0, r.coverAreaM2, 1e-9)
        assertEquals(0, r.ridgeCount)
        assertFalse(r.recovered)
    }

    /** 零坡角：归平屋面工况，面积等于水平投影。 */
    @Test
    fun `零坡角 归 ZERO_ANGLE 投影面积`() {
        val r = host.resolve(10.0, 6.0, 0.0, 0.3)
        assertEquals(BlankCase.ZERO_ANGLE, r.case)
        assertEquals(60.0, r.coverAreaM2, 1e-9)
    }

    /** 负垄距：归负垄距工况，垄距钳到下限。 */
    @Test
    fun `负垄距 归 NEGATIVE_PITCH 钳到下限`() {
        val r = host.resolve(10.0, 6.0, 30.0, -0.2)
        assertEquals(BlankCase.NEGATIVE_PITCH, r.case)
        assertEquals(TilebreakConst.MIN_PITCH_M, r.pitchM, 1e-9)
        assertTrue(r.recovered)
    }

    /** 全 NaN：归缺值工况，落空默认值，面积归零。 */
    @Test
    fun `全 NaN 归 ALL_NAN 默认空量`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, r.case)
        assertEquals(0.0, r.coverAreaM2, 1e-9)
        assertEquals(0, r.ridgeCount)
        assertTrue(r.recovered)
    }

    /** 极巨：超上限的长钳到工程上限。 */
    @Test
    fun `极巨 归 OVERSIZE 钳到上限`() {
        val r = host.resolve(2000.0, 6.0, 30.0, 0.3)
        assertEquals(BlankCase.OVERSIZE, r.case)
        assertEquals(TilebreakConst.MAX_DIM_M, r.lengthM, 1e-9)
        assertTrue(r.recovered)
    }

    /** 极微：低于下限的长钳到最小可用值。 */
    @Test
    fun `极微 归 TINY 钳到下限`() {
        val r = host.resolve(0.001, 6.0, 30.0, 0.3)
        assertEquals(BlankCase.TINY, r.case)
        assertEquals(TilebreakConst.MIN_DIM_M, r.lengthM, 1e-9)
        assertTrue(r.recovered)
    }

    // 手算：尺寸极巨判定为 `length/width > MAX_DIM_M(1000)`，等于 1000 不越界；
    // 坡角 30、垄距 0.3 均在界内，落 NORMAL。
    @Test
    fun `长恰等于尺寸上限一千归 NORMAL`() {
        val r = host.resolve(TilebreakConst.MAX_DIM_M, 6.0, 30.0, 0.3)
        assertEquals(BlankCase.NORMAL, r.case)
    }

    // 手算：坡角极巨判定为 `angleDeg >= MAX_ANGLE_DEG(89.5)`，等于 89.5 即命中；
    // 尺寸正常，归 OVERSIZE。
    @Test
    fun `坡角恰等于角度上限八十九点五归 OVERSIZE`() {
        val r = host.resolve(10.0, 6.0, TilebreakConst.MAX_ANGLE_DEG, 0.3)
        assertEquals(BlankCase.OVERSIZE, r.case)
    }

    // 手算：极微判定为 `length in 0.0..MIN_DIM_M(0.01)` 闭区间，等于 0.01 命中 TINY；
    // 钳制后长仍为下限 0.01。
    @Test
    fun `长恰等于尺寸下限零点零一归 TINY`() {
        val r = host.resolve(TilebreakConst.MIN_DIM_M, 6.0, 30.0, 0.3)
        assertEquals(BlankCase.TINY, r.case)
        assertEquals(TilebreakConst.MIN_DIM_M, r.lengthM, 1e-9)
    }

    /** 正常输入：不触发兜底。 */
    @Test
    fun `正常输入 归 NORMAL`() {
        val r = host.resolve(10.0, 6.0, 30.0, 0.3)
        assertEquals(BlankCase.NORMAL, r.case)
        assertEquals(TilebreakErr.OK, r.err)
    }

    /** 结果字段永不为 null：工况、错误码、消息都有确定值。 */
    @Test
    fun `结果字段 均非空`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertNotNull(r.case)
        assertNotNull(r.err)
        assertNotNull(r.message)
        assertTrue(r.message.isNotBlank())
    }

    /** 批量坏输入：各类极端值混合调用，全部返回确定对象、不抛异常。 */
    @Test
    fun `批量极端输入 不抛异常`() {
        val batch = listOf(
            doubleArrayOf(0.0, 0.0, 0.0, 0.0),
            doubleArrayOf(-5.0, 6.0, 30.0, 0.3),
            doubleArrayOf(10.0, -6.0, 30.0, 0.3),
            doubleArrayOf(10.0, 6.0, -30.0, 0.3),
            doubleArrayOf(10.0, 6.0, 30.0, -0.3),
            doubleArrayOf(5000.0, 6000.0, 89.9, 0.0001),
            doubleArrayOf(Double.NaN, 1.0, 1.0, 0.1),
            doubleArrayOf(1.0, Double.NaN, 1.0, 0.1)
        )
        for (v in batch) {
            val r = host.resolve(v[0], v[1], v[2], v[3])
            assertNotNull(r.case)
            assertNotNull(r.message)
        }
    }

    /** 空态未恢复，极巨经钳制恢复，两类标记分开。 */
    @Test
    fun `恢复标记 空态 false 极巨 true`() {
        val empty = host.resolve(0.0, 6.0, 30.0, 0.3)
        val big = host.resolve(2000.0, 6.0, 30.0, 0.3)
        assertFalse(empty.recovered)
        assertTrue(big.recovered)
    }

    /** 零坡角面积 = 长 × 宽。 */
    @Test
    fun `零坡角 面积等于长乘宽`() {
        val r = host.resolve(8.0, 5.0, 0.0, 0.25)
        assertEquals(40.0, r.coverAreaM2, 1e-9)
    }

    /** 负垄距钳制后等于下限值。 */
    @Test
    fun `负垄距 钳制值等于最小垄距`() {
        val r = host.resolve(10.0, 6.0, 30.0, -1.0)
        assertEquals(TilebreakConst.MIN_PITCH_M, r.pitchM, 1e-9)
    }

    /** 汇总：三类工况分别计数，正常与兜底分开。 */
    @Test
    fun `汇总 工况计数`() {
        val normal = host.resolve(10.0, 6.0, 30.0, 0.3)
        val empty = host.resolve(0.0, 6.0, 30.0, 0.3)
        val big = host.resolve(2000.0, 6.0, 30.0, 0.3)
        val stats = TilebreakStatsHost().summarize(listOf(normal, empty, big))
        assertEquals(3, stats.sampleCount)
        assertEquals(1, stats.normalCount)
        assertEquals(2, stats.fallbackCount)
        assertEquals(1, stats.caseBreakdown[BlankCase.NORMAL])
        assertEquals(1, stats.caseBreakdown[BlankCase.EMPTY_ROOF])
        assertEquals(1, stats.caseBreakdown[BlankCase.OVERSIZE])
    }

    /** 全 NaN 结果面积与垄数均为零。 */
    @Test
    fun `全 NaN 面积垄数归零`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(0.0, r.coverAreaM2, 1e-9)
        assertEquals(0, r.ridgeCount)
    }

    /** 幂等：同输入解两次，结果逐项相等。 */
    @Test
    fun `重复兜底 结果一致`() {
        val a = host.resolve(2000.0, 6.0, 30.0, -0.2)
        val b = host.resolve(2000.0, 6.0, 30.0, -0.2)
        assertEquals(a, b)
    }

    /** 空屋面结果面积为零。 */
    @Test
    fun `空屋面 面积归零`() {
        val r = host.resolve(0.0, 0.0, 30.0, 0.3)
        assertEquals(BlankCase.EMPTY_ROOF, r.case)
        assertEquals(0.0, r.coverAreaM2, 1e-9)
    }
}
