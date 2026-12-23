package io.legado.app.ui.components.inkslate

import io.legado.app.ui.components.InkIconSet
import io.legado.app.ui.components.inkslate.contract.InkPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 体系色图标映射单测（切片-24 `SYSTEM_COLORS` 落点）。
 *
 * 为什么测这条：六色最易错配——花青/石青同青系、藤黄/暖金同黄系，本测逐项断言
 * preset 原名 ↔ 图标一一对应，防把花青挂到石青、藤黄挂到暖金。纯 JVM，不测像素。
 */
class SystemColorIconsTest {

    @Test
    fun six_colors_map_to_six_distinct_icons() {
        val resolved = SystemColorIcons.ordered
        assertEquals(6, resolved.size)
        assertEquals(6, resolved.toSet().size)
        assertTrue(resolved.all { it > 0 })
    }

    @Test
    fun each_preset_maps_to_its_own_color_icon() {
        assertEquals(InkIconSet.COLOR_VERMILLION, SystemColorIcons.iconFor(InkPalette.VERMILION))
        assertEquals(InkIconSet.COLOR_INK_GRAY, SystemColorIcons.iconFor(InkPalette.INK_GRAY))
        assertEquals(InkIconSet.COLOR_FLOWER_BLUE, SystemColorIcons.iconFor(InkPalette.INDIGO))
        assertEquals(InkIconSet.COLOR_VINE_YELLOW, SystemColorIcons.iconFor(InkPalette.GAMBOGE))
        assertEquals(InkIconSet.COLOR_WARM_GOLD, SystemColorIcons.iconFor(InkPalette.WARM_GOLD))
        assertEquals(InkIconSet.COLOR_STONE_BLUE, SystemColorIcons.iconFor(InkPalette.STONE_BLUE))
    }

    @Test
    fun palette_bar_covers_six_presets() {
        assertEquals(6, InkPalette.bar.size)
    }
}
