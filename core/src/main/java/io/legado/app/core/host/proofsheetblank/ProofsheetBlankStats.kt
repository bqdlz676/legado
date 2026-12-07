package io.legado.app.core.host.proofsheetblank

/**
 * 校样兜底统计：汇总一批兜底结果的类别分布与修复概貌。
 * 统计只读结果对象，不回写安全值；空列表返回 Empty 常量。
 */
data class ProofsheetBlankStats(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val restoredCount: Int,
    val clampedCount: Int,
    val defaultReusedCount: Int,
    val byKind: Map<String, Int>,
    val avgHeight: Double,
    val avgWidth: Double,
    val avgRows: Double,
    val minRowCount: Int,
    val maxRowCount: Int,
    val fallbackRatio: Double,
    val printableCount: Int,
    val tinyCount: Int
) {

    /** 快照自报：统计对象不可变，返回自身即当前口径快照。 */
    fun snapshot(): ProofsheetBlankStats = this

    companion object {

        /** 空态口径：计数与均值归零，类别分布为空表。 */
        val Empty = ProofsheetBlankStats(
            total = 0,
            normalCount = 0,
            fallbackCount = 0,
            restoredCount = 0,
            clampedCount = 0,
            defaultReusedCount = 0,
            byKind = emptyMap(),
            avgHeight = 0.0,
            avgWidth = 0.0,
            avgRows = 0.0,
            minRowCount = 0,
            maxRowCount = 0,
            fallbackRatio = 0.0,
            printableCount = 0,
            tinyCount = 0
        )

        /** 汇总：clamped 记极巨/极微两类钳制，defaultReused 记回落默认版面的三类。 */
        fun summarize(results: List<ProofsheetBlankResult>): ProofsheetBlankStats {
            if (results.isEmpty()) {
                return Empty
            }
            val normal = results.count { it.kind == BlankKind.NORMAL }
            val restored = results.count { it.restored }
            val clamped = results.count {
                it.kind == BlankKind.OVERSIZED || it.kind == BlankKind.TINY
            }
            val defaultReused = results.count {
                it.kind == BlankKind.EMPTY_FRAME ||
                    it.kind == BlankKind.ALL_NAN ||
                    it.kind == BlankKind.ZERO_ROWS
            }
            val kindMap = mutableMapOf<String, Int>()
            for (item in results) {
                kindMap[item.kind.label] = (kindMap[item.kind.label] ?: 0) + 1
            }
            return ProofsheetBlankStats(
                total = results.size,
                normalCount = normal,
                fallbackCount = results.size - normal,
                restoredCount = restored,
                clampedCount = clamped,
                defaultReusedCount = defaultReused,
                byKind = kindMap,
                avgHeight = results.map { it.frameHeight }.average(),
                avgWidth = results.map { it.frameWidth }.average(),
                avgRows = results.map { it.rowCount }.average(),
                minRowCount = results.minOfOrNull { it.rowCount } ?: 0,
                maxRowCount = results.maxOfOrNull { it.rowCount } ?: 0,
                fallbackRatio = ratio(results.size - normal, results.size),
                printableCount = results.count { it.kind == BlankKind.NORMAL && !it.restored },
                tinyCount = results.count { it.kind == BlankKind.TINY }
            )
        }
        /** 占比口径：分母为零回落 0，杜绝除零产生 NaN。 */
        private fun ratio(part: Int, whole: Int): Double {
            if (whole <= 0) return 0.0
            return part.toDouble() / whole
        }
    }
}
