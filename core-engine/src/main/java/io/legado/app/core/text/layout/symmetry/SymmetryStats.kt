package io.legado.app.core.text.layout.symmetry

/**
 * 对开对齐统计快照：五类留痕次数 + 最近一次偏移 / 坐标 / 内偏移差。
 *
 * 〔口径〕统计只做不可变累加快照，不回写对齐结果；次数按事件计，最新偏移与坐标取最近
 * 一次记录，供上层观测对齐质量与告警阈值。空输入全零，不抛空指针。
 *
 * @property invalidCount 坏规格 / 非正页高 / 非正书眉高的结果数（三件合计）。
 * @property clampedCount 页码盒高钳制 + 书眉内偏移钳制的合计次数。
 * @property subPixelCount 基线余量非行高整数倍、按最小余量平移的次数。
 * @property excessCount 基线偏移超过可注入上限的次数。
 * @property verticalAxisCount 竖排页码按 x 槽位对齐的次数。
 * @property baselineOffsetPx 最近一次右页基线偏移（px）。
 * @property footerYPx 最近一次页码 y（px）；左右同高。
 * @property headlineYPx 最近一次书眉 y（px）；左右同高。
 * @property innerInsetDiffPx 最近一次左右书眉内偏移差绝对值（px）。
 */
data class SymmetryStats(
    val invalidCount: Int,
    val clampedCount: Int,
    val subPixelCount: Int,
    val excessCount: Int,
    val verticalAxisCount: Int,
    val baselineOffsetPx: Int,
    val footerYPx: Int,
    val headlineYPx: Int,
    val innerInsetDiffPx: Int,
) {
    companion object {
        /** 空快照；各次数与偏移全零。 */
        val Empty: SymmetryStats = SymmetryStats(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /**
         * 记一次对齐求解：五类标记按结果 flag 累加，最新偏移 / 坐标覆盖旧值。
         *
         * @param baseline 本次基线对齐结果。
         * @param footer 本次页码落位结果。
         * @param headline 本次书眉落位结果。
         * @param acc 上一快照；缺省从 [Empty] 起。
         */
        fun record(
            baseline: BaselineResult,
            footer: FooterResult,
            headline: HeadlineResult,
            acc: SymmetryStats = Empty,
        ): SymmetryStats {
            val invalid = listOf(baseline.invalid, footer.invalid, headline.invalid)
                .count { it }
            val clamped = listOf(footer.clamped, headline.clamped).count { it }
            return acc.copy(
                invalidCount = acc.invalidCount + invalid,
                clampedCount = acc.clampedCount + clamped,
                subPixelCount = acc.subPixelCount + baseline.subPixel.count(),
                excessCount = acc.excessCount + baseline.excess.count(),
                verticalAxisCount = acc.verticalAxisCount + footer.verticalAxis.count(),
                baselineOffsetPx = baseline.rightOffsetPx,
                footerYPx = footer.leftYPx,
                headlineYPx = headline.leftYPx,
                innerInsetDiffPx = HeadlineAlign.insetDiff(headline),
            )
        }

        /**
         * 汇总三组结果列表；顺序记录，最新一条的偏移 / 坐标落账。
         * 列表长度不一致时按最短组对齐，缺项不计次数。
         */
        fun summarize(
            baselines: List<BaselineResult>,
            footers: List<FooterResult>,
            headlines: List<HeadlineResult>,
        ): SymmetryStats {
            var acc = Empty
            val n = minOf(baselines.size, footers.size, headlines.size)
            for (i in 0 until n) {
                acc = record(baselines[i], footers[i], headlines[i], acc)
            }
            return acc
        }

        private fun Boolean.count(): Int = if (this) 1 else 0
    }
}
