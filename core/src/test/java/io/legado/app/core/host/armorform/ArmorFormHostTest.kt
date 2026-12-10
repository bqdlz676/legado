package io.legado.app.core.host.armorform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * armorform 单测：覆盖正常路径、边界（0/1/极大/NaN）、非法入参、幂等、空态与分档归属。
 * 口径只做记记统计，断言围绕 Host 的返回闭包与 Stats 聚合板展开。
 */
class ArmorFormHostTest {

    /** 合法入参应返回 Ok，主口径三项派生量均可取到非空值。 */
    @Test
    fun `合法入参返回 Ok 且派生量齐备`() {
        val raw = RawScales(length = 100.0, width = 40.0, thickness = 5.0, overlap = 20.0)
        val result = ArmorFormHost.evaluate(raw)
        assertTrue(result is ArmorFormResult.Ok)
        val outcome = (result as ArmorFormResult.Ok).outcome
        assertNotNull(outcome)
    }

    /** 覆盖率：露出面积比名义面积，叠量 20/片长 100 时露出八成，覆盖率应为 0.8。 */
    @Test
    fun `覆盖率按露出面积比名义面积计算`() {
        val raw = RawScales(100.0, 40.0, 5.0, 20.0)
        val outcome = (ArmorFormHost.evaluate(raw) as ArmorFormResult.Ok).outcome
        assertEquals(0.8, outcome.coverage, 1e-9)
    }

    /** 活动度：叠量占比的补数，叠量两成时活动度应为 0.8。 */
    @Test
    fun `活动度为叠量占比的补数`() {
        val raw = RawScales(100.0, 40.0, 5.0, 20.0)
        val outcome = (ArmorFormHost.evaluate(raw) as ArmorFormResult.Ok).outcome
        assertEquals(0.8, outcome.mobility, 1e-9)
    }

    /** 等效厚度：搭接段按叠量占比叠加一层，厚 5、叠量两成时折算为 6.0。 */
    @Test
    fun `等效厚度按搭接占比加权叠加`() {
        val raw = RawScales(100.0, 40.0, 5.0, 20.0)
        val outcome = (ArmorFormHost.evaluate(raw) as ArmorFormResult.Ok).outcome
        assertEquals(6.0, outcome.eqThickness, 1e-9)
    }

    /** 备查量：搭接率应为 0.2，长宽比应为 2.5，刚柔指数应为 0.05。 */
    @Test
    fun `备查量搭接率长宽比刚柔指数落位`() {
        val raw = RawScales(100.0, 40.0, 5.0, 20.0)
        val outcome = (ArmorFormHost.evaluate(raw) as ArmorFormResult.Ok).outcome
        assertEquals(0.2, outcome.overlapRatio, 1e-9)
        assertEquals(2.5, outcome.aspect, 1e-9)
        assertEquals(0.05, outcome.stiffness, 1e-9)
    }

