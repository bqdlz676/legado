package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * 帧状态契约单测（纯 JVM）。覆盖 §4.6.2（371–383 字段）、§4.6.4（385 幂等签名）、
 * §4.5 四态降级、冲突 6 换日边界；正例 / 边界 / 非法三类齐。
 */
class CosmoStateTest {

    private fun epoch(y: Int, mo: Int, d: Int, h: Int = 12, mi: Int = 0): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneOffset.ofHours(8)).toInstant().toEpochMilli()

    @Test
    fun `派生-同一时刻两次逐字段相等幂等`() {
        val t = epoch(2026, 6, 21, 12, 0)
        assertEquals(CosmoState.derive(t), CosmoState.derive(t))
    }

    @Test
    fun `字段-节气卦律五行非空`() {
        val s = CosmoState.derive(epoch(2026, 6, 21))
        assertNotNull(s.jieqi)
        assertNotNull(s.guaQi)
        assertNotNull(s.lü)
        assertNotNull(s.reigningElement)
        assertTrue(s.monthGanzhi.isNotEmpty())
        assertTrue(s.dayGanzhi.isNotEmpty())
    }

    @Test
    fun `数值-阴阳相位钳制零到一`() {
        val s = CosmoState.derive(epoch(2026, 6, 21))
        assertTrue(s.yinYangPhase in 0f..1f)
    }

    @Test
    fun `数值-太阳黄经落在零到三百六十`() {
        val s = CosmoState.derive(epoch(2026, 9, 3))
        assertTrue(s.solarLongitudeDeg in 0.0..359.9999)
    }

    @Test
    fun `数值-赤纬钳制负二十三点四四到正二十三点四四`() {
        val s = CosmoState.derive(epoch(2026, 1, 15))
        assertTrue(s.declinationDeg in -23.44..23.44)
    }

    @Test
    fun `夏至-当令火节气夏至相位近一`() {
        val s = CosmoState.derive(epoch(2026, 6, 21, 12, 0))
        assertEquals(Wuxing.Wuxing.HUO, s.reigningElement)
        assertEquals("夏至", s.jieqi.name)
        assertTrue(s.yinYangPhase >= 0.9f)
    }

    @Test
    fun `冬至-当令水节气冬至相位近零`() {
        val s = CosmoState.derive(epoch(2026, 12, 21, 12, 0))
        assertEquals(Wuxing.Wuxing.SHUI, s.reigningElement)
        assertEquals("冬至", s.jieqi.name)
        assertTrue(s.yinYangPhase <= 0.1f)
    }

    @Test
    fun `年干支-二〇二六丙午`() {
        val s = CosmoState.derive(epoch(2026, 6, 21))
        assertEquals("丙午", s.yearGanzhi)
    }

    @Test
    fun `初候-一期二十四初候可命中`() {
        val s = CosmoState.derive(epoch(2026, 2, 5))
        assertNotNull(s.hou)
    }

    @Test
    fun `月令-条目与文献宿非空`() {
        val s = CosmoState.derive(epoch(2026, 6, 21))
        assertNotNull(s.yueLing)
        assertNotNull(s.documentaryXiu)
        assertTrue(s.documentaryXiu!!.startsWith("日在"))
    }

    @Test
    fun `四态-正常派生收口为Ready或Degraded且状态在`() {
        val result = CosmoState.deriveResult(epoch(2026, 6, 21))
        assertTrue(result is CosmoState.CosmoResult.Ready || result is CosmoState.CosmoResult.Degraded)
        val state = when (result) {
            is CosmoState.CosmoResult.Ready -> result.state
            is CosmoState.CosmoResult.Degraded -> result.state
            else -> null
        }
        assertNotNull(state)
    }

    @Test
    fun `四态-极端时刻归Empty不崩`() {
        assertTrue(CosmoState.deriveResult(Long.MIN_VALUE) is CosmoState.CosmoResult.Empty)
    }

    @Test
    fun `换日-二十三点后日干支与纯函数一致`() {
        val t = epoch(2026, 6, 21, 23, 30)
        val s = CosmoState.derive(t)
        assertEquals(GanzhiCosmo.dayGanzhi(t), s.dayGanzhi)
    }

    @Test
    fun `时区-同一时区重复派生稳定`() {
        val t = epoch(2026, 6, 21, 12, 0)
        assertEquals(CosmoState.derive(t, 8), CosmoState.derive(t, 8))
    }

    @Test
    fun `春分-节气春分赤纬近零`() {
        val s = CosmoState.derive(epoch(2026, 3, 20, 12, 0))
        assertEquals("春分", s.jieqi.name)
        // 低精度周年黄经（Jieqi.kt §4.6.2.2，明示近似、±1 天容差）；春分点赤纬近零，
        // 赤纬随黄经近春分点按日约 0.21° 摆动，按该精度量级取 1° 容差。
        assertEquals(0.0, s.declinationDeg, 1.0)
    }

    @Test
    fun `非法-极端毫秒派生不崩且数值合法`() {
        val s = CosmoState.derive(Long.MAX_VALUE)
        assertTrue(s.solarLongitudeDeg in 0.0..359.9999)
        assertTrue(s.yinYangPhase in 0f..1f)
    }

    @Test
    fun `字段-时干支可空但类型对齐契约`() {
        val s = CosmoState.derive(epoch(2026, 6, 21))
        assertTrue(s.hourGanzhi == null || s.hourGanzhi!!.length == 2)
    }

    @Test
    fun `幂等-拨回任意时刻与首达逐字段相等`() {
        val t1 = epoch(2026, 1, 1)
        val t2 = epoch(2026, 12, 31)
        CosmoState.derive(t1)
        CosmoState.derive(t2)
        assertEquals(CosmoState.derive(t1), CosmoState.derive(t1))
    }
}
