package io.legado.app.core.text.layout.figure

/**
 * 图版统计快照：图数、按高二次缩次数、整块下推次数、超页降级次数、整组下推次数。
 *
 * 为什么统计只读快照：计数服务于版式复盘（哪些章图被压、哪些页半空），
 * 不回写落版裁决；空输入给全零，不抛空指针。
 */
data class FigureStats(
    val figureCount: Int,
    val shrunkCount: Int,
    val pushedCount: Int,
    val fitPageCount: Int,
    val groupPushedCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「有一张图」。 */
        val Empty: FigureStats = FigureStats(0, 0, 0, 0, 0)

        /**
         * 汇总一批图框与落位结果。
         *
         * @param boxes 入版图框（[FigureBox.of] 过滤后的非空集）。
         * @param placed 分页器落位结果；shrunk 取自图框，其余三项取自落位标记。
         */
        fun summarize(boxes: List<FigureBox>, placed: List<PlacedFigure>): FigureStats =
            FigureStats(
                figureCount = boxes.size,
                shrunkCount = boxes.count { it.shrunk },
                pushedCount = placed.count { it.pushed },
                fitPageCount = placed.count { it.fitPage },
                groupPushedCount = placed.count { it.groupPushed },
            )
    }
}
