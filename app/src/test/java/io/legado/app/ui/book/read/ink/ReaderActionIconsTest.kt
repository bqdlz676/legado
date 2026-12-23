package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读页单件动作图标映射单测（切片-24 单件组：批注 / 主题色块 / 古今切换 / 画板入口）。
 *
 * 为什么测这条：四枚图标分属高亮菜单、主题面板、排版方向面板、更多菜单画板入口，映射错位会把卷轴挂到
 * 排版按钮上；断言四枚齐全、不重复、逐枚对应。纯 JVM，不测像素。
 */
class ReaderActionIconsTest {

    @Test
    fun four_actions_map_to_four_distinct_icons() {
        assertEquals(4, ReaderActionIcons.ordered.size)
        assertEquals(4, ReaderActionIcons.ordered.toSet().size)
        assertTrue(ReaderActionIcons.ordered.all { it > 0 })
    }

    @Test
    fun each_action_maps_to_expected_icon() {
        assertEquals(InkIconSet.ANNOTATE, ReaderActionIcons.iconFor(ReaderAction.ANNOTATE))
        assertEquals(InkIconSet.THEME_SWATCH, ReaderActionIcons.iconFor(ReaderAction.THEME_SWATCH))
        assertEquals(InkIconSet.TOGGLE_LAYOUT, ReaderActionIcons.iconFor(ReaderAction.TOGGLE_LAYOUT))
        assertEquals(InkIconSet.PAINT, ReaderActionIcons.iconFor(ReaderAction.PAINT))
    }
}
