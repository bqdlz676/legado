package io.legado.app.core.text.layout.marginnote

/**
 * 单条批注在锚定、缩字、溢出三关后的汇总快照；供 [MarginStats] 聚合，不回写裁决。
 *
 * @property boxInvalid 页边几何判 invalid（[MarginBox.Status.NONE]）。
 * @property narrow 页边低于可注入最小边宽。
 * @property clamped 行号 / gap / 缩放比任一被钳到合法边界。
 * @property unanchored 锚定失败，回退浮注。
 * @property tooSmall 缩后字号跌破可读阈，停止再缩。
 * @property placement 最终落位裁决。
 * @property ratio 本条实际缩放比；未缩字记 1。
 * @property charsPerLine 本条每行可容纳字数；不可放记 0。
 */
data class MarginOutcome(
    val boxInvalid: Boolean,
    val narrow: Boolean,
    val clamped: Boolean,
    val unanchored: Boolean,
    val tooSmall: Boolean,
    val placement: Placement,
    val ratio: Float,
    val charsPerLine: Int,
)

/**
 * 本页边注统计：各裁决标记次数、平均缩放比、平均每行字数与被降级条数。
 *
 * 〔降级口径〕被降级条数 = tooSmall + moved + dropped：凡没按原样留在页边的都计入，
 * 供上层评估窄边页的批注损失面；fits / keptHead 属落位成功，不计降级。
 */
data class MarginStats(
    val noteCount: Int,
    val invalidCount: Int,
    val narrowCount: Int,
    val clampedCount: Int,
    val unanchoredCount: Int,
    val tooSmallCount: Int,
    val fitsCount: Int,
    val keptHeadCount: Int,
    val movedCount: Int,
    val droppedCount: Int,
    val avgRatio: Double,
    val avgCharsPerLine: Double,
    val degradedCount: Int,
) {

    companion object {

        /** 空页边统计：全零，不抛空指针。 */
        val Empty: MarginStats = MarginStats(
            noteCount = 0,
            invalidCount = 0,
            narrowCount = 0,
            clampedCount = 0,
            unanchoredCount = 0,
            tooSmallCount = 0,
            fitsCount = 0,
            keptHeadCount = 0,
            movedCount = 0,
            droppedCount = 0,
            avgRatio = 0.0,
            avgCharsPerLine = 0.0,
            degradedCount = 0,
        )

        /** 从一批单条快照汇总；只读聚合，不改入参。 */
        fun of(outcomes: List<MarginOutcome>): MarginStats {
            val n = outcomes.size
            if (n == 0) return Empty

            var invalid = 0
            var narrow = 0
            var clamped = 0
            var unanchored = 0
            var tooSmall = 0
            var fits = 0
            var keptHead = 0
            var moved = 0
            var dropped = 0
            var ratioSum = 0.0
            var charsSum = 0

            for (o in outcomes) {
                if (o.boxInvalid) invalid++
                if (o.narrow) narrow++
                if (o.clamped) clamped++
                if (o.unanchored) unanchored++
                if (o.tooSmall) tooSmall++
                when (o.placement) {
                    Placement.FITS -> fits++
                    Placement.KEPT_HEAD -> keptHead++
                    Placement.MOVED -> moved++
                    Placement.DROPPED -> dropped++
                }
                ratioSum += o.ratio
                charsSum += o.charsPerLine
            }

            return MarginStats(
                noteCount = n,
                invalidCount = invalid,
                narrowCount = narrow,
                clampedCount = clamped,
                unanchoredCount = unanchored,
                tooSmallCount = tooSmall,
                fitsCount = fits,
                keptHeadCount = keptHead,
                movedCount = moved,
                droppedCount = dropped,
                avgRatio = ratioSum / n,
                avgCharsPerLine = charsSum.toDouble() / n,
                degradedCount = tooSmall + moved + dropped,
            )
        }
    }
}
