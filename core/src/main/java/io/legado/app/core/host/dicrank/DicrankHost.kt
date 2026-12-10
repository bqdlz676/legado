package io.legado.app.core.host.dicrank

import kotlin.math.max
import kotlin.math.min

/**
 * 候选排序宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 打分口径：词性基础分 + 词频档位分 + 本义奖励分。
 * - 词性：名词 40 / 动词 30 / 形容词 20 / 其他 10。
 * - 词频：封顶 100，每满 10 计 1 分（0..10）。
 * - 本义：是本义加 15，否则 0。
 * 排位：总分降序 → 词频降序 → 词面字典序升序；超出返回上限的条目记 dropped。
 */
sealed interface DicrankState {

    /** 全部候选均在结果表内，无截断。 */
    data class Ready(
        val ranked: List<RankedItem>,
    ) : DicrankState

    /** 结果已出，但有 [dropped] 条超出上限被截掉。 */
    data class Degraded(
        val ranked: List<RankedItem>,
        val dropped: Int,
    ) : DicrankState

    /** 提交为空或词面全空；链路正常。 */
    data object Empty : DicrankState

    /** 数据缺失：携带可读原因，等待下一次提交恢复。 */
    data class Failed(
        val reason: String,
    ) : DicrankState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [DicrankState] 一一对应。 */
enum class DicrankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 候选排序宿主；返回条数上限在构造无关的每次调用内夹到 [MIN_LIMIT]..[MAX_LIMIT]。 */
class DicrankHost {

    private var stats: DicrankStats = DicrankStats.Empty

    private var state: DicrankState = DicrankState.Empty

    /**
     * 对 [items] 打分排位，返回前 [limit] 条；返回迁移后的状态，不入异常路径。
     * 为什么排序三键兜底：总分、词频、词面逐级比较，同分批次重跑顺序稳定；limit 在调用内夹界，防越界截断。
     */
    fun rank(items: List<RankItem>, limit: Int): DicrankState {
        val clippedLimit = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
        val valid = items.filter { it.word.trim().isNotEmpty() }
        stats = stats.bumpSubmitted(items.size)
        if (valid.isEmpty()) {
            state = DicrankState.Empty
            return state
        }
        val scored = valid.map { item ->
            RankedItem(
                word = item.word,
                score = scoreOf(item),
                frequency = item.frequency,
            )
        }
        val ordered = scored.sortedWith(
            compareByDescending<RankedItem> { it.score }
                .thenByDescending { it.frequency }
                .thenBy { it.word },
        )
        val ranked = ordered.take(clippedLimit)
        val dropped = items.size - ranked.size
        stats = stats.bumpRanked(ranked.size).bumpDropped(dropped)
        state = when {
            dropped > 0 -> DicrankState.Degraded(ranked.toList(), dropped)
            else -> DicrankState.Ready(ranked.toList())
        }
        return state
    }

    /** 当前状态只读副本；引用透出后内部状态字段不被外部改乱。 */
    fun state(): DicrankState = state

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条密封状态做 when。 */
    fun stage(): DicrankStage = when (state) {
        is DicrankState.Ready -> DicrankStage.Ready
        is DicrankState.Degraded -> DicrankStage.Degraded
        is DicrankState.Empty -> DicrankStage.Empty
        is DicrankState.Failed -> DicrankStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DicrankStats = stats

    private fun scoreOf(item: RankItem): Int {
        val posWeight = when (item.pos) {
            PosTag.Noun -> NOUN_WEIGHT
            PosTag.Verb -> VERB_WEIGHT
            PosTag.Adjective -> ADJ_WEIGHT
            PosTag.Other -> OTHER_WEIGHT
        }
        val freqPoints = min(max(item.frequency, 0), FREQ_CAPACITY) / FREQ_UNIT
        val literalBonus = if (item.isLiteral) LITERAL_BONUS else 0
        return posWeight + freqPoints + literalBonus
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 50
        private const val NOUN_WEIGHT = 40
        private const val VERB_WEIGHT = 30
        private const val ADJ_WEIGHT = 20
        private const val OTHER_WEIGHT = 10
        private const val FREQ_CAPACITY = 100
        private const val FREQ_UNIT = 10
        private const val LITERAL_BONUS = 15
    }
}
