package io.legado.app.core.battle.sim.round

/**
 * 一回合汇总纯规则集（无副作用：不读时钟、不随机、不碰平台类型）。
 *
 * 为什么集中在此：多路战果合并与按阵营聚合的口径若散落到汇总器里，重复调用容易
 * 出现「交手次数 / 折损求和」不一致；本件只做纯归并，便于单测逐条钉死。
 */
internal object RoundRules {

    /**
     * 把一条战果路径并入阵营汇总表：同阵营交手次数 +1、折损累加；名字取首个非空白登记。
     * 为什么按阵营而非按单体聚合：一回合汇总回答「各方打了几仗、折损多少」，单体明细归回放层。
     */
    fun mergePath(
        acc: MutableMap<String, RoundReport.RoundFactionSummary>,
        path: RoundReport.RoundPath,
    ) {
        fun put(factionId: String, factionName: String, loss: Double) {
            val prev = acc[factionId]
            acc[factionId] = if (prev == null) {
                RoundReport.RoundFactionSummary(
                    factionId = factionId,
                    factionName = factionName,
                    fights = 1,
                    losses = loss,
                )
            } else {
                prev.copy(
                    factionName = prev.factionName.ifBlank { factionName },
                    fights = prev.fights + 1,
                    losses = prev.losses + loss,
                )
            }
        }
        put(path.factionAId, path.factionAName, path.lossA)
        put(path.factionBId, path.factionBName, path.lossB)
    }

    /**
     * 留痕计数：逐条统计每种留痕出现次数。为什么显式计数而不是只给列表——
     * 上层审计需要「哪类规则命中几次」，计数表是汇总层的一等留痕。
     */
    fun tally(notes: List<RoundNote>): Map<RoundNote, Int> =
        notes.groupingBy { it }.eachCount()

    /** 折损合法性：折损不得为负；负折损等于凭空增兵，属录入异常。 */
    fun isValidLoss(loss: Double): Boolean = loss >= 0.0

    /** 回合号合法性：负回合号属快照异常；不钳零兜底，坏数据走阻断分支。 */
    fun isValidRound(round: Int): Boolean = round >= 0
}
