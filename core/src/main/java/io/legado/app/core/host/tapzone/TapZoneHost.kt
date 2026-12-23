package io.legado.app.core.host.tapzone

import io.legado.app.core.host.tapzone.TapConfig
import io.legado.app.core.host.tapzone.TapMark
import io.legado.app.core.host.tapzone.TapStage
import io.legado.app.core.host.tapzone.TapZoneEvent
import io.legado.app.core.host.tapzone.TapZoneStats
import io.legado.app.core.host.tapzone.Zone
import io.legado.app.core.host.tapzone.ZoneState

/**
 * 触控分区状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：配置非法（任一比例 ≤0 或 ≥1、左右和 ≥1、上下和 ≥1）回落默认，计 invalid；
 * - 判据②：按比例分区，落点压边界线归 CENTER，计 border；
 * - 判据③：同一 Zone 在 300ms 内二次点击判 DoubleTap 并消费挂起，计 doubled；
 * - 判据④：单次点击挂 pending；[expirePending] 在窗口外标记等待超时；
 * - 判据⑤：CENTER 只作菜单呼出，不参与双击，计 centerTap；
 * - 判据⑥：Ready / Degraded(有 invalid) / Empty(未设尺寸) / Failed。
 *
 * 时间口径：所有毫秒值由事件入参携带，Host 内部不取系统时钟，回放测试可构造任意时刻序列。
 */
class TapZoneHost {

    /** 双击判定窗口（毫秒）。 */
    private val doubleWindowMs: Long = 300L

