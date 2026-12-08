package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * 二十四节气锚表与定气公式单测（纯 JVM，体例对齐 SkyContractTest）。
 * 覆盖 T2（427–433）、冲突 5（140–145）、§4.6.2.3 赤纬公式；正例 / 边界 / 非法三类齐。
 */
class JieqiTest {

    private fun epoch(y: Int, mo: Int, d: Int, h: Int = 12, mi: Int = 0): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneOffset.ofHours(8)).toInstant().toEpochMilli()

    @Test
    fun `节气表-二十四行齐全`() {
        assertEquals(24, Jieqi.JIEQI_TABLE.size)
    }

    @Test
    fun `节气表-黄经锚角等差十五度`() {
        val longs = Jieqi.JIEQI_TABLE.map { it.solarLongitudeDeg }.sorted()
        for (i in 1 until longs.size) {
            assertEquals(15.0, longs[i] - longs[i - 1], 1e-9)
        }
    }

    @Test
    fun `节气锚点-立春三百一十五度`() {
        val lichun = Jieqi.JIEQI_TABLE.first { it.name == "立春" }
        assertEquals(315.0, lichun.solarLongitudeDeg, 0.0)
    }

    @Test
    fun `节气锚点-春分零度`() {
        assertEquals(0.0, Jieqi.JIEQI_TABLE.first { it.name == "春分" }.solarLongitudeDeg, 0.0)
    }

    @Test
    fun `节气锚点-夏至九十度`() {
        assertEquals(90.0, Jieqi.JIEQI_TABLE.first { it.name == "夏至" }.solarLongitudeDeg, 0.0)
    }

    @Test
    fun `节气锚点-秋分一百八十度`() {
        assertEquals(180.0, Jieqi.JIEQI_TABLE.first { it.name == "秋分" }.solarLongitudeDeg, 0.0)
    }

    @Test
    fun `节气锚点-冬至二百七十度`() {
        assertEquals(270.0, Jieqi.JIEQI_TABLE.first { it.name == "冬至" }.solarLongitudeDeg, 0.0)
    }

    @Test
    fun `节气查表-夏至锚角落到夏至`() {
        assertEquals("夏至", Jieqi.jieqiAt(90.0).name)
    }

    @Test
    fun `节气查表-冬至锚角落到冬至`() {
        assertEquals("冬至", Jieqi.jieqiAt(270.0).name)
    }

    @Test
    fun `节气查表-立春锚角落到立春`() {
        assertEquals("立春", Jieqi.jieqiAt(315.0).name)
    }

    @Test
    fun `赤纬-夏至为正历算倾角`() {
        assertEquals(CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG, Jieqi.declinationDeg(90.0), 1e-6)
    }

    @Test
    fun `赤纬-冬至为负历算倾角`() {
        assertEquals(-CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG, Jieqi.declinationDeg(270.0), 1e-6)
    }

    @Test
    fun `赤纬-二分接近零度`() {
        assertEquals(0.0, Jieqi.declinationDeg(0.0), 1e-6)
        assertEquals(0.0, Jieqi.declinationDeg(180.0), 1e-6)
    }

    @Test
    fun `初候-立春初候东风解冻挂礼记行号`() {
        val hou = Jieqi.houOf("立春")
        assertNotNull(hou)
        assertEquals("东风解冻", hou!!.name)
        assertTrue(hou.sourceRef.startsWith("礼记.txt:"))
    }

    @Test
    fun `初候-二十四条初候齐全`() {
        assertEquals(24, Jieqi.HOU_TABLE.size)
    }

    @Test
    fun `边界-负黄经归一化到零到三百六十`() {
        assertEquals(45.0, Jieqi.normalizeDeg(-315.0), 1e-9)
    }

    @Test
    fun `边界-非有限值回零度不抛异常`() {
        assertEquals(0.0, Jieqi.normalizeDeg(Double.NaN), 1e-9)
        assertEquals(0.0, Jieqi.normalizeDeg(Double.POSITIVE_INFINITY), 1e-9)
    }

    @Test
    fun `非法-未知节气名查初候返回null`() {
        assertNull(Jieqi.houOf("不存在节气"))
    }

    @Test
    fun `派生-固定时刻黄经落在合法区间`() {
        val lon = Jieqi.solarLongitudeDeg(epoch(2026, 6, 21))
        assertTrue(lon in 0.0..359.9999)
    }

    @Test
    fun `幂等-同一时刻两次黄经逐位相等`() {
        val t = epoch(2026, 12, 21, 18, 30)
        assertEquals(Jieqi.solarLongitudeDeg(t), Jieqi.solarLongitudeDeg(t), 1e-12)
    }

    @Test
    fun `表内-月建律名卦名非空`() {
        assertTrue(Jieqi.JIEQI_TABLE.all { it.monthBranch.isNotEmpty() })
        assertTrue(Jieqi.JIEQI_TABLE.all { it.lüName.isNotEmpty() })
        assertTrue(Jieqi.JIEQI_TABLE.all { it.messageGua.isNotEmpty() })
    }

    @Test
    fun `边界-黄经边界零点归春分`() {
        assertEquals("春分", Jieqi.jieqiAt(0.0).name)
        assertTrue(abs(Jieqi.jieqiAt(359.0).solarLongitudeDeg) <= 15.0)
    }
}
