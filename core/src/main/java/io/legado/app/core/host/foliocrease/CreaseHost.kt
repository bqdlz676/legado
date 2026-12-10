package io.legado.app.core.host.foliocrease

/**
 * 对开折页 · 折线避让迁移器（纯 JVM，可单测；为什么这样做：事件进、整数避让快照出，
 * 切版心判定、偏移像素与建议移位收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 折线跨进版心判据：bodyL < creaseX < bodyR；落在左右界上不算被切。
 * - ② 被切时偏移像素 = 折线到最近版心边的距离；建议移位落到最近边外侧 1px。
 * - ③ 折线超出全张宽夹紧到右界，记夹紧，转 Degraded。
 * - ④ 全张宽为 0 或版心宽为 0 落 Empty；负坐标 / 左界大于右界 / 右界出全张进 Failed。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class CreaseHost {

    private companion object {
        /** 幂等比对哨兵：尚未携入规格时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前避让快照（不可变，外部只读）。 */
    var state: CreaseResult = CreaseResult(
        sheetW = 0,
        creaseX = 0,
        bodyL = 0,
        bodyR = 0,
        bodyW = 0,
        cutByCrease = false,
        offsetPx = 0,
        suggestedShift = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CreaseStage = CreaseStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CreaseMark = CreaseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CreaseStats = CreaseStats.Empty
        private set

    /** 当前全张宽 px。 */
    private var sheetW: Int = 0

    /** 当前生效折线横坐标（夹紧后）。 */
    private var creaseX: Int = 0

    /** 当前版心左界。 */
    private var bodyL: Int = 0

    /** 当前版心右界。 */
    private var bodyR: Int = 0

    /** 是否已携入规格（判据④ Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始折线横坐标；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawCrease: Int = RAW_NONE

    /** 上一条原始全张宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawSheet: Int = RAW_NONE

    /** 上一条原始左界；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawL: Int = RAW_NONE

    /** 上一条原始右界；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawR: Int = RAW_NONE

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CreaseEvent): CreaseResult {
        if (event !is CreaseEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is CreaseEvent.SetCrease -> onSetCrease(
                event.sheetW,
                event.creaseX,
                event.bodyL,
                event.bodyR,
                event.nowMs,
            )
            is CreaseEvent.Reset -> onReset()
        }
    }

    private fun onSetCrease(
        rawSheet: Int,
        rawCrease: Int,
        rawL: Int,
        rawR: Int,
        nowMs: Long,
    ): CreaseResult {
        if (stage == CreaseStage.Failed) {
            return reject()
        }
        if (rawSheet < 0 || rawCrease < 0 || rawL < 0 || rawR < 0) {
            fail("坐标非法：全张 $rawSheet，折线 $rawCrease，版心 $rawL–$rawR")
            return state
        }
        if (rawL > rawR) {
            fail("版心左界大于右界：$rawL > $rawR")
            return state
        }
        specKnown = true
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawSheet == 0 || rawL == rawR) {
            sheetW = rawSheet
            creaseX = rawCrease
            bodyL = rawL
            bodyR = rawR
            lastRawSheet = rawSheet
            lastRawCrease = rawCrease
            lastRawL = rawL
            lastRawR = rawR
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CreaseMark.EMPTY
            refreshStage()
            return publish()
        }

        if (rawR > rawSheet) {
            fail("版心右界出全张：$rawR > $rawSheet")
            return state
        }

        if (rawSheet == lastRawSheet && rawCrease == lastRawCrease &&
            rawL == lastRawL && rawR == lastRawR
        ) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CreaseMark.IDEMPOTENT
            return publish()
        }
        lastRawSheet = rawSheet
        lastRawCrease = rawCrease
        lastRawL = rawL
        lastRawR = rawR

        val clamped = rawCrease > rawSheet
        val effCrease = if (clamped) rawSheet else rawCrease
        sheetW = rawSheet
        creaseX = effCrease
        bodyL = rawL
        bodyR = rawR

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) CreaseMark.CLAMPED else CreaseMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CreaseResult {
        sheetW = 0
        creaseX = 0
        bodyL = 0
        bodyR = 0
        specKnown = false
        lastRawSheet = RAW_NONE
        lastRawCrease = RAW_NONE
        lastRawL = RAW_NONE
        lastRawR = RAW_NONE
        degraded = false
        stage = CreaseStage.Empty
        reason = ""
        lastMark = CreaseMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == CreaseStage.Failed) {
            return
        }
        stage = when {
            !specKnown || sheetW == 0 || bodyL == bodyR -> CreaseStage.Empty
            degraded -> CreaseStage.Degraded
            else -> CreaseStage.Ready
        }
    }

    private fun reject(): CreaseResult {
        lastMark = CreaseMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = CreaseStage.Failed
        lastMark = CreaseMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CreaseResult {
        val bodyW = bodyR - bodyL
        val cut = bodyL < creaseX && creaseX < bodyR
        val leftGap = creaseX - bodyL
        val rightGap = bodyR - creaseX
        val offset = if (cut) {
            if (leftGap < rightGap) leftGap else rightGap
        } else {
            0
        }
        val shift = if (!cut) {
            0
        } else if (leftGap <= rightGap) {
            bodyL - 1 - creaseX
        } else {
            bodyR + 1 - creaseX
        }
        state = CreaseResult(
            sheetW = sheetW,
            creaseX = creaseX,
            bodyL = bodyL,
            bodyR = bodyR,
            bodyW = bodyW,
            cutByCrease = cut,
            offsetPx = offset,
            suggestedShift = shift,
        )
        return state
    }
}
