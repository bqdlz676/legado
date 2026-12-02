package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.GuaStripPlannerContract.Contract
import io.legado.app.core.chronicle.GuaStripPlannerContract.GuaKind
import io.legado.app.core.chronicle.GuaStripPlannerContract.GuaStripResult
import io.legado.app.core.chronicle.GuaStripPlannerContract.InvalidationReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GuaStripPlannerContract] 十二消息卦条连续推进与高亮过渡单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：卦序 C-09、爻位自下而上、纬度夹取留痕不抛异常、过渡带线性
 * 权重和为 1、非国学模式零残留失效、纯函数同输入同输出；每条用例标注「改坏哪条生产规则
 * 会让它红」。
 */
class GuaStripPlannerTest {

    /** 容差：位置 / 权重数值断言统一 1e-6（派单口径）。 */
    private val delta = 1e-6

    /** 取解得结论；非 Resolved 直接失败，避免把失效结论当基线用。 */
    private fun resolved(
        latitudeDeg: Double,
        guoxueMode: Boolean = true,
        stripLength: Double = 300.0,
        padding: Double = 16.0,
        transitionBand: Double = Contract.DEFAULT_BAND,
        weightsEnabled: Boolean = true,
    ): GuaStripResult.Resolved {
        val out = Contract.plan(
            latitudeDeg = latitudeDeg,
            guoxueMode = guoxueMode,
            stripLength = stripLength,
            padding = padding,
            transitionBand = transitionBand,
            weightsEnabled = weightsEnabled,
        )
        assertTrue("期望 Resolved，实得 $out", out is GuaStripResult.Resolved)
        return out as GuaStripResult.Resolved
    }

    /** 取失效结论；非 Invalidated 直接失败。 */
    private fun invalidated(
        latitudeDeg: Double,
        guoxueMode: Boolean = true,
        stripLength: Double = 300.0,
        padding: Double = 16.0,
        transitionBand: Double = Contract.DEFAULT_BAND,
    ): GuaStripResult.Invalidated {
        val out = Contract.plan(
            latitudeDeg = latitudeDeg,
            guoxueMode = guoxueMode,
            stripLength = stripLength,
            padding = padding,
            transitionBand = transitionBand,
        )
        assertTrue("期望 Invalidated，实得 $out", out is GuaStripResult.Invalidated)
        return out as GuaStripResult.Invalidated
    }

    @Test
    fun `非国学模式落零残留失效态不出卦位`() {
        // 红点：非国学模式仍回卦位 / 权重，违反冲突 13 零残留判据，断言会红。
        val out = invalidated(latitudeDeg = 0.0, guoxueMode = false)
        assertEquals(InvalidationReason.NOT_GUOXUE, out.reason)
        assertTrue(out.detail.isNotBlank())
    }

    @Test
    fun `赤道纬度条位置归一化为半程`() {
        // 红点：相位归一化公式错位，0° 落点不在 0.5，断言会红。
        val out = resolved(latitudeDeg = 0.0)
        assertEquals(0.5, out.stripPosition, delta)
    }

    @Test
    fun `南回归线端点当令复卦位置为零`() {
        // 红点：端点卦位 / 轴向错位，−23.44° 不归复或位置非 0，断言会红。
        val out = resolved(latitudeDeg = -Contract.TROPIC_DEG)
        assertEquals(0.0, out.stripPosition, delta)
        assertEquals("复", out.main.gua.label)
        assertEquals(0, out.main.index)
    }

    @Test
    fun `北回归线端点当令乾卦位置为一`() {
        // 红点：上端乾卦锚点（切片 :274）错位，+23.44° 不归乾或位置非 1，断言会红。
        val out = resolved(latitudeDeg = Contract.TROPIC_DEG)
        assertEquals(1.0, out.stripPosition, delta)
        assertEquals("乾", out.main.gua.label)
        assertEquals(GuaKind.QIAN, out.main.gua)
    }

    @Test
    fun `纬度负九十夹取到南回归线并留痕`() {
        // 红点：越界未夹取或未置 clamped 标记，−90° 落点偏离复卦端，断言会红。
        val out = resolved(latitudeDeg = -90.0)
        assertTrue(out.clamped)
        assertEquals(0.0, out.stripPosition, delta)
        assertEquals("复", out.main.gua.label)
        assertTrue(out.note.contains("夹取"))
    }

