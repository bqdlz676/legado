package io.legado.app.core.host.tilebreakblank

/**
 * 兜底工况汇总（Stats 层）。
 *
 * 统计六类兜底各命中多少次、其中多少条经钳制恢复出量、多少条仍是空态，
 * 便于判断录入端哪一类坏数据最多，回头在表单上加前置校验。
 */

/**
 * 兜底汇总结果。
 * @param sampleCount 参与汇总条数
 * @param normalCount 未触发兜底的条数
 * @param recoveredCount 经钳制恢复出量的条数
 * @param emptyFallbackCount 按空态出量、未恢复的条数
 * @param caseBreakdown 各工况命中次数
 * @param errBreakdown 各错误码次数
 */
data class TilebreakStats(
    val sampleCount: Int,
    val normalCount: Int,
    val recoveredCount: Int,
    val emptyFallbackCount: Int,
    val caseBreakdown: Map<BlankCase, Int>,
    val errBreakdown: Map<TilebreakErr, Int>
) {
    /** 触发兜底的条数。 */
    val fallbackCount: Int
        get() = sampleCount - normalCount

    /** 兜底条中的恢复占比；无兜底条时返回 0，避免除零。 */
    fun recoveryRatio(): Double {
        if (fallbackCount == 0) return 0.0
        return recoveredCount.toDouble() / fallbackCount
    }
}

/** 汇总计算器，纯函数式。 */
class TilebreakStatsHost {

    /**
     * 汇总多条兜底结果。
     * 正常条不计入恢复与空态；工况与错误码双口径计数，
     * 既看业务分类，也便于和错误日志对表。空列表返回全零确定对象。
     */
    fun summarize(results: List<TilebreakResult>): TilebreakStats {
        if (results.isEmpty()) {
            return emptyStats()
        }

        var normal = 0
        var recovered = 0
        var emptyFallback = 0
        val caseMap = HashMap<BlankCase, Int>()
        val errMap = HashMap<TilebreakErr, Int>()

        for (r in results) {
            caseMap[r.case] = (caseMap[r.case] ?: 0) + 1
            errMap[r.err] = (errMap[r.err] ?: 0) + 1
            when {
                r.isValid -> normal += 1
                r.recovered -> recovered += 1
                else -> emptyFallback += 1
            }
        }

        return TilebreakStats(
            sampleCount = results.size,
            normalCount = normal,
            recoveredCount = recovered,
            emptyFallbackCount = emptyFallback,
            caseBreakdown = caseMap,
            errBreakdown = errMap
        )
    }

    /** 空批兜底：全零、空分布表。 */
    private fun emptyStats(): TilebreakStats = TilebreakStats(
        sampleCount = 0,
        normalCount = 0,
        recoveredCount = 0,
        emptyFallbackCount = 0,
        caseBreakdown = emptyMap(),
        errBreakdown = emptyMap()
    )
}
