package io.legado.app.core.host.foldsnap

/**
 * 折角拖动吸附 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、吸附快照出，
 * 最近角与翻折阈规则收口在本类；适用条件：不取系统钟、不碰平台类型，全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 四角坐标由页面宽高推得：TL(0,0) TR(w,0) BL(0,h) BR(w,h)。
 * - ② 吸附距离用曼哈顿距离（免开方，保整数）；并列时按 TL→TR→BL→BR 次序取先。
 * - ③ 进度 = 宽高两向百分比取大；宽或高为 0 时该向记 0，不做除零。
 * - ④ 进度达到 60% 阈触发整页翻折。
 * - ⑤ 拖动坐标越出页内夹紧；页面为 0 落 Empty；宽高为负进 Failed。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FoldsnapHost {

    private companion object {
        /** 整页翻折进度阈（判据④）。 */
        const val FLIP_PCT = 60

        /** 幂等哨兵：尚未携入拖动点时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前吸附快照（不可变，外部只读）。 */
    var state: SnapResult = SnapResult(
        dragX = 0,
        dragY = 0,
        corner = SnapCorner.TL,
        snapDist = 0,
        progressPct = 0,
        flip = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FoldsnapStage = FoldsnapStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldsnapMark = FoldsnapMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FoldsnapStats = FoldsnapStats.Empty
        private set

    /** 当前页面宽 px。 */
    private var pageW: Int = 0

    /** 当前页面高 px。 */
    private var pageH: Int = 0

    /** 当前生效拖动点 x px。 */
    private var dragX: Int = 0

    /** 当前生效拖动点 y px。 */
    private var dragY: Int = 0

    /** 是否已携入页面规格（判据⑤ Empty 口径）。 */
    private var pageKnown: Boolean = false

    /** 上一条原始拖动 x；幂等比对用，哨兵 −1。 */
    private var lastRawX: Int = RAW_NONE

    /** 上一条原始拖动 y；幂等比对用，哨兵 −1。 */
    private var lastRawY: Int = RAW_NONE

    /** 是否已携入拖动点；未携入时幂等比对不与 −1 哨兵误撞。 */
    private var dragKnown: Boolean = false

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：业务事件计入事件总数；Reset 是控制事件，只复位快照、不清累计，也不计入 eventTotal（DP1 口径）。 */
    fun dispatch(event: FoldsnapEvent): SnapResult {
        return when (event) {
            is FoldsnapEvent.Reset -> onReset()
            is FoldsnapEvent.SetPage -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onSetPage(event.w, event.h, event.nowMs)
            }
            is FoldsnapEvent.SetDrag -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onSetDrag(event.x, event.y, event.nowMs)
            }
        }
    }

    private fun onSetPage(w: Int, h: Int, nowMs: Long): SnapResult {
        if (stage == FoldsnapStage.Failed) {
            return reject()
        }
        if (w < 0 || h < 0) {
            fail("页面宽高非法：$w × $h")
            return state
        }
        pageKnown = true
        pageW = w
        pageH = h
        stats = stats.copy(lastSeenMs = nowMs)

        if (w == 0 || h == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FoldsnapMark.EMPTY
            refreshStage()
            return publish()
        }

        lastMark = FoldsnapMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDrag(rawX: Int, rawY: Int, nowMs: Long): SnapResult {
        if (stage == FoldsnapStage.Failed) {
            return reject()
        }
        if (!pageKnown) {
            lastMark = FoldsnapMark.EMPTY
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return publish()
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (dragKnown && rawX == lastRawX && rawY == lastRawY) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FoldsnapMark.IDEMPOTENT
            return publish()
        }
        lastRawX = rawX
        lastRawY = rawY
        dragKnown = true

        val clampedX = rawX < 0 || rawX > pageW
        val clampedY = rawY < 0 || rawY > pageH
        val clamped = clampedX || clampedY
        dragX = when {
            rawX < 0 -> 0
            rawX > pageW -> pageW
            else -> rawX
        }
        dragY = when {
            rawY < 0 -> 0
            rawY > pageH -> pageH
            else -> rawY
        }

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) FoldsnapMark.CLAMPED else FoldsnapMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SnapResult {
        pageW = 0
        pageH = 0
        dragX = 0
        dragY = 0
        pageKnown = false
        lastRawX = RAW_NONE
        lastRawY = RAW_NONE
        dragKnown = false
        degraded = false
        stage = FoldsnapStage.Empty
        reason = ""
        lastMark = FoldsnapMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == FoldsnapStage.Failed) {
            return
        }
        stage = when {
            !pageKnown || pageW == 0 || pageH == 0 -> FoldsnapStage.Empty
            degraded -> FoldsnapStage.Degraded
            else -> FoldsnapStage.Ready
        }
    }

    private fun reject(): SnapResult {
        lastMark = FoldsnapMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FoldsnapStage.Failed
        lastMark = FoldsnapMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun absDiff(a: Int, b: Int): Int {
        val d = a - b
        return if (d < 0) -d else d
    }

    private fun nearestCorner(x: Int, y: Int): Pair<SnapCorner, Int> {
        val dTl = absDiff(x, 0) + absDiff(y, 0)
        val dTr = absDiff(x, pageW) + absDiff(y, 0)
        val dBl = absDiff(x, 0) + absDiff(y, pageH)
        val dBr = absDiff(x, pageW) + absDiff(y, pageH)
        var best = SnapCorner.TL
        var bestDist = dTl
        if (dTr < bestDist) {
            best = SnapCorner.TR
            bestDist = dTr
        }
        if (dBl < bestDist) {
            best = SnapCorner.BL
            bestDist = dBl
        }
        if (dBr < bestDist) {
            best = SnapCorner.BR
            bestDist = dBr
        }
        return best to bestDist
    }

    private fun publish(): SnapResult {
        if (!pageKnown || pageW == 0 || pageH == 0) {
            state = SnapResult(
                dragX = dragX,
                dragY = dragY,
                corner = SnapCorner.TL,
                snapDist = 0,
                progressPct = 0,
                flip = false,
            )
            return state
        }
        val (corner, dist) = nearestCorner(dragX, dragY)
        val hp = if (pageW > 0) dragX * 100 / pageW else 0
        val vp = if (pageH > 0) dragY * 100 / pageH else 0
        val progress = if (hp > vp) hp else vp
        val flip = progress >= FLIP_PCT
        state = SnapResult(
            dragX = dragX,
            dragY = dragY,
            corner = corner,
            snapDist = dist,
            progressPct = progress,
            flip = flip,
        )
        return state
    }
}
