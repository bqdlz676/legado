package io.legado.app.core.host.battlerank

import kotlin.math.max

/**
 * 战功排序宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 战功分 = 斩获 × W_KILLS + 支援 × W_ASSISTS + 存活 × W_SURVIVED。
 * - 排序：分数降序；同分存活优先；再同斩获优先；最后标识升序。
 * - 空批次落 [BattlerankState.Empty]；标识空 / 重复、计数为负判非法，落 [BattlerankState.Failed]。
 * - 排名行数超过上限的部分记入 [BattlerankState.Degraded.clipped]，名次按全量顺序编号。
 */
sealed interface BattlerankState {

    /** 正常出排名表，未触发截断。 */
    data class Ready(
        val rows: List<RankedRow>,
    ) : BattlerankState

    /** 出表正常，但行数超出上限；[clipped] 为被截掉的行数，[total] 为全量行数。 */
    data class Degraded(
        val rows: List<RankedRow>,
        val clipped: Int,
        val total: Int,
    ) : BattlerankState

    /** 批次为空，链路正常。 */
    data object Empty : BattlerankState

    /** 入参非法：携带可读原因，等待下一次排序恢复。 */
    data class Failed(
        val reason: String,
    ) : BattlerankState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [BattlerankState] 一一对应。 */
enum class BattlerankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 排序宿主：一次 [rank] 调用迁移一次状态；统计只读累计，不参与战功判定。
 */
class BattlerankHost {

    private var stats: BattlerankStats = BattlerankStats.Empty

    private var state: BattlerankState = BattlerankState.Empty

    /**
     * 对 [entries] 排名，调用时刻 [nowMs] 由外部传入。返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun rank(entries: List<RankEntry>, nowMs: Long): BattlerankState {
        stats = stats.bumpProbe(nowMs)
        val invalid = validate(entries)
        if (invalid != null) {
            state = BattlerankState.Failed(invalid)
            stats = stats.bumpMiss()
            return state
        }
        if (entries.isEmpty()) {
            state = BattlerankState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val ordered = entries.sortedWith(
            compareByDescending<RankEntry> { score(it) }
                .thenByDescending { it.survived }
                .thenByDescending { it.kills }
                .thenBy { it.id },
        )
        val rows = ordered.mapIndexed { index, entry ->
            RankedRow(
                id = entry.id,
                score = score(entry),
                kills = entry.kills,
                assists = entry.assists,
                survived = entry.survived,
                rank = index + 1,
            )
        }
        val clipped = max(0, rows.size - MAX_ROWS)
        val kept = if (rows.size > MAX_ROWS) rows.subList(0, MAX_ROWS) else rows
        state = if (clipped > 0) {
            BattlerankState.Degraded(kept.toList(), clipped, rows.size)
        } else {
            BattlerankState.Ready(kept.toList())
        }
        stats = stats.bumpHit(kept.size)
        return state
    }

    /** 当前状态只读副本：外部拿不到可变引用，状态迁移只经 rank 收口一处。 */
    fun state(): BattlerankState = state

    /** 当前宿主显式状态：由内部状态映射出枚举供壳层分流，外部不直接改写状态机。 */
    fun stage(): BattlerankStage = when (state) {
        is BattlerankState.Ready -> BattlerankStage.Ready
        is BattlerankState.Degraded -> BattlerankStage.Degraded
        is BattlerankState.Empty -> BattlerankStage.Empty
        is BattlerankState.Failed -> BattlerankStage.Failed
    }

    /** 当前累计统计只读快照：计数字段不可变，调用方拿到副本不会反向改动宿主累计。 */
    fun stats(): BattlerankStats = stats

    private fun score(entry: RankEntry): Double =
        entry.kills * W_KILLS + entry.assists * W_ASSISTS + entry.survived * W_SURVIVED

    private fun validate(entries: List<RankEntry>): String? {
        val seen = mutableSetOf<String>()
        for (e in entries) {
            if (e.id.isBlank()) return "entry id must not be blank"
            if (!seen.add(e.id)) return "duplicate entry id: ${e.id}"
            if (e.kills < 0) return "entry ${e.id} kills negative: ${e.kills}"
            if (e.assists < 0) return "entry ${e.id} assists negative: ${e.assists}"
            if (e.survived < 0) return "entry ${e.id} survived negative: ${e.survived}"
        }
        return null
    }

    companion object {
        private const val MAX_ROWS = 32
        private const val W_KILLS = 3.0
        private const val W_ASSISTS = 1.0
        private const val W_SURVIVED = 2.0
    }
}
