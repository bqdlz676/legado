package io.legado.app.core.host.ribbonmark

import kotlin.math.min

/**
 * 书签丝带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，丝带矩形与折角三角
 * 公式及钳位回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pageH <= 0 判非法输入，进 Failed。
 * - ② posY 钳到 [0, pageH]，越界计 clamped。
 * - ③ 丝带高 h = min(ribbonLen, pageH - posY)，底端被页底截断。
 * - ④ 折角三角由矩形与折角边 leg = min(fold, h) 推出三顶点。
 * - ⑤ 归一后规格完全相同则幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / invalid）/ Empty（未到达书签）/ Failed。
 */
class RibbonmarkHost {

    private companion object {
        /** 丝带宽下限（px，判据②配套）。 */
        const val W_MIN = 1

        /** 丝带宽上限（px）。 */
        const val W_MAX = 48

        /** 下垂长度下限（px）。 */
        const val LEN_MIN = 1

        /** 下垂长度上限（px）。 */
        const val LEN_MAX = 320

        /** 折角边下限（px）。 */
        const val FOLD_MIN = 1

        /** 折角边上限（px）。 */
        const val FOLD_MAX = 32

        /** 默认丝带宽（px，未 Tune 时兜底）。 */
        const val DEFAULT_W = 12

        /** 默认下垂长度（px）。 */
        const val DEFAULT_LEN = 64

        /** 默认折角边（px）。 */
        const val DEFAULT_FOLD = 16
    }

    /** 当前丝带几何快照（不可变，外部只读）。 */
    var state: RibbonmarkState = RibbonmarkState(
        spec = RibbonmarkSpec(posY = 0, pageH = 0, ribbonW = 0, ribbonLen = 0, fold = 0),
        rect = RibbonRect(x = 0, y = 0, w = 0, h = 0),
        triangle = RibbonTriangle(IntPoint(0, 0), IntPoint(0, 0), IntPoint(0, 0)),
        clamped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonmarkStage = RibbonmarkStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonmarkMark = RibbonmarkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonmarkStats = RibbonmarkStats.Empty
        private set

    /** 是否已到达书签；未到达落 Empty（判据⑥）。 */
    private var arrived: Boolean = false

    /** 当前归一后的书签纵向位置。 */
    private var posY: Int = 0

    /** 当前页高。 */
    private var pageH: Int = 0

    /** 当前丝带宽。 */
    private var ribbonW: Int = DEFAULT_W

    /** 当前下垂长度。 */
    private var ribbonLen: Int = DEFAULT_LEN

    /** 当前折角边。 */
    private var fold: Int = DEFAULT_FOLD

    /** 降级置位：发生过 clamped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonmarkEvent): RibbonmarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonmarkEvent.Arrive -> onArrive(event.posY, event.pageH, event.nowMs)
            is RibbonmarkEvent.Tune -> onTune(event.ribbonW, event.ribbonLen, event.fold, event.nowMs)
            RibbonmarkEvent.Reset -> onReset()
        }
    }

    private fun onArrive(posIn: Int, pageIn: Int, nowMs: Long): RibbonmarkState {
        if (stage == RibbonmarkStage.Failed) {
            return reject()
        }
        if (pageIn <= 0) {
            fail("页高必须为正：$pageIn")
            return state
        }

        val posClamped = posIn < 0 || posIn > pageIn
        val pos = posIn.coerceIn(0, pageIn)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (arrived && pos == posY && pageIn == pageH && ribbonW == this.ribbonW &&
            ribbonLen == this.ribbonLen && fold == this.fold
        ) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonmarkMark.IDEMPOTENT
            return publish()
        }

        posY = pos
        pageH = pageIn
        arrived = true
        recompute()
        if (posClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (posClamped) RibbonmarkMark.CLAMPED else RibbonmarkMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onTune(wIn: Int, lenIn: Int, foldIn: Int, nowMs: Long): RibbonmarkState {
        if (stage == RibbonmarkStage.Failed) {
            return reject()
        }
        if (!arrived) {
            return reject()
        }

        val invalid = wIn <= 0 || lenIn <= 0 || foldIn <= 0
        val upperClamped = wIn > W_MAX || lenIn > LEN_MAX || foldIn > FOLD_MAX
        val w = wIn.coerceIn(W_MIN, W_MAX)
        val len = lenIn.coerceIn(LEN_MIN, LEN_MAX)
        val f = foldIn.coerceIn(FOLD_MIN, FOLD_MAX)
        // 判据⑤：归一后规格完全相同才幂等；非法回落不算幂等。
        if (!invalid && !upperClamped && w == ribbonW && len == ribbonLen && f == fold) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonmarkMark.IDEMPOTENT
            return publish()
        }

        ribbonW = w
        ribbonLen = len
        fold = f
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> RibbonmarkMark.INVALID
            upperClamped -> RibbonmarkMark.CLAMPED
            else -> RibbonmarkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    /** 矩形高取下垂长与页底余量的较小者；折角三角三顶点自矩形底边推出（判据③④）。 */
    private fun recompute() {
        val h = min(ribbonLen, pageH - posY)
        val rect = RibbonRect(x = 0, y = posY, w = ribbonW, h = h)
        val leg = min(fold, h)
        val triangle = RibbonTriangle(
            a = IntPoint(x = 0, y = posY + h - leg),
            b = IntPoint(x = ribbonW, y = posY + h - leg),
            c = IntPoint(x = ribbonW, y = posY + h),
        )
        state = state.copy(rect = rect, triangle = triangle)
    }

    private fun onReset(): RibbonmarkState {
        arrived = false
        posY = 0
        pageH = 0
        ribbonW = DEFAULT_W
        ribbonLen = DEFAULT_LEN
        fold = DEFAULT_FOLD
        degraded = false
        stage = RibbonmarkStage.Empty
        reason = ""
        lastMark = RibbonmarkMark.PLAIN
        state = state.copy(
            rect = RibbonRect(x = 0, y = 0, w = 0, h = 0),
            triangle = RibbonTriangle(IntPoint(0, 0), IntPoint(0, 0), IntPoint(0, 0)),
        )
        return publish()
    }

    private fun refreshStage() {
        if (stage == RibbonmarkStage.Failed) {
            return
        }
        stage = when {
            !arrived -> RibbonmarkStage.Empty
            degraded -> RibbonmarkStage.Degraded
            else -> RibbonmarkStage.Ready
        }
    }

    private fun reject(): RibbonmarkState {
        lastMark = RibbonmarkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonmarkStage.Failed
        lastMark = RibbonmarkMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): RibbonmarkState {
        state = RibbonmarkState(
            spec = RibbonmarkSpec(
                posY = posY,
                pageH = pageH,
                ribbonW = ribbonW,
                ribbonLen = ribbonLen,
                fold = fold,
            ),
            rect = state.rect,
            triangle = state.triangle,
            clamped = degraded,
        )
        return state
    }
}
