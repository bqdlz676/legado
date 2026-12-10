package io.legado.app.core.host.frameweight

/**
 * 框线压重迁移器（纯 JVM，可单测；为什么这样做：事件进、整数立体快照出，
 * 压断判定与建议粗收口在本类，接线侧只能发事件不能就地改状态；适用条件：
 * 不依赖系统时钟、不碰平台类型、全整数运算，框线粗为除数先判零）。
 *
 * 口径要点：
 * - ① 立体感 = 压深 × 立体系数 / 框线粗；框线粗为 0 时立体感记 0，不做除法。
 * - ② 框线粗大于边距整除 2 即判定压断，转 Degraded。
 * - ③ 建议框线粗 = 边距整除 2。
 * - ④ 框线粗、压深、边距任一为负进 Failed；尚无线重时落 Empty；Failed 下动作被拒。
 * - ⑤ 连续相同线重幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FrameWeightHost {

    private companion object {
        /** 立体系数：立体感 = 压深 × 该系数 / 框线粗（判据①）。 */
        const val RELIEF_FACTOR = 100

        /** 边距折半除数：压断口径与建议粗均取边距 / 2（判据②③）。 */
        const val DIV_HALF = 2

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前线重快照（不可变，外部只读）。 */
    var state: WeightResult = WeightResult(
        stroke = 0,
        depth = 0,
        margin = 0,
        stereo = 0,
        broken = false,
        suggestedStroke = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FrameWeightStage = FrameWeightStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FrameWeightMark = FrameWeightMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FrameWeightStats = FrameWeightStats.Empty
        private set

    /** 当前框线粗。 */
    private var stroke: Int = 0

    /** 当前压深。 */
    private var depth: Int = 0

    /** 当前边距。 */
    private var margin: Int = 0

    /** 是否已携入线重规格（判据④ Empty 口径）。 */
    private var weightKnown: Boolean = false

    /** 上一条原始框线粗；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawStroke: Int = RAW_NONE

    /** 上一条原始压深；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawDepth: Int = RAW_NONE

    /** 上一条原始边距；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawMargin: Int = RAW_NONE

    /** 事件入口：合法规格事件先计入事件总数，再按封闭集合分发；Reset 不进事件总数。 */
    fun dispatch(event: FrameWeightEvent): WeightResult {
        when (event) {
            is FrameWeightEvent.SetWeight -> stats = stats.copy(eventTotal = stats.eventTotal + 1)
            is FrameWeightEvent.Reset -> Unit
        }
        return when (event) {
            is FrameWeightEvent.SetWeight -> onSetWeight(event.stroke, event.depth, event.margin, event.nowMs)
            is FrameWeightEvent.Reset -> onReset()
        }
    }

    private fun onSetWeight(rawStroke: Int, rawDepth: Int, rawMargin: Int, nowMs: Long): WeightResult {
        if (stage == FrameWeightStage.Failed) {
            return reject()
        }
        if (rawStroke < 0 || rawDepth < 0 || rawMargin < 0) {
            fail("线重参数非法：stroke=$rawStroke depth=$rawDepth margin=$rawMargin")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawStroke == lastRawStroke && rawDepth == lastRawDepth && rawMargin == lastRawMargin) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FrameWeightMark.IDEMPOTENT
            return publish()
        }
        lastRawStroke = rawStroke
        lastRawDepth = rawDepth
        lastRawMargin = rawMargin
        weightKnown = true
        stroke = rawStroke
        depth = rawDepth
        margin = rawMargin

        val halfMargin = rawMargin / DIV_HALF
        val broken = rawStroke > halfMargin
        if (broken) {
            stats = stats.copy(brokenCount = stats.brokenCount + 1)
            lastMark = FrameWeightMark.BROKEN
        } else {
            lastMark = FrameWeightMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(broken)
        return publish()
    }

    private fun onReset(): WeightResult {
        stroke = 0
        depth = 0
        margin = 0
        weightKnown = false
        lastRawStroke = RAW_NONE
        lastRawDepth = RAW_NONE
        lastRawMargin = RAW_NONE
        stage = FrameWeightStage.Empty
        reason = ""
        lastMark = FrameWeightMark.RESET
        return publish()
    }

    private fun refreshStage(broken: Boolean) {
        if (stage == FrameWeightStage.Failed) {
            return
        }
        stage = when {
            !weightKnown -> FrameWeightStage.Empty
            broken -> FrameWeightStage.Degraded
            else -> FrameWeightStage.Ready
        }
    }

    private fun reject(): WeightResult {
        lastMark = FrameWeightMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FrameWeightStage.Failed
        lastMark = FrameWeightMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): WeightResult {
        val stereo = if (stroke == 0) 0 else depth * RELIEF_FACTOR / stroke
        val broken = stroke > margin / DIV_HALF
        val suggestedStroke = margin / DIV_HALF
        state = WeightResult(
            stroke = stroke,
            depth = depth,
            margin = margin,
            stereo = stereo,
            broken = broken,
            suggestedStroke = suggestedStroke,
        )
        return state
    }
}
