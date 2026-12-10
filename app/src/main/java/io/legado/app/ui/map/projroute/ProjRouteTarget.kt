package io.legado.app.ui.map.projroute

/**
 * 地图投影 / 巡游路径查看器面板目标枚举（纯 JVM，不引 Android / Compose，可直接单测）。
 *
 * 接线口径：两个面板只做参数收集与 core 快照展示，**不替换**既有地球仪 / 战役结算口径——
 * - [PROJ] 对照 [io.legado.app.core.host.mercproj.MercprojHost]：Web Mercator 正反算，
 *   微度经纬 ↔ 世界像素，越界 / 非法缩放档落 Failed，高纬落 Degraded；
 * - [ROUTE] 对照 [io.legado.app.core.host.maproute.MapRouteHost]：归一化航点成线、
 *   越界坐标丢弃、同 id 去重、游标前进与缩放钳制。
 */
enum class ProjRouteTarget(
    /** Intent extra 取值键；与启动方约定的路由标识。 */
    val key: String,
    /** 面板在入口行里的中文名。 */
    val label: String,
    /** 对应 core Host 类名，供空态 / 日志对账。 */
    val host: String,
) {
    /** 墨卡托投影正反算（core `MercprojHost`）。 */
    PROJ("proj", "投影换算", "MercprojHost"),

    /** 巡游航点路径（core `MapRouteHost`）。 */
    ROUTE("route", "巡游路径", "MapRouteHost");

    companion object {
        /**
         * 入口 key → 面板目标。空白 / 未知 key 返回 null：宿主层据此走异常兜底空态，
         * 不在路由层猜一个默认面板，避免把错误入口静默挂到别的视图上。
         */
        fun fromKey(key: String?): ProjRouteTarget? =
            entries.firstOrNull { it.key == key?.trim() }
    }
}
