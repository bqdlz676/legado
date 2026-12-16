package io.legado.app.core.text.layout.ladder2

/** 标题挂底判定标记。 */
enum class KeepTag {
    /** 留在本页。 */
    KEPT,

    /** 余量不足连带行数，整条推到下页。 */
    PUSH_NEXT,

    /** 本页已无剩余行，标题自新页起。 */
    FRESH_PAGE,

    /** 明确允许挂底（keepWithNextLines 为 0）。 */
    NO_KEEP,
}

/**
 * 标题挂页底判定回执。
 *
 * @property tag 判定标记。
 * @property linesLeftOnPage 钳后剩余行数；负值归 0。
 * @property clamped 原始剩余行数为负，已钳 0。
 */
data class KeepDecision(
    val tag: KeepTag,
    val linesLeftOnPage: Int,
    val clamped: Boolean,
) {

    companion object {
        /**
         * 判标题能否挂在本页剩余空间。
         *
         * 〔口径〕先钳负余量；连带行数为 0 是明确允许挂底，标 [KeepTag.NO_KEEP]；
         * 余量为 0 标 [KeepTag.FRESH_PAGE]；余量少于连带行数标 [KeepTag.PUSH_NEXT]。
         * 本层只出判定，不做断行、不画装饰。
         */
        fun keep(heading: Level, linesLeftOnPageRaw: Int): KeepDecision {
            val clamped = linesLeftOnPageRaw < 0
            val linesLeft = if (clamped) 0 else linesLeftOnPageRaw

            val tag = when {
                heading.keepWithNextLines == 0 -> KeepTag.NO_KEEP
                linesLeft == 0 -> KeepTag.FRESH_PAGE
                linesLeft < heading.keepWithNextLines -> KeepTag.PUSH_NEXT
                else -> KeepTag.KEPT
            }
            return KeepDecision(tag = tag, linesLeftOnPage = linesLeft, clamped = clamped)
        }
    }
}
