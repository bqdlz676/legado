package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N-020 国学宇宙观层 · 五行五方锚点 / 德行表单测（切片-27 T1 / T6）。
 *
 * 口径：木火土金水 = 东南中西北；德行短语逐字照录《尚书·洪范》；五锚点落中国区示意盒；
 * 当令五行按黄经区间（四立为界，长夏归土）。纯 JVM，不碰 Android / Compose。
 */
class WuxingTest {

    @Test
    fun `五行德行表五条齐全 方位 德行 季节段逐字非空`() {
        val rows = Wuxing.ROWS
        assertEquals(5, rows.size)

        val expected = listOf(
            Wuxing.Wuxing.MU to Triple("东", "曲直", "春"),
            Wuxing.Wuxing.HUO to Triple("南", "炎上", "夏"),
            Wuxing.Wuxing.TU to Triple("中", "稼穑", "长夏"),
            Wuxing.Wuxing.JIN to Triple("西", "从革", "秋"),
            Wuxing.Wuxing.SHUI to Triple("北", "润下", "冬"),
        )
        val shengKeExpected = mapOf(
            Wuxing.Wuxing.MU to listOf("木生火", "木克土"),
            Wuxing.Wuxing.HUO to listOf("火生土", "火克金"),
            Wuxing.Wuxing.TU to listOf("土生金", "土克水"),
            Wuxing.Wuxing.JIN to listOf("金生水", "金克木"),
            Wuxing.Wuxing.SHUI to listOf("水生木", "水克火"),
        )
        rows.forEachIndexed { index, row ->
            val (element, triple) = expected[index]
            assertEquals(element, row.element)
            assertEquals(triple.first, row.direction)
            assertEquals(triple.second, row.virtue)
            assertEquals(triple.third, row.seasonRange)
            assertEquals("${element.element} 相生相克两条", 2, row.shengKe.size)
            assertEquals(shengKeExpected.getValue(element), row.shengKe)
        }
    }

    @Test
    fun `五方锚点坐标逐字 落中国区盒内 取色 token 同源`() {
        val anchors = Wuxing.ANCHORS
        assertEquals(5, anchors.size)
        assertTrue(Wuxing.allAnchorsInsideChinaBox())

        val mu = Wuxing.anchorOf(Wuxing.Wuxing.MU)
        assertEquals(34.0, mu.lat, 1e-9)
        assertEquals(117.0, mu.lng, 1e-9)
        val huo = Wuxing.anchorOf(Wuxing.Wuxing.HUO)
        assertEquals(30.0, huo.lat, 1e-9)
        assertEquals(112.0, huo.lng, 1e-9)
        val tu = Wuxing.anchorOf(Wuxing.Wuxing.TU)
        assertEquals(34.0, tu.lat, 1e-9)
        assertEquals(112.0, tu.lng, 1e-9)
        val jin = Wuxing.anchorOf(Wuxing.Wuxing.JIN)
        assertEquals(34.0, jin.lat, 1e-9)
        assertEquals(107.0, jin.lng, 1e-9)
        val shui = Wuxing.anchorOf(Wuxing.Wuxing.SHUI)
        assertEquals(38.0, shui.lat, 1e-9)
        assertEquals(112.0, shui.lng, 1e-9)

        anchors.forEach { anchor ->
            assertEquals("brandGold", anchor.colorToken)
            assertEquals(anchor.element.seasonRange, anchor.reignSeason)
        }
    }

    @Test
    fun `当令五行按黄经区间归属 长夏归土`() {
        assertEquals(Wuxing.Wuxing.MU, Wuxing.reigningElementAt(0.0))
        assertEquals(Wuxing.Wuxing.HUO, Wuxing.reigningElementAt(60.0))
        assertEquals(Wuxing.Wuxing.TU, Wuxing.reigningElementAt(120.0))
        assertEquals(Wuxing.Wuxing.JIN, Wuxing.reigningElementAt(180.0))
        assertEquals(Wuxing.Wuxing.SHUI, Wuxing.reigningElementAt(260.0))
        // 立春界 315° 回到木；长夏土区间 105–135°。
        assertEquals(Wuxing.Wuxing.MU, Wuxing.reigningElementAt(350.0))
        assertEquals(Wuxing.Wuxing.TU, Wuxing.reigningElementAt(120.0))
    }
}
