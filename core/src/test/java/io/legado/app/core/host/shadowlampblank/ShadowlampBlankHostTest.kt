package io.legado.app.core.host.shadowlampblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 空态兜底测试：六种病态输入各归确定类别，覆盖正常态、幂等、空态汇总与工厂确定性。

class ShadowlampBlankHostTest {

    private val host = ShadowlampBlankHost()

    @Test
    fun `正常入参记为正常态不触发兜底`() {
        val out = host.resolve(BlankInput(24.0, 16.0, 6.0, 3, 36.0))
        assertTrue(out.isNormal)
        assertFalse(out.fallbackApplied)
        assertEquals(BlankKind.NORMAL, out.kind)
    }

    @Test
    fun `高宽皆空归入空面具档`() {
        val out = host.resolve(BlankInput(0.0, 0.0, 0.0, 3, 30.0))
        assertEquals(BlankKind.EMPTY_MASK, out.kind)
        assertTrue(out.fallbackApplied)
    }

    @Test
    fun `零关节归入零关节档`() {
        val out = host.resolve(BlankInput(24.0, 16.0, 6.0, 0, 30.0))
        assertEquals(BlankKind.ZERO_JOINT, out.kind)
    }

    @Test
    fun `负杆长归入负杆长档`() {
        val out = host.resolve(BlankInput(24.0, 16.0, 6.0, 3, -4.0))
        assertEquals(BlankKind.NEG_ROD, out.kind)
    }

    @Test
    fun `参数全 NaN 归入全缺失档`() {
        val out = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN, 3, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, out.kind)
    }

    @Test
    fun `极巨尺寸归入极巨档`() {
        val out = host.resolve(BlankInput(2.0e7, 16.0, 6.0, 3, 30.0))
        assertEquals(BlankKind.VAST, out.kind)
    }

    @Test
    fun `极微尺寸归入极微档`() {
        val out = host.resolve(BlankInput(1.0e-9, 16.0, 6.0, 3, 30.0))
        assertEquals(BlankKind.TINY, out.kind)
    }

    @Test
    fun `兜底结果对象永不为空`() {
        val out = host.resolve(BlankInput(0.0, 0.0, 0.0, 0, -1.0))
        assertNotNull(out)
    }

    @Test
    fun `兜底字段回填默认值`() {
        val out = host.allNan()
        assertEquals(ShadowlampBlankAnchor.DEFAULT_HEIGHT, out.height, 1e-9)
        assertEquals(ShadowlampBlankAnchor.DEFAULT_WIDTH, out.width, 1e-9)
        assertEquals(ShadowlampBlankAnchor.DEFAULT_EYE, out.eyeSpacing, 1e-9)
        assertEquals(ShadowlampBlankAnchor.DEFAULT_FREEDOM, out.freedom)
        assertEquals(ShadowlampBlankAnchor.DEFAULT_ROD_RATIO, out.rodRatio, 1e-9)
    }

    @Test
    fun `同一入参重复解析结果一致`() {
        val input = BlankInput(0.0, 0.0, 0.0, 0, -1.0)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    @Test
    fun `空面具工厂返回确定对象`() {
        assertEquals(BlankKind.EMPTY_MASK, host.emptyMask().kind)
    }

    @Test
    fun `零关节工厂返回确定对象`() {
        assertEquals(BlankKind.ZERO_JOINT, host.zeroJoint().kind)
    }

    @Test
    fun `负杆长工厂返回确定对象`() {
        assertEquals(BlankKind.NEG_ROD, host.negativeRod().kind)
    }

    @Test
    fun `全缺失工厂返回确定对象`() {
        assertEquals(BlankKind.ALL_NAN, host.allNan().kind)
    }

    @Test
    fun `极巨工厂返回确定对象`() {
        assertEquals(BlankKind.VAST, host.vast().kind)
    }

    @Test
    fun `极微工厂返回确定对象`() {
        assertEquals(BlankKind.TINY, host.tiny().kind)
    }

    @Test
    fun `正常态杆长配比按面高计算`() {
        val out = host.resolve(BlankInput(24.0, 16.0, 6.0, 3, 36.0))
        assertEquals(1.5, out.rodRatio, 1e-9)
    }

    @Test
    fun `单个眼孔 NaN 不抛异常正常落档`() {
        val out = host.resolve(BlankInput(24.0, 16.0, Double.NaN, 3, 30.0))
        assertNotNull(out)
        assertTrue(out.isNormal)
    }

    @Test
    fun `空清单汇总返回全零兜底`() {
        val stats = ShadowlampBlankStatsCalculator().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.fingerprint, 1e-9)
    }

    @Test
    fun `六类兜底结果均标记已兜底`() {
        val outs = listOf(
            host.emptyMask(),
            host.zeroJoint(),
            host.negativeRod(),
            host.allNan(),
            host.vast(),
            host.tiny()
        )
        assertTrue(outs.all { it.fallbackApplied })
        assertEquals(6, outs.size)
    }

    // 主路径：正常入参四维审计全亮灯；眼距脏值时 eyePresent 回落 false。
    @Test
    fun `audit lights all present on clean input`() {
        val clean = host.audit(BlankInput(24.0, 16.0, 6.0, 3, 30.0))
        assertTrue(clean.allPresent)
        val dirty = host.audit(BlankInput(24.0, 16.0, Double.NaN, 3, 30.0))
        assertFalse(dirty.eyePresent)
    }

    // 边界：高度等于极微下限 1e-6 不算极微，按正常入参通过。
    @Test
    fun `tiny floor equal threshold passes as normal`() {
        val out = host.resolve(BlankInput(1.0e-6, 16.0, 6.0, 3, 30.0))
        assertEquals(BlankKind.NORMAL, out.kind)
        assertTrue(out.isNormal)
    }
}
