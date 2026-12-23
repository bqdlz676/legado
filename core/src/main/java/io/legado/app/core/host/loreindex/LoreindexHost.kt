package io.legado.app.core.host.loreindex

/**
 * 条目索引树宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 卷 → 篇 → 条 三级挂树，同级按首次出现顺序排列，序号从 1 起，总数为同级兄弟数。
 * - 任一级名称空白即在该级补空槽节点，条目不丢；补槽记录计入 [LoreindexState.Degraded.slotted]。
 * - 记录编号空白，判非法，落 [LoreindexState.Failed]。
 * - 存在补槽记录时落 [LoreindexState.Degraded]。
 */
sealed interface LoreindexState {

    /** 正常出树，无缺级补槽。 */
    data class Ready(
        val roots: List<IndexNode>,
    ) : LoreindexState

    /** 出树，但存在缺级补槽记录；[slotted] 为这类记录数。 */
    data class Degraded(
        val roots: List<IndexNode>,
        val slotted: Int,
    ) : LoreindexState

    /** 待挂记录为空，链路正常但无对象。 */
    data object Empty : LoreindexState

    /** 入参非法：携带可读原因，等待下一次挂树恢复。 */
    data class Failed(
        val reason: String,
    ) : LoreindexState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [LoreindexState] 一一对应。 */
enum class LoreindexStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 挂树宿主：一次 [build] 调用迁移一次状态；统计只读累计，不参与挂树判定。
 */
class LoreindexHost {

    private var stats: LoreindexStats = LoreindexStats.Empty

    private var state: LoreindexState = LoreindexState.Empty

    /**
     * 把 [records] 挂成三级树。[nowMs] 为入参时刻，透传统计，不读系统钟。非法入参不抛异常，落 Failed。
     */
    fun build(records: List<IndexRecord>, nowMs: Long): LoreindexState {
        stats = stats.bumpProbe(nowMs)
        val invalid = records.firstOrNull { it.id.isBlank() }
        if (invalid != null) {
            state = LoreindexState.Failed("record id invalid")
            stats = stats.bumpMiss()
            return state
        }
        if (records.isEmpty()) {
            state = LoreindexState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val volumeMap = LinkedHashMap<String, LinkedHashMap<String, LinkedHashSet<String>>>()
        var slotted = 0
        for (record in records) {
            val volume = slot(record.volume)
            val chapter = slot(record.chapter)
            val clause = slot(record.clause)
            if (volume.isEmpty() || chapter.isEmpty() || clause.isEmpty()) slotted += 1
            val chapterMap = volumeMap.getOrPut(volume) { LinkedHashMap() }
            val clauseSet = chapterMap.getOrPut(chapter) { LinkedHashSet() }
            clauseSet += clause
        }
        val roots = buildVolumes(volumeMap)
        state = if (slotted == 0) {
            LoreindexState.Ready(roots)
        } else {
            LoreindexState.Degraded(roots, slotted)
        }
        val nodeCount = countNodes(roots)
        stats = stats.bumpHit(nodeCount)
        if (slotted > 0) stats = stats.bumpSlot(slotted)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): LoreindexState = state

    /** 当前宿主显式状态。 */
    fun stage(): LoreindexStage = when (state) {
        is LoreindexState.Ready -> LoreindexStage.Ready
        is LoreindexState.Degraded -> LoreindexStage.Degraded
        is LoreindexState.Empty -> LoreindexStage.Empty
        is LoreindexState.Failed -> LoreindexStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): LoreindexStats = stats

    private fun buildVolumes(
        volumeMap: LinkedHashMap<String, LinkedHashMap<String, LinkedHashSet<String>>>,
    ): List<IndexNode> {
        val volumes = volumeMap.keys.toList()
        return volumes.mapIndexed { vIndex, volume ->
            val chapterMap = volumeMap.getValue(volume)
            val children = buildChapters(chapterMap)
            IndexNode(volume, vIndex + 1, volumes.size, children)
        }
    }

    private fun buildChapters(
        chapterMap: LinkedHashMap<String, LinkedHashSet<String>>,
    ): List<IndexNode> {
        val chapters = chapterMap.keys.toList()
        return chapters.mapIndexed { cIndex, chapter ->
            val clauses = chapterMap.getValue(chapter).toList()
            val children = clauses.mapIndexed { clauseIndex, clause ->
                IndexNode(clause, clauseIndex + 1, clauses.size, emptyList())
            }
            IndexNode(chapter, cIndex + 1, chapters.size, children)
        }
    }

    private fun countNodes(roots: List<IndexNode>): Int {
        var total = 0
        for (root in roots) {
            total += 1
            for (chapter in root.children) {
                total += 1
                total += chapter.children.size
            }
        }
        return total
    }

    private fun slot(raw: String): String = if (raw.isBlank()) SLOT_LABEL else raw

    companion object {
        /** 空槽标签；与正常名称区分开，便于壳层画占位样式。 */
        const val SLOT_LABEL = ""
    }
}
