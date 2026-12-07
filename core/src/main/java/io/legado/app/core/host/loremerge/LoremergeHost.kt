package io.legado.app.core.host.loremerge

/**
 * 交叉引用合并宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 按事件归并键分组，组内标题与出处去重后按首次出现顺序保留，两处出处都不丢。
 * - 组内出现两种及以上标题，组标记冲突；存在冲突组时整体落 [LoremergeState.Degraded]。
 * - 编号 / 事件键 / 标题 / 出处空白，判非法，落 [LoremergeState.Failed]。
 */
sealed interface LoremergeState {

    /** 正常出组，无字段冲突。 */
    data class Ready(
        val groups: List<MergedEvent>,
    ) : LoremergeState

    /** 出组，但存在冲突组；[conflicts] 为这类组数。 */
    data class Degraded(
        val groups: List<MergedEvent>,
        val conflicts: Int,
    ) : LoremergeState

    /** 待合并记载为空，链路正常但无对象。 */
    data object Empty : LoremergeState

    /** 入参非法：携带可读原因，等待下一次合并恢复。 */
    data class Failed(
        val reason: String,
    ) : LoremergeState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [LoremergeState] 一一对应。 */
enum class LoremergeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 合并宿主：一次 [merge] 调用迁移一次状态；统计只读累计，不参与合并判定。
 */
class LoremergeHost {

    private var stats: LoremergeStats = LoremergeStats.Empty

    private var state: LoremergeState = LoremergeState.Empty

    /**
     * 合并 [records]。[nowMs] 为入参时刻，透传统计，不读系统钟。非法入参不抛异常，落 Failed。
     */
    fun merge(records: List<MergeRecord>, nowMs: Long): LoremergeState {
        stats = stats.bumpProbe(nowMs)
        val invalid = records.firstOrNull {
            it.id.isBlank() || it.eventKey.isBlank() || it.title.isBlank() || it.source.isBlank()
        }
        if (invalid != null) {
            state = LoremergeState.Failed("record id/eventKey/title/source invalid")
            stats = stats.bumpMiss()
            return state
        }
        if (records.isEmpty()) {
            state = LoremergeState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val grouped = LinkedHashMap<String, MutableList<MergeRecord>>()
        for (record in records) {
            grouped.getOrPut(record.eventKey) { mutableListOf() }.add(record)
        }
        val groups = grouped.map { (eventKey, members) ->
            val titles = members.map { it.title }.distinct()
            val sources = members.map { it.source }.distinct()
            MergedEvent(
                eventKey = eventKey,
                titles = titles,
                sources = sources,
                conflicting = titles.size > 1,
            )
        }
        val conflicts = groups.count { it.conflicting }
        state = if (conflicts == 0) {
            LoremergeState.Ready(groups)
        } else {
            LoremergeState.Degraded(groups, conflicts)
        }
        stats = stats.bumpHit(groups.size)
        if (conflicts > 0) stats = stats.bumpConflict(conflicts)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): LoremergeState = state

    /** 当前宿主显式状态。 */
    fun stage(): LoremergeStage = when (state) {
        is LoremergeState.Ready -> LoremergeStage.Ready
        is LoremergeState.Degraded -> LoremergeStage.Degraded
        is LoremergeState.Empty -> LoremergeStage.Empty
        is LoremergeState.Failed -> LoremergeStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): LoremergeStats = stats
}
