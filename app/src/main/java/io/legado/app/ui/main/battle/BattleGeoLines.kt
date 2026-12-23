package io.legado.app.ui.main.battle

import io.legado.app.ui.main.BattleGeoBridge
import io.legado.app.ui.map.crossing.model.VictoryType

/**
 * 地理裁决四路结论 → 只读文案的共享折视（ui/main/battle 内部复用）。
 *
 * 口径：逐态接战核心封闭结论（可通行 / 受阻 / 不足；推进 / 宿营 / 阻断 / 不足；
 * 充足 / 临界 / 断粮 / 断线 / 不足；通视 / 遮蔽 / 不足），不把数据不足态解释为
 * 「顺利行军」或「粮道通畅」；缺字段落占位串，不外抛异常。
 */

/** 行军路线结论摘要：推进里程 / 余粮天数 / 宿营 / 受阻 / 数据不足。 */
fun routeSummary(route: BattleGeoBridge.RouteVerdict): String = when (route) {
    is BattleGeoBridge.RouteVerdict.Marched -> {
        val arrival = route.arrivalLabel?.let { "（$it）" } ?: ""
        "推进 ${fmt1(route.traveledKm)} km · 余粮 ${fmt1(route.remainingDays)} 日$arrival"
    }
    is BattleGeoBridge.RouteVerdict.Encamped -> "宿营 ${route.campLabel}：${route.reason}"
    is BattleGeoBridge.RouteVerdict.Blocked -> "受阻：${route.reason}"
    is BattleGeoBridge.RouteVerdict.Unknown -> "数据不足：${route.reason}"
}

/** 天候 / 路况结论行：天气 · 路况 · 速度系数；受阻 / 不足逐态留痕。 */
fun roadwayLine(roadway: BattleGeoBridge.RoadwayVerdict): String = when (roadway) {
    is BattleGeoBridge.RoadwayVerdict.Passable ->
        "路况　${roadway.weatherLabel}·${roadway.roadwayLabel}　系数 ${fmt2(roadway.coefficient)}"
    is BattleGeoBridge.RoadwayVerdict.Impassable -> "路况　受阻：${roadway.reason}"
    is BattleGeoBridge.RoadwayVerdict.Unknown -> "路况　不足：${roadway.reason}"
}

/** 补给线结论行：充足 / 临界 / 断粮 / 断线 / 不足，附余粮天数与盈缺。 */
fun supplyLine(supply: BattleGeoBridge.SupplyVerdict): String = when (supply) {
    is BattleGeoBridge.SupplyVerdict.Sufficient ->
        "补给　充足：余粮 ${fmt1(supply.remainingDays)} 日 · 日盈 ${fmt2(supply.dailySurplus)}　${supply.reason}"
    is BattleGeoBridge.SupplyVerdict.Tight ->
        "补给　临界：余粮 ${fmt1(supply.remainingDays)} 日 · 日缺 ${fmt2(supply.dailyDeficit)}　${supply.reason}"
    is BattleGeoBridge.SupplyVerdict.Starving -> "补给　断粮：${supply.reason}"
    is BattleGeoBridge.SupplyVerdict.Cut -> "补给　断线：${supply.reason}"
    is BattleGeoBridge.SupplyVerdict.Unknown -> "补给　不足：${supply.reason}"
}

/** 地形遮蔽结论行：通视 / 遮蔽（高差）/ 不足。 */
fun terrainLine(terrain: BattleGeoBridge.TerrainVerdict): String = when (terrain) {
    BattleGeoBridge.TerrainVerdict.Clear -> "地形　通视"
    is BattleGeoBridge.TerrainVerdict.Occluded ->
        "地形　遮蔽：${terrain.typeLabel}　高差 ${fmt1(terrain.heightDiffM)} 米　${terrain.reason}"
    is BattleGeoBridge.TerrainVerdict.Unknown -> "地形　不足：${terrain.reason}"
}

/** 胜利条件类型中文标注；未知类型回退原始枚举名。 */
fun victoryLabel(type: VictoryType): String = when (type) {
    VictoryType.ANNIHILATE -> "歼灭"
    VictoryType.CAPTURE -> "夺城"
    VictoryType.DEFEND -> "守备"
    VictoryType.ESCAPE -> "脱走"
    VictoryType.REACH_POINT -> "抵达"
    VictoryType.ROUT -> "击溃"
    VictoryType.COMPOUND -> "组合"
}

/** 目标条件求值状态：成立 / 未成立 / 待定（null 不补默认未达成）。 */
fun objectiveStatus(held: Boolean?): String = when (held) {
    true -> "成立"
    false -> "未成立"
    null -> "待定"
}
