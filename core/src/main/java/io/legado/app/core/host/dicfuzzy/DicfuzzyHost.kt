package io.legado.app.core.host.dicfuzzy

import kotlin.math.min

/**
 * 模糊匹配宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 编辑距离用双向滚动数组的 Levenshtein；距离 ≤ 阈值入选，超阈淘汰并计数。
 * - 排序：距离升序 → 字长升序 → 词频降序 → 词面字典序升序（确定性兜底）。
 * - 空查询或空池落 [DicfuzzyState.Empty]；有入选且同时存在淘汰条目时落 Degraded。
 */
sealed interface DicfuzzyState {

    /** 全部池条目均在阈值内，结果齐备。 */
    data class Ready(
        val matches: List<FuzzyMatch>,
    ) : DicfuzzyState

    /** 有入选结果，但另有 [rejected] 条因超阈被淘汰。 */
    data class Degraded(
        val matches: List<FuzzyMatch>,
        val rejected: Int,
    ) : DicfuzzyState

    /** 空查询、空池或全部超阈；链路正常。 */
    data object Empty : DicfuzzyState

    /** 数据缺失：携带可读原因，等待下一次查询恢复。 */
    data class Failed(
        val reason: String,
    ) : DicfuzzyState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [DicfuzzyState] 一一对应。 */
enum class DicfuzzyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 模糊匹配宿主。
 *
 * @param maxDistance 入选距离上限；构造时夹到 [MIN_DISTANCE]..[MAX_DISTANCE]。
 */
class DicfuzzyHost(maxDistance: Int) {

    private val threshold: Int = maxDistance.coerceIn(MIN_DISTANCE, MAX_DISTANCE)

    private var stats: DicfuzzyStats = DicfuzzyStats.Empty

    private var state: DicfuzzyState = DicfuzzyState.Empty

    /**
     * 在 [pool] 中模糊匹配 [query]；返回迁移后的状态，不入异常路径。
     * 为什么排序键逐级兜底：距离、字长、频次、词面逐级比较，同批重跑顺序稳定；空查询空池落 Empty。
     */
    fun match(query: String, pool: List<FuzzyEntry>): DicfuzzyState {
        stats = stats.bumpQuery()
        val needle = query.trim()
        if (needle.isEmpty() || pool.isEmpty()) {
            state = DicfuzzyState.Empty
            return state
        }
        val kept = mutableListOf<FuzzyMatch>()
        var rejected = 0
        for (entry in pool) {
            if (entry.word.isBlank()) {
                rejected++
                continue
            }
            val distance = levenshtein(needle, entry.word)
            if (distance <= threshold) {
                kept.add(FuzzyMatch(entry.word, distance, entry.frequency))
            } else {
                rejected++
            }
        }
        kept.sortWith(
            compareBy<FuzzyMatch> { it.distance }
                .thenBy { it.word.length }
                .thenByDescending { it.frequency }
                .thenBy { it.word },
        )
        stats = stats.bumpMatched(kept.size).bumpRejected(rejected)
        state = when {
            kept.isEmpty() -> DicfuzzyState.Empty
            rejected > 0 -> DicfuzzyState.Degraded(kept.toList(), rejected)
            else -> DicfuzzyState.Ready(kept.toList())
        }
        return state
    }

    /** 当前状态只读副本；引用透出后内部状态字段不被外部改乱。 */
    fun state(): DicfuzzyState = state

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条密封状态做 when。 */
    fun stage(): DicfuzzyStage = when (state) {
        is DicfuzzyState.Ready -> DicfuzzyStage.Ready
        is DicfuzzyState.Degraded -> DicfuzzyStage.Degraded
        is DicfuzzyState.Empty -> DicfuzzyStage.Empty
        is DicfuzzyState.Failed -> DicfuzzyStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DicfuzzyStats = stats

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { index -> index }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost)
            }
            val swap = prev
            prev = cur
            cur = swap
        }
        return prev[b.length]
    }

    companion object {
        private const val MIN_DISTANCE = 0
        private const val MAX_DISTANCE = 4
    }
}
