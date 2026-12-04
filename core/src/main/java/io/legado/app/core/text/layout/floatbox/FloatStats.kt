package io.legado.app.core.text.layout.floatbox

/**
 * 绕排统计：占位数、已落版数、钳制数、顺延数、被图占用的总行数。
 *
 * 〔口径〕统计只读结果快照，不回写落版裁决；空列表给全零统计，不抛空指针。
 */
data class FloatStats(
    val boxCount: Int,
    val placedCount: Int,
    val clampedCount: Int,
    val deferredCount: Int,
    val occupiedRows: Int,
) {

    companion object {

        /**
         * 汇总一批落版结果。
         *
         * @param results 落版结果列表。
         *
         * clamped 取结果矩形上的钳制痕；deferred 含「晚于首行落版」与「整页无位」两类；
         * occupiedRows 累计各图整行数，未落版不占行；占位数即入参条数，不做去重。
         */
        fun summarize(results: List<FloatResult>): FloatStats {
            var placed = 0
            var clamped = 0
            var deferred = 0
            var rows = 0
            for (result in results) {
                if (result.placed) placed += 1
                if (result.rect?.clamped == true) clamped += 1
                if (result.deferred) deferred += 1
                rows += result.consumedRows
            }
            return FloatStats(
                boxCount = results.size,
                placedCount = placed,
                clampedCount = clamped,
                deferredCount = deferred,
                occupiedRows = rows,
            )
        }
    }
}

