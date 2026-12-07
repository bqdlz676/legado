package io.legado.app.core.host.cpcsection

/**
 * 长征 17 段分段状态机迁移器（纯 JVM，可单测；全程整数，除法前先判零，不取系统钟、不做 IO）。
 *
 * 定位口径：
 * - 序号越界（0..16 之外）、全线长为负、可视长非正、节点数为负记 INVALID，落 Failed；
 * - 节点数为零或全线长为零落 Empty；不做夹紧，入参原值回显在快照里；
 * - 段起点 = 序号 · 总长 / 17，段终点 = (序号+1) · 总长 / 17，整数除法；
 * - 段长大于可视长判跨屏；跨屏分段点按可视长逐段切分，末点不取段尾本身；
 * - 跨屏落 Degraded，单屏落 Ready。
 */
class CpcsectionHost {

    /** 当前定位快照（不可变，外部只读）；初始为全零占位面孔。 */
    var result: SectionResult = emptyResult()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SectionStage = SectionStage.Empty
        private set

    /** Failed 原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SectionMark = SectionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CpcsectionStats = CpcsectionStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CpcsectionEvent): SectionResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CpcsectionEvent.Locate -> onLocate(event.query)
            CpcsectionEvent.Reset -> onReset()
        }
        return result
    }

    private fun onLocate(q: SectionQuery) {
        if (q.segIndex < 0 || q.segIndex >= SEGMENT_COUNT) {
            enterFailed(REASON_INDEX, q.nowMs)
            return
        }
        if (q.totalLength < 0) {
            enterFailed(REASON_LENGTH, q.nowMs)
            return
        }
        if (q.viewLength <= 0) {
            enterFailed(REASON_VIEW, q.nowMs)
            return
        }
        if (q.nodeCount < 0) {
            enterFailed(REASON_NODES, q.nowMs)
            return
        }
        if (q.nodeCount == 0 || q.totalLength == 0) {
            result = SectionResult(
                segIndex = q.segIndex,
                startOffset = 0,
                endOffset = 0,
                sectionLength = 0,
                nodeCount = q.nodeCount,
                crossScreen = false,
                splitPoints = emptyList(),
            )
            stage = SectionStage.Empty
            reason = ""
            lastMark = SectionMark.EMPTY
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return
        }
        val startOffset = q.segIndex * q.totalLength / SEGMENT_COUNT
        val endOffset = (q.segIndex + 1) * q.totalLength / SEGMENT_COUNT
        val sectionLength = endOffset - startOffset
        val crossScreen = sectionLength > q.viewLength
        val splitPoints = mutableListOf<Int>()
        if (crossScreen) {
            var cut = q.viewLength
            while (cut < sectionLength) {
                splitPoints.add(cut)
                cut += q.viewLength
            }
        }
        result = SectionResult(
            segIndex = q.segIndex,
            startOffset = startOffset,
            endOffset = endOffset,
            sectionLength = sectionLength,
            nodeCount = q.nodeCount,
            crossScreen = crossScreen,
            splitPoints = splitPoints,
        )
        stats = stats.copy(
            crossedCount = stats.crossedCount + (if (crossScreen) 1 else 0),
            splitTotal = stats.splitTotal + splitPoints.size,
            nodeTotal = stats.nodeTotal + q.nodeCount,
        )
        reason = ""
        if (crossScreen) {
            stage = SectionStage.Degraded(result)
            lastMark = SectionMark.CROSS
        } else {
            stage = SectionStage.Ready(result)
            lastMark = SectionMark.PLAIN
        }
    }

    private fun enterFailed(reason: String, nowMs: Long) {
        result = emptyResult()
        stage = SectionStage.Failed(reason, nowMs)
        this.reason = reason
        lastMark = SectionMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        result = emptyResult()
        stage = SectionStage.Empty
        reason = ""
        lastMark = SectionMark.PLAIN
    }

    private fun emptyResult(): SectionResult = SectionResult(
        segIndex = 0,
        startOffset = 0,
        endOffset = 0,
        sectionLength = 0,
        nodeCount = 0,
        crossScreen = false,
        splitPoints = emptyList(),
    )

    companion object {
        /** 长征段总数：0..16 共 17 段。 */
        const val SEGMENT_COUNT: Int = 17

        /** 段序号越界原因码。 */
        const val REASON_INDEX: String = "cpcsection-seg-index"

        /** 全线长为负原因码。 */
        const val REASON_LENGTH: String = "cpcsection-length-negative"

        /** 可视长非正原因码。 */
        const val REASON_VIEW: String = "cpcsection-view-nonpositive"

        /** 节点数为负原因码。 */
        const val REASON_NODES: String = "cpcsection-nodes-negative"
    }
}
