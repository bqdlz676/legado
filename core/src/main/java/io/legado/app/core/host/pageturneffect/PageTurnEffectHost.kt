package io.legado.app.core.host.pageturneffect

import io.legado.app.core.host.pageturneffect.PageTurnEffectStats
import io.legado.app.core.host.pageturneffect.PageTurnEvent
import io.legado.app.core.host.pageturneffect.TurnKind
import io.legado.app.core.host.pageturneffect.TurnMark
import io.legado.app.core.host.pageturneffect.TurnStage
import io.legado.app.core.host.pageturneffect.TurnState
import kotlin.math.abs

/**
 * 翻页效果迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ratio 恒钳在 [0,1]，由相对锚点的位移线性映射，随 x 单调不减；越界计 clamped；
 * - 松手速度 ≥ [VELOCITY_THRESHOLD] px/s 且 ratio ≥ [COMPLETE_RATIO] 才走「翻页完成」，
 *   否则回弹；
 * - 回弹 / 完成动画时长按剩余距离线性映射到 [MIN_SETTLE_MS, MAX_SETTLE_MS]，超限钳制；
 * - [TurnKind.CURL] 仅在横屏宽高比 ≥ [LANDSCAPE_ASPECT] 时可用，否则回落 SLIDE 计 degraded；
 * - Ready / Degraded（回落或钳制）/ Empty（未开始）/ Failed（非法入参）显式落态。
 */
class PageTurnEffectHost {

    /** 当前翻页状态（不可变，外部只读）。 */
    var state: TurnState = TurnState(TurnKind.SLIDE, dragging = false, dragRatio = 0f, settleMs = 0L)
        private set

    /** 宿主显式状态。 */
    var stage: TurnStage = TurnStage.Empty
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TurnMark = TurnMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PageTurnEffectStats = PageTurnEffectStats.Empty
        private set

    /** 最近一次滴答携带的毫秒值；Host 不取系统时钟。 */
    var lastTickMs: Long = 0L
        private set

    /**
     * 当前视口宽高比，由壳层在 SetKind 之前注入（纯数据，不持有平台类型）。
     * 默认 1.0（保守按竖屏处理）；≥ [LANDSCAPE_ASPECT] 才允许 CURL。
     */
    var viewAspectRatio: Float = 1.0f

    /** 拖拽锚点 x；null 表示尚未开始拖拽。 */
    private var anchorX: Float? = null

    /** 事件入口：先累计事件总数再分发；坏输入落 Failed 不改已有手势态，手势态只由封闭事件迁移。 */
    fun dispatch(event: PageTurnEvent): TurnState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PageTurnEvent.BeginDrag -> onBeginDrag(event.x)
            is PageTurnEvent.Drag -> onDrag(event.x)
            is PageTurnEvent.EndDrag -> onEndDrag(event.velocityPx)
            is PageTurnEvent.SetKind -> onSetKind(event.kind)
            is PageTurnEvent.Tick -> onTick(event.nowMs)
            is PageTurnEvent.Reset -> onReset()
        }
    }

    private fun onBeginDrag(x: Float): TurnState {
        if (!x.isFinite()) return invalid("BAD_ANCHOR", "begin drag anchor not finite")
        anchorX = x
        state = state.copy(dragging = true, dragRatio = 0f, settleMs = 0L)
        reason = null
        lastMark = TurnMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onDrag(x: Float): TurnState {
        val anchor = anchorX
        if (anchor == null) {
            reject("NO_DRAG", "drag before begin")
            return state
        }
        if (!x.isFinite()) return invalid("BAD_X", "drag x not finite")
        val raw = (x - anchor) / DRAG_SPAN_PX
        val clampedRatio = raw.coerceIn(0f, 1f)
        if (clampedRatio != raw) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = state.copy(dragRatio = clampedRatio)
        lastMark = if (clampedRatio != raw) TurnMark.CLAMPED else TurnMark.PLAIN
        lastHint = null
        reason = null
        refreshStage()
        return state
    }

    private fun onEndDrag(velocityPx: Float): TurnState {
        if (anchorX == null) {
            reject("NO_DRAG", "end drag before begin")
            return state
        }
        if (!velocityPx.isFinite()) return invalid("BAD_VELOCITY", "velocity not finite")
        val velocity = abs(velocityPx)
        val complete = velocity >= VELOCITY_THRESHOLD && state.dragRatio >= COMPLETE_RATIO
        // 剩余距离：完成态离翻满还差 1-ratio；回弹态离归位还差 ratio。
        val remaining = if (complete) 1f - state.dragRatio else state.dragRatio
        val rawMs = MIN_SETTLE_MS + ((MAX_SETTLE_MS - MIN_SETTLE_MS) * remaining).toLong()
        val settle = rawMs.coerceIn(MIN_SETTLE_MS, MAX_SETTLE_MS)
        if (settle != rawMs) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        anchorX = null
        state = state.copy(dragging = false, dragRatio = state.dragRatio, settleMs = settle.toLong())
        lastMark = if (settle != rawMs) TurnMark.CLAMPED else TurnMark.PLAIN
        lastHint = if (complete) "COMPLETED" else "REBOUND"
        reason = null
        refreshStage()
        return state
    }

    private fun onSetKind(kind: TurnKind): TurnState {
        val allowedCurl = viewAspectRatio >= LANDSCAPE_ASPECT
        if (kind == TurnKind.CURL && !allowedCurl) {
            state = state.copy(kind = TurnKind.SLIDE)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = TurnMark.DEGRADED
            lastHint = "CURL_DEGRADED"
            reason = null
            refreshStage()
            return state
        }
        state = state.copy(kind = kind)
        lastMark = TurnMark.PLAIN
        lastHint = null
        reason = null
        refreshStage()
        return state
    }

    private fun onTick(nowMs: Long): TurnState {
        lastTickMs = nowMs
        lastMark = TurnMark.PLAIN
        lastHint = null
        return state
    }

    private fun onReset(): TurnState {
        anchorX = null
        state = TurnState(TurnKind.SLIDE, dragging = false, dragRatio = 0f, settleMs = 0L)
        stage = TurnStage.Empty
        reason = null
        lastMark = TurnMark.PLAIN
        lastHint = null
        return state
    }

    private fun reject(hint: String, why: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = TurnMark.REJECTED
        lastHint = hint
        reason = why
    }

    private fun invalid(hint: String, why: String): TurnState {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        stage = TurnStage.Failed
        lastMark = TurnMark.INVALID
        lastHint = hint
        reason = why
        return state
    }

    private fun refreshStage() {
        if (stage == TurnStage.Failed) return
        stage = when {
            stats.degradedCount > 0 || stats.clampedCount > 0 -> TurnStage.Degraded
            !state.dragging && anchorX == null && state.dragRatio == 0f -> TurnStage.Empty
            else -> TurnStage.Ready
        }
    }

    companion object {
        /** 判定「快速甩动」的速度阈值（px/s）。 */
        const val VELOCITY_THRESHOLD: Float = 1200f

        /** 允许按速度完成翻页的最低进度。 */
        const val COMPLETE_RATIO: Float = 0.5f

        /** 动画时长下限（ms）。 */
        const val MIN_SETTLE_MS: Long = 120L

        /** 动画时长上限（ms）。 */
        const val MAX_SETTLE_MS: Long = 320L

        /** 横屏判定宽高比阈值；CURL 仅在 ≥ 此值时可用。 */
        const val LANDSCAPE_ASPECT: Float = 1.2f

        /** 拖拽位移折算 ratio 的跨度（px）。 */
        const val DRAG_SPAN_PX: Float = 300f
    }
}