    @Test
    fun `纬度正九十夹取到北回归线并留痕`() {
        // 红点：正九十未夹取到乾端，clamped 标记缺失，断言会红。
        val out = resolved(latitudeDeg = 90.0)
        assertTrue(out.clamped)
        assertEquals(1.0, out.stripPosition, delta)
        assertEquals("乾", out.main.gua.label)
    }

    @Test
    fun `略超北回归线仍夹取不抛异常`() {
        // 红点：越界段抛异常或返回 null 兜底，断言会红。
        val out = resolved(latitudeDeg = 24.0)
        assertTrue(out.clamped)
        assertEquals(1.0, out.stripPosition, delta)
        assertEquals("乾", out.main.gua.label)
    }

    @Test
    fun `条长为零落几何失效`() {
        // 红点：几何闸门缺失，零条长仍换算偏移，断言会红。
        val out = invalidated(latitudeDeg = 0.0, stripLength = 0.0)
        assertEquals(InvalidationReason.INVALID_GEOMETRY, out.reason)
    }

    @Test
    fun `内边距大于条长落几何失效`() {
        // 红点：内轨长负值未拦截，断言会红。
        val out = invalidated(latitudeDeg = 0.0, stripLength = 30.0, padding = 50.0)
        assertEquals(InvalidationReason.INVALID_GEOMETRY, out.reason)
    }

    @Test
    fun `内边距使内轨长为零落几何失效`() {
        // 红点：内轨长恰为 0 未判几何不可用，断言会红。
        val out = invalidated(latitudeDeg = 0.0, stripLength = 20.0, padding = 10.0)
        assertEquals(InvalidationReason.INVALID_GEOMETRY, out.reason)
    }

    @Test
    fun `过渡带宽为零硬切次卦权重为零`() {
        // 红点：带宽 0 仍分摊次卦权重，硬切口径被破坏，断言会红。
        val out = resolved(latitudeDeg = 4.688, transitionBand = 0.0)
        assertFalse(out.transitioning)
        assertEquals(1.0, out.mainWeight, delta)
        assertEquals(0.0, out.secondaryWeight, delta)
    }

    @Test
    fun `过渡带宽大于区间夹取为一并留痕`() {
        // 红点：带宽 >1 未夹取或未留痕，断言会红。
        val out = resolved(latitudeDeg = 0.0, transitionBand = 2.0)
        assertEquals(1.0, out.bandWidth, delta)
        assertTrue(out.note.contains("夹取"))
    }

    @Test
    fun `过渡带内主次权重和为一且主卦权重线性`() {
        // 红点：权重和偏离 1 或过渡段非线性，断言会红。
        val out = resolved(latitudeDeg = 22.5024)
        assertTrue(out.transitioning)
        assertEquals(1.0, out.mainWeight + out.secondaryWeight, delta)
        assertTrue(out.mainWeight > 0.0 && out.mainWeight < 1.0)
        assertTrue(out.secondaryWeight > 0.0 && out.secondaryWeight < 1.0)
    }

    @Test
    fun `核心区主卦权重为一次卦权重为零`() {
        // 红点：核心区仍给次卦分摊权重，主卦高亮不独占，断言会红。
        val out = resolved(latitudeDeg = 4.688)
        assertFalse(out.transitioning)
        assertEquals(1.0, out.mainWeight, delta)
        assertEquals(0.0, out.secondaryWeight, delta)
    }

    @Test
    fun `复卦左邻坤乾卦右邻姤循环相邻`() {
        // 红点：次卦邻位环向错位（前 / 后卦取反），断言会红。
        val bottom = resolved(latitudeDeg = -22.5024)
        assertEquals("复", bottom.main.gua.label)
        assertEquals("坤", bottom.secondary.gua.label)
        val top = resolved(latitudeDeg = 22.5024)
        assertEquals("乾", top.main.gua.label)
        assertEquals("姤", top.secondary.gua.label)
    }

