package io.legado.app.core.host.slipcasedraw

/**
 * 函套抽拉宿主。
 * 为什么单独算：抽出比例、书名露出判定、剩余厚必须共用同一套厚度口径，
 * 分开算会出现"比例算到满抽却仍有剩余厚"的矛盾。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟，除法先判零。
 */
class SlipcasedrawHost {

    fun resolve(input: SlipcasedrawInput): SlipcasedrawResult {
        if (input.totalThickness < 0) {
            return SlipcasedrawResult.Failed(CODE_ILLEGAL_THICKNESS, KEY_ILLEGAL_THICKNESS)
        }
        if (input.drawnDistance < 0) {
            return SlipcasedrawResult.Failed(CODE_ILLEGAL_DISTANCE, KEY_ILLEGAL_DISTANCE)
        }
        if (input.totalThickness == 0) {
            return SlipcasedrawResult.Empty(KEY_NO_BOOK)
        }
        if (input.drawnDistance > input.totalThickness) {
            return SlipcasedrawResult.Degraded(
                ratioMilli = RATIO_FULL,
                remainingThickness = 0,
                reasonKey = KEY_OVERDRAWN
            )
        }
        val ratio = ratioMilli(input.totalThickness, input.drawnDistance)
        val revealed = titleRevealed(ratio)
        val remaining = remainingThickness(input.totalThickness, input.drawnDistance)
        return SlipcasedrawResult.Ready(
            ratioMilli = ratio,
            titleRevealed = revealed,
            remainingThickness = remaining,
            drawnDistance = input.drawnDistance
        )
    }

    /** 抽出千分比：drawn*1000/total；总厚为零或越界给 0，除前判零。 */
    fun ratioMilli(totalThickness: Int, drawnDistance: Int): Int {
        if (totalThickness <= 0) return 0
        if (drawnDistance < 0 || drawnDistance > totalThickness) return 0
        return drawnDistance * RATIO_FULL / totalThickness
    }

    /** 书名露出：千分比严格大于露出阈值；比例越界给 false。 */
    fun titleRevealed(ratioMilli: Int): Boolean {
        if (ratioMilli < 0 || ratioMilli > RATIO_FULL) return false
        return ratioMilli > TITLE_THRESHOLD
    }

    /** 剩余厚：总厚减已抽；入参非法给 0。 */
    fun remainingThickness(totalThickness: Int, drawnDistance: Int): Int {
        if (totalThickness <= 0) return 0
        if (drawnDistance < 0 || drawnDistance > totalThickness) return 0
        return totalThickness - drawnDistance
    }

    /** 满抽收口：距离超过总厚时比例记满、剩余记零。 */
    fun clampDrawn(totalThickness: Int, drawnDistance: Int): Int {
        if (totalThickness <= 0) return 0
        if (drawnDistance < 0) return 0
        return if (drawnDistance > totalThickness) totalThickness else drawnDistance
    }

    /** 距露出书名还差多少千分比；已露出或越界给 0。 */
    fun revealHeadroom(ratioMilli: Int): Int {
        if (ratioMilli < 0 || ratioMilli > RATIO_FULL) return 0
        if (ratioMilli >= TITLE_THRESHOLD) return 0
        return TITLE_THRESHOLD - ratioMilli
    }

    companion object {
        const val CODE_ILLEGAL_THICKNESS = 1
        const val CODE_ILLEGAL_DISTANCE = 2

        const val KEY_ILLEGAL_THICKNESS = "slipcase.draw.illegal_thickness"
        const val KEY_ILLEGAL_DISTANCE = "slipcase.draw.illegal_distance"
        const val KEY_NO_BOOK = "slipcase.draw.no_book"
        const val KEY_OVERDRAWN = "slipcase.draw.overdrawn"

        private const val RATIO_FULL = 1000
        private const val TITLE_THRESHOLD = 600
    }
}
