package io.legado.app.core.a2.mansion2

/**
 * 二十八宿画像只读快照：宿数、unknown/dup/drift/invalid 计数、各象宿数与平均宿度。
 *
 * 为什么用不可变快照：宿度与归类回执在星图链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param mansionCount 入账宿数
 * @param unknownCount 未识别宿名条数
 * @param dupCount 重复宿名条数（不含首条）
 * @param driftCount 宿度总和漂移触发次数
 * @param invalidCount 宿度非法被取 0 的条数
 * @param dragonCount 东方苍龙名下宿数
 * @param warriorCount 北方玄武名下宿数
 * @param tigerCount 西方白虎名下宿数
 * @param birdCount 南方朱雀名下宿数
 * @param avgDegree 平均宿度；无入账宿时为 0，不除零
 */
data class MansionStats(
    val mansionCount: Long,
    val unknownCount: Long,
    val dupCount: Long,
    val driftCount: Long,
    val invalidCount: Long,
    val dragonCount: Long,
    val warriorCount: Long,
    val tigerCount: Long,
    val birdCount: Long,
    val avgDegree: Double,
) {

    /** 空基线：计数归零、均值 0，避免下游对 null 快照拆字段。 */
    companion object {
        val Empty: MansionStats = MansionStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：分度回执与归类回执分录入账，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，分度归 [Zone]，四象归类归 [Group]。
 */
class MansionStatsRecorder {

    private var mansionCount = 0L
    private var unknownCount = 0L
    private var dupCount = 0L
    private var driftCount = 0L
    private var invalidCount = 0L
    private var dragonCount = 0L
    private var warriorCount = 0L
    private var tigerCount = 0L
    private var birdCount = 0L
    private var totalDegree = 0.0

    /** 上报一次分度回执：宿数、非法条数、漂移标记与宿度合计入账。 */
    fun recordZones(result: Zone.ZoneResult) {
        mansionCount += result.zones.size
        invalidCount += result.invalidCount
        if (result.drift) driftCount++
        totalDegree += result.zones.sumOf { it.degrees }
    }

    /** 上报一次归类回执：未知、重复条数与各象宿数入账。 */
    fun recordGroup(result: Group.GroupResult) {
        unknownCount += result.unknownCount
        dupCount += result.dupCount
        dragonCount += result.bySymbol[Symbol.AZURE_DRAGON]?.size ?: 0
        warriorCount += result.bySymbol[Symbol.BLACK_WARRIOR]?.size ?: 0
        tigerCount += result.bySymbol[Symbol.WHITE_TIGER]?.size ?: 0
        birdCount += result.bySymbol[Symbol.VERMILION_BIRD]?.size ?: 0
    }

    /** 取当前计数只读快照；平均宿度按入账宿数摊，无宿返 0 不除零。 */
    fun snapshot(): MansionStats {
        val avg = if (mansionCount == 0L) 0.0 else totalDegree / mansionCount
        return MansionStats(
            mansionCount = mansionCount,
            unknownCount = unknownCount,
            dupCount = dupCount,
            driftCount = driftCount,
            invalidCount = invalidCount,
            dragonCount = dragonCount,
            warriorCount = warriorCount,
            tigerCount = tigerCount,
            birdCount = birdCount,
            avgDegree = avg,
        )
    }
}
