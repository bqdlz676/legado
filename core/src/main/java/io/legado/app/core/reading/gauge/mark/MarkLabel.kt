package io.legado.app.core.reading.gauge.mark

/**
 * 章名标注排布：左右避让、超长截断加省略号、同屏最多显 N 个；纯计算不持状态。
 * 记录类 [MarkLabel] 与排布入口 [MarkLabels] 分立，避免同类名对象与数据类命名冲突。
 *
 * 〔口径〕
 * - 最多显 [maxLabels] 个；maxLabels < 1 兜底为 1；非法标记跳过，不占名额。
 * - 章名按字符数截断到 [maxChars]：超出保留前 maxChars−1 字 + 省略号；maxChars 为 1 时只出省略号。
 * - 左右避让：位置 ≤ 0.5 归 [LabelSide.LEFT]，否则归 [LabelSide.RIGHT]，标注靠条外侧排，避免中间挤叠。
 * - 名称表缺项（下标越界）回空串，不抛异常；[barWidth] 预留给上层按条宽二次避让，本层只做字符级截断。
 */
enum class LabelSide { LEFT, RIGHT }

/** 一条落位标注：归属章序、截断后文字、条上位置、避让侧。 */
data class MarkLabel(
    val chapter: Int,
    val text: String,
    val position: Double,
    val side: LabelSide,
)

object MarkLabels {

    /** 默认同屏标注上限：窄条上不铺满字。 */
    const val DEFAULT_MAX_LABELS: Int = 6

    /** 默认单名截断字符数。 */
    const val DEFAULT_MAX_CHARS: Int = 8

    const val ELLIPSIS: String = "…"

    fun layout(
        marks: List<ChapterMark>,
        names: List<String>,
        barWidth: Double,
        maxLabels: Int = DEFAULT_MAX_LABELS,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): List<MarkLabel> {
        val limit = if (maxLabels >= 1) maxLabels else 1
        val chars = if (maxChars >= 1) maxChars else 1
        // 条宽脏值不影响截断与名额口径，仅交上层做外侧避让。
        val out = ArrayList<MarkLabel>(limit)
        for ((index, mark) in marks.withIndex()) {
            if (out.size >= limit) break
            if (!mark.valid) continue
            val raw = names.getOrNull(index) ?: ""
            val text = truncate(raw, chars)
            val side = if (mark.position <= 0.5) LabelSide.LEFT else LabelSide.RIGHT
            out.add(MarkLabel(mark.chapter, text, mark.position, side))
        }
        return out
    }

    /** 超长加省略号截断；空串原样返回。 */
    fun truncate(name: String, maxChars: Int): String {
        if (name.length <= maxChars) return name
        if (maxChars == 1) return ELLIPSIS
        return name.substring(0, maxChars - 1) + ELLIPSIS
    }
}
