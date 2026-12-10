package io.legado.app.core.host.maproute

import io.legado.app.core.host.maproute.MapRouteEvent
import io.legado.app.core.host.maproute.MapRouteMark
import io.legado.app.core.host.maproute.MapRouteStage
import io.legado.app.core.host.maproute.MapRouteStats
import io.legado.app.core.host.maproute.MapRouteStatsRecorder
import io.legado.app.core.host.maproute.RouteState
import io.legado.app.core.host.maproute.Waypoint

/** 缩放级别合法下界。 */
private const val ZOOM_MIN = 0.3f

/** 缩放级别合法上界。 */
private const val ZOOM_MAX = 4.0f

/** 初始缩放级别。 */
private const val DEFAULT_ZOOM = 1.0f

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的路线快照
 * @param mark 判定标记；REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class MapRouteResult(
    val state: RouteState,
    val mark: MapRouteMark,
    val reason: String?,
)

/**
 * 地图路线状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径（对应派单判据）：
 * - 判据①：坐标非归一化（任一分量 <0 或 >1）的点丢弃，计 dropped；
 * - 判据②：少于 2 个有效点视为无法成线，state 为空，计 tooFew；
 * - 判据③：Advance 到末尾不动，计 noop；
 * - 判据④：zoom 钳到 [0.3, 4.0]，计 clamped；
 * - 判据⑤：同 id 重复点保留先到者，计 deduped；
 * - 判据⑥：四态 Ready / Degraded(有 dropped/clamped/deduped) / Empty(无路线) / Failed。
 */
class MapRouteHost {

    /** 当前有效航点（Host 内部可变，对外只出不可变快照）。 */
    private var points: MutableList<Waypoint> = mutableListOf()

    /** 当前航点游标。 */
    private var cursor: Int = 0

    /** 当前缩放级别。 */
    private var zoom: Float = DEFAULT_ZOOM

    /** 降级标记位：任一为真则进 Degraded。 */
    private var hasDropped: Boolean = false
    private var hasDeduped: Boolean = false
    private var hasClamped: Boolean = false

    private val recorder = MapRouteStatsRecorder()

    /**
     * 投递一个路线事件，返回迁移回执。
     * 为什么坐标归一化、id 去重、游标推进与缩放钳制收口在本入口：越界过滤、先到者优先与末尾不动只随本入口推进，
     * 外部不就地改航点列表与游标，保证同一批航点重复迁移四态结论一致，复位只清路线而累计台账不清零。
     */
    fun accept(event: MapRouteEvent): MapRouteResult {
        recorder.recordEvent()
        return when (event) {
            is MapRouteEvent.DataReady -> onDataReady(event.list)
            MapRouteEvent.Advance -> onAdvance()
            is MapRouteEvent.SetZoom -> onSetZoom(event.zoom)
            MapRouteEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): MapRouteStats = recorder.snapshot()

    /** 当前路线只读快照。 */
    fun state(): RouteState = RouteState(points.toList(), cursor, zoom)

    /** 当前宿主显式状态。 */
    fun stage(): MapRouteStage = refreshStage()

    private fun onDataReady(list: List<Waypoint>): MapRouteResult {
        val kept = mutableListOf<Waypoint>()
        var dropped = 0L
        var deduped = 0L
        for (raw in list) {
            // 判据①：分量非有限或越界即丢弃；NaN/无穷比较恒为 false，须先于区间比较拦截。
            if (!raw.x.isFinite() || !raw.y.isFinite() ||
                raw.x < 0f || raw.x > 1f || raw.y < 0f || raw.y > 1f) {
                dropped++
                continue
            }
            // 判据⑤：同 id 保留先到者，后到者去重。
            if (kept.any { it.id == raw.id }) {
                deduped++
                continue
            }
            kept.add(raw)
        }
        if (dropped > 0L) {
            recorder.addDropped(dropped)
            hasDropped = true
        }
        if (deduped > 0L) {
            recorder.addDeduped(deduped)
            hasDeduped = true
        }
        // 判据②：不足两点无法成线，state 置空。
        if (kept.size < 2) {
            recorder.recordTooFew()
            points = mutableListOf()
            cursor = 0
            return MapRouteResult(state(), MapRouteMark.TOO_FEW, "too-few-waypoints")
        }
        points = kept
        cursor = 0
        val mark = when {
            dropped > 0L -> MapRouteMark.DROPPED
            deduped > 0L -> MapRouteMark.DEDUPED
            else -> MapRouteMark.OK
        }
        return MapRouteResult(state(), mark, null)
    }

    private fun onAdvance(): MapRouteResult {
        // 判据③：无路线或已在末尾，游标不动。
        if (points.size < 2 || cursor >= points.size - 1) {
            recorder.recordNoop()
            return MapRouteResult(state(), MapRouteMark.NOOP, "cursor-at-end")
        }
        cursor += 1
        return MapRouteResult(state(), MapRouteMark.OK, null)
    }

    private fun onSetZoom(value: Float): MapRouteResult {
        // 边界兜底：NaN / 无穷大不可比较，拒绝并保留旧缩放。
        if (!value.isFinite()) {
            recorder.recordRejected()
            return MapRouteResult(state(), MapRouteMark.REJECTED, "non-finite-zoom")
        }
        // 判据④：双向钳制，越界计 clamped。
        val clamped = value.coerceIn(ZOOM_MIN, ZOOM_MAX)
        if (clamped != value) {
            recorder.recordClamped()
            hasClamped = true
        }
        zoom = clamped
        return MapRouteResult(state(), MapRouteMark.OK, null)
    }

    private fun onReset(): MapRouteResult {
        points = mutableListOf()
        cursor = 0
        zoom = DEFAULT_ZOOM
        hasDropped = false
        hasDeduped = false
        hasClamped = false
        return MapRouteResult(state(), MapRouteMark.OK, null)
    }

    private fun refreshStage(): MapRouteStage = when {
        points.isEmpty() -> MapRouteStage.Empty
        hasDropped || hasDeduped || hasClamped -> MapRouteStage.Degraded
        else -> MapRouteStage.Ready
    }
}