    /** 当前分区快照（不可变，外部只读）。 */
    var state: ZoneState = ZoneState(
        config = TapConfig.Default,
        lastZone = null,
        pendingMs = null,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TapStage = TapStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TapMark = TapMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TapZoneStats = TapZoneStats.Empty
        private set

    /** 挂起待二次确认的分区；null 表示无挂起。 */
    private var pendingZone: Zone? = null

    /** 挂起点击时刻（事件携带毫秒值）；与 [pendingZone] 成对存在。 */
    private var pendingAtMs: Long? = null

    /** 是否已拿到有效尺寸。 */
    private var sizeSet: Boolean = false

    /** 是否出现过非法配置（Degraded 口径，一旦落定不被常规事件覆盖）。 */
    private var hasInvalid: Boolean = false

    /** 是否存在挂起点击。 */
    val pending: Boolean
        get() = pendingZone != null && pendingAtMs != null

    /** 事件入口。 */
    fun dispatch(event: TapZoneEvent): ZoneState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TapZoneEvent.SetConfig -> onSetConfig(event.cfg)
            is TapZoneEvent.Tap -> onTap(event.x, event.y, event.w, event.h, event.atMs)
            TapZoneEvent.DoubleTap -> onDoubleTap()
            TapZoneEvent.Reset -> onReset()
        }
    }

    /** 判据①：非法配置回落默认并计 invalid；合法配置落位。 */
    private fun onSetConfig(cfg: TapConfig): ZoneState {
        if (!cfg.isValid()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            hasInvalid = true
            state = state.copy(config = TapConfig.Default)
            lastMark = TapMark.INVALID
            lastHint = "invalid-config"
            refreshStage()
            return state
        }
        state = state.copy(config = cfg)
        lastMark = TapMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据②③④⑤：单次点击落区、挂起 / 双击 / 菜单呼出。 */
    private fun onTap(x: Float, y: Float, w: Float, h: Float, atMs: Long): ZoneState {
        if (x.isNaN() || y.isNaN() || w.isNaN() || h.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = TapStage.Failed
            reason = "coordinate is NaN"
            lastMark = TapMark.INVALID
            lastHint = "nan-coordinate"
            return state
        }
        if (w <= 0f || h <= 0f) {
            // 判据⑥：未设尺寸落 Empty，事件拒收。
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            clearPending()
            sizeSet = false
            stage = TapStage.Empty
            lastMark = TapMark.REJECTED
            lastHint = "no-size"
            return state
        }
        sizeSet = true

        val (zone, onBorder) = resolveZone(x, y, w, h, state.config)
        state = state.copy(lastZone = zone)

        if (zone == Zone.CENTER) {
            // 判据⑤：中栏菜单呼出，清挂起，不参与双击；压线仍计 border（判据②）。
            stats = stats.copy(centerTapCount = stats.centerTapCount + 1)
            if (onBorder) stats = stats.copy(borderCount = stats.borderCount + 1)
            clearPending()
            lastMark = if (onBorder) TapMark.BORDER else TapMark.CENTER_TAP
            lastHint = if (onBorder) "border-center" else "center-menu"
            refreshStage()
            return state
        }

        val pending = pendingZone
        val pendingAt = pendingAtMs
        val withinWindow = pending != null && pendingAt != null &&
            atMs - pendingAt in 0L..doubleWindowMs

        if (pending == zone && withinWindow) {
            // 判据③：同区 300ms 内二次点击，判双击并消费挂起。
            stats = stats.copy(doubledCount = stats.doubledCount + 1)
            clearPending()
            lastMark = TapMark.DOUBLED
            lastHint = "double-tap"
            refreshStage()
            return state
        }

        // 判据④：单次点击挂起，等待超时或二次确认。
        pendingZone = zone
        pendingAtMs = atMs
        state = state.copy(pendingMs = atMs)
        if (onBorder) {
            stats = stats.copy(borderCount = stats.borderCount + 1)
            lastMark = TapMark.BORDER
            lastHint = "border-zone"
        } else {
            lastMark = TapMark.PENDING
            lastHint = "pending"
        }
        refreshStage()
        return state
    }

    /** 外部显式双击：消费既有挂起；无挂起则拒收。 */
    private fun onDoubleTap(): ZoneState {
        if (pendingZone == null || pendingAtMs == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = TapMark.REJECTED
            lastHint = "no-pending"
            return state
        }
        stats = stats.copy(doubledCount = stats.doubledCount + 1)
        clearPending()
        lastMark = TapMark.DOUBLED
        lastHint = "external-double-tap"
        refreshStage()
        return state
    }

    /**
     * 判据④：挂起点击超出双击窗口后标记等待超时，清挂起；窗口内调用不动挂起。
     * @param atMs 当前时刻（事件携带毫秒值）。
     */
    fun expirePending(atMs: Long): ZoneState {
        val pendingAt = pendingAtMs
        if (pendingAt == null) {
            lastMark = TapMark.PLAIN
            lastHint = null
            return state
        }
        if (atMs - pendingAt > doubleWindowMs) {
            clearPending()
            lastMark = TapMark.PLAIN
            lastHint = "pending-expired"
        }
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): ZoneState {
        state = ZoneState(TapConfig.Default, lastZone = null, pendingMs = null)
        clearPending()
        sizeSet = false
        hasInvalid = false
        stage = TapStage.Empty
        reason = null
        lastMark = TapMark.PLAIN
        lastHint = null
        return state
    }

    /** 分区判定：边界线归 CENTER；返回 (分区, 是否压线)。 */
    private fun resolveZone(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        cfg: TapConfig,
    ): Pair<Zone, Boolean> {
        val nx = x / w
        val ny = y / h
        val left = cfg.leftRatio
        val right = 1f - cfg.rightRatio
        val top = cfg.topRatio
        val bottom = 1f - cfg.bottomRatio

        val onBorder = nx == left || nx == right || ny == top || ny == bottom
        if (onBorder) return Zone.CENTER to true

        val col = when {
            nx < left -> 0
            nx > right -> 2
            else -> 1
        }
        val row = when {
            ny < top -> 0
            ny > bottom -> 2
            else -> 1
        }
        if (col == 1) return Zone.CENTER to false
        return if (col == 0) {
            when (row) {
                0 -> Zone.LEFT_TOP to false
                1 -> Zone.LEFT_MID to false
                else -> Zone.LEFT_BOTTOM to false
            }
        } else {
            when (row) {
                0 -> Zone.RIGHT_TOP to false
                1 -> Zone.RIGHT_MID to false
                else -> Zone.RIGHT_BOTTOM to false
            }
        }
    }

    private fun clearPending() {
        pendingZone = null
        pendingAtMs = null
        state = state.copy(pendingMs = null)
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == TapStage.Failed) return
        // Degraded 优先于 Empty：出现过非法配置即降级，尺寸缺失只在无降级信号时落 Empty。
        stage = when {
            hasInvalid -> TapStage.Degraded
            !sizeSet -> TapStage.Empty
            else -> TapStage.Ready
        }
    }
}
