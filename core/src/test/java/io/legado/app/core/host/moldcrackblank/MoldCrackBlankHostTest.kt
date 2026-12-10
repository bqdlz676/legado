package io.legado.app.core.host.moldcrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：覆盖六类异常输入落档、合法折算、非法体积归零、
 * 空态台账、混合计数与幂等性；全程断言不抛异常。
 */
class MoldCrackBlankHostTest {

    private val host = MoldCrackBlankHost()
    private val stats = MoldCrackBlankStats()

    @Test
    fun `全零录入落档空墨锭`() {
        val outcome = host.resolve(0.0, 0.0, 0.0)
        assertEquals(BlankStatus.EMPTY, outcome.status)
    }

    @Test
    fun `锭宽为零落档零锭宽`() {
        val outcome = host.resolve(10.0, 0.0, 2.0)
        assertEquals(BlankStatus.ZERO_WIDTH, outcome.status)
    }

    @Test
    fun `锭长为负落档负锭长`() {
        val outcome = host.resolve(-3.0, 5.0, 2.0)
        assertEquals(BlankStatus.NEGATIVE_LENGTH, outcome.status)
    }

    @Test
    fun `三个尺寸全 NaN 落档全 NaN`() {
        val outcome = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankStatus.ALL_NAN, outcome.status)
    }

    @Test
    fun `单边超上限落档极巨`() {
        val outcome = host.resolve(35.0, 5.0, 2.0)
        assertEquals(BlankStatus.OVERSIZE, outcome.status)
    }

    @Test
    fun `单边低于下限落档极微`() {
        val outcome = host.resolve(0.05, 5.0, 2.0)
        assertEquals(BlankStatus.UNDERSIZE, outcome.status)
    }

    @Test
    fun `合法尺寸落档合法并折算体积`() {
        val outcome = host.resolve(10.0, 5.0, 2.0)
        assertEquals(BlankStatus.VALID, outcome.status)
        assertEquals(100.0, outcome.volumeCm3, 1e-9)
    }

    @Test
    fun `结果状态体积注记均不为 null`() {
        val outcome = host.resolve(10.0, 5.0, 2.0)
        assertNotNull(outcome.status)
        assertNotNull(outcome.volumeCm3)
        assertNotNull(outcome.note)
        assertTrue(outcome.note.isNotEmpty())
    }

    @Test
    fun `非法档体积固定为零`() {
        val bad = host.resolve(Double.NaN, 0.0, -1.0)
        assertEquals(0.0, bad.volumeCm3, 1e-9)
    }

    @Test
    fun `六类输入逐笔兜底均不抛异常`() {
        val cases = listOf(
            host.resolve(0.0, 0.0, 0.0),
            host.resolve(10.0, 0.0, 2.0),
            host.resolve(-3.0, 5.0, 2.0),
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(35.0, 5.0, 2.0),
            host.resolve(0.05, 5.0, 2.0)
        )
        assertEquals(6, cases.size)
        assertTrue(cases.all { it.status != null })
    }

    @Test
    fun `空列表台账全部归零`() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertEquals(0, tally.valid)
        assertEquals(0, tally.illegalCount)
        assertEquals(0.0, stats.illegalRatio(tally), 1e-9)
    }

    @Test
    fun `混合录入按档计数正确`() {
        val inputs = listOf(
            BlankStickInput(10.0, 5.0, 2.0),
            BlankStickInput(0.0, 0.0, 0.0),
            BlankStickInput(10.0, 0.0, 2.0),
            BlankStickInput(-3.0, 5.0, 2.0),
            BlankStickInput(Double.NaN, Double.NaN, Double.NaN),
            BlankStickInput(35.0, 5.0, 2.0),
            BlankStickInput(0.05, 5.0, 2.0)
        )
        val tally = stats.tally(inputs)
        assertEquals(7, tally.total)
        assertEquals(1, tally.valid)
        assertEquals(1, tally.empty)
        assertEquals(1, tally.zeroWidth)
        assertEquals(1, tally.negativeLength)
        assertEquals(1, tally.allNan)
        assertEquals(1, tally.oversize)
        assertEquals(1, tally.undersize)
    }

    @Test
    fun `同一录入两次落档一致幂等`() {
        val first = host.resolve(-3.0, 5.0, 2.0)
        val second = host.resolve(-3.0, 5.0, 2.0)
        assertEquals(first, second)
    }

    @Test
    fun `负宽度残余非法量归入极微`() {
        val outcome = host.resolve(10.0, -2.0, 2.0)
        assertEquals(BlankStatus.UNDERSIZE, outcome.status)
    }

    @Test
    fun `无穷大单边落档极巨`() {
        val outcome = host.resolve(Double.POSITIVE_INFINITY, 5.0, 2.0)
        assertEquals(BlankStatus.OVERSIZE, outcome.status)
    }

    @Test
    fun `单值 NaN 其余有限归入极微`() {
        val outcome = host.resolve(10.0, Double.NaN, 2.0)
        assertEquals(BlankStatus.UNDERSIZE, outcome.status)
    }

    @Test
    fun `台账总数等于各档计数之和`() {
        val inputs = listOf(
            BlankStickInput(10.0, 5.0, 2.0),
            BlankStickInput(35.0, 5.0, 2.0),
            BlankStickInput(0.05, 5.0, 2.0)
        )
        val tally = stats.tally(inputs)
        val sum = tally.valid + tally.empty + tally.zeroWidth +
            tally.negativeLength + tally.allNan + tally.oversize + tally.undersize
        assertEquals(tally.total, sum)
    }

    @Test
    fun `非法占比按总数折算`() {
        val inputs = listOf(
            BlankStickInput(10.0, 5.0, 2.0),
            BlankStickInput(35.0, 5.0, 2.0)
        )
        val tally = stats.tally(inputs)
        assertEquals(0.5, stats.illegalRatio(tally), 1e-9)
    }

    @Test
    fun `dim bounds lower and upper stay valid`() {
        assertEquals(BlankStatus.VALID, host.resolve(0.1, 5.0, 2.0).status)
        assertEquals(BlankStatus.VALID, host.resolve(30.0, 5.0, 2.0).status)
    }

    @Test
    fun `side counts locate oversize and undersize edges`() {
        val over = BlankStickInput(35.0, 5.0, 2.0)
        assertEquals(1, host.oversizeSideCount(over))
        val under = BlankStickInput(0.05, 5.0, 2.0)
        assertEquals(1, host.undersizeSideCount(under))
    }

    @Test
    fun `legal and illegal filters split batch`() {
        val inputs = listOf(
            BlankStickInput(10.0, 5.0, 2.0),
            BlankStickInput(35.0, 5.0, 2.0)
        )
        assertEquals(1, host.legalInputs(inputs).size)
        assertEquals(1, host.illegalInputs(inputs).size)
    }

    @Test
    fun `dominant illegal and ratio complement`() {
        val inputs = listOf(
            BlankStickInput(10.0, 5.0, 2.0),
            BlankStickInput(35.0, 5.0, 2.0),
            BlankStickInput(35.0, 5.0, 2.0)
        )
        val tally = stats.tally(inputs)
        assertEquals(BlankStatus.OVERSIZE, stats.dominantIllegal(tally))
        assertEquals(1.0, stats.ratioComplement(tally), 1e-9)
        assertEquals(1.0 / 3.0, stats.legalRatio(tally), 1e-9)
    }
}
