package io.legado.app.core.host.wmarkblank

import io.legado.app.core.host.wmarkblank.BlankPresentation
import io.legado.app.core.host.wmarkblank.BlankState
import io.legado.app.core.host.wmarkblank.WmarkblankEvent
import io.legado.app.core.host.wmarkblank.WmarkblankMark
import io.legado.app.core.host.wmarkblank.WmarkblankStage
import io.legado.app.core.host.wmarkblank.WmarkblankStats

/**
 * 空态判定状态机迁移器（纯 JVM 纯数据，可单测；不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 画布过小：canvasW < tileW 或 canvasH < tileH → Empty，文案键 wmark.blank.canvas_too_small。
 * - ② 间距为零：gapX == 0 或 gapY == 0 → Empty，文案键 wmark.blank.gap_zero。
 * - ③ 透明度为零：alpha == 0 → Empty，文案键 wmark.blank.alpha_zero。
 * - ④ 判定优先级：画布过小 → 间距为零 → 透明度为零 → 常规可展示；互不抢态。
 * - ⑤ 宽高 / 尺寸 / 间距为负、alpha 越界 [0, 1000] 进 Failed，不产生非法文案。
 * - ⑥ 四态 Ready / Degraded / Empty（三种空态）/ Failed（reason 空串表正常，无 null 兜底）。
 */
class WmarkblankHost {

    private companion object {

        /** 未设值哨兵：用 -1 占位，避免可空字段兜底。 */
        const val UNKNOWN = -1

        /** 透明度满量程千分比。 */
        const val ALPHA_FULL = 1000
    }

    /** 当前判定快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(
        canvasW = 0,
        canvasH = 0,
        tileW = 0,
        gapX = 0,
        gapY = 0,
        alpha = 0,
        presentation = BlankPresentation("", ""),
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WmarkblankStage = WmarkblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WmarkblankMark = WmarkblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WmarkblankStats = WmarkblankStats.Empty
        private set

    private var lastCanvasW: Int = UNKNOWN; private var lastCanvasH: Int = UNKNOWN
    private var lastTileW: Int = UNKNOWN
    private var lastGapX: Int = UNKNOWN; private var lastGapY: Int = UNKNOWN
    private var lastAlpha: Int = UNKNOWN
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WmarkblankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WmarkblankEvent.Inspect -> onInspect(event)
            is WmarkblankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(event: WmarkblankEvent.Inspect): BlankState {
        if (stage is WmarkblankStage.Failed) {
            return reject()
        }
        if (event.canvasW < 0 || event.canvasH < 0 || event.tileW < 0) {
            fail("画布或水印尺寸为负：w=${event.canvasW} h=${event.canvasH} tile=${event.tileW}")
            return state
        }
        if (event.gapX < 0 || event.gapY < 0) {
            fail("间距为负：gapX=${event.gapX} gapY=${event.gapY}")
            return state
        }
        if (event.alpha < 0 || event.alpha > ALPHA_FULL) {
            fail("透明度越界：alpha=${event.alpha}")
            return state
        }
        val sameAsLast = lastCanvasW == event.canvasW &&
            lastCanvasH == event.canvasH &&
            lastTileW == event.tileW &&
            lastGapX == event.gapX &&
            lastGapY == event.gapY &&
            lastAlpha == event.alpha
        if (sameAsLast) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = WmarkblankMark.IDEMPOTENT
            return publish()
        }
        lastCanvasW = event.canvasW
        lastCanvasH = event.canvasH
        lastTileW = event.tileW
        lastGapX = event.gapX
        lastGapY = event.gapY
        lastAlpha = event.alpha
        lastMs = event.nowMs
        when {
            event.canvasW < event.tileW || event.canvasH < event.tileW -> {
                state = BlankState(
                    canvasW = event.canvasW,
                    canvasH = event.canvasH,
                    tileW = event.tileW,
                    gapX = event.gapX,
                    gapY = event.gapY,
                    alpha = event.alpha,
                    presentation = BlankPresentation(
                        copyKey = "wmark.blank.canvas_too_small",
                        suggestion = "wmark.blank.canvas_too_small.hint",
                    ),
                    lastEventMs = lastMs,
                )
                stage = WmarkblankStage.Empty
                lastMark = WmarkblankMark.TOO_SMALL
                stats = stats.copy(tooSmallCount = stats.tooSmallCount + 1)
            }
            event.gapX == 0 || event.gapY == 0 -> {
                state = BlankState(
                    canvasW = event.canvasW,
                    canvasH = event.canvasH,
                    tileW = event.tileW,
                    gapX = event.gapX,
                    gapY = event.gapY,
                    alpha = event.alpha,
                    presentation = BlankPresentation(
                        copyKey = "wmark.blank.gap_zero",
                        suggestion = "wmark.blank.gap_zero.hint",
                    ),
                    lastEventMs = lastMs,
                )
                stage = WmarkblankStage.Empty
                lastMark = WmarkblankMark.GAP_ZERO
                stats = stats.copy(gapZeroCount = stats.gapZeroCount + 1)
            }
            event.alpha == 0 -> {
                state = BlankState(
                    canvasW = event.canvasW,
                    canvasH = event.canvasH,
                    tileW = event.tileW,
                    gapX = event.gapX,
                    gapY = event.gapY,
                    alpha = event.alpha,
                    presentation = BlankPresentation(
                        copyKey = "wmark.blank.alpha_zero",
                        suggestion = "wmark.blank.alpha_zero.hint",
                    ),
                    lastEventMs = lastMs,
                )
                stage = WmarkblankStage.Empty
                lastMark = WmarkblankMark.ALPHA_ZERO
                stats = stats.copy(alphaZeroCount = stats.alphaZeroCount + 1)
            }
            else -> {
                state = BlankState(
                    canvasW = event.canvasW,
                    canvasH = event.canvasH,
                    tileW = event.tileW,
                    gapX = event.gapX,
                    gapY = event.gapY,
                    alpha = event.alpha,
                    presentation = BlankPresentation("", ""),
                    lastEventMs = lastMs,
                )
                stage = WmarkblankStage.Ready
                lastMark = WmarkblankMark.PLAIN
                stats = stats.copy(readyCount = stats.readyCount + 1)
            }
        }
        return state
    }

    private fun onReset(): BlankState {
        lastCanvasW = UNKNOWN
        lastCanvasH = UNKNOWN
        lastTileW = UNKNOWN
        lastGapX = UNKNOWN
        lastGapY = UNKNOWN
        lastAlpha = UNKNOWN
        lastMs = 0L
        reason = ""
        lastMark = WmarkblankMark.PLAIN
        stage = WmarkblankStage.Empty
        state = BlankState(0, 0, 0, 0, 0, 0, BlankPresentation("", ""), 0L)
        return publish()
    }

    private fun reject(): BlankState {
        lastMark = WmarkblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = WmarkblankStage.Failed
        lastMark = WmarkblankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): BlankState = state
}
