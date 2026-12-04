package io.legado.app.core.text.layout.linemap

/**
 * 行号反查结果：块序号 + 块内第几行，命中状态留痕。
 *
 * 〔口径〕line <1 钳到第 1 行标 [clamped]；超总行数钳末行标 [overEnd]；
 * 命中块首行标 [atBlockStart]；落在图 / 注内部标 [inBlock]——该位置不可选中，
 * 落点回退到块首行（[lineInBlock] = 1），标记仍留痕供上层呈现与书签回写。
 *
 * @property blockIndex 命中块 0 基序号；空编号表为 -1（无块可落）。
 * @property lineInBlock 块内行号（1 基）；图 / 注内部回退到 1。
 * @property clamped 入参行号 <1 被钳到首行。
 * @property overEnd 入参行号超总行数被钳到末行。
 * @property atBlockStart 落点在块首行。
 * @property inBlock 落点原在图 / 注内部（不可选中区）。
 */
data class Anchor(
    val blockIndex: Int,
    val lineInBlock: Int,
    val clamped: Boolean,
    val overEnd: Boolean,
    val atBlockStart: Boolean,
    val inBlock: Boolean,
) {

    companion object {

        /**
         * 由全局行号反查块序号与块内行号。
         *
         * @param numbering 全局行号编排结果。
         * @param line 待查全局行号（1 基）。
         */
        fun anchor(numbering: Numbering, line: Int): Anchor {
            if (numbering.empty) {
                // 空表无块可落：给占位序号并把两类边界标记都置上，上层按空章兜底。
                return Anchor(
                    blockIndex = -1,
                    lineInBlock = 1,
                    clamped = true,
                    overEnd = true,
                    atBlockStart = true,
                    inBlock = false,
                )
            }

            var target = line
            var clamped = false
            var overEnd = false
            if (target < 1) {
                target = 1
                clamped = true
            }
            if (target > numbering.totalLines) {
                target = numbering.totalLines
                overEnd = true
            }

            val span = numbering.spans.first { target in it.startLine..it.endLine }
            val rawLineInBlock = target - span.startLine + 1
            val isFigureLike = span.kind == BlockKind.FIGURE || span.kind == BlockKind.NOTE
            val interior = isFigureLike && rawLineInBlock > 1

            return Anchor(
                blockIndex = span.blockIndex,
                lineInBlock = if (interior) 1 else rawLineInBlock,
                clamped = clamped,
                overEnd = overEnd,
                atBlockStart = interior || rawLineInBlock == 1,
                inBlock = interior,
            )
        }
    }
}
