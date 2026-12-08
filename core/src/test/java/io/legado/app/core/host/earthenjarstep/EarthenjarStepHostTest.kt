package io.legado.app.core.host.earthenjarstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * earthenjarstep 测试：五阶正常落阶、四档边界等值归属、负值 / NaN / 无穷非法入参、
 * 幂等、空态与阶序对照；边界值归属按左闭右开写死断言。
 */
class EarthenjarStepHostTest {

    private val host = EarthenjarStepHost()
    private val stats = EarthenjarStepStats()

    @Test
    fun `一度落醴阶`() {
        assertEquals(EarthenjarStepTier.LI, host.classify(1.0).tier)
    }

    @Test
    fun `三点九九九度仍落醴阶`() {
        assertEquals(EarthenjarStepTier.LI, host.classify(3.999).tier)
    }

    @Test
    fun `边界四度归浆阶`() {
        assertEquals(EarthenjarStepTier.JIANG, host.classify(4.0).tier)
    }

    @Test
    fun `九点九九九度仍落浆阶`() {
        assertEquals(EarthenjarStepTier.JIANG, host.classify(9.999).tier)
    }

    @Test
    fun `边界十度归酤阶`() {
        assertEquals(EarthenjarStepTier.GU, host.classify(10.0).tier)
    }

    @Test
    fun `十七点九九九度仍落酤阶`() {
        assertEquals(EarthenjarStepTier.GU, host.classify(17.999).tier)
    }

    @Test
    fun `边界十八度归醇阶`() {
        assertEquals(EarthenjarStepTier.CHUN, host.classify(18.0).tier)
    }

    @Test
    fun `二十七点九九九度仍落醇阶`() {
        assertEquals(EarthenjarStepTier.CHUN, host.classify(27.999).tier)
    }

    @Test
    fun `边界二十八度归酎阶`() {
        assertEquals(EarthenjarStepTier.ZHOU, host.classify(28.0).tier)
    }

    @Test
    fun `五十度落酎阶`() {
        assertEquals(EarthenjarStepTier.ZHOU, host.classify(50.0).tier)
    }

    @Test
    fun `零度归醴阶`() {
        assertEquals(EarthenjarStepTier.LI, host.classify(0.0).tier)
    }

    @Test
    fun `负度数判为非法`() {
        val result = host.classify(-3.0)
        assertEquals(EarthenjarStepTier.INVALID, result.tier)
        assertEquals(EarthenjarStepErrorCode.NEGATIVE, result.errorCode)
    }

    @Test
    fun `NaN 度数判为非有限`() {
        val result = host.classify(Double.NaN)
        assertEquals(EarthenjarStepErrorCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `无穷度数判为非有限`() {
        val result = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(EarthenjarStepErrorCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `同一度数重复落阶结果一致幂等`() {
        val first = host.classify(12.0)
        val second = host.classify(12.0)
        assertEquals(first.tier, second.tier)
        assertEquals(first.lowerBound, second.lowerBound, 1e-9)
        assertEquals(first.upperBound, second.upperBound, 1e-9)
    }

    @Test
    fun `边界表共五档且下界闭上界开`() {
        val table = stats.boundaryTable()
        assertEquals(5, table.size)
        for (row in table) {
            assertTrue(row.lowerInclusive)
            assertTrue(!row.upperInclusive)
        }
    }

    @Test
    fun `阶序对照：酎高于醴`() {
        assertTrue(stats.strengthCompare(EarthenjarStepTier.ZHOU, EarthenjarStepTier.LI) > 0)
        assertTrue(stats.strengthCompare(EarthenjarStepTier.LI, EarthenjarStepTier.ZHOU) < 0)
    }

    @Test
    fun `非法阶不参与强弱对照`() {
        assertEquals(0, stats.strengthCompare(EarthenjarStepTier.INVALID, EarthenjarStepTier.ZHOU))
    }

    @Test
    fun `样本分布按阶计数`() {
        val models = listOf(
            host.classifyModel(1.0),
            host.classifyModel(5.0),
            host.classifyModel(11.0),
            host.classifyModel(20.0),
            host.classifyModel(30.0),
            host.classifyModel(-1.0)
        )
        val dist = stats.distribution(models)
        assertEquals(1, dist[EarthenjarStepTier.LI])
        assertEquals(1, dist[EarthenjarStepTier.JIANG])
        assertEquals(1, dist[EarthenjarStepTier.GU])
        assertEquals(1, dist[EarthenjarStepTier.CHUN])
        assertEquals(1, dist[EarthenjarStepTier.ZHOU])
        assertEquals(1, dist[EarthenjarStepTier.INVALID])
    }

    @Test
    fun `空样本分布计数全零`() {
        val dist = stats.distribution(emptyList())
        for (count in dist.values) assertEquals(0, count)
    }

    @Test
    fun `最高阶取样本中最大阶`() {
        val models = listOf(host.classifyModel(1.0), host.classifyModel(30.0), host.classifyModel(8.0))
        assertEquals(EarthenjarStepTier.ZHOU, stats.highestTier(models))
    }

    @Test
    fun `有效样本数排除非法阶`() {
        val models = listOf(host.classifyModel(1.0), host.classifyModel(-2.0), host.classifyModel(30.0))
        assertEquals(2, stats.validCount(models))
    }

    // 对账 · 最低阶回查醴阶，酤阶占有效样本五分之一。
    @Test
    fun `weakest tier and tier ratio`() {
        val models = listOf(
            host.classifyModel(1.0), host.classifyModel(5.0), host.classifyModel(11.0),
            host.classifyModel(20.0), host.classifyModel(30.0), host.classifyModel(-1.0)
        )
        assertEquals(EarthenjarStepTier.LI, stats.weakestTier(models))
        assertEquals(0.2, requireNotNull(stats.tierRatio(models)[EarthenjarStepTier.GU]) { "GU 阶占比应存在" }, 1e-9)
    }

    // 对账 · 指定阶平均度数回查，有效样本占比按总数均分。
    @Test
    fun `average degree and valid ratio`() {
        val models = listOf(
            host.classifyModel(1.0), host.classifyModel(5.0), host.classifyModel(11.0),
            host.classifyModel(20.0), host.classifyModel(30.0), host.classifyModel(-1.0)
        )
        assertEquals(5.0, stats.averageDegreeOf(models, EarthenjarStepTier.JIANG), 1e-9)
        assertEquals(5.0 / 6.0, stats.validRatio(models), 1e-9)
    }
}
