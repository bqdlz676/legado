package io.legado.app.core.text.layout.progress

/**
 * 进度点：全局行序号 + 归属章 + 章内行 + 全书比值。
 *
 * 〔比值口径〕首行 0.0、末行 1.0；总行数 0（空书）比值兜 0.0，不除零。
 * 比值只作内部定位换算，落字百分比文案归上层；本件不出文案。
 *
 * @property globalLine 全局行序号（已钳到合法域）。
 * @property chapterIndex 归属章序号；空拓扑记 0。
 * @property lineInChapter 章内行序号（本章首行为 0）。
 * @property ratio 全书比值，0.0..1.0。
 */
data class ProgressPoint(
    val globalLine: Int,
    val chapterIndex: Int,
    val lineInChapter: Int,
    val ratio: Double,
) {
    companion object {
        /** 由全局行与章归属组装进度点；[totalLines] 为空拓扑时比值兜 0.0。 */
        fun of(
            globalLine: Int,
            chapterIndex: Int,
            lineInChapter: Int,
            totalLines: Int,
        ): ProgressPoint =
            ProgressPoint(
                globalLine = globalLine,
                chapterIndex = chapterIndex,
                lineInChapter = lineInChapter,
                ratio = ratioOf(totalLines, globalLine),
            )

        /**
         * 行 → 全书比值：空书 0.0；单行 1.0；其余 `line / (total - 1)`，先钳 [0, total-1] 再算。
         */
        fun ratioOf(totalLines: Int, globalLine: Int): Double {
            if (totalLines <= 0) return 0.0
            if (totalLines == 1) return 1.0
            val clamped = globalLine.coerceIn(0, totalLines - 1)
            return clamped.toDouble() / (totalLines - 1)
        }
    }
}
