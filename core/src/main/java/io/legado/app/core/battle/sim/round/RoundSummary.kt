package io.legado.app.core.battle.sim.round

/**
 * 一回合汇总结果 sealed 分支：正常汇总 [Summarized] / 输入非法 [Blocked]。
 * 为什么 sealed：出口两类互斥，上层 when 穷尽即可；非法输入走 [Blocked] 留理由，不抛异常。
 */
sealed class RoundReport {

    /**
     * 一条战果路径：不可变纯数据。路径只带折损量，兵力前后值由 force 包结算后传入。
     *
     * @param factionAId 甲方阵营标识；@param factionBId 乙方阵营标识
     * @param factionAName 甲方可读名，仅回源用；@param factionBName 乙方可读名
     * @param lossA 甲方本路径折损；@param lossB 乙方本路径折损
     */
    data class RoundPath(
        val factionAId: String,
        val factionAName: String,
        val lossA: Double,
        val factionBId: String,
        val factionBName: String,
        val lossB: Double,
    )

    /**
     * 阵营汇总条目：fights 为该阵营经手的交手次数，losses 为多路折损累加。
     */
    data class RoundFactionSummary(
        val factionId: String,
        val factionName: String,
        val fights: Int,
        val losses: Double,
    )

    /**
     * 正常汇总：fightCount 为路径总数；factions 为按阵营聚合条目；noteCounts 为留痕计数表；
     * empty 标记空回合（无路径），空态必须显式给出，不能靠空列表让上层猜。
     */
    data class Summarized(
        val round: Int,
        val fightCount: Int,
        val factions: List<RoundFactionSummary>,
        val noteCounts: Map<RoundNote, Int>,
        val notes: List<RoundNote>,
        val empty: Boolean,
        val nowMs: Long,
    ) : RoundReport()

    /** 阻断：回合号越界 / 标识空白 / 折损为负；reason 为中文短句，不抛异常。 */
    data class Blocked(
        val reason: String,
        val notes: List<RoundNote>,
        val nowMs: Long,
    ) : RoundReport()
}
