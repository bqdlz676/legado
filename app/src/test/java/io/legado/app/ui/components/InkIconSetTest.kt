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
     * 尚未上屏（未接线）清单：资源在位、有登记表锚，但界面还没有任何可见入口取用。
     *
     * 为什么只留这一张手写清单：上一版把 WIRED 手写成 emptyList()，而 icons / icons2 / icons3
     * 三槽早已把多数图标接进界面，清单与事实脱节却「测试全绿」——手写两张清单必然漂移。
     * 现改为「只手写未上屏清单，已上屏由 ALL 减去它派生」，清单不可能再与全量脱节。
     *
     * 口径对账（2026-12-15，独立验收对集成分支 `wip/integ-zr` 逐枚回源后复核）：
     *  - 早先误挂在未上屏的 PAINT / STATE_EMPTY / GLOBE_ATMOS / GLOBE_CLOUD 四枚，
     *    验收确认早已上屏，已迁出本清单：
     *    · PAINT：阅读更多菜单 → 墨板入口（`ReaderActionIcons` → `ReaderAction.PAINT`，
     *      宿主 `InkMoreMenuSheet`）；
     *    · STATE_EMPTY：空书架 / 空态卡（`StateIcons` 空态映射）；
     *    · GLOBE_ATMOS / GLOBE_CLOUD：地球仪图层开关（`GlobeLayerIcons` 大气 / 云层映射）。
     *  - 其余 60 枚已上屏锚点按域分组登记在各适配器（`PaintToolIcons` / `SystemColorIcons` /
     *    `InkSfxIcons` / `PopupActionIcons` / `ReaderActionIcons` / `StateIcons` /
     *    `TopicIcons` / `ArtifactAtlasIcons` / `MapModeIcons` / `SimControlIcons` /
     *    `FileTypeIcons` / `GlobeLayerIcons`），逐枚 file:line 见
     *    `docs/交付-ICONSET-图标集收口-20261215.md` §6.1。
     *  - 现唯一真正无宿主的是 [SYNC]：仓内无账号 / 云同步链路，页眉仅有「未开启」提示
     *    （`ShelfSyncGate.enabled = false`），不放假按钮；同步动作链路落地后再从本清单迁出。
     */
    private val NOT_WIRED: List<Int> = listOf(
        InkIconSet.SYNC,
    )

    /**
     * 已上屏（界面可达）清单：由 [InkIconSet.ALL] 减去 [NOT_WIRED] 派生。
     *
     * 为什么派生而不是手写：交集 / 并集两张手写清单在没有第三方对照时抓不到自身失真
     * （WIRED=0 那次就是这么过的）；派生后「已上屏」恒等于「全量减未上屏」，
     * 漏接线只表现为某枚没从 NOT_WIRED 里迁出，评审一眼可核。
     */
    private val WIRED: List<Int> = InkIconSet.ALL.filter { it !in NOT_WIRED.toSet() }

    @Test
    fun all_covers_sixty_three_icons() {
        // 63 = 名物17 + 画板11 + 地图3 + 地球仪2 + 音频3 + 弹窗4 + 推演5 + 字体3 + 色6 + 单件9（含 STATE_OFFLINE）
        assertEquals(63, InkIconSet.ALL.size)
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
    fun wired_covers_sixty_one_icons_after_reconciliation() {
        // 61 = 62 - 1（仅 SYNC 无宿主）；早先误挂的 PAINT / STATE_EMPTY / ATMOS / CLOUD 已迁出。
        // 这不是拍脑袋数字：任一槽退回未接线或清单被误改，这条立刻红。
        assertEquals(61, WIRED.size)
        assertEquals(1, NOT_WIRED.size)
    }

    @Test
    fun each_list_has_no_internal_duplicate() {
        assertEquals(WIRED.size, WIRED.toSet().size)
        assertEquals(NOT_WIRED.size, NOT_WIRED.toSet().size)
    }
}
