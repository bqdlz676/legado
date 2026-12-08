package io.legado.app.core.host.bamboohateform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形制模块单测：覆盖正常推算、边界值、非法入参、空态汇总、幂等与等值归属。
 * 断言只依赖 Host/Stats 的公开口径，不反向耦合几何内部实现。
 */
class BamboohateformHostTest {

    private val host = BamboohateformHost()
    private val stats = BamboohateformStats()

    @Test
    fun `正常笠径笠高骨数推算成功`() {
        val r = host.evaluate(FormInput(42.0, 18.0, 16))
        assertTrue(r.ok)
        assertEquals(0, r.errorCode)
        assertTrue(r.arcArea > 0.0)
        assertTrue(r.stripLength > 0.0)
    }

    @Test
    fun `遮蔽半径等于笠径一半`() {
        val r = host.evaluate(FormInput(42.0, 18.0, 16))
        assertEquals(21.0, r.shieldRadius, 1e-9)
    }

    @Test
    fun `母线长大于笠高与笠径半长`() {
        val r = host.evaluate(FormInput(40.0, 10.0, 12))
        assertTrue(r.slantLength > 10.0)
        assertTrue(r.slantLength > 20.0)
    }

    @Test
    fun `篾总长不少于纵骨用料`() {
        val r = host.evaluate(FormInput(40.0, 10.0, 12))
        val longitudinal = 12 * r.slantLength
        assertTrue(r.stripLength >= longitudinal)
    }

    @Test
    fun `笠径为零判非法不抛异常`() {
        val r = host.evaluate(FormInput(0.0, 18.0, 16))
        assertTrue(!r.ok)
        assertTrue(r.errorCode != 0)
    }

    @Test
    fun `笠径为负判非法`() {
        val r = host.evaluate(FormInput(-42.0, 18.0, 16))
        assertTrue(!r.ok)
    }

    @Test
    fun `笠高为零判非法`() {
        val r = host.evaluate(FormInput(42.0, 0.0, 16))
        assertTrue(!r.ok)
        assertEquals(FormLimits.CODE_HEIGHT_INVALID, r.errorCode)
    }

    @Test
    fun `笠高为负判非法`() {
        val r = host.evaluate(FormInput(42.0, -5.0, 16))
        assertTrue(!r.ok)
    }

    @Test
    fun `竹骨数为零判非法`() {
        val r = host.evaluate(FormInput(42.0, 18.0, 0))
        assertTrue(!r.ok)
        assertEquals(FormLimits.CODE_RIBS_INVALID, r.errorCode)
    }

    @Test
    fun `竹骨数为负判非法`() {
        val r = host.evaluate(FormInput(42.0, 18.0, -8))
        assertTrue(!r.ok)
    }

    @Test
    fun `笠径为NaN返回错误码不抛异常`() {
        val r = host.evaluate(FormInput(Double.NaN, 18.0, 16))
        assertTrue(!r.ok)
        assertEquals(FormLimits.CODE_DIAMETER_NOT_FINITE, r.errorCode)
    }

    @Test
    fun `笠径为无穷大判越界类非法`() {
        val r = host.evaluate(FormInput(Double.POSITIVE_INFINITY, 18.0, 16))
        assertTrue(!r.ok)
    }

    @Test
    fun `竹骨数取下限四根仍合法`() {
        val r = host.evaluate(FormInput(30.0, 12.0, FormLimits.RIBS_MIN))
        assertTrue(r.ok)
    }

    @Test
    fun `竹骨数取上限六十四根仍合法`() {
        val r = host.evaluate(FormInput(30.0, 12.0, FormLimits.RIBS_MAX))
        assertTrue(r.ok)
    }

    @Test
    fun `相同入参两次推算结果幂等`() {
        val a = host.evaluate(FormInput(42.0, 18.0, 16))
        val b = host.evaluate(FormInput(42.0, 18.0, 16))
        assertEquals(a.arcArea, b.arcArea, 1e-12)
        assertEquals(a.stripLength, b.stripLength, 1e-12)
    }

