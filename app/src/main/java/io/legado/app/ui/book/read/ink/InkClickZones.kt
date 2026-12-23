package io.legado.app.ui.book.read.ink

/**
 * 落文 · 单击九宫格分区与动作映射（纯 JVM，可离线单测）。
 *
 * 对齐旧 ReadView 九宫格（基线 ReadView.kt:247-256）与 ClickActionConfigDialog 动作表
 * （基线 ClickActionConfigDialog.kt:25-43）：
 *
 *  - 横纵各三分：列界 w*0.33 / w*0.66，行界 h*0.33 / h*0.66；
 *  - 左右两列向屏内收 `pageTouchClick` px（旧 pageTouchClick 内边距，ReadView.kt:248-256）；
 *  - 九宫动作编号与旧 selector 一一对应；默认值对齐 AppConfig clickActionTL..BR（AppConfig.kt:57-65）。
 *
 * 不变式：纯坐标 / 纯数据，不读 SharedPreferences；动作编号由宿主从 AppConfig 灌入，本件只做分区与兜底。
 */

/** 九宫格位（行优先：上 / 中 / 下 × 左 / 中 / 右）。 */
enum class ClickZone { TL, TC, TR, ML, MC, MR, BL, BC, BR }

/** 单击动作编号（对齐 ClickActionConfigDialog.actions 键值）。 */
object ClickAction {
    /** 无动作。 */
    const val NONE = -1

    /** 打开菜单。 */
    const val MENU = 0

    /** 下一页。 */
    const val NEXT_PAGE = 1

    /** 上一页。 */
    const val PREV_PAGE = 2

    /** 下一章。 */
    const val NEXT_CHAPTER = 3

    /** 上一章。 */
    const val PREV_CHAPTER = 4

    /** 朗读上一段。 */
    const val ALOUD_PREV_PARAGRAPH = 5

    /** 朗读下一段。 */
    const val ALOUD_NEXT_PARAGRAPH = 6

    /** 添加书签。 */
    const val BOOKMARK_ADD = 7

    /** 编辑内容。 */
    const val EDIT_CONTENT = 8

    /** 替换规则开关。 */
    const val REPLACE_STATE_CHANGE = 9

    /** 章节列表。 */
    const val CHAPTER_LIST = 10

    /** 正文搜索。 */
    const val SEARCH_CONTENT = 11

    /** 同步阅读进度。 */
    const val SYNC_PROGRESS = 12

    /** 朗读暂停 / 继续。 */
    const val ALOUD_PAUSE_RESUME = 13
}

/**
 * 九宫动作映射快照（九个槽位各存一个 [ClickAction] 编号）。
 * 默认值逐槽对齐 AppConfig 旧默认（AppConfig.kt:57-65）。
 */
data class ClickActionMap(
    val TL: Int,
    val TC: Int,
    val TR: Int,
    val ML: Int,
    val MC: Int,
    val MR: Int,
    val BL: Int,
    val BC: Int,
    val BR: Int,
) {
    /** 取某槽位动作编号。 */
    fun actionFor(zone: ClickZone): Int = when (zone) {
        ClickZone.TL -> TL
        ClickZone.TC -> TC
        ClickZone.TR -> TR
        ClickZone.ML -> ML
        ClickZone.MC -> MC
        ClickZone.MR -> MR
        ClickZone.BL -> BL
        ClickZone.BC -> BC
        ClickZone.BR -> BR
    }

    companion object {
        /** 旧默认：左右中边多为上一页，中间菜单，右列 / 下中为下一页。 */
        val DEFAULT = ClickActionMap(
            TL = ClickAction.PREV_PAGE,
            TC = ClickAction.PREV_PAGE,
            TR = ClickAction.NEXT_PAGE,
            ML = ClickAction.PREV_PAGE,
            MC = ClickAction.MENU,
            MR = ClickAction.NEXT_PAGE,
            BL = ClickAction.PREV_PAGE,
            BC = ClickAction.NEXT_PAGE,
            BR = ClickAction.NEXT_PAGE,
        )

        /**
         * 兜底：九宫没有任何菜单槽位时，把中间槽恢复为菜单。
         * 对齐 AppConfig.detectClickArea（AppConfig.kt:994-1002）：旧实现九个动作连乘非 0
         * （即没有 0=菜单）时，强制 MC=0 并提示。本纯函数只返回修正后的映射，提示文案归宿主。
         */
        fun restoreMenuSlot(map: ClickActionMap): ClickActionMap {
            val hasMenu = map.TL == ClickAction.MENU || map.TC == ClickAction.MENU ||
                map.TR == ClickAction.MENU || map.ML == ClickAction.MENU ||
                map.MC == ClickAction.MENU || map.MR == ClickAction.MENU ||
                map.BL == ClickAction.MENU || map.BC == ClickAction.MENU ||
                map.BR == ClickAction.MENU
            return if (hasMenu) map else map.copy(MC = ClickAction.MENU)
        }
    }
}

/** 九宫格分区计算器（无状态纯函数）。 */
object InkClickZones {

    /**
     * 触点分区。
     *
     * @param x 触点 x（壳坐标 px）
     * @param y 触点 y（壳坐标 px）
     * @param width 壳宽 px
     * @param height 壳高 px
     * @param edgeInsetPx 左右列内缩 px（旧 pageTouchClick，AppConfig.pageTouchClick）
     * @return 命中槽位；落在左右内缩带内 / 退化尺寸 / NaN 时返回 null（旧实现无 Rect 命中即不触发动作）。
     */
    fun classify(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        edgeInsetPx: Float,
    ): ClickZone? {
        if (width <= 0f || height <= 0f) return null
        if (x.isNaN() || y.isNaN()) return null
        val inset = edgeInsetPx.coerceAtLeast(0f)
        val col = when {
            x < inset -> return null
            x <= width / 3f -> Column.Left
            x <= width * 2f / 3f -> Column.Middle
            x <= width - inset -> Column.Right
            else -> return null
        }
        val row = when {
            y < height / 3f -> Row.Top
            y < height * 2f / 3f -> Row.Middle
            else -> Row.Bottom
        }
        return resolve(row, col)
    }

    private enum class Column { Left, Middle, Right }
    private enum class Row { Top, Middle, Bottom }

    private fun resolve(row: Row, col: Column): ClickZone = when (row to col) {
        Row.Top to Column.Left -> ClickZone.TL
        Row.Top to Column.Middle -> ClickZone.TC
        Row.Top to Column.Right -> ClickZone.TR
        Row.Middle to Column.Left -> ClickZone.ML
        Row.Middle to Column.Middle -> ClickZone.MC
        Row.Middle to Column.Right -> ClickZone.MR
        Row.Bottom to Column.Left -> ClickZone.BL
        Row.Bottom to Column.Middle -> ClickZone.BC
        else -> ClickZone.BR
    }
}
