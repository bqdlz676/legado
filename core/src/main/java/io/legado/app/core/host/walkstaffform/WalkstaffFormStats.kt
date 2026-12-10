package io.legado.app.core.host.walkstaffform

/**
 * 形制批次汇总：通过/失败计数、承重与摆幅均值极值、弱杖标记，
 * 另统计材质相符件数、短粗件数与长细比、回转半径均值。
 * 空批次返回全零确定对象，不抛异常；均值在通过数为零时回 0，避免除零。
 */
object WalkstaffFormStats {

    // 弱杖阈值（牛）：约合 15 kg 握持余量，低于此值在工艺注记中单列为需复检件。
    // 取 150 N 的依据：普通成人单手握持施力有限，但手杖需承担滑倒瞬间的瞬时冲量，
    // 余量低于 150 N 时磨损一点就可能逼近屈曲临界。
    private const val WEAK_LOAD_THRESHOLD_N = 150.0

    /** 汇总结果：只统计 code = OK 的条目参与数值聚合，错误条目单列计数。 */
    data class WalkstaffFormStatsReport(
        val total: Int,
        val okCount: Int,
        val errorCount: Int,
        val avgSafetyLoadN: Double,
        val maxSafetyLoadN: Double,
        val minSafetyLoadN: Double,
        val avgSwayMmPerN: Double,
        val maxSwayMmPerN: Double,
        val weakCount: Int,
        val matchedMaterialCount: Int,
        val shortColumnCount: Int,
        val avgSlenderness: Double,
        val avgGyrationM: Double,
        val avgOwnWeightN: Double,
        val matchedRate: Double,
        val shortColumnRate: Double
    )

    fun summarize(results: List<WalkstaffFormResult>): WalkstaffFormStatsReport {
        val okList = results.filter { it.code == WalkstaffFormCodes.OK }
        val total = results.size
        val okCount = okList.size
        val errorCount = total - okCount

        // 均值/极值先判空批次与空通过集，避免对空列表取 min/max 抛异常。
        val avgLoad = if (okCount == 0) 0.0 else okList.map { it.safetyLoadN }.average()
        val maxLoad = if (okCount == 0) 0.0 else okList.maxOf { it.safetyLoadN }
        val minLoad = if (okCount == 0) 0.0 else okList.minOf { it.safetyLoadN }
        val avgSway = if (okCount == 0) 0.0 else okList.map { it.swayPerNewtonMm }.average()
        val maxSway = if (okCount == 0) 0.0 else okList.maxOf { it.swayPerNewtonMm }
        // 弱杖计数只看安全承重阈值；摆幅大但承重足的杖不判弱，反之亦然，两条线不混算。
        val weakCount = okList.count { it.safetyLoadN < WEAK_LOAD_THRESHOLD_N }
        // 材质相符件：实测模量落在预设材质离散带内的条目。
        val matchedMaterial = okList.count { it.materialMatched }
        // 短粗件：长细比低于欧拉适用下限，屈曲结论需另按压溃复核。
        val shortColumn = okList.count { it.slendernessRatio < WalkstaffFormLimits.SLENDER_MIN }
        val avgSlenderness = if (okCount == 0) 0.0 else okList.map { it.slendernessRatio }.average()
        val avgGyration = if (okCount == 0) 0.0 else okList.map { it.radiusOfGyrationM }.average()
        val avgOwnWeight = if (okCount == 0) 0.0 else okList.map { it.estimatedOwnWeightN }.average()
        // 比率类指标以通过数为分母；空批次回 0，避免除零。
        val matchedRate = if (okCount == 0) 0.0 else matchedMaterial.toDouble() / okCount
        val shortColumnRate = if (okCount == 0) 0.0 else shortColumn.toDouble() / okCount

        return WalkstaffFormStatsReport(
            total = total,
            okCount = okCount,
            errorCount = errorCount,
            avgSafetyLoadN = avgLoad,
            maxSafetyLoadN = maxLoad,
            minSafetyLoadN = minLoad,
            avgSwayMmPerN = avgSway,
            maxSwayMmPerN = maxSway,
            weakCount = weakCount,
            matchedMaterialCount = matchedMaterial,
            shortColumnCount = shortColumn,
            avgSlenderness = avgSlenderness,
            avgGyrationM = avgGyration,
            avgOwnWeightN = avgOwnWeight,
            matchedRate = matchedRate,
            shortColumnRate = shortColumnRate
        )
    }

    /** 弱杖阈值对外只读暴露，测试与注记可引用同一口径，避免两处各写一个魔数。 */
    fun weakLoadThresholdN(): Double = WEAK_LOAD_THRESHOLD_N
}
