package io.legado.app.ui.card

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 空态/无结果图标映射单测（切片-24 `STATE_EMPTY` / `STATE_NOTFOUND` 落点）。
 *
 * 为什么测这条：无结果变体挂「无」字图标，空书架挂「空」字图标叠在书脊线稿旁；
 * 离线变体保留既有朱砂断环自绘主视觉。断言 NotFound / EmptyShelf 各取登记图标，Offline 回落 null。
 */
class StateIconsTest {

    @Test
    fun NotFound_maps_to_state_notfound_icon() {
        assertEquals(InkIconSet.STATE_NOTFOUND, StateIcons.iconFor(EmptyKind.NotFound))
    }

    @Test
    fun EmptyShelf_maps_to_state_empty_icon() {
        assertEquals(InkIconSet.STATE_EMPTY, StateIcons.iconFor(EmptyKind.EmptyShelf))
    }

    @Test
    fun offline_fallback_to_null() {
        assertNull(StateIcons.iconFor(EmptyKind.Offline))
    }
}
