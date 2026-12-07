package io.legado.app.core.host.heftstonestep

/**
 * 磨石分阶统计快照（只读累计，不参与落阶判定）。
 *
 * 口径：eventTotal = Host 收到的每一条分阶判定；readyCount = 落阶成立次数；
 * invalidCount = 任一非法入参次数；nanCount = 含非数值次数；
 * negativeCount = 负粗糙度次数；rangeInvalidCount = 超量程次数；
 * readyForNextCount = 已达下一阶门槛次数；
 * selectCount / roughCutCount / coarseGrindCount / fineGrindCount / polishCount = 各工序落阶次数。
 */
data class HeftstoneStepStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val invalidCount: Int = 0,
    val nanCount: Int = 0,
    val negativeCount: Int = 0,
    val rangeInvalidCount: Int = 0,
    val readyForNextCount: Int = 0,
    val finalCount: Int = 0,
    val roughCount: Int = 0,
    val selectCount: Int = 0,
    val roughCutCount: Int = 0,
    val coarseGrindCount: Int = 0,
    val fineGrindCount: Int = 0,
    val polishCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点，不改累计口径。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "invalidCount" to invalidCount,
        "nanCount" to nanCount,
        "negativeCount" to negativeCount,
        "rangeInvalidCount" to rangeInvalidCount,
        "readyForNextCount" to readyForNextCount,
        "finalCount" to finalCount,
        "roughCount" to roughCount,
        "selectCount" to selectCount,
        "roughCutCount" to roughCutCount,
        "coarseGrindCount" to coarseGrindCount,
        "fineGrindCount" to fineGrindCount,
        "polishCount" to polishCount,
    )

    /** 成立占比：总条数为零时返回零，避免空批次除零得到 NaN 占比。 */
    fun readyRatio(): Double = if (eventTotal == 0) 0.0 else readyCount.toDouble() / eventTotal

    /** 非法占比：口径与 readyRatio 一致，分母同为总条数，便于同屏对比。 */
    fun invalidRatio(): Double = if (eventTotal == 0) 0.0 else invalidCount.toDouble() / eventTotal

    /** 可晋级占比：已达下一阶门槛的成立条目占总条数，分母为零返回零。 */
    fun readyForNextRatio(): Double =
        if (eventTotal == 0) 0.0 else readyForNextCount.toDouble() / eventTotal

    /** 指定工序落阶占比：传入各工序计数，分母为总条数，便于并排看工序分布。 */
    fun stageRatio(count: Int): Double =
        if (eventTotal == 0) 0.0 else count.toDouble() / eventTotal

    /** 末道完成占比：已到抛光的条目占总条数，分母为零返回零。 */
    fun finalRatio(): Double =
        if (eventTotal == 0) 0.0 else finalCount.toDouble() / eventTotal

    /** 粗加工段占比：前三道条目占总条数，用于判断一批石料是否仍在去料阶段。 */
    fun roughRatio(): Double =
        if (eventTotal == 0) 0.0 else roughCount.toDouble() / eventTotal

    /** 尚未可晋级条数：成立条目减去已达门槛条目，供排工安排下一道工序。 */
    fun notReadyCount(): Int = readyCount - readyForNextCount

    /** 已落档条目合计：五道工序计数相加，应与 readyCount 相等，用于自检分档有无漏计。 */
    fun stagedCount(): Int = selectCount + roughCutCount + coarseGrindCount + fineGrindCount + polishCount

    /** 抛光段占比：末道条目占总条数，与 finalRatio 口径一致，供成品率注记取用。 */
    fun polishRatio(): Double =
        if (eventTotal == 0) 0.0 else polishCount.toDouble() / eventTotal

    /** 按工序累加对应落阶计数；UNKNOWN 不计入任一工序，避免空阶污染分档口径。 */
    fun bumpStage(stage: HeftstoneStage): HeftstoneStepStats = when (stage) {
        HeftstoneStage.SELECT_STONE -> copy(selectCount = selectCount + 1)
        HeftstoneStage.ROUGH_CUT -> copy(roughCutCount = roughCutCount + 1)
        HeftstoneStage.COARSE_GRIND -> copy(coarseGrindCount = coarseGrindCount + 1)
        HeftstoneStage.FINE_GRIND -> copy(fineGrindCount = fineGrindCount + 1)
        HeftstoneStage.POLISH -> copy(polishCount = polishCount + 1)
        HeftstoneStage.UNKNOWN -> this
    }

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HeftstoneStepStats = HeftstoneStepStats()
    }
}
