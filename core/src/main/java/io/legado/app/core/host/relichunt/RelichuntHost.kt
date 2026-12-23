package io.legado.app.core.host.relichunt

/**
 * 线索递进查找宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 每条线索的命中数 = 在正文里出现过的不同线索词个数；零命中不进候选。
 * - 排序：命中数降序；相同命中数按首次出现位置升序；再相同按编号字典序。
 * - 线索编号或称谓空白、线索词表为空或含空白词，判非法，落 [RelichuntState.Failed]。
 * - 线索表内重复编号保留首条，重复数记入 [RelichuntState.Degraded.duplicates]。
 */
sealed interface RelichuntState {

    /** 正常出候选，无重复编号、无同数同位并列。 */
    data class Ready(
        val candidates: List<HuntCandidate>,
    ) : RelichuntState

    /** 出候选，但存在重复编号或同数同位并列；[duplicates] 为重复编号条数，[ties] 为并列被兜底条数。 */
    data class Degraded(
        val candidates: List<HuntCandidate>,
        val duplicates: Int,
        val ties: Int,
    ) : RelichuntState

    /** 正文为空、线索表为空，或所有线索均零命中，链路正常但无候选。 */
    data object Empty : RelichuntState

    /** 入参非法：携带可读原因，等待下一次查找恢复。 */
    data class Failed(
        val reason: String,
    ) : RelichuntState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [RelichuntState] 一一对应。 */
enum class RelichuntStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 查找宿主：一次 [hunt] 调用迁移一次状态；统计只读累计，不参与排序判定。
 */
class RelichuntHost {

    private var stats: RelichuntStats = RelichuntStats.Empty

    private var state: RelichuntState = RelichuntState.Empty

    /**
     * 在 [text] 上按 [clues] 递进查找。返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun hunt(text: String, clues: List<ClueSpec>): RelichuntState {
        stats = stats.bumpHunt()
        val invalid = clues.firstOrNull {
            it.id.isBlank() || it.name.isBlank() || it.words.isEmpty() || it.words.any { w -> w.isBlank() }
        }
        if (invalid != null) {
            state = RelichuntState.Failed("clue id/name/words must not be blank")
            stats = stats.bumpMiss()
            return state
        }
        if (text.isEmpty() || clues.isEmpty()) {
            state = RelichuntState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val dedup = dedupe(clues)
        val candidates = dedup.list.mapNotNull { clue -> score(text, clue) }
        if (candidates.isEmpty()) {
            state = RelichuntState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val ranked = candidates.sortedWith(
            compareByDescending<HuntCandidate> { it.hitCount }
                .thenBy { it.firstPosition }
                .thenBy { it.id },
        )
        val ties = countTies(ranked)
        state = if (dedup.duplicates == 0 && ties == 0) {
            RelichuntState.Ready(ranked)
        } else {
            RelichuntState.Degraded(ranked, dedup.duplicates, ties)
        }
        stats = stats.bumpHit(ranked.size)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): RelichuntState = state

    /** 当前宿主显式状态。 */
    fun stage(): RelichuntStage = when (state) {
        is RelichuntState.Ready -> RelichuntStage.Ready
        is RelichuntState.Degraded -> RelichuntStage.Degraded
        is RelichuntState.Empty -> RelichuntStage.Empty
        is RelichuntState.Failed -> RelichuntStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RelichuntStats = stats

    private fun dedupe(clues: List<ClueSpec>): DedupeResult {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<ClueSpec>()
        var duplicates = 0
        for (clue in clues) {
            if (seen.add(clue.id)) {
                kept.add(clue)
            } else {
                duplicates++
            }
        }
        return DedupeResult(kept, duplicates)
    }

    private fun score(text: String, clue: ClueSpec): HuntCandidate? {
        val found = clue.words.distinct().filter { text.indexOf(it) >= 0 }
        if (found.isEmpty()) return null
        val first = found.minOf { text.indexOf(it) }
        return HuntCandidate(clue.id, clue.name, found.size, first)
    }

    private fun countTies(ranked: List<HuntCandidate>): Int {
        var ties = 0
        for (i in 1 until ranked.size) {
            val prev = ranked[i - 1]
            val cur = ranked[i]
            if (prev.hitCount == cur.hitCount && prev.firstPosition == cur.firstPosition) ties++
        }
        return ties
    }

    private data class DedupeResult(
        val list: List<ClueSpec>,
        val duplicates: Int,
    )
}
