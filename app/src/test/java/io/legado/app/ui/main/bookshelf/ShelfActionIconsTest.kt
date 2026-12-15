package io.legado.app.ui.main.bookshelf

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架页眉动作图标 + 同步闸门单测（切片-24 `SYNC` 落点）。
 *
 * 为什么测这条：同步入口是矢量同步环，与四枚汉字印信分列；闸门未落地前必须保持禁用态且提示文案在位，
 * 防止后续改动把占位提示误接成假同步动作。纯 JVM，不测像素。
 */
class ShelfActionIconsTest {

    @Test
    fun sync_slot_maps_to_sync_icon() {
        assertEquals(InkIconSet.SYNC, ShelfActionIcons.sync)
        assertTrue(ShelfActionIcons.sync > 0)
    }

    @Test
    fun sync_gate_is_disabled_with_hint() {
        // 云端同步链路未落地：闸门必须为关，点击只弹未开启提示，不触发同步动作。
        assertFalse(ShelfSyncGate.enabled)
        assertTrue(ShelfSyncGate.HINT.isNotBlank())
    }
}
