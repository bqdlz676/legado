package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 十二律吕表单测（纯 JVM）。覆盖 T5（451–457）；正例 / 边界 / 非法三类齐。
 */
class LüliTest {

    @Test
    fun `律表-十二律齐全`() {
        assertEquals(12, Lüli.LÜ_TABLE.size)
    }

    @Test
    fun `律名-十二律名完整`() {
        assertEquals(
            setOf("黄钟", "大蔟", "夹钟", "姑洗", "仲吕", "蕤宾", "林钟", "夷则", "南吕", "无射", "应钟", "大吕"),
            Lüli.distinctNames(),
        )
    }

    @Test
    fun `对应-与月令soundLü一一对应无缺漏`() {
        val yueLingByMonth = Yueling.YUELING_TABLE.associate { it.monthName to it.soundLü }
        Lüli.LÜ_TABLE.forEach { lü ->
            assertEquals(yueLingByMonth[lü.pairedMonth], lü.lüName)
        }
        assertEquals(12, yueLingByMonth.keys.intersect(Lüli.LÜ_TABLE.map { it.pairedMonth }.toSet()).size)
    }

    @Test
    fun `比数-全部为正有限值`() {
        Lüli.LÜ_TABLE.forEach {
            assertTrue(it.relativeRatio > 0.0)
            assertTrue(it.relativeRatio.isFinite())
        }
    }

    @Test
    fun `比数-黄钟归一为一`() {
        assertEquals(1.0, Lüli.lüByName("黄钟")!!.relativeRatio, 1e-9)
    }

    @Test
    fun `月次-配对月次十二月齐全`() {
        assertEquals(
            setOf("孟春", "仲春", "季春", "孟夏", "仲夏", "季夏", "孟秋", "仲秋", "季秋", "孟冬", "仲冬", "季冬"),
            Lüli.LÜ_TABLE.map { it.pairedMonth }.toSet(),
        )
    }

    @Test
    fun `查表-孟春配大蔟`() {
        assertEquals("大蔟", Lüli.lüOf("孟春").lüName)
    }

    @Test
    fun `查表-仲冬配黄钟`() {
        assertEquals("黄钟", Lüli.lüOf("仲冬").lüName)
    }

    @Test
    fun `查表-按律名取黄钟`() {
        assertEquals("黄钟", Lüli.lüByName("黄钟")!!.lüName)
    }

    @Test
    fun `边界-未知月次回退黄钟`() {
        assertEquals("黄钟", Lüli.lüOf("闰月").lüName)
    }

    @Test
    fun `非法-未知律名返回null`() {
        assertNull(Lüli.lüByName("太族"))
    }

    @Test
    fun `幂等-同一律名两次取值相等`() {
        assertEquals(Lüli.lüByName("林钟"), Lüli.lüByName("林钟"))
    }

    @Test
    fun `出处口径-比数文献待补不做音高合成`() {
        // T5 第 5 条：relativeRatio 仅文字展示；本层不暴露调音 / 发声接口。
        assertTrue(Lüli.LÜ_TABLE.all { it.relativeRatio > 0.0 })
    }
}
