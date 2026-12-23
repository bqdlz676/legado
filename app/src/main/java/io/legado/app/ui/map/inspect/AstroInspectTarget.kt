package io.legado.app.ui.map.inspect

/**
 * 星图天象与战役域「查看 / 对比」面板目标枚举（纯 JVM，不引 Android / Compose，可直接单测）。
 *
 * 接线口径：三个面板只做参数收集与 core 快照展示，**不替换**既有绘制 / 结算口径——
 * - [MARK] 对照 [io.legado.app.core.host.astromark.AstromarkHost]：星等 → 半径档 / 透明度档 / 可见性；
 *   与壳层 `SkyParams.starDiameterPx`（锚点分段插值、直径 px、动态 blend 阈值）口径不同。
 * - [LOSS] 对照 [io.legado.app.core.host.battleloss.BattlelossHost]：兰彻斯特平方律，胜方开方余量、败方归零；
 *   与壳层 `CombatResolver`（损耗池按占比分摊、双方都损）口径不同。
 * - [RANK] 对照 [io.legado.app.core.host.battlerank.BattlerankHost]：加权战功排序、同分破平、上限 32 行。
 */
enum class AstroInspectTarget(
    /** Intent extra 取值键；与启动方约定的路由标识。 */
    val key: String,
    /** 面板在入口行里的中文名。 */
    val label: String,
    /** 对应 core Host 类名，供空态 / 日志对账。 */
    val host: String,
) {
    /** 星等外观对照表（core `AstromarkHost`）。 */
    MARK("mark", "星等外观对照", "AstromarkHost"),

    /** 战损推演器（core `BattlelossHost`）。 */
    LOSS("loss", "战损推演", "BattlelossHost"),

    /** 战功榜（core `BattlerankHost`）。 */
    RANK("rank", "战功榜", "BattlerankHost");

    companion object {
        /**
         * 入口 key → 面板目标。空白 / 未知 key 返回 null：宿主层据此走异常兜底空态，
         * 不在路由层猜一个默认面板，避免把错误入口静默挂到别的视图上。
         */
        fun fromKey(key: String?): AstroInspectTarget? =
            entries.firstOrNull { it.key == key?.trim() }
    }
}