    /** 片长 NaN 应判 E_NAN_INPUT，不抛异常。 */
    @Test
    fun `片长 NaN 返回 NaN 错误码`() {
        val raw = RawScales(Double.NaN, 40.0, 5.0, 20.0)
        val result = ArmorFormHost.evaluate(raw)
        assertTrue(result is ArmorFormResult.Fail)
        assertEquals(ArmorFormErrorCode.E_NAN_INPUT, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 片宽 NaN 同样落 E_NAN_INPUT。 */
    @Test
    fun `片宽 NaN 返回 NaN 错误码`() {
        val raw = RawScales(100.0, Double.NaN, 5.0, 20.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_NAN_INPUT, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 厚度 NaN 落 E_NAN_INPUT；厚度虽可为零，但 NaN 不可参与算术。 */
    @Test
    fun `厚度 NaN 返回 NaN 错误码`() {
        val raw = RawScales(100.0, 40.0, Double.NaN, 20.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_NAN_INPUT, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 叠量 NaN 落 E_NAN_INPUT。 */
    @Test
    fun `叠量 NaN 返回 NaN 错误码`() {
        val raw = RawScales(100.0, 40.0, 5.0, Double.NaN)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_NAN_INPUT, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 片长为负落 E_NEGATIVE；负值不自动取正。 */
    @Test
    fun `片长为负返回负值错误码`() {
        val raw = RawScales(-10.0, 40.0, 5.0, 2.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_NEGATIVE, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 叠量为负落 E_NEGATIVE。 */
    @Test
    fun `叠量为负返回负值错误码`() {
        val raw = RawScales(100.0, 40.0, 5.0, -3.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_NEGATIVE, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 片长为零落 E_ZERO_DIM，避免除零退化。 */
    @Test
    fun `片长为零返回零尺寸错误码`() {
        val raw = RawScales(0.0, 40.0, 5.0, 2.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_ZERO_DIM, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 片宽为零落 E_ZERO_DIM。 */
    @Test
    fun `片宽为零返回零尺寸错误码`() {
        val raw = RawScales(100.0, 0.0, 5.0, 2.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_ZERO_DIM, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 叠量恰等于片长落 E_OVERFLOW；露出长度为零，铺装不成立。 */
    @Test
    fun `叠量等于片长返回叠量越界错误码`() {
        val raw = RawScales(100.0, 40.0, 5.0, 100.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_OVERFLOW, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 叠量大于片长落 E_OVERFLOW。 */
    @Test
    fun `叠量大于片长返回叠量越界错误码`() {
        val raw = RawScales(100.0, 40.0, 5.0, 120.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_OVERFLOW, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 极巨片长落 E_EXTREME，防止浮点区间被撑爆。 */
    @Test
    fun `极巨片长返回极值错误码`() {
        val raw = RawScales(1.0e9, 40.0, 5.0, 20.0)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_EXTREME, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 极微片长落 E_EXTREME，识别退化小量。 */
    @Test
    fun `极微片长返回极值错误码`() {
        val raw = RawScales(1.0e-12, 40.0, 5.0, 1.0e-13)
        val result = ArmorFormHost.evaluate(raw)
        assertEquals(ArmorFormErrorCode.E_EXTREME, (result as ArmorFormResult.Fail).failure.code)
    }

    /** 幂等：同一入参连算两次，派生量逐项相等。 */
    @Test
    fun `重复计算结果一致`() {
        val raw = RawScales(80.0, 30.0, 4.0, 10.0)
        val first = (ArmorFormHost.evaluate(raw) as ArmorFormResult.Ok).outcome
        val second = (ArmorFormHost.evaluate(raw) as ArmorFormResult.Ok).outcome
        assertEquals(first.coverage, second.coverage, 1e-12)
        assertEquals(first.mobility, second.mobility, 1e-12)
        assertEquals(first.eqThickness, second.eqThickness, 1e-12)
    }

    /** 空态：空列表统计板 total 为零，均值为 NaN，不返 null。 */
    @Test
    fun `空列表统计板全零且不返 null`() {
        val board = ArmorFormStats.tally(emptyList())
        assertEquals(0, board.total)
        assertEquals(0, board.okCount)
        assertTrue(board.avgCoverage.isNaN())
        assertNotNull(board.failByCode)
        assertNotNull(board.bandByCoverage)
    }

    /** 混合批次：成功项计入均值，失败项按错误码归字典；通过率与主因可查。 */
    @Test
    fun `混合批次成功失败分别归集`() {
        val items = listOf(
            RawScales(100.0, 40.0, 5.0, 20.0),
            RawScales(0.0, 40.0, 5.0, 2.0),
            RawScales(100.0, 40.0, 5.0, 120.0)
        )
        val board = ArmorFormStats.tally(items)
        assertEquals(3, board.total)
        assertEquals(1, board.okCount)
        assertEquals(2, board.failCount)
        // failByCode 按错误码归集失败条数（Int）：仅第 2 条 length=0 落 E_ZERO_DIM，计数 1；第 3 条叠量越界另落 E_OVERFLOW（ArmorFormHost:71-82）。
        assertEquals(1, board.failByCode[ArmorFormErrorCode.E_ZERO_DIM])
        assertEquals(1.0 / 3.0, ArmorFormStats.passRate(board), 1e-9)
    }

    /** 分档归属：0.8 及以上 HIGH，0.5 至 0.8 MID，低于 0.5 LOW；边界 0.8 归 HIGH。 */
    @Test
    fun `覆盖率分档边界归属写死`() {
        assertEquals(CoverageBand.HIGH, ArmorFormHost.bandOf(0.8))
        assertEquals(CoverageBand.MID, ArmorFormHost.bandOf(0.79))
        assertEquals(CoverageBand.MID, ArmorFormHost.bandOf(0.5))
        assertEquals(CoverageBand.LOW, ArmorFormHost.bandOf(0.49))
    }

    /** 刚柔分档：0.08 及以上 STIFF，0.02 至 0.08 MID，低于 0.02 SOFT；边界 0.08 归 STIFF。 */
    @Test
    fun `刚柔分档边界归属写死`() {
        assertEquals(Rigidity.STIFF, ArmorFormHost.rigidityOf(0.08))
        assertEquals(Rigidity.MID, ArmorFormHost.rigidityOf(0.079))
        assertEquals(Rigidity.MID, ArmorFormHost.rigidityOf(0.02))
        assertEquals(Rigidity.SOFT, ArmorFormHost.rigidityOf(0.019))
    }

    /** 空批次记为干净：failureFree 为真，主导档位与主导刚柔档均为 null。 */
    @Test
    fun `空批次干净且主导档为空`() {
        val board = ArmorFormStats.tally(emptyList())
        assertTrue(ArmorFormStats.failureFree(board))
        assertEquals(null, ArmorFormStats.dominantBand(board))
        assertEquals(null, ArmorFormStats.dominantRigidity(board))
    }

    @Test
    fun `dominant failure and band pass rate settle on counts`() {
        val items = listOf(
            RawScales(100.0, 40.0, 5.0, 20.0),
            RawScales(0.0, 40.0, 5.0, 2.0),
            RawScales(100.0, 0.0, 5.0, 2.0),
            RawScales(100.0, 40.0, 5.0, 120.0)
        )
        val board = ArmorFormStats.tally(items)
        assertEquals(ArmorFormErrorCode.E_ZERO_DIM, ArmorFormStats.dominantFailure(board))
        assertEquals(0.25, ArmorFormStats.bandPassRate(board, CoverageBand.HIGH), 1e-9)
    }

    @Test
    fun `outcome extrema averages and dominant band rigidity`() {
        val items = listOf(
            RawScales(100.0, 40.0, 5.0, 20.0),
            RawScales(80.0, 30.0, 4.0, 10.0)
        )
        val board = ArmorFormStats.tally(items)
        assertEquals(2, board.okCount)
        assertEquals(0.8375, board.avgCoverage, 1e-9)
        assertEquals(0.8375, board.avgMobility, 1e-9)
        assertEquals(5.25, board.avgEqThickness, 1e-9)
        assertEquals(0.8, board.minCoverage, 1e-9)
        assertEquals(0.875, board.maxCoverage, 1e-9)
        assertEquals(0.8, board.minMobility, 1e-9)
        assertEquals(0.875, board.maxMobility, 1e-9)
        assertEquals(CoverageBand.HIGH, ArmorFormStats.dominantBand(board))
        assertEquals(Rigidity.MID, ArmorFormStats.dominantRigidity(board))
    }

    @Test
    fun `extreme thresholds equal edge values stay valid`() {
        val atMax = ArmorFormHost.evaluate(RawScales(1.0e6, 40.0, 5.0, 20.0))
        assertTrue(atMax is ArmorFormResult.Ok)
        val atMin = ArmorFormHost.evaluate(RawScales(1.0e-9, 40.0, 5.0, 1.0e-13))
        assertTrue(atMin is ArmorFormResult.Ok)
    }
}
