package io.legado.app.core.text.layout.columnindex

/**
 * 章内列信息（不可变纯数据）：章序号、本章列数、本章首行号、每列行数，以及折算后的
 * 本章总行数与三类留痕。本件只做章内口径落定，不排全书列号、不反查列内行位——
 * 全书接续归 [NumberingIndex]，列内行区间归 [InColumn]。
 *
 * 〔口径〕colCount 或 linePerCol ≤0 判 [invalid]：坏章不进编号序列，也不吐负行数；
 * firstLine <1 钳到 1 并标 [clamped]（坏数据兜底，钳后值不回写原文定位）；
 * lineCount = colCount × linePerCol，乘积先按 Long 相乘，超出 Int 上限标 [overflow]，
 * 数值保持正 Long 回传，严禁 Int 回绕成负让列号倒退。
 *
 * @property chapterIndex 章在入参表中的 0 基序号。
 * @property colCount 钳后本章列数；[invalid] 时为入参原值留痕，不参与编号。
 * @property firstLine 钳后本章首行号（≥1）。
 * @property linePerCol 每列承载行数；≤0 时章整体 [invalid]。
 * @property lineCount 本章总行数；[invalid] 落 0，正常路径为正 Long。末章半满时
 * 可由实际行数覆写容量乘积，供 [InColumn] 判末列不满。
 * @property invalid 列数或每列行数非法（≤0）。
 * @property clamped 首行号 <1 被钳到 1。
 * @property overflow 容量乘积超出 Int 上限，已按 Long 保全正数值。
 */
data class ColSpan(
    val chapterIndex: Int,
    val colCount: Int,
    val firstLine: Int,
    val linePerCol: Int,
    val lineCount: Long,
    val invalid: Boolean,
    val clamped: Boolean,
    val overflow: Boolean,
) {

    companion object {

        /**
         * 由原始口径拼章内列信息。
         *
         * @param chapterIndex 0 基章序号。
         * @param colCount 本章列数；≤0 判 [invalid]。
         * @param firstLine 本章首行号；<1 钳 1 标 [clamped]。
         * @param linePerCol 每列行数上限；≤0 判 [invalid]。
         * @param actualLineCount 末章半满时的实际总行数；缺省 -1 取容量乘积
         * （colCount × linePerCol），覆写值不得为负。
         */
        fun of(
            chapterIndex: Int,
            colCount: Int,
            firstLine: Int,
            linePerCol: Int,
            actualLineCount: Long = -1L,
        ): ColSpan {
            val invalid = colCount <= 0 || linePerCol <= 0
            val clamped = firstLine < 1
            val safeFirst = firstLine.coerceAtLeast(1)

            // 先升 Long 相乘再判溢出：Int 直乘会在临界值回绕成负，列号随之倒退。
            val product = colCount.toLong() * linePerCol.toLong()
            val overflow = !invalid && product > Int.MAX_VALUE
            val lineCount = when {
                invalid -> 0L
                actualLineCount >= 0 -> actualLineCount.coerceAtLeast(0L)
                else -> product
            }

            return ColSpan(
                chapterIndex = chapterIndex,
                colCount = colCount,
                firstLine = safeFirst,
                linePerCol = linePerCol,
                lineCount = lineCount,
                invalid = invalid,
                clamped = clamped,
                overflow = overflow,
            )
        }
    }
}
