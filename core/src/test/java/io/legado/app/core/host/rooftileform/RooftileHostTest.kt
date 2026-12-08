package io.legado.app.core.host.rooftileform

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull

/**
 * 屋面形制覆瓦量计算测试。
 * 覆盖：正常算例、零/负/NaN/越界入参、边界垄数与瓦片数、幂等、汇总空态。
 */
class RooftileHostTest {

    private val host = RooftileHost()

    /** 标准算例：长 10 m、宽 6 m、坡角 30°、垄距 0.3 m。 */
    @Test
    fun `正常算例 垄数 单垄瓦片 面积 均符合手算`() {
        val r = host.compute(10.0, 6.0, 30.0, 0.3)
        assertEquals(RooftileErr.OK, r.err)
        assertEquals(21, r.ridgeCount)
        assertEquals(32, r.tilesPerRidge)
        assertEquals(672, r.totalTiles)
        // 斜长 = 6 / cos30° ≈ 6.9282，面积 ≈ 69.282
        assertTrue(kotlin.math.abs(r.slopeLengthM - 6.928203) < 1e-6)
        assertTrue(kotlin.math.abs(r.coverAreaM2 - 69.282032) < 1e-6)
    }

    /** 屋面长为零：归长度错误，数值项归零，不抛异常。 */
    @Test
    fun `零长度 返回 ERR_LENGTH 且数值归零`() {
        val r = host.compute(0.0, 6.0, 30.0, 0.3)
        assertEquals(RooftileErr.ERR_LENGTH, r.err)
        assertEquals(0, r.totalTiles)
        assertEquals(0.0, r.coverAreaM2, 1e-9)
    }

    /** 屋面宽为零：归宽度错误。 */
    @Test
    fun `零宽度 返回 ERR_WIDTH`() {
        val r = host.compute(10.0, 0.0, 30.0, 0.3)
        assertEquals(RooftileErr.ERR_WIDTH, r.err)
    }

    /** 负垄距：归垄距错误。 */
    @Test
    fun `负垄距 返回 ERR_PITCH`() {
        val r = host.compute(10.0, 6.0, 30.0, -0.2)
        assertEquals(RooftileErr.ERR_PITCH, r.err)
    }

    /** 长度 NaN：先于大小比较被拦，归 NaN 错误。 */
    @Test
    fun `长度 NaN 返回 ERR_NAN`() {
        val r = host.compute(Double.NaN, 6.0, 30.0, 0.3)
        assertEquals(RooftileErr.ERR_NAN, r.err)
    }

    /** 坡角 90°：超出常规坡屋面区间。 */
    @Test
    fun `坡角九十度 返回 ERR_ANGLE`() {
        val r = host.compute(10.0, 6.0, 90.0, 0.3)
        assertEquals(RooftileErr.ERR_ANGLE, r.err)
    }

    /** 长 2000 m：超工程上限，归极巨拦截。 */
    @Test
    fun `超上限长度 返回 ERR_OVERFLOW`() {
        val r = host.compute(2000.0, 6.0, 30.0, 0.3)
        assertEquals(RooftileErr.ERR_OVERFLOW, r.err)
    }

    /** 垄距 0.001 m：低于下限，按垄距错误处理。 */
    @Test
    fun `极微垄距 返回 ERR_PITCH`() {
        val r = host.compute(10.0, 6.0, 30.0, 0.001)
        assertEquals(RooftileErr.ERR_PITCH, r.err)
    }

    /** 边界值：长/宽恰等于上限 1000、垄距恰等于下限 0.01，判定式 `> MAX_DIM`/`< MIN_PITCH`（Host:35,41），包容性。 */
    @Test
    fun `尺寸与垄距恰等于上下限 仍判 OK`() {
        val r = host.compute(RooftileConst.MAX_DIM_M, RooftileConst.MAX_DIM_M, 30.0, RooftileConst.MIN_PITCH_M)
        assertEquals(RooftileErr.OK, r.err)
    }

    /** 边界值：坡角恰等于上界 89.5°，判定式 `angle < MAX_ANGLE_DEG`（Host:125），上界排他。 */
    @Test
    fun `坡角恰等于上界八九点五返回 ERR_ANGLE`() {
        val r = host.compute(10.0, 6.0, RooftileConst.MAX_ANGLE_DEG, 0.3)
        assertEquals(RooftileErr.ERR_ANGLE, r.err)
    }

