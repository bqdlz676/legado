package io.legado.app.core.text.layout.timeline

import kotlin.math.coerceAtLeast
import kotlin.math.min

/**
 * 年表一行：一个公元年的若干事件条目 + 重要性权重。
 *
 * 〔行高口径〕可见行数 = min(条目数, maxLines)，行高 = 可见行数 × 单行行高；
 * 行至少占一行（空条目年仍出一格，不塌成零高）。
 * 〔上限回落〕maxLines < 1 是坏配置，回落 [DEFAULT_MAX_LINES] 并标 [clamped]，不抛。
 * 〔折叠口径〕条目数超 maxLines 时余下条目不占行高，标 [folded]；折叠部分原文仍留在
 * [entries] 供展开层取用，本层只裁格占、不删条目。
 *
 * @property year 纪年锚。
 * @property entries 本年条目原文（折叠部分也保留）。
 * @property weight 权重（同年多格归并取最大）；供上层排序与视觉轻重，本层不参与裁决。
 * @property maxLines 钳制后的有效行数上限（≥1）。
 * @property clamped 原始 maxLines <1 被回落默认值。
 * @property folded 条目数超上限、剩余条目被折叠。
 * @property heightPx 按注入行高估算的行高（px）。
 */
data class TimelineRow(
    val year: EraYear,
    val entries: List<String>,
    val weight: Int,
    val maxLines: Int,
    val clamped: Boolean,
    val folded: Boolean,
    val heightPx: Float,
) {

    /** 可见条目数（不超过上限）；空条目年可见 1 行占位。 */
    val visibleCount: Int get() = min(entries.size, maxLines).coerceAtLeast(1)

    /** 行高估算（实例口径）：按本行条目数与注入行高、上限重算，与构造口径一致。 */
    fun rowHeight(lineHeightPx: Float, maxLines: Int): Float {
        val eff = effectiveLines(maxLines)
        return min(entries.size, eff).coerceAtLeast(1) * lineHeightPx
    }

    companion object {
        const val DEFAULT_MAX_LINES = 3

        /** 有效行数上限：<1 回落默认 3；零与负值是坏配置，本层不抛。 */
        fun effectiveLines(maxLines: Int): Int =
            if (maxLines < 1) DEFAULT_MAX_LINES else maxLines

        /** 行高估算：可见行数 × 单行行高；可见行数至少 1。 */
        fun rowHeight(entryCount: Int, lineHeightPx: Float, maxLines: Int): Float {
            val eff = effectiveLines(maxLines)
            return min(entryCount, eff).coerceAtLeast(1) * lineHeightPx
        }

        /**
         * 由原始输入建行。
         *
         * @param lineHeightPx 正文单行行高（px），由调用方按字号 × 行距比注入。
         */
        fun of(
            year: EraYear,
            entries: List<String>,
            weight: Int,
            maxLines: Int,
            lineHeightPx: Float,
        ): TimelineRow {
            val eff = effectiveLines(maxLines)
            val clamped = maxLines < 1
            val folded = entries.size > eff
            val heightPx = rowHeight(entries.size, lineHeightPx, maxLines)
            return TimelineRow(
                year = year,
                entries = entries,
                weight = weight,
                maxLines = eff,
                clamped = clamped,
                folded = folded,
                heightPx = heightPx,
            )
        }
    }
}
