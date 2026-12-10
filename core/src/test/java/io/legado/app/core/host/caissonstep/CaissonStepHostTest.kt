package io.legado.app.core.host.caissonstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藻井落阶宿主测试。
 * 覆盖：五阶正常落阶、等值归属、边界（0/9/10/负/NaN）、偶数并入、幂等、批量。
 */
class CaissonStepHostTest {

    private val host = CaissonStepHost()

    // 一层：初阶单层藻井。
    @Test
    fun `一层落入阶一`() {
        val r = host.classify(1)
        assertEquals(CaissonStepStats.ERR_OK, r.errorCode)
        assertEquals(1, r.stepIndex)
        assertTrue(r.standard)
    }

    // 三层：阶二。
    @Test
    fun `三层落入阶二`() {
        val r = host.classify(3)
        assertEquals(2, r.stepIndex)
        assertEquals("三叠藻井", r.stepName)
    }

    // 五层：阶三。
    @Test
    fun `五层落入阶三`() {
        val r = host.classify(5)
        assertEquals(3, r.stepIndex)
    }

    // 七层：阶四。
    @Test
    fun `七层落入阶四`() {
        val r = host.classify(7)
        assertEquals(4, r.stepIndex)
    }

    // 九层：阶五顶级。
    @Test
    fun `九层落入阶五`() {
        val r = host.classify(9)
        assertEquals(5, r.stepIndex)
        assertEquals("九叠藻井", r.stepName)
    }

    // 等值归属：3 是阶二下界，闭区间归阶二。
    @Test
    fun `下界三归阶二`() {
        assertEquals(2, host.classify(3).stepIndex)
        assertTrue(host.classify(3).onBoundary)
        assertEquals("下界", host.classify(3).boundaryKind)
    }

    // 等值归属：5 归阶三。
    @Test
    fun `下界五归阶三`() {
        assertEquals(3, host.classify(5).stepIndex)
    }

    // 等值归属：7 归阶四。
    @Test
    fun `下界七归阶四`() {
        assertEquals(4, host.classify(7).stepIndex)
    }

    // 等值归属：9 归阶五上界。
    @Test
    fun `上界九归阶五`() {
        val r = host.classify(9)
        assertEquals(5, r.stepIndex)
        assertEquals("上界", r.boundaryKind)
    }

    // 零层：低于下限错误码。
    @Test
    fun `零层回下限错误码`() {
        val r = host.classify(0)
        assertEquals(CaissonStepStats.ERR_TOO_LOW, r.errorCode)
    }

    // 十层：高于上限错误码。
    @Test
    fun `十层回上限错误码`() {
        val r = host.classify(10)
        assertEquals(CaissonStepStats.ERR_TOO_HIGH, r.errorCode)
    }

    // 负数：同下限越界。
    @Test
    fun `负层数回下限错误码`() {
        assertEquals(CaissonStepStats.ERR_TOO_LOW, host.classify(-4).errorCode)
    }

    // NaN：非数值错误码，结果对象非空。
    @Test
    fun `NaN 回非数值错误码`() {
        val r = host.classify(Double.NaN)
        assertEquals(CaissonStepStats.ERR_NAN, r.errorCode)
        assertNotNull(r)
    }

    // 偶数二层：并入阶一并挂形制提示，不判死刑。
    @Test
    fun `偶数二层并入阶一`() {
        val r = host.classify(2)
        assertEquals(1, r.stepIndex)
        assertTrue(r.evenAdjusted)
        assertFalse(r.standard)
    }

    // 偶数四层：并入阶二。
    @Test
    fun `偶数四层并入阶二`() {
        assertEquals(2, host.classify(4).stepIndex)
    }

    // 幂等：同一层数连判两次结论相等。
    @Test
    fun `重复落阶结果一致`() {
        assertEquals(host.classify(5), host.classify(5))
    }

    // 批量落阶：条数与入参一一对应，空表回空表。
    @Test
    fun `批量落阶逐条对应`() {
        val list = host.classifyAll(listOf(1, 3, 9))
        assertEquals(3, list.size)
        assertEquals(1, list[0].stepIndex)
        assertEquals(2, list[1].stepIndex)
        assertEquals(5, list[2].stepIndex)
        assertTrue(host.classifyAll(emptyList()).isEmpty())
    }

    // 标准层判定：奇数标准层为真，偶数与越界为假。
    @Test
    fun `标准层序列判定`() {
        assertTrue(host.isStandard(7))
        assertFalse(host.isStandard(6))
        assertFalse(host.isStandard(11))
    }

    // 等级比较：阶五高于阶一。
    @Test
    fun `阶序比较高下`() {
        val low = host.classify(1)
        val high = host.classify(9)
        assertTrue(host.compareGrade(high, low) > 0)
    }

    // 回显与区间标签恒非空。
    @Test
    fun `回显文本恒非空`() {
        assertNotNull(host.describe(host.classify(5)))
        assertNotNull(host.boundText(3))
        assertNotNull(host.describe(host.classify(-1)))
    }
}
