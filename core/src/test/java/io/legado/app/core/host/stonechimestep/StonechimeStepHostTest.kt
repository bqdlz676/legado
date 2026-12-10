package io.legado.app.core.host.stonechimestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五声落阶测试：覆盖五阶正常落位、左右边界等值归属、非法值域、NaN、幂等与空态汇总。
 */
class StonechimeStepHostTest {

    private val host = StonechimeStepHost()
    private val summarizer = StonechimeStepStatsSummarizer()
    private val min = 0.0
    private val max = 100.0

    @Test
    fun `阶内十分之一落宫`() {
        val model = host.classify(10.0, min, max)
        assertTrue(model.isValid)
        assertEquals(0, model.stepOrder)
        assertEquals("宫", model.stepTitle)
    }

    @Test
    fun `阶内三十分落商`() {
        val model = host.classify(30.0, min, max)
        assertEquals(1, model.stepOrder)
        assertEquals("商", model.stepTitle)
    }

    @Test
    fun `阶内五十分落角`() {
        val model = host.classify(50.0, min, max)
        assertEquals(2, model.stepOrder)
        assertEquals("角", model.stepTitle)
    }

    @Test
    fun `阶内七十分落徵`() {
        val model = host.classify(70.0, min, max)
        assertEquals(3, model.stepOrder)
        assertEquals("徵", model.stepTitle)
    }

    @Test
    fun `阶内九十分落羽`() {
        val model = host.classify(90.0, min, max)
        assertEquals(4, model.stepOrder)
        assertEquals("羽", model.stepTitle)
    }

    @Test
    fun `下界等值按左闭口径归宫`() {
        val model = host.classify(0.0, min, max)
        assertEquals(0, model.stepOrder)
    }

    @Test
    fun `上界等值按写死口径归羽`() {
        val model = host.classify(100.0, min, max)
        assertEquals(4, model.stepOrder)
        assertEquals("羽", model.stepTitle)
    }

    @Test
    fun `段首边界二十分归商不归宫`() {
        val model = host.classify(20.0, min, max)
        assertEquals(1, model.stepOrder)
    }

    @Test
    fun `值域上界小于下界返回定义域非法`() {
        val model = host.classify(50.0, 80.0, 20.0)
        assertEquals(StonechimeStepModel.CODE_DOMAIN_INVALID, model.errorCode)
    }

    @Test
    fun `数值低于下界返回越下界错误码`() {
        val model = host.classify(-1.0, min, max)
        assertEquals(StonechimeStepModel.CODE_BELOW_MIN, model.errorCode)
    }

    @Test
    fun `数值高于上界返回越上界错误码`() {
        val model = host.classify(101.0, min, max)
        assertEquals(StonechimeStepModel.CODE_ABOVE_MAX, model.errorCode)
    }

    @Test
    fun `数值为 NaN 返回非有限错误码`() {
        val model = host.classify(Double.NaN, min, max)
        assertEquals(StonechimeStepModel.CODE_NON_FINITE, model.errorCode)
    }

    @Test
    fun `同批数值两次落阶结果一致即幂等`() {
        val first = host.classify(55.0, min, max)
        val second = host.classify(55.0, min, max)
        assertEquals(first, second)
    }

    @Test
    fun `空批次汇总全零且不崩`() {
        val stats = summarizer.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(5, stats.countByOrder.size)
        assertTrue(stats.errorsByCode.isEmpty())
    }

    @Test
    fun `五阶各一条汇总计数均为一`() {
        val list = host.classifyAll(listOf(10.0, 30.0, 50.0, 70.0, 90.0), min, max)
        val stats = summarizer.summarize(list)
        assertEquals(5, stats.validCount)
        assertEquals(listOf(1, 1, 1, 1, 1), stats.countByOrder)
        assertTrue(summarizer.isPentatonicComplete(stats))
    }

    @Test
    fun `只落两阶时五声不完整`() {
        val list = host.classifyAll(listOf(10.0, 30.0), min, max)
        val stats = summarizer.summarize(list)
        assertFalse(summarizer.isPentatonicComplete(stats))
    }

    @Test
    fun `批量判定保留错误条目供按码聚合`() {
        val list = host.classifyAll(listOf(10.0, -5.0, 150.0), min, max)
        assertEquals(3, list.size)
        assertEquals(2, list.count { !it.isValid })
    }

    @Test
    fun `边界快照左右边界与阶名自洽`() {
        val model = host.classify(40.0, min, max)
        assertEquals(40.0, model.lowBound, 1.0e-9)
        assertEquals(60.0, model.highBound, 1.0e-9)
    }

    // 主路径：段首边界 60.0 归徵阶，不归角阶。
    @Test
    fun `segment head sixty falls zhi`() {
        val model = host.classify(60.0, min, max)
        assertEquals(3, model.stepOrder)
        assertEquals("徵", model.stepTitle)
    }

    // 边界：段首边界 80.0 归羽阶，不归徵阶。
    @Test
    fun `segment head eighty falls yu`() {
        val model = host.classify(80.0, min, max)
        assertEquals(4, model.stepOrder)
        assertEquals("羽", model.stepTitle)
    }
}
