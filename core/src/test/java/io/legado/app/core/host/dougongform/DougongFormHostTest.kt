package io.legado.app.core.host.dougongform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斗拱铺作推算宿主测试。
 * 覆盖：正常推算、边界（0/5/越界）、非法入参、幂等、单调关系、回显兜底。
 */
class DougongFormHostTest {

    private val host = DougongFormHost()

    // 一跳一等材：出一跳为五铺作（4 + 1）。
    @Test
    fun `一跳一等材得五铺作`() {
        val r = host.compute(1, 1)
        assertEquals(DougongFormStats.ERR_OK, r.errorCode)
        assertEquals(5, r.layers)
    }

    // 不出跳：四铺作，分解表为空。
    @Test
    fun `零跳为四铺作且无逐跳分解`() {
        val r = host.compute(0, 3)
        assertEquals(4, r.layers)
        assertTrue(r.breakdown.isEmpty())
    }

    // 五跳上限：九铺作，仍属合法区间。
    @Test
    fun `五跳上限得九铺作`() {
        val r = host.compute(5, 2)
        assertEquals(9, r.layers)
        assertEquals(5, r.breakdown.size)
    }

    // 同一跳数下，八等材宽高小于一等材：材等越小用材越小。
    @Test
    fun `八等材尺寸小于一等材`() {
        val big = host.compute(2, 1)
        val small = host.compute(2, 8)
        assertTrue(big.supportWidth > small.supportWidth)
        assertTrue(big.totalHeight > small.totalHeight)
    }

    // 出跳数负数：回出跳越界错误码，不抛异常。
    @Test
    fun `出跳负数回错误码`() {
        val r = host.compute(-1, 1)
        assertEquals(DougongFormStats.ERR_CHU_TIAO, r.errorCode)
    }

    // 出跳数超五跳：同样回越界码。
    @Test
    fun `出跳超上限回错误码`() {
        val r = host.compute(6, 1)
        assertEquals(DougongFormStats.ERR_CHU_TIAO, r.errorCode)
    }

    // 材等 0 越界。
    @Test
    fun `材等零回错误码`() {
        val r = host.compute(1, 0)
        assertEquals(DougongFormStats.ERR_CAI_DENG, r.errorCode)
    }

    // 材等 9 越界。
    @Test
    fun `材等九回错误码`() {
        val r = host.compute(1, 9)
        assertEquals(DougongFormStats.ERR_CAI_DENG, r.errorCode)
    }

    // 双项越界：单独成双项码，便于录入侧分别提示。
    @Test
    fun `双项越界回双项码`() {
        val r = host.compute(-3, 12)
        assertEquals(DougongFormStats.ERR_BOTH, r.errorCode)
    }

    // 幂等：同一输入连算两次，结论逐项相等。
    @Test
    fun `重复推算结果一致`() {
        val a = host.compute(3, 4)
        val b = host.compute(3, 4)
        assertEquals(a, b)
    }

    // 承托宽度随跳数单调增大：每跳都在累加挑长。
    @Test
    fun `宽度随跳数单调增大`() {
        val zero = host.compute(0, 1)
        val one = host.compute(1, 1)
        val two = host.compute(2, 1)
        assertTrue(one.supportWidth > zero.supportWidth)
        assertTrue(two.supportWidth > one.supportWidth)
    }

    // 非法对象字段齐全：宽高、层数落零，名分回显非空。
    @Test
    fun `非法结果字段齐全不回空`() {
        val r = host.compute(-2, 0)
        assertNotNull(r)
        assertEquals(0, r.layers)
        assertEquals(0.0, r.supportWidth, 0.0)
        assertEquals(0.0, r.totalHeight, 0.0)
        assertNotNull(r.caiName)
        assertNotNull(r.breakdown)
    }

    // 便捷重载与模型入参结果一致：两条入口口径必须相同。
    @Test
    fun `重载与模型入口结果一致`() {
        val direct = host.compute(2, 5)
        val viaModel = host.compute(DougongFormModel(2, 5))
        assertEquals(direct, viaModel)
    }

    // 逐跳分解表行数等于跳数，末行累计宽等于承托宽。
    @Test
    fun `分解表行数与累计宽吻合`() {
        val r = host.compute(3, 3)
        assertEquals(3, r.breakdown.size)
        val last = r.breakdown.last()
        assertEquals(r.supportWidth, last.cumulativeWidth, 1e-9)
    }

    // 挑出等级档界：0 跳坐斗、一跳单挑、三跳重挑。
    @Test
    fun `挑出等级按跳数落档`() {
        assertEquals("坐斗", host.compute(0, 1).loadGrade)
        assertEquals("单挑", host.compute(1, 1).loadGrade)
        assertEquals("重挑", host.compute(3, 1).loadGrade)
    }

    // 材等分档：一二等大式、三四五中式、六七八小式。
    @Test
    fun `材等落入大中小三档`() {
        assertEquals(DougongFormModel.SIZE_DA, host.compute(1, 1).sizeClass)
        assertEquals(DougongFormModel.SIZE_ZHONG, host.compute(1, 4).sizeClass)
        assertEquals(DougongFormModel.SIZE_XIAO, host.compute(1, 7).sizeClass)
    }

    // 比较器：宽高排序返回确定的序关系。
    @Test
    fun `宽高比较器返回正负序`() {
        val a = host.compute(3, 1)
        val b = host.compute(1, 8)
        assertTrue(host.compareWidth(a, b) > 0)
        assertTrue(host.compareHeight(a, b) > 0)
    }

    // 回显：合法给铺作描述，非法给错误码提示，恒非空文本。
    @Test
    fun `回显文本恒非空`() {
        assertNotNull(host.describe(host.compute(2, 2)))
        assertNotNull(host.describe(host.compute(-1, 1)))
    }

    @Test
    fun `斗口分换算合法与越界具体值`() {
        assertEquals(10.0, host.douKouFen(1), 1e-9)
        assertEquals(0.0, host.douKouFen(9), 1e-9)
    }

    @Test
    fun `合法回显文案与同宽比较相等`() {
        val r = host.compute(2, 2)
        assertEquals("二等材·6 铺作·单挑", host.describe(r))
        assertEquals(0, host.compareWidth(r, host.compute(2, 2)))
    }
}
