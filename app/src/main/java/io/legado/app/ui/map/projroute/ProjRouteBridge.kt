package io.legado.app.ui.map.projroute

import io.legado.app.core.host.maproute.MapRouteEvent
import io.legado.app.core.host.maproute.MapRouteHost
import io.legado.app.core.host.maproute.MapRouteResult
import io.legado.app.core.host.maproute.MapRouteStage
import io.legado.app.core.host.maproute.MapRouteStats
import io.legado.app.core.host.maproute.RouteState
import io.legado.app.core.host.maproute.Waypoint
import io.legado.app.core.host.mercproj.MercprojBackInput
import io.legado.app.core.host.mercproj.MercprojFwdInput
import io.legado.app.core.host.mercproj.MercprojHost
import io.legado.app.core.host.mercproj.MercprojResult
import io.legado.app.core.host.mercproj.MercprojStage
import io.legado.app.core.port.ClockPort

/**
 * 地图投影 / 巡游路径查看桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把面板收集的经纬 / 像素 / 航点翻译成 core [MercprojHost] / [MapRouteHost] 事件；
 * 投影换算、越界拒收、高纬降级、航点丢弃 / 去重 / 游标 / 缩放钳制规则全部收口在 core，
 * 本桥不重复实现第二套状态机。Host 为桥内部私有字段，构造缝可在测试替换；时刻由 [ClockPort]
 * 注入——生产走平台系统时钟，测试可注入固定时钟，Host 自身不读墙钟。
 *
 * 口径边界：本桥只服务「查看 / 对比」面板；壳层既有地球仪渲染 / 战役结算口径保留未动，互不替换。
 */
class ProjRouteBridge(
    private val clock: ClockPort,
    private val projHost: MercprojHost = MercprojHost(),
    private val routeHost: MapRouteHost = MapRouteHost(),
) {

    /** 最近一次路线事件回执（供模型回读拦截原因；未投递过为 null）。 */
    private var lastRoute: MapRouteResult? = null

    /** 正算：微度经纬 + 缩放档 → 世界像素。 */
    fun forward(lonMicro: Long, latMicro: Long, zoom: Int): MercprojResult =
        projHost.forward(
            MercprojFwdInput(
                lonMicro = lonMicro,
                latMicro = latMicro,
                zoom = zoom,
                nowMs = clock.nowMillis(),
            ),
        )

    /** 反算：世界像素 + 缩放档 → 微度经纬。 */
    fun back(x: Long, y: Long, zoom: Int): MercprojResult =
        projHost.back(
            MercprojBackInput(x = x, y = y, zoom = zoom, nowMs = clock.nowMillis()),
        )

    /** 当前投影宿主显式状态枚举。 */
    fun projStage(): MercprojStage = projHost.stage

    /** 批量载入航点；越界坐标 / 重复 id 在 core 内归一。 */
    fun routeLoad(points: List<Waypoint>): MapRouteResult =
        routeHost.accept(MapRouteEvent.DataReady(points)).also { lastRoute = it }

    /** 游标前进到下一航点；已在末尾则 core 不动。 */
    fun routeAdvance(): MapRouteResult =
        routeHost.accept(MapRouteEvent.Advance).also { lastRoute = it }

    /** 设置缩放级别；越界值由 core 钳制。 */
    fun routeSetZoom(zoom: Float): MapRouteResult =
        routeHost.accept(MapRouteEvent.SetZoom(zoom)).also { lastRoute = it }

    /** 复位到空路线快照；累计统计不清零。 */
    fun routeReset(): MapRouteResult =
        routeHost.accept(MapRouteEvent.Reset).also { lastRoute = it }

    /** 当前路线只读快照。 */
    fun routeState(): RouteState = routeHost.state()

    /** 当前路线宿主显式状态枚举。 */
    fun routeStage(): MapRouteStage = routeHost.stage()

    /** 当前路线累计统计只读快照。 */
    fun routeStats(): MapRouteStats = routeHost.stats()

    /** 最近一次路线事件的拦截原因；常规通过为 null。 */
    fun lastRouteReason(): String? = lastRoute?.reason
}
