package io.legado.app.core.host.detailfeed

/**
 * 条目流装配迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 权重双向钳到 [0, 1000]，越界计 clamped。
 * - ② 排序后序号 rank 从 1 开始回填。
 * - ③ 标识或标题空白的条目拒入丢弃，不计入装配。
 * - ④ totalWeight 为被接受条目权重之和。
 * - ⑤ 同权重条目按入流先后稳定排序，不发生随机乱序。
 * - ⑥ 四态 Ready / Degraded(钳制痕迹) / Empty(空流) / Failed。
 *
 * Host 不持有可变 UI 类型；排序为纯整数与字符串比较，不依赖随机源。
 */
class DetailfeedHost {

    private companion object {
        /** 权重下限（判据①）。 */
        const val WEIGHT_MIN = 0

        /** 权重上限（判据①）。 */
        const val WEIGHT_MAX = 1000
    }

    /** 当前条目流快照（不可变，外部只读）。 */
    var state: FeedSnapshot = FeedSnapshot(
        items = emptyList(),
        accepted = 0,
        dropped = 0,
        totalWeight = 0,
    )
        private set

    /** 宿主显式四态。 */
    var stage: DetailfeedStage = DetailfeedStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DetailfeedMark = DetailfeedMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DetailfeedStats = DetailfeedStats.Empty
        private set

    /** 被接受条目（保持入流顺序，装配时再排序）。 */
    private val accepted: MutableList<FeedEntry> = mutableListOf()

    /** 入流序号，用于同权重稳定排序（判据⑤）。 */
    private var order: Int = 0

    /** 降级置位：出现过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：钳制、拒入、稳定排序与序号回填只此一处改内部流，
     * 外部不就地增删条目，保证 Ready/Degraded/Empty/Failed 四态迁移与排序口径一致。
     */
    fun dispatch(event: DetailfeedEvent): FeedSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DetailfeedEvent.AddEntry -> onAddEntry(event.id, event.kind, event.weight, event.title)
            is DetailfeedEvent.ReplaceAll -> onReplaceAll(event.entries)
            is DetailfeedEvent.Reset -> onReset()
        }
    }

    private fun onAddEntry(id: String, kind: FeedKind, weight: Int, title: String): FeedSnapshot {
        if (stage is DetailfeedStage.Failed) {
            return reject()
        }
        val clampedWeight = clampWeight(weight)
        val clamped = clampedWeight != weight
        if (id.isBlank() || title.isBlank()) {
            dropOne()
            return publish()
        }
        accepted.add(FeedEntry(id = id, kind = kind, weight = clampedWeight, title = title))
        order += 1
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = DetailfeedMark.CLAMPED
        } else {
            lastMark = DetailfeedMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReplaceAll(entries: List<FeedEntry>): FeedSnapshot {
        if (stage is DetailfeedStage.Failed) {
            return reject()
        }
        accepted.clear()
        order = 0
        degraded = false
        var droppedNow = 0
        for (raw in entries) {
            val clampedWeight = clampWeight(raw.weight)
            if (raw.id.isBlank() || raw.title.isBlank()) {
                droppedNow += 1
                continue
            }
            if (clampedWeight != raw.weight) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
            }
            accepted.add(raw.copy(weight = clampedWeight))
            order += 1
        }
        if (droppedNow > 0) {
            stats = stats.copy(droppedCount = stats.droppedCount + droppedNow)
        }
        lastMark = DetailfeedMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FeedSnapshot {
        accepted.clear()
        order = 0
        degraded = false
        stage = DetailfeedStage.Empty
        lastMark = DetailfeedMark.PLAIN
        return publish()
    }

    /** 权重双向钳制到 [0, 1000]（判据①）。 */
    private fun clampWeight(weight: Int): Int = weight.coerceIn(WEIGHT_MIN, WEIGHT_MAX)

    private fun dropOne() {
        lastMark = DetailfeedMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            droppedCount = stats.droppedCount + 1,
        )
        refreshStage()
    }

    private fun refreshStage() {
        stage = when {
            accepted.isEmpty() -> DetailfeedStage.Empty
            degraded -> DetailfeedStage.Degraded
            else -> DetailfeedStage.Ready
        }
    }

    private fun reject(): FeedSnapshot {
        lastMark = DetailfeedMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 装配：权重降序，同权重按入流先后稳定排序，rank 从 1 回填（判据②⑤）。 */
    private fun assemble(): List<AssembledItem> {
        val ranked = accepted.mapIndexed { index, entry -> entry to index }
        val sorted = ranked.sortedWith(
            compareByDescending<Pair<FeedEntry, Int>> { it.first.weight }
                .thenBy { it.second },
        )
        return sorted.mapIndexed { index, pair -> AssembledItem(rank = index + 1, entry = pair.first) }
    }

    private fun publish(): FeedSnapshot {
        val items = assemble()
        val totalWeight = accepted.sumOf { it.weight }
        state = FeedSnapshot(
            items = items,
            accepted = accepted.size,
            dropped = stats.droppedCount,
            totalWeight = totalWeight,
        )
        stats = stats.copy(assembledCount = accepted.size)
        return state
    }
}