    /** 零坡角合法：平屋面斜长等于水平宽，面积为长乘宽。 */
    @Test
    fun `零坡角 按平屋面出量`() {
        val r = host.compute(10.0, 6.0, 0.0, 0.3)
        assertEquals(RooftileErr.OK, r.err)
        assertEquals(6.0, r.slopeLengthM, 1e-9)
        assertEquals(60.0, r.coverAreaM2, 1e-9)
    }

    /** 宽恰为垄距整数倍：起垄一道加整数道，两端不重复加垄。 */
    @Test
    fun `宽为垄距整数倍 垄数为 倍数加一`() {
        val r = host.compute(10.0, 0.6, 0.0, 0.3)
        assertEquals(3, r.ridgeCount)
    }

    /** 斜长恰为两片瓦有效步距：单垄两片，不多不少。 */
    @Test
    fun `斜长恰为两步距 单垄两片瓦`() {
        val r = host.compute(10.0, 0.44, 0.0, 0.3)
        assertEquals(2, r.tilesPerRidge)
    }

    /** 幂等：同一入参算两次，结果逐项相等。 */
    @Test
    fun `重复计算 结果一致`() {
        val a = host.compute(10.0, 6.0, 30.0, 0.3)
        val b = host.compute(10.0, 6.0, 30.0, 0.3)
        assertEquals(a, b)
    }

    // 手算：平坡分界 `angle < FLAT_LIMIT_DEG(5.0)`，5.0 压线不算平坡，4.99 邻外第一值按平坡口径。
    @Test
    fun `平坡分界角五度压线不算平坡`() {
        val at = host.compute(10.0, 6.0, 5.0, 0.3)
        assertEquals(RooftileErr.OK, at.err)
        assertFalse(at.flatRoof)
        val below = host.compute(10.0, 6.0, 4.99, 0.3)
        assertTrue(below.flatRoof)
    }

    // 手算：坡角上界排他 `angle < MAX_ANGLE_DEG(89.5)`，89.51 邻外第一值落 ERR_ANGLE。
    @Test
    fun `坡角邻外上界八九点五一判角错`() {
        val r = host.compute(10.0, 6.0, 89.51, 0.3)
        assertEquals(RooftileErr.ERR_ANGLE, r.err)
    }

    // 手算：面积分档 `<20` 小、`<60` 中、其余大；20.0 与 60.0 压线归高档，19.99 邻外归小档。
    @Test
    fun `面积分档分界二十与六十归高档`() {
        assertEquals("中屋面", RooftileTier.tierOf(20.0))
        assertEquals("大屋面", RooftileTier.tierOf(60.0))
        assertEquals("小屋面", RooftileTier.tierOf(19.99))
    }

    /** 负坡角同样归坡角错误。 */
    @Test
    fun `负坡角 返回 ERR_ANGLE`() {
        val r = host.compute(10.0, 6.0, -5.0, 0.3)
        assertEquals(RooftileErr.ERR_ANGLE, r.err)
    }

    /** 垄距 NaN：归 NaN 错误。 */
    @Test
    fun `垄距 NaN 返回 ERR_NAN`() {
        val r = host.compute(10.0, 6.0, 30.0, Double.NaN)
        assertEquals(RooftileErr.ERR_NAN, r.err)
    }

    /** 正常算例面积为正，消息非空。 */
    @Test
    fun `正常结果 面积为正且消息非空`() {
        val r = host.compute(10.0, 6.0, 30.0, 0.3)
        assertTrue(r.coverAreaM2 > 0.0)
        assertNotNull(r.message)
        assertTrue(r.message.isNotBlank())
    }

    /** 汇总：一好一坏，有效/失败计数与错误分布正确。 */
    @Test
    fun `汇总 有效失败计数与错误分布`() {
        val statsHost = RooftileStatsHost()
        val ok = host.compute(10.0, 6.0, 30.0, 0.3)
        val bad = host.compute(0.0, 6.0, 30.0, 0.3)
        val stats = statsHost.summarize(listOf(ok, bad))
        assertEquals(2, stats.sampleCount)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.errBreakdown[RooftileErr.OK])
        assertEquals(1, stats.errBreakdown[RooftileErr.ERR_LENGTH])
    }

    /** 空批汇总：全零确定对象，不抛异常。 */
    @Test
    fun `空批汇总 全零不抛异常`() {
        val stats = RooftileStatsHost().summarize(emptyList())
        assertEquals(0, stats.sampleCount)
        assertEquals(0.0, stats.totalAreaM2, 1e-9)
        assertEquals(0, stats.totalTiles)
    }
}
