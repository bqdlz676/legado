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

    /**
     * 已上屏（界面可达）清单：图标已被某个 Compose / View 入口经 [InkIconSet] 真正取用，
     * 用户在对应界面能看到。
     *
     * 维护规则（增删都必须改这里，不允许出现清单外的图标）：
     *  - 某枚图标从 [NOT_WIRED] 移到本清单，必须同时在界面代码里真正取用它；
     *    只挪清单、不接代码，等于把它重新变回「零引用」；
     *  - 新增图标先落 [NOT_WIRED]，接线完成后再移到本清单；
     *  - 本清单允许非空也允许为空，但每一枚都要显式写成员常量，不许用整组列表兜底。
     */
    private val WIRED: List<Int> = emptyList()

    /**
     * 尚未上屏（未接线）清单：资源在位、有登记表锚，但界面还没有任何入口取用。
     *
     * 允许非空；每一枚都必须被显式列举。当前 62 枚全部在此（界面槽位随各任务陆续接线），
     * 接好一枚就从这里移一枚到 [WIRED]。
     */
    private val NOT_WIRED: List<Int> =
        InkIconSet.NAME_CATEGORIES + InkIconSet.PAINT_TOOLS + InkIconSet.MAP_MODES +
            InkIconSet.GLOBE_LAYERS + InkIconSet.AUDIO_STATES + InkIconSet.POPUP_ACTIONS +
            InkIconSet.SIM_CONTROLS + InkIconSet.FILE_TYPES + InkIconSet.SYSTEM_COLORS +
            listOf(
                InkIconSet.ANNOTATE, InkIconSet.SYNC, InkIconSet.THEME_SWATCH,
                InkIconSet.TOGGLE_LAYOUT, InkIconSet.TOPIC_BATTLE, InkIconSet.TOPIC_MARX,
                InkIconSet.STATE_EMPTY, InkIconSet.STATE_NOTFOUND,
            )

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

    // ── 界面可达性守门：已上屏 / 未上屏两张清单必须把 ALL 分干净，不重不漏 ──

    @Test
    fun wired_and_pending_partition_all_icons_without_overlap() {
        val all = InkIconSet.ALL.toSet()
        // 并集等于全量：新增图标若忘了落进任一清单，这里直接红。
        assertEquals(all, (WIRED + NOT_WIRED).toSet())
        // 交集为空：一枚图标不能同时算已上屏和未上屏。
        assertTrue(WIRED.toSet().intersect(NOT_WIRED.toSet()).isEmpty())
    }

    @Test
    fun each_list_has_no_internal_duplicate() {
        assertEquals(WIRED.size, WIRED.toSet().size)
        assertEquals(NOT_WIRED.size, NOT_WIRED.toSet().size)
    }
}