    @Test
    fun `空结果汇总退回全零不抛空指针`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.averageArea, 1e-12)
        assertEquals(0.0, s.validRatio, 1e-12)
    }

    @Test
    fun `汇总只在合法条目上取均值`() {
        val ok = host.evaluate(FormInput(42.0, 18.0, 16))
        val bad = host.evaluate(FormInput(-1.0, 18.0, 16))
        val s = stats.summarize(listOf(ok, bad))
        assertEquals(2, s.total)
        assertEquals(1, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(ok.arcArea, s.averageArea, 1e-12)
    }

    @Test
    fun `用料密度在合法样本上为正`() {
        val r = host.evaluate(FormInput(42.0, 18.0, 16))
        assertTrue(stats.materialDensity(r) > 0.0)
    }

    @Test
    fun `evaluateAll 保持入参顺序与合法条数`() {
        val results = host.evaluateAll(
            listOf(FormInput(42.0, 18.0, 16), FormInput(-1.0, 18.0, 16))
        )
        assertEquals(2, results.size)
        assertTrue(results[0].ok)
        assertFalse(results[1].ok)
    }

    @Test
    fun `sizeClass 按笠径分档非法回落小笠`() {
        assertEquals(FormSizeClass.SMALL, host.sizeClass(host.evaluate(FormInput(15.0, 12.0, 8))))
        assertEquals(FormSizeClass.MEDIUM, host.sizeClass(host.evaluate(FormInput(42.0, 18.0, 16))))
        assertEquals(FormSizeClass.LARGE, host.sizeClass(host.evaluate(FormInput(80.0, 30.0, 24))))
        assertEquals(FormSizeClass.SMALL, host.sizeClass(host.evaluate(FormInput(-1.0, 18.0, 16))))
    }

    @Test
    fun `compare 面积大者胜非法对照胜者为空`() {
        val big = host.evaluate(FormInput(42.0, 18.0, 16))
        val small = host.evaluate(FormInput(30.0, 12.0, 12))
        val cmp = host.compare("big", big, "small", small)
        assertTrue(cmp.areaGap > 0.0)
        assertEquals("big", cmp.winnerId)
        val bad = host.evaluate(FormInput(-1.0, 18.0, 16))
        val broken = host.compare("big", bad, "small", small)
        assertEquals("", broken.winnerId)
        assertEquals(0.0, broken.areaGap, 1e-12)
    }

    @Test
    fun `breakdownBySize 分档归集与平均骨数`() {
        val results = host.evaluateAll(
            listOf(
                FormInput(80.0, 30.0, 24),
                FormInput(42.0, 18.0, 16),
                FormInput(-1.0, 18.0, 16)
            )
        )
        val breakdown = stats.breakdownBySize(results, host)
        assertEquals(1, breakdown.large)
        assertEquals(1, breakdown.medium)
        assertEquals(1, breakdown.small)
        assertEquals(20, breakdown.averageRibs)
    }

    @Test
    fun `medianArea 单值直取空表归零`() {
        val ok = host.evaluate(FormInput(42.0, 18.0, 16))
        assertEquals(ok.arcArea, stats.medianArea(listOf(ok)), 1e-12)
        assertEquals(0.0, stats.medianArea(emptyList()), 1e-12)
    }

    @Test
    fun `areaPerRib 合法面积除以骨数非法归零`() {
        val ok = host.evaluate(FormInput(42.0, 18.0, 16))
        assertEquals(ok.arcArea / 16.0, stats.areaPerRib(ok), 1e-12)
        val bad = host.evaluate(FormInput(-1.0, 18.0, 16))
        assertEquals(0.0, stats.areaPerRib(bad), 1e-12)
        assertTrue(stats.isValid(ok))
        assertFalse(stats.isValid(bad))
    }
}
