package io.legado.app.core.host.daylilystem

/**
 * 萱草纹茎段转折状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：段数、段长、各段弯度 ≥0 合法，负值落 Failed；段数为零落 NO_SEGMENT；
 * 总弯量 = 各段弯度之和（Long 累加）；每段偏移 = 段长 × 弯度 / 30（整数商）；
 * 累计偏移逐段累加；总弯量 >24 度或累计偏移 >120 像素判出框，落 Degraded；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class DaylilystemHost {

    /** 当前转折结论（不可变，外部只读）。 */
    var state: StemResolution = StemResolution(
        reason = StemReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        segmentCount = 0,
        segmentLength = 0,
        totalBend = 0L,
        perSegmentOffset = 0,
        maxOffset = 0,
        outOfFrame = false,
        advisedBend = FRAME_BEND_MAX,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StemStage = StemStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StemMark = StemMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DaylilystemStats = DaylilystemStats.Empty
        private set

    private var configured: Boolean = false

    /** 各段累计偏移轨迹：第 0 项为起点 0，供 [offsetAt] 回查。 */
    private var trace: List<Int> = listOf(0)

    /**
     * 事件入口。
     * 每来一条事件先累计 eventTotal 再分派，统计计数与判定路径解耦，复位后累计读数仍可追溯全部过往事件。
     */
    fun dispatch(event: StemEvent): StemResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StemEvent.Inspect -> onInspect(event)
            StemEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StemEvent.Inspect): StemResolution {
        val hasNegativeBend = e.bends.any { it < 0 }
        if (e.segmentCount < 0 || e.segmentLength < 0 || hasNegativeBend) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StemMark.INVALID
            lastHint = "daylilystem-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StemStage.Failed
            return state
        }
        if (e.segmentCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StemMark.NO_SEGMENT
            lastHint = "daylilystem-no-segment"
            reasonCode = 0
            state = StemResolution(
                reason = StemReason.NO_SEGMENT,
                messageKey = "daylilystem-no-segment",
                adviceKey = "daylilystem-advice-add-segment",
                resolved = false,
                segmentCount = 0,
                segmentLength = e.segmentLength,
                totalBend = e.bends.sumOf { it.toLong() },
                perSegmentOffset = 0,
                maxOffset = 0,
                outOfFrame = false,
                advisedBend = FRAME_BEND_MAX,
            )
            configured = true
            stage = StemStage.Empty
            return state
        }
        val totalBend = e.bends.sumOf { it.toLong() }
        val stepOffsets = e.bends.map { bend -> e.segmentLength * bend / OFFSET_DENOMINATOR }
        val cumulative = mutableListOf(0)
        var cursor = 0
        for (step in stepOffsets) {
            cursor += step
            cumulative.add(cursor)
        }
        val maxOffset = cursor
        val perSegmentOffset = stepOffsets.firstOrNull() ?: 0
        val outOfFrame = totalBend > FRAME_BEND_MAX || maxOffset > FRAME_OFFSET_MAX
        trace = cumulative
        if (outOfFrame) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                outFrameCount = stats.outFrameCount + 1,
            )
            lastMark = StemMark.OUT_OF_FRAME
            lastHint = "daylilystem-out-of-frame"
            reasonCode = 0
            state = StemResolution(
                reason = StemReason.OUT_OF_FRAME,
                messageKey = "daylilystem-out-of-frame",
                adviceKey = "daylilystem-advice-flatten-bend",
                resolved = false,
                segmentCount = e.segmentCount,
                segmentLength = e.segmentLength,
                totalBend = totalBend,
                perSegmentOffset = perSegmentOffset,
                maxOffset = maxOffset,
                outOfFrame = true,
                advisedBend = FRAME_BEND_MAX,
            )
            configured = true
            stage = StemStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StemMark.READY
        lastHint = ""
        reasonCode = 0
        state = StemResolution(
            reason = StemReason.READY,
            messageKey = "daylilystem-ready",
            adviceKey = "daylilystem-advice-none",
            resolved = true,
            segmentCount = e.segmentCount,
            segmentLength = e.segmentLength,
            totalBend = totalBend,
            perSegmentOffset = perSegmentOffset,
            maxOffset = maxOffset,
            outOfFrame = false,
            advisedBend = FRAME_BEND_MAX,
        )
        configured = true
        stage = StemStage.Ready
        return state
    }

    private fun onReset(): StemResolution {
        state = StemResolution(
            reason = StemReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            segmentCount = 0,
            segmentLength = 0,
            totalBend = 0L,
            perSegmentOffset = 0,
            maxOffset = 0,
            outOfFrame = false,
            advisedBend = FRAME_BEND_MAX,
        )
        trace = listOf(0)
        configured = false
        stage = StemStage.Empty
        reasonCode = 0
        lastMark = StemMark.READY
        lastHint = ""
        return state
    }

    /** 第 index 段（零起）累计横向偏移；下标为负按零起算，越界取末段轨迹。 */
    fun offsetAt(index: Int): Int {
        if (index < 0) return trace.first()
        return trace.getOrElse(index) { trace.last() }
    }

    companion object {
        /** 总弯量出框上限：超过 24 度即茎形弯折失稳。 */
        const val FRAME_BEND_MAX = 24

        /** 累计偏移出框上限：超过 120 像素即探出压印框。 */
        const val FRAME_OFFSET_MAX = 120

        /** 偏移折算分母：段长 × 弯度 / 30 得每段横向偏移。 */
        const val OFFSET_DENOMINATOR = 30

        const val CODE_INVALID_INPUT = 1
    }
}
