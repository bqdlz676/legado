package io.legado.app.ui.components.inkslate.contract

import io.legado.app.ui.components.ComponentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * S-12 画板预设色同包 contract 单测（纯 JVM，只用 org.junit + java.*，不引 Compose / Android）。
 *
 * 对账口径（docs/落文-模块契约索引.md §1.3）：
 *  - 墨灰 = text-tertiary #9B9687 降明度 18% → 复算 #7F7B6F；
 *  - 花青 = stone-blue #3A6B66 提明度 6% → 复算 #46746F；
 *  - 藤黄 = brand-copper #8B6914 提明度 12% → 复算 #997B30。
 * 收口后六色直连 [ComponentPalette] 正式 token；本测断言两层：① token 直连且 ARGB 固定；
 * ② 登记出处可复现——按 §1.3 比例对基础 token 走通道公式，结果与登记 token 一致。
 */
class InkDerivedColorsTest {

    private fun alpha(c: Long): Int = (c ushr 24).toInt()
    private fun red(c: Long): Int = ((c shr 16) and 0xFFL).toInt()
    private fun green(c: Long): Int = ((c shr 8) and 0xFFL).toInt()
    private fun blue(c: Long): Int = (c and 0xFFL).toInt()

    @Test
    fun `墨灰直连正式 token 且与 §1·3 降明度复算值一致`() {
        assertEquals(ComponentPalette.INK_GRAY, InkPalette.INK_GRAY.token)
        // 登记值固定：#9B9687 降 18% → R127 G123 B111 = 0xFF7F7B6F
        assertEquals(0xFF7F7B6FL, ComponentPalette.INK_GRAY)
        assertEquals(127, red(ComponentPalette.INK_GRAY))
        assertEquals(123, green(ComponentPalette.INK_GRAY))
        assertEquals(111, blue(ComponentPalette.INK_GRAY))

        // 复算可追溯：darken(text-tertiary, 18%) 与登记 token 逐通道一致
        val reproduced = InkDerivedColors.darken(
            ComponentPalette.TEXT_TERTIARY,
            InkDerivedColors.INK_GRAY_DARKEN_RATIO,
        )
        assertEquals(ComponentPalette.INK_GRAY, reproduced)
        assertEquals(255, alpha(ComponentPalette.INK_GRAY))
    }

    @Test
    fun `花青直连正式 token 且与 §1·3 提明度复算值一致`() {
        assertEquals(ComponentPalette.INDIGO, InkPalette.INDIGO.token)
        // 登记值固定：#3A6B66 提 6% → R70 G116 B111 = 0xFF46746F
        assertEquals(0xFF46746FL, ComponentPalette.INDIGO)
        assertEquals(70, red(ComponentPalette.INDIGO))
        assertEquals(116, green(ComponentPalette.INDIGO))
        assertEquals(111, blue(ComponentPalette.INDIGO))

        val reproduced = InkDerivedColors.lighten(
            ComponentPalette.STONE_BLUE,
            InkDerivedColors.INDIGO_LIGHTEN_RATIO,
        )
        assertEquals(ComponentPalette.INDIGO, reproduced)
        assertEquals(255, alpha(ComponentPalette.INDIGO))
    }

    @Test
    fun `藤黄直连正式 token 且与 §1·3 提明度复算值一致`() {
        assertEquals(ComponentPalette.GAMBOGE, InkPalette.GAMBOGE.token)
        // 登记值固定：#8B6914 提 12% → R153 G123 B48 = 0xFF997B30
        assertEquals(0xFF997B30L, ComponentPalette.GAMBOGE)
        assertEquals(153, red(ComponentPalette.GAMBOGE))
        assertEquals(123, green(ComponentPalette.GAMBOGE))
        assertEquals(48, blue(ComponentPalette.GAMBOGE))

        val reproduced = InkDerivedColors.lighten(
            ComponentPalette.BRAND_COPPER,
            InkDerivedColors.GAMBOGE_LIGHTEN_RATIO,
        )
        assertEquals(ComponentPalette.GAMBOGE, reproduced)
        assertEquals(255, alpha(ComponentPalette.GAMBOGE))
    }

    @Test
    fun `六色收口解析与反查闭环 未知色回退墨灰`() {
        // 六色一律直取 token，门面不再二次偏移
        assertEquals(ComponentPalette.TEXT_ACCENT, InkDerivedColors.resolvedColor(InkPalette.VERMILION))
        assertEquals(ComponentPalette.INK_GRAY, InkDerivedColors.resolvedColor(InkPalette.INK_GRAY))
        assertEquals(ComponentPalette.INDIGO, InkDerivedColors.resolvedColor(InkPalette.INDIGO))
        assertEquals(ComponentPalette.GAMBOGE, InkDerivedColors.resolvedColor(InkPalette.GAMBOGE))
        assertEquals(ComponentPalette.BRAND_GOLD, InkDerivedColors.resolvedColor(InkPalette.WARM_GOLD))
        assertEquals(ComponentPalette.STONE_BLUE, InkDerivedColors.resolvedColor(InkPalette.STONE_BLUE))

        // 反查闭环：每个收口色都能回查到对应预设
        InkPalette.bar.forEach { preset ->
            assertNotNull(InkDerivedColors.presetOfArgb(InkDerivedColors.resolvedColor(preset)))
        }

        // 未知工具名回退墨灰，不抛异常
        val fallback = InkDerivedColors.derivedInkColor("不存在的色名")
        assertEquals((InkDerivedColors.inkGray and 0xFFFFFFFFL).toInt(), fallback)
    }
}
