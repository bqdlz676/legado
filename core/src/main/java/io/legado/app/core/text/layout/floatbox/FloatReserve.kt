package io.legado.app.core.text.layout.floatbox

/**
 * 分页预留行：keepWithNext 语义下，必须与图同页绑定的相邻行带。
 *
 * 坐标口径：预留行的横向带与图同 x 区间；纵向按行序号回查候选行 y。
 */
data class ReserveRow(
    val ordinal: Int,
    val y: Float,
    val xStart: Float,
    val xEnd: Float,
)

/**
 * 分页预留声明：图前绑定行 [topReserve]、图后绑定行 [bottomReserve]。
 *
 * 〔防切断口径〕图不允许被分页线切成两半：图前一段尾行不许孤悬页底，
 * 图后一段首行不许落到次页页顶；绑定行由分页层在切页前统一避让。
 */
data class FloatReserve(
    val topReserve: List<ReserveRow>,
    val bottomReserve: List<ReserveRow>,
    val keepWithNext: Boolean,
) {

    companion object {

        /**
         * 为已落版图声明分页预留。
         *
         * @param placed 落版结果；未落版返空预留，[FloatReserve.keepWithNext] 置 false。
         * @param lines 候选行，按序号回查相邻行 y；越界序号（页首 / 页尾外）跳过不补造。
         * @param keepTop 图前须同页绑定的行数。
         * @param keepBottom 图后须同页绑定的行数。
         */
        fun declare(
            placed: FloatResult,
            lines: List<CandidateLine>,
            keepTop: Int = 1,
            keepBottom: Int = 1,
        ): FloatReserve {
            val rect = placed.rect
            val anchor = placed.rowOrdinal
            if (rect == null || anchor == null) {
                return FloatReserve(emptyList(), emptyList(), keepWithNext = false)
            }
            val byOrdinal = lines.associateBy { it.ordinal }

            val top = mutableListOf<ReserveRow>()
            for (back in 1..keepTop.coerceAtLeast(0)) {
                val line = byOrdinal[anchor - back] ?: continue
                top.add(ReserveRow(line.ordinal, line.y, rect.x, rect.right))
            }

            val bottom = mutableListOf<ReserveRow>()
            val lastRow = anchor + placed.consumedRows - 1
            for (fwd in 1..keepBottom.coerceAtLeast(0)) {
                val line = byOrdinal[lastRow + fwd] ?: continue
                bottom.add(ReserveRow(line.ordinal, line.y, rect.x, rect.right))
            }

            return FloatReserve(top, bottom, keepWithNext = true)
        }
    }
}

