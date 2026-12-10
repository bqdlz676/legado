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

    // 等值归属：9 归阶五。
    @Test
    fun `上界九归阶五`() {
        val r = host.classify(9)
        assertEquals(5, r.stepIndex)
        // 阶五区间 [9,9] 上下界重合，装配时先判下界（CaissonStepStats.ok: kind when 顺序）→ 下界
        assertEquals("下界", r.boundaryKind)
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

    // 无穷大同样按非数值拦下，不渗进区间比较。
    @Test
    fun `无穷大回非数值错误码`() {
        assertEquals(CaissonStepStats.ERR_NAN, host.classify(Double.POSITIVE_INFINITY).errorCode)
    }

    // 二层是阶一上界，闭区间归阶一并记上界。
    @Test
    fun `二层记阶一上界`() {
        val r = host.classify(2)
        assertTrue(r.onBoundary)
        assertEquals("上界", r.boundaryKind)
    }

    // 到代表层数的差值：二层对单层代表差 1。
    @Test
    fun `差值取代表层距离`() {
        assertEquals(1, host.classify(2).distanceToRepresentative)
    }

    // 代表层数直取：阶三代表 5；阶号越界回 0。
    @Test
    fun `代表层数与越界兜底`() {
        assertEquals(5, host.representativeOf(3))
        assertEquals(0, host.representativeOf(9))
    }

    // 阶号前后步：初阶不前退、顶级不后越，非法回 0。
    @Test
    fun `阶号前后步钳制`() {
        assertEquals(1, host.previousStep(1))
        assertEquals(5, host.nextStep(5))
        assertEquals(0, host.previousStep(0))
    }

    // 录入原因四态固定文案。
    @Test
    fun `录入原因四态`() {
        assertEquals("低于单层", host.reasonOf(0))
        assertEquals("超过九重", host.reasonOf(10))
        assertEquals("偶数层非奇数制", host.reasonOf(2))
        assertEquals("合制", host.reasonOf(5))
    }

    // 区间回显：合法给闭区间，非法回未定阶。
    @Test
    fun `区间回显与未定阶兜底`() {
        assertEquals("3–4 层", host.boundText(2))
        assertEquals("未定阶", host.boundText(0))
    }

    // 常量与覆盖区间回读。
    @Test
    fun `阶数与覆盖区间`() {
        assertEquals(5, host.stepCount())
        assertEquals("1–9 层", host.coveredRange())
    }

    // 混合批量：非法条目不影响其余，错误码原样保留。
    @Test
    fun `混合批量保留非法条`() {
        val list = host.classifyAll(listOf(1, 10))
        assertEquals(2, list.size)
        assertEquals(CaissonStepStats.ERR_TOO_HIGH, list[1].errorCode)
    }
}
