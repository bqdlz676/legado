package io.legado.app.ui.card

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 空态/无结果图标映射单测（切片-24 `STATE_EMPTY` / `STATE_NOTFOUND` 落点）。
 *
 * 为什么测这条：无结果变体挂「无」字图标，空书架/离线变体保留既有自绘主视觉；
 * 断言只有 NotFound 取到登记图标，其余回落 null，防图标挤进书脊/断环构图。纯 JVM，不测像素。
 */
class StateIconsTest {

    @Test
    fun NotFound_maps_to_state_notfound_icon() {
        assertEquals(InkIconSet.STATE_NOTFOUND, StateIcons.iconFor(EmptyKind.NotFound))
    }

    @Test
    fun empty_shelf_and_offline_fallback_to_null() {
        assertNull(StateIcons.iconFor(EmptyKind.EmptyShelf))
        assertNull(StateIcons.iconFor(EmptyKind.Offline))
    }
}
