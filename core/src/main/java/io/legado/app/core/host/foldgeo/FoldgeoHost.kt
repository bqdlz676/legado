package io.legado.app.core.host.foldgeo

/**
 * 纸张一角翻折 · 几何迁移器（纯 JVM，可单测；为什么这样做：事件进、整数几何快照出，
 * 顶点与可见区规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 页角取左上，折边 s 对应 △(0,0)(s,0)(0,s)；可见区宽高 = 页宽高 − s。
 * - ② 边长超出页面短边夹紧到 min(w,h)，记 clamped，转 Degraded。
 * - ③ 页面宽或高为 0 落 Empty；宽高为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 边长达到遮字阈值且可见区仍非空才判 coversText。
 * - ⑤ 连续相同边长幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FoldgeoHost {

    private companion object {
        /** 遮字阈值 px：折边达到该值视为遮到首行文字（判据④）。 */
        const val TEXT_COVER_MIN = 16

        /** 幂等比对的哨兵：尚未携入边长时用 −1，避免可空字段。 */
        const val RAW_SIDE_NONE = -1
    }

    /** 当前几何快照（不可变，外部只读）。 */
    var state: GeoResult = GeoResult(
        pageW = 0,
        pageH = 0,
        side = 0,
        triangle = GeoTriangle(GeoPoint(0, 0), GeoPoint(0, 0), GeoPoint(0, 0)),
        visibleW = 0,
        visibleH = 0,
        coversText = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FoldgeoStage = FoldgeoStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldgeoMark = FoldgeoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FoldgeoStats = FoldgeoStats.Empty
        private set

    /** 当前页面宽 px。 */
    private var pageW: Int = 0

    /** 当前页面高 px。 */
    private var pageH: Int = 0

    /** 当前生效折边 px（夹紧后）。 */
    private var side: Int = 0

    /** 是否已携入页面规格（判据③ Empty 口径）。 */
    private var pageKnown: Boolean = false

    /** 上一条原始边长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawSide: Int = RAW_SIDE_NONE

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FoldgeoEvent): GeoResult {
        return when (event) {
            is FoldgeoEvent.SetPage -> onSetPage(event.w, event.h, event.nowMs)
            is FoldgeoEvent.SetSide -> onSetSide(event.side, event.nowMs)
            is FoldgeoEvent.Reset -> onReset()
        }
    }

    private fun onSetPage(w: Int, h: Int, nowMs: Long): GeoResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (stage == FoldgeoStage.Failed) {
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
            side = 0
            lastRawSide = RAW_SIDE_NONE
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FoldgeoMark.EMPTY
            refreshStage()
            return publish()
        }

        val maxSide = if (pageH < pageW) pageH else pageW
        val eff = if (side > maxSide) maxSide else side
        side = eff
        lastMark = FoldgeoMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSide(rawSide: Int, nowMs: Long): GeoResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (stage == FoldgeoStage.Failed) {
            return reject()
        }
        if (!pageKnown) {
            return rejectEmpty()
        }
        if (rawSide < 0) {
            fail("折边边长非法：$rawSide")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawSide == lastRawSide) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FoldgeoMark.IDEMPOTENT
            return publish()
        }
        lastRawSide = rawSide

        val maxSide = if (pageH < pageW) pageH else pageW
        val clamped = rawSide > maxSide
        val eff = if (clamped) maxSide else rawSide
        side = eff

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) FoldgeoMark.CLAMPED else FoldgeoMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GeoResult {
        pageW = 0
        pageH = 0
        side = 0
        pageKnown = false
        lastRawSide = RAW_SIDE_NONE
        degraded = false
        stage = FoldgeoStage.Empty
        reason = ""
        lastMark = FoldgeoMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == FoldgeoStage.Failed) {
            return
        }
        stage = when {
            !pageKnown || pageW == 0 || pageH == 0 -> FoldgeoStage.Empty
            degraded -> FoldgeoStage.Degraded
            else -> FoldgeoStage.Ready
        }
    }

    private fun reject(): GeoResult {
        lastMark = FoldgeoMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun rejectEmpty(): GeoResult {
        lastMark = FoldgeoMark.EMPTY
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FoldgeoStage.Failed
        lastMark = FoldgeoMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): GeoResult {
        val visibleW = pageW - side
        val visibleH = pageH - side
        val triangle = GeoTriangle(
            a = GeoPoint(0, 0),
            b = GeoPoint(side, 0),
            c = GeoPoint(0, side),
        )
        val coversText = side >= TEXT_COVER_MIN && visibleW > 0 && visibleH > 0
        state = GeoResult(
            pageW = pageW,
            pageH = pageH,
            side = side,
            triangle = triangle,
            visibleW = visibleW,
            visibleH = visibleH,
            coversText = coversText,
        )
        return state
    }
}
