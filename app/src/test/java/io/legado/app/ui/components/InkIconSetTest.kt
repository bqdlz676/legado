package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 功能图标登记表单测（切片-24 图标集合）。
 *
 * 为什么要有这组断言：62 枚图标在 2026-12-12 被「零引用死资源」清理删过一次，
 * 判死依据就是「代码里一处都不引用」。本测把「登记表必须覆盖 62 枚、且不重复」钉死，
 * 以后再跑零引用扫描，这 62 个 `R.drawable` 都至少有一条代码引用（本表），不会重演误删。
 */
class InkIconSetTest {

    @Test
    fun all_covers_sixty_two_icons() {
        // 62 = 名物17 + 画板11 + 地图3 + 地球仪2 + 音频3 + 弹窗4 + 推演5 + 字体3 + 色6 + 单件8
        assertEquals(62, InkIconSet.ALL.size)
    }

    @Test
    fun no_duplicate_drawable_between_groups() {
        val distinct = InkIconSet.ALL.toSet()
        assertEquals(InkIconSet.ALL.size, distinct.size)
    }

    @Test
    fun group_sizes_match_spec_sheets() {
        assertEquals(17, InkIconSet.NAME_CATEGORIES.size)
        assertEquals(11, InkIconSet.PAINT_TOOLS.size)
        assertEquals(3, InkIconSet.MAP_MODES.size)
        assertEquals(2, InkIconSet.GLOBE_LAYERS.size)
        assertEquals(3, InkIconSet.AUDIO_STATES.size)
        assertEquals(4, InkIconSet.POPUP_ACTIONS.size)
        assertEquals(5, InkIconSet.SIM_CONTROLS.size)
        assertEquals(3, InkIconSet.FILE_TYPES.size)
        assertEquals(6, InkIconSet.SYSTEM_COLORS.size)
    }

    @Test
    fun all_ids_are_positive_resource_ids() {
        // R.drawable 常量在单测里是普通 int；为 0 说明资源没生成（被删或被 aapt 过滤）。
        assertTrue(InkIconSet.ALL.all { it > 0 })
    }
}
