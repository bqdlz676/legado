package io.legado.app.ui.map.chronicle

/**
 * 天象 / 谶兆编年查阅器面板目标枚举（纯 JVM，不引 Android / Compose，可直接单测）。
 *
 * 接线口径：两个面板只做参数收集与 core 快照展示，**不替换**既有绘制 / 结算口径——
 * - [CHRONICLE] 对照 [io.legado.app.core.host.chronoscan.ChronoscanHost]：事件按年升序排布、
 *   缺年落末尾、拒收空 id / 空标签、同 id 去重；
 * - [OMEN] 对照 [io.legado.app.core.host.omenread.OmenreadHost]：征兆词命中、类别与可信度分、
 *   重叠命中贪心消解、词表缺失落 Failed。
 */
enum class ChronicleTarget(
    /** Intent extra 取值键；与启动方约定的路由标识。 */
    val key: String,
    /** 面板在入口行里的中文名。 */
    val label: String,
    /** 对应 core Host 类名，供空态 / 日志对账。 */
    val host: String,
) {
    /** 编年事件时间轴（core `ChronoscanHost`）。 */
    CHRONICLE("chronicle", "编年事件", "ChronoscanHost"),

    /** 谶兆异象识别（core `OmenreadHost`）。 */
    OMEN("omen", "谶兆异象", "OmenreadHost");

    companion object {
        /**
         * 入口 key → 面板目标。空白 / 未知 key 返回 null：宿主层据此走异常兜底空态，
         * 不在路由层猜一个默认面板，避免把错误入口静默挂到别的视图上。
         */
        fun fromKey(key: String?): ChronicleTarget? =
            entries.firstOrNull { it.key == key?.trim() }
    }
}
