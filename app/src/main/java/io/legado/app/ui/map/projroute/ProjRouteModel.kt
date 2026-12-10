package io.legado.app.ui.map.projroute

import io.legado.app.core.host.maproute.MapRouteStage
import io.legado.app.core.host.maproute.Waypoint
import io.legado.app.core.host.mercproj.MercprojResult
import io.legado.app.core.host.mercproj.MercprojStage
import io.legado.app.help.SystemClockPort
import kotlin.math.roundToLong

/** 投影面板视图态（不可变，外部只读）。 */
data class ProjView(
    /** 宿主收口态；模型尚未发起换算时为 null。 */
    val stage: MercprojStage?,
    /** Empty / Degraded / Failed 携带的可读原因键；常规态为 null。 */
    val reason: String?,
    /** 对应建议键；常规态为 null。 */
    val suggestion: String?,
    val x: Long,
    val y: Long,
    val lonMicro: Long,
    val latMicro: Long,
)

/** 面板输入的一条巡游航点（文案态；坐标文案尚未归一）。 */
data class RouteInput(
    val id: String,
    val xText: String,
    val yText: String,
)

/** 巡游路径一行展示态。 */
data class RouteRow(
    val id: String,
    val x: Float,
    val y: Float,
)

/** 巡游路径面板视图态（不可变，外部只读）。 */
data class RouteView(
    val stage: MapRouteStage?,
    val reason: String?,
    val rows: List<RouteRow>,
    val cursor: Int,
    val zoom: Float,
    val dropped: Long,
    val deduped: Long,
    val noop: Long,
    val tooFew: Long,
    val clamped: Long,
)

/**
 * 地图投影 / 巡游路径查看器 · 纯 JVM 视图模型。
 *
 * 职责边界：文案归一（十进制度数 → 微度整数、像素 / 缩放档文案解析）在模型层；投影换算、
 * 越界拒收、高纬降级、航点丢弃 / 去重 / 游标 / 缩放钳制规则单一源在 core Host，本类不复制第二份。
 * 非法 / 缺源输入经 core Failed 收口，reason 原样上屏。
 */
class ProjRouteModel(
    private val bridge: ProjRouteBridge = ProjRouteBridge(SystemClockPort),
) {

    /** 正算：十进制度数 → 微度整数，交 core 出世界像素。 */
    fun forward(lonText: String, latText: String, zoomText: String): ProjView {
        val lon = lonText.trim().toDoubleOrNull()
        val lat = latText.trim().toDoubleOrNull()
        val zoom = zoomText.trim().toIntOrNull()
        if (lon == null || lat == null || zoom == null) {
            return ProjView(
                stage = null,
                reason = "经纬度 / 缩放档无法解析：请输入十进制度数与整数缩放档",
                suggestion = null,
                x = 0, y = 0, lonMicro = 0, latMicro = 0,
            )
        }
        val result = bridge.forward(
            lonMicro = (lon * MICRO_PER_DEGREE).roundToLong(),
            latMicro = (lat * MICRO_PER_DEGREE).roundToLong(),
            zoom = zoom,
        )
        return projSnapshot(result)
    }

    /** 反算：世界像素 → 微度经纬，交 core 出经纬度微度。 */
    fun back(xText: String, yText: String, zoomText: String): ProjView {
        val x = xText.trim().toLongOrNull()
        val y = yText.trim().toLongOrNull()
        val zoom = zoomText.trim().toIntOrNull()
        if (x == null || y == null || zoom == null) {
            return ProjView(
                stage = null,
                reason = "像素坐标 / 缩放档无法解析：请输入整数像素与整数缩放档",
                suggestion = null,
                x = 0, y = 0, lonMicro = 0, latMicro = 0,
            )
        }
        return projSnapshot(bridge.back(x, y, zoom))
    }

    private fun projSnapshot(result: MercprojResult): ProjView = when (result) {
        is MercprojResult.Ready -> ProjView(
            stage = bridge.projStage(),
            reason = null,
            suggestion = null,
            x = result.x,
            y = result.y,
            lonMicro = result.lonMicro,
            latMicro = result.latMicro,
        )
        is MercprojResult.Degraded -> ProjView(
            stage = bridge.projStage(),
            reason = result.reasonKey,
            suggestion = result.suggestionKey,
            x = result.x,
            y = result.y,
            lonMicro = result.lonMicro,
            latMicro = result.latMicro,
        )
        is MercprojResult.Empty -> ProjView(
            stage = bridge.projStage(),
            reason = result.reasonKey,
            suggestion = result.suggestionKey,
            x = 0, y = 0, lonMicro = 0, latMicro = 0,
        )
        is MercprojResult.Failed -> ProjView(
            stage = bridge.projStage(),
            reason = result.reasonKey,
            suggestion = result.suggestionKey,
            x = 0, y = 0, lonMicro = 0, latMicro = 0,
        )
    }

    /** 批量载入巡游航点；越界坐标 / 重复 id 由 core 丢弃 / 去重计数。 */
    fun loadRoute(items: List<RouteInput>): RouteView {
        val points = items.map { item ->
            Waypoint(
                id = item.id.trim(),
                x = item.xText.trim().toFloatOrNull() ?: 0f,
                y = item.yText.trim().toFloatOrNull() ?: 0f,
            )
        }
        bridge.routeLoad(points)
        return routeSnapshot()
    }

    /** 游标前进到下一航点；已在末尾 core 不动。 */
    fun advance(): RouteView {
        bridge.routeAdvance()
        return routeSnapshot()
    }

    /** 设置缩放级别；越界值由 core 钳制。 */
    fun setZoom(zoomText: String): RouteView {
        zoomText.trim().toFloatOrNull()?.let { bridge.routeSetZoom(it) }
        return routeSnapshot()
    }

    private fun routeSnapshot(): RouteView {
        val state = bridge.routeState()
        val stats = bridge.routeStats()
        return RouteView(
            stage = bridge.routeStage(),
            reason = bridge.lastRouteReason(),
            rows = state.points.map { RouteRow(it.id, it.x, it.y) },
            cursor = state.cursor,
            zoom = state.zoom,
            dropped = stats.dropped,
            deduped = stats.deduped,
            noop = stats.noop,
            tooFew = stats.tooFew,
            clamped = stats.clamped,
        )
    }

    companion object {
        /** 一度 = 1_000_000 微度（与 core 投影口径一致）。 */
        private const val MICRO_PER_DEGREE = 1_000_000.0

        /** 面板首屏示例航点（仅展示用种子；规则口径仍以 core 为准）。 */
        fun sampleRoute(): List<RouteInput> = listOf(
            RouteInput("起点", "0.20", "0.30"),
            RouteInput("中军", "0.55", "0.50"),
            RouteInput("终点", "0.80", "0.70"),
        )
    }
}