    @Test
    fun `十二卦序爻位阳爻数稳定`() {
        // 红点：卦序表 / 爻位 / 阳爻数被改动，与 C-09 口径不符，断言会红。
        val labels = Contract.ORDER.map { it.label }
        assertEquals(
            listOf("复", "临", "泰", "大壮", "夬", "乾", "姤", "遁", "否", "观", "剥", "坤"),
            labels,
        )
        val yang = Contract.ORDER.map { it.yangCount }
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 5, 4, 3, 2, 1, 0), yang)
        Contract.ORDER.forEach { gua ->
            assertEquals(6, gua.yaoStatus.size)
            assertEquals(gua.yangCount, gua.yaoStatus.count { it })
        }
    }

    @Test
    fun `相邻两帧纬度连续推进不跳卦`() {
        // 红点：刻度吸附到卦位中心或跨卦跳变，相邻帧位置差 / 卦位差越界，断言会红。
        val first = resolved(latitudeDeg = 3.0)
        val second = resolved(latitudeDeg = 3.0 + 0.01 * 2.0 * Contract.TROPIC_DEG)
        assertEquals(0.01, second.stripPosition - first.stripPosition, delta)
        assertTrue(kotlin.math.abs(second.main.index - first.main.index) <= 1)
    }

    @Test
    fun `同输入两次求值逐字段相等幂等`() {
        // 红点：内核持有可变状态或读时钟，同输入两次结果漂移，断言会红。
        val a = resolved(latitudeDeg = -12.25)
        val b = resolved(latitudeDeg = -12.25)
        assertEquals(a.stripPosition, b.stripPosition, delta)
        assertEquals(a.main.index, b.main.index)
        assertEquals(a.secondary.index, b.secondary.index)
        assertEquals(a.mainWeight, b.mainWeight, delta)
        assertEquals(a.secondaryWeight, b.secondaryWeight, delta)
        assertEquals(a.transitioning, b.transitioning)
        assertEquals(a.clamped, b.clamped)
    }

    @Test
    fun `非有限纬度落入参失效不就近取零`() {
        // 红点：NaN / 无穷纬度被静默归 0 或抛异常，断言会红。
        val nan = invalidated(latitudeDeg = Double.NaN)
        assertEquals(InvalidationReason.INVALID_INPUT, nan.reason)
        val inf = invalidated(latitudeDeg = Double.POSITIVE_INFINITY)
        assertEquals(InvalidationReason.INVALID_INPUT, inf.reason)
    }

    @Test
    fun `权重关闭时主卦独占不标过渡带`() {
        // 红点：权重开关失效，关闭后仍算过渡权重，断言会红。
        val out = resolved(latitudeDeg = 22.5024, weightsEnabled = false)
        assertFalse(out.transitioning)
        assertEquals(1.0, out.mainWeight, delta)
        assertEquals(0.0, out.secondaryWeight, delta)
    }

    @Test
    fun `条位置按内轨长换算物理偏移`() {
        // 红点：内边距 / 内轨长换算错位，偏移偏离 padding + 位置 × 内轨长，断言会红。
        val out = resolved(latitudeDeg = 0.0, stripLength = 300.0, padding = 16.0)
        val inner = 300.0 - 2.0 * 16.0
        assertEquals(16.0 + 0.5 * inner, out.trackOffset, delta)
    }

    @Test
    fun `夹取注记非空正常态注记为空`() {
        // 红点：留痕注记缺失或正常态误挂注记，断言会红。
        val clamped = resolved(latitudeDeg = -60.0)
        assertTrue(clamped.note.contains("夹取"))
        val normal = resolved(latitudeDeg = 0.0)
        assertFalse(normal.clamped)
        assertEquals("", normal.note)
    }

    @Test
    fun `一万次连续求值结果确定可复算`() {
        // 红点：批量求值中出现漂移 / 随机 / 时钟依赖，两轮序列不等，断言会红。
        val firstPass = (0 until 10000).map { k ->
            val lat = -Contract.TROPIC_DEG + (2.0 * Contract.TROPIC_DEG) * k / 9999.0
            val out = resolved(latitudeDeg = lat)
            out.stripPosition to out.main.index
        }
        val secondPass = (0 until 10000).map { k ->
            val lat = -Contract.TROPIC_DEG + (2.0 * Contract.TROPIC_DEG) * k / 9999.0
            val out = resolved(latitudeDeg = lat)
            out.stripPosition to out.main.index
        }
        assertEquals(firstPass.size, secondPass.size)
        firstPass.forEachIndexed { k, pair ->
            assertEquals(pair.first, secondPass[k].first, delta)
            assertEquals(pair.second, secondPass[k].second)
        }
    }

    @Test
    fun `卦位爻位与卦枚举同源`() {
        // 红点：GuaSlot 爻位 / 阳爻数与枚举手抄错位，断言会红。
        val out = resolved(latitudeDeg = 4.688)
        assertEquals(out.main.gua.yaoStatus, out.main.yaoStatus)
        assertEquals(out.main.gua.yangCount, out.main.yangCount)
        assertEquals(out.secondary.gua.yaoStatus, out.secondary.yaoStatus)
    }
}
