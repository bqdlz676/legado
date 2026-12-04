package io.legado.app.core.text.layout.measure

/** 可改参数：字号 / 行距 / 版心宽。 */
enum class FixTarget { FONT_SIZE, LINE_GAP, BLOCK_WIDTH }

/** 建议方向：放大 / 收小 / 双向待校。 */
enum class FixDirection { INCREASE, DECREASE, ADJUST }

/**
 * 单项可改建议回执。
 *
 * 〔口径〕[score] = 偏离量 × 受影响行数，先改牵动面最大的项；[ratioOff] 标明该项为行距失衡
 * （行距比落出舒适区），排序时压过同分的字数项；[affectedLines] 为该项覆盖的行数，[direction]
 * 给调大还是调小，[reason] 留封闭原因码供回执回放。
 */
data class FixItem(
    val target: FixTarget,
    val direction: FixDirection,
    val score: Double,
    val affectedLines: Int,
    val ratioOff: Boolean,
    val reason: String,
)

/** 排序结果：[ok] 为全部达标；[ratioOff] 标明本趟存在行距比失衡项；[items] 前三项按优先级排定。 */
data class RankResult(
    val ok: Boolean,
    val ratioOff: Boolean,
    val items: List<FixItem>,
)

/**
 * 可改项排序：按「偏离量 × 受影响行数」给字号 / 行距 / 版心宽三项排优先级，行距比失衡项优先。
 *
 * 为什么偏离要乘行数：只看单行最大偏离，会把只影响一行的断行残句排在牵动整段的字宽问题前面；
 * 乘上受影响行数，先解决牵动面大的通病，孤字残留交断行策略另管。
 * 为什么 ratioOff 优先：行距本身失衡时，调字号只改变每行字数，修不掉行高节奏；先把行距比拉回
 * 舒适区，再谈字宽与版心，避免在失衡行距上去拧字号。
 *
 * 〔注入项〕行距比舒适区上下限可构造注入；规格 invalid 时不出行距项，不拿 0 比值误判失衡。
 */
class RankFix(
    private val ratioLow: Double = DEFAULT_RATIO_LOW,
    private val ratioHigh: Double = DEFAULT_RATIO_HIGH,
) {

    /**
     * @param audit 整批行裁决结果。
     * @param spec 度量规格；提供行距比与 invalid 标记。
     */
    fun rank(audit: AuditResult, spec: MeasureSpec): RankResult {
        val ok = audit.shortCount == 0 && audit.longCount == 0 && audit.lonelyCount == 0

        val shortLines = audit.lines.filter { it.verdict == LineVerdict.TOO_SHORT || it.verdict == LineVerdict.LONELY }
        val longLines = audit.lines.filter { it.verdict == LineVerdict.TOO_LONG }
        val shortDeviation = shortLines.sumOf { it.deviation }
        val longDeviation = longLines.sumOf { it.deviation }
        val affected = shortLines + longLines

        val items = mutableListOf<FixItem>()

        // 行距项：仅在行距比落出舒适区时入列；invalid 规格不参与比值判定。
        if (!spec.invalid && (spec.lineRatio < ratioLow || spec.lineRatio > ratioHigh)) {
            val below = spec.lineRatio < ratioLow
            val offAmount = if (below) ratioLow - spec.lineRatio else spec.lineRatio - ratioHigh
            val gapAffected = audit.lines.count { it.verdict != LineVerdict.BLANK }
            val direction = if (below) FixDirection.INCREASE else FixDirection.DECREASE
            items += FixItem(
                target = FixTarget.LINE_GAP,
                direction = direction,
                score = offAmount * gapAffected,
                affectedLines = gapAffected,
                ratioOff = true,
                reason = if (below) "ratio-low" else "ratio-high",
            )
        }

        if (affected.isNotEmpty()) {
            val deviationSum = shortDeviation + longDeviation
            val score = deviationSum * affected.size

            // 字号：行偏短（装不下字）收小字号以容纳更多字；行偏长放大字号以减少每行字数。
            val fontDirection = when {
                shortDeviation > longDeviation -> FixDirection.DECREASE
                longDeviation > shortDeviation -> FixDirection.INCREASE
                else -> FixDirection.ADJUST
            }
            items += FixItem(
                target = FixTarget.FONT_SIZE,
                direction = fontDirection,
                score = score.toDouble(),
                affectedLines = affected.size,
                ratioOff = false,
                reason = "char-per-line",
            )

            // 版心宽：行偏短加宽版心；行偏长收窄版心。
            val widthDirection = when {
                shortDeviation > longDeviation -> FixDirection.INCREASE
                longDeviation > shortDeviation -> FixDirection.DECREASE
                else -> FixDirection.ADJUST
            }
            items += FixItem(
                target = FixTarget.BLOCK_WIDTH,
                direction = widthDirection,
                score = score.toDouble(),
                affectedLines = affected.size,
                ratioOff = false,
                reason = "char-per-line",
            )
        }

        val ordered = items.sortedWith(
            compareByDescending<FixItem> { it.ratioOff }
                .thenByDescending { it.score }
                .thenBy { it.target.ordinal },
        ).take(TOP_N)

        return RankResult(ok = ok, ratioOff = ordered.any { it.ratioOff }, items = ordered)
    }

    companion object {
        /** 行距比舒适区下限：行高不小于 1.5 倍字号。 */
        const val DEFAULT_RATIO_LOW: Double = 1.5

        /** 行距比舒适区上限：行高不大于 2.0 倍字号。 */
        const val DEFAULT_RATIO_HIGH: Double = 2.0

        /** 回执只给前三项可改建议。 */
        const val TOP_N: Int = 3
    }
}
