package io.legado.app.core.battle.sim.round

/**
 * 一回合战果汇总器（纯函数：不读时钟、不随机、不碰平台类型）。
 *
 * 口径：多路战果路径逐条并入按阵营聚合表；交手次数与折损累加；留痕逐条计数；
 * 空路径回合给显式空态；回合号 / 标识 / 折损非法走 [RoundReport.Blocked]，不抛异常。
 */
object RoundAggregator {

    /**
     * 汇总一回合全部战果路径。
     *
     * @param round 当前回合号；≥0
     * @param paths 本回合战果路径；空表给空态，不按「双方无事」猜胜负
     * @param nowMs 时间戳入参：本件不读系统时钟，留痕时刻由上层携带
     */
    fun aggregate(
        round: Int,
        paths: List<RoundReport.RoundPath>,
        nowMs: Long,
    ): RoundReport {
        val notes = mutableListOf<RoundNote>()

        // 闸门一：回合号先校验；负回合号属快照异常，不进路径拆解。
        if (!RoundRules.isValidRound(round)) {
            notes += RoundNote.InvalidRound
            return RoundReport.Blocked("回合号为负（$round），快照数据异常", notes, nowMs)
        }

        // 空回合：无战果路径给明确空态；fightCount 为 0、阵营表为空、留痕记 EmptyRoundState。
        if (paths.isEmpty()) {
            notes += RoundNote.EmptyRoundState
            return RoundReport.Summarized(
                round = round,
                fightCount = 0,
                factions = emptyList(),
                noteCounts = RoundRules.tally(notes),
                notes = notes.toList(),
                empty = true,
                nowMs = nowMs,
            )
        }

        // 闸门二：逐路径字段校验；空白标识 / 负折损命中即阻断，不把坏路径并入汇总表。
        for (path in paths) {
            if (path.factionAId.isBlank() || path.factionBId.isBlank()) {
                notes += RoundNote.BlankFactionId
                return RoundReport.Blocked("路径阵营标识为空白，战果无法归属", notes, nowMs)
            }
            if (!RoundRules.isValidLoss(path.lossA) || !RoundRules.isValidLoss(path.lossB)) {
                notes += RoundNote.NegativeLoss
                return RoundReport.Blocked("路径折损为负（甲 ${path.lossA} / 乙 ${path.lossB}），数据异常", notes, nowMs)
            }
        }

        // 合并：多路路径并入阵营表；多于一路才记 MultiplePathsMerged，单路不凑留痕。
        val acc = mutableMapOf<String, RoundReport.RoundFactionSummary>()
        for (path in paths) RoundRules.mergePath(acc, path)
        notes += RoundNote.FactionAggregated
        if (paths.size > 1) notes += RoundNote.MultiplePathsMerged
        notes += RoundNote.TraceCountRecorded

        val factions = acc.values.sortedBy { it.factionId }
        return RoundReport.Summarized(
            round = round,
            fightCount = paths.size,
            factions = factions,
            noteCounts = RoundRules.tally(notes),
            notes = notes.toList(),
            empty = false,
            nowMs = nowMs,
        )
    }
}
