package io.legado.app.core.host.tagfold

/**
 * 纸条折角 · 规格迁移器（纯 JVM，可单测；为什么这样做：事件进、整数折角快照出，
 * 折数、折角宽与可见高规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 折角宽 = 条宽 / 折角系数；系数为常量 4。
 * - ② 折数：条宽 ≤ 书架高不折；≤ 两倍书架高折一折；超出折两折。
 * - ③ 折后可见高：不折取条宽；一折条宽 / 2；两折条宽 / 3。
 * - ④ 条宽为负、书架高为 0 或为负进 Failed；条宽为 0 落 Empty；Failed 下动作被拒。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class TagfoldHost {

    private companion object {
        /** 折角宽整除系数（判据①）。 */
        const val CORNER_DIV = 4

        /** 一折后均分的除数。 */
        const val DIV_TWO = 2

        /** 两折后均分的除数。 */
        const val DIV_THREE = 3

        /** 倍乘系数：超出两倍书架高即折两折（判据②）。 */
        const val DOUBLE_TIMES = 2

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前折角快照（不可变，外部只读）。 */
    var state: FoldResult = FoldResult(
        stripWidth = 0,
        shelfHeight = 0,
        cornerW = 0,
        folds = 0,
        doubleFold = false,
        visibleH = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FoldStage = FoldStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldMark = FoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TagfoldStats = TagfoldStats.Empty
        private set

    /** 当前条宽。 */
    private var stripWidth: Int = 0

    /** 当前书架高。 */
    private var shelfHeight: Int = 0

    /** 是否已携入规格（判据④ Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始条宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawWidth: Int = RAW_NONE

    /** 上一条原始书架高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawShelf: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FoldEvent): FoldResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FoldEvent.SetFold -> onSetFold(event.stripWidth, event.shelfHeight, event.nowMs)
            is FoldEvent.Reset -> onReset()
        }
    }

    private fun onSetFold(rawWidth: Int, rawShelf: Int, nowMs: Long): FoldResult {
        if (stage == FoldStage.Failed) {
            return reject()
        }
        if (rawWidth < 0 || rawShelf <= 0) {
            fail("折角参数非法：stripWidth=$rawWidth shelfHeight=$rawShelf")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawWidth == lastRawWidth && rawShelf == lastRawShelf) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FoldMark.IDEMPOTENT
            return publish()
        }
        lastRawWidth = rawWidth
        lastRawShelf = rawShelf
        specKnown = true
        stripWidth = rawWidth
        shelfHeight = rawShelf

        val folds = resolveFolds(rawWidth, rawShelf)
        when (folds) {
            1 -> {
                stats = stats.copy(onceCount = stats.onceCount + 1)
                lastMark = FoldMark.ONCE
            }
            2 -> {
                stats = stats.copy(doubleCount = stats.doubleCount + 1)
                lastMark = FoldMark.DOUBLE
            }
            else -> lastMark = FoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(folds)
        return publish()
    }

    private fun onReset(): FoldResult {
        stripWidth = 0
        shelfHeight = 0
        specKnown = false
        lastRawWidth = RAW_NONE
        lastRawShelf = RAW_NONE
        stage = FoldStage.Empty
        reason = ""
        lastMark = FoldMark.RESET
        return publish()
    }

    /** 折数判定：不折 / 一折 / 两折；书架高已先判非零。 */
    private fun resolveFolds(width: Int, shelf: Int): Int = when {
        width <= shelf -> 0
        width <= shelf * DOUBLE_TIMES -> 1
        else -> 2
    }

    private fun refreshStage(folds: Int) {
        if (stage == FoldStage.Failed) {
            return
        }
        stage = when {
            !specKnown || stripWidth == 0 -> FoldStage.Empty
            folds > 0 -> FoldStage.Degraded
            else -> FoldStage.Ready
        }
    }

    private fun reject(): FoldResult {
        lastMark = FoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FoldStage.Failed
        lastMark = FoldMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): FoldResult {
        val cornerW = stripWidth / CORNER_DIV
        val folds = if (shelfHeight == 0) 0 else resolveFolds(stripWidth, shelfHeight)
        val visibleH = when (folds) {
            1 -> stripWidth / DIV_TWO
            2 -> stripWidth / DIV_THREE
            else -> stripWidth
        }
        state = FoldResult(
            stripWidth = stripWidth,
            shelfHeight = shelfHeight,
            cornerW = cornerW,
            folds = folds,
            doubleFold = folds == 2,
            visibleH = visibleH,
        )
        return state
    }
}
