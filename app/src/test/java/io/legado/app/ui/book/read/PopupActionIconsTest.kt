package io.legado.app.ui.book.read

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选区弹窗动作图标映射单测（切片-24 `POPUP_ACTIONS` 落点）。
 *
 * 为什么测这条：弹窗条目可被用户配置分区到主行/更多行，图标与动作必须随条目走；
 * 断言复制/高亮/搜索/分享四枚齐全且不重复，其余条目回落 null。纯 JVM，不测像素。
 */
class PopupActionIconsTest {

    @Test
    fun four_actions_map_to_four_distinct_icons() {
        val resolved = PopupActionIcons.ordered.filterNotNull()
        assertEquals(4, resolved.size)
        assertEquals(4, resolved.toSet().size)
        assertTrue(resolved.all { it > 0 })
    }

    @Test
    fun each_action_maps_to_expected_icon() {
        assertEquals(InkIconSet.POPUP_COPY, PopupActionIcons.iconFor(TextSelectMenuItem.Copy))
        assertEquals(InkIconSet.POPUP_HIGHLIGHT, PopupActionIcons.iconFor(TextSelectMenuItem.Highlight))
        assertEquals(InkIconSet.POPUP_SEARCH, PopupActionIcons.iconFor(TextSelectMenuItem.Search))
        assertEquals(InkIconSet.POPUP_SHARE, PopupActionIcons.iconFor(TextSelectMenuItem.Share))
    }

    @Test
    fun unsupported_items_fallback_to_null() {
        // 词典 / 浏览器 / 朗读 / 书签 / 替换 / 外部应用均无登记图标。
        assertNull(PopupActionIcons.iconFor(TextSelectMenuItem.Dict))
        assertNull(PopupActionIcons.iconFor(TextSelectMenuItem.Browser))
        assertNull(PopupActionIcons.iconFor(TextSelectMenuItem.Bookmark))
        assertNull(PopupActionIcons.iconFor(TextSelectMenuItem.ProcessText))
    }
}
