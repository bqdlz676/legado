package io.legado.app.ui.main

import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.VictoryType

/**
 * 战役回放面板 · 原生控件渲染层（不引 Compose）。
 *
 * 职责：把桥接层 [ReplayDeck] 逐回合铺成卡片行——关键帧 / 终局判定 / 目标条件求值 /
 * 城池易手表 / 每回合阵营兵力·折损·士气·补给与四路地理裁决 / 兜底告警逐项可见。
 * 纯渲染：不补假战果、不猜胜负；空态与缺件标注由调用侧串传入。
 *
 * 配色口径沿用既有战役面板：深墨底 [BG_PANEL]、米色正文 [TEXT_MAIN]、云灰备注 [TEXT_MUTED]；
 * 不在此另造色值或圆角动效。
 */
object BattleReplayPanel {

    private const val BG_PANEL = 0xCC1B1410.toInt()
    private const val TEXT_MAIN = 0xFFE8D9B8.toInt()
    private const val TEXT_MUTED = 0xFF9A8F76.toInt()

    /** 装配整局回放视图；[deck] 任一列表为空都出对应兜底行，不留空白。 */
    fun build(context: Context, deck: ReplayDeck): ScrollView {
        val scroll = ScrollView(context)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 24)
            setBackgroundColor(BG_PANEL)
        }
        scroll.addView(
            column,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        // 关键帧带：开战 / 转折 / 失守 / 终局，逐帧一行。
        if (deck.keyframes.isNotEmpty()) {
            column.addView(sectionTitle(context, "战局关键帧"))
            deck.keyframes.forEach { column.addView(noteLine(context, it)) }
        }

        // 终局判定：命中终局口径才出，无终局不冒充「战果吻合」。
        deck.outcomeLabel?.let {
            column.addView(sectionTitle(context, "终局判定"))
            column.addView(bodyLine(context, it))
        }

        // 目标条件求值：末回合根条件逐条给成立 / 未成立 / 待定与依据；子条件缩进列出。
        deck.objective?.let { objective ->
            column.addView(sectionTitle(context, "目标判定"))
            renderObjective(context, column, objective, "")
        }

        // 城池易手表：按回合顺序展开全局易手全表；无易手落兜底行，不留空白。
        column.addView(sectionTitle(context, "城池易手"))
        if (deck.cityChanges.isEmpty()) {
            column.addView(noteLine(context, "名册无夺城 / 城破事件，本局无城池易手记录"))
        } else {
            deck.cityChanges.forEach { change ->
                column.addView(
                    bodyLine(
                        context,
                        "城 ${change.cityName}　" +
                            "${change.fromName ?: "无主"} → ${change.toName ?: "无主"}" +
                            "（第 ${change.turn} 回合）",
                    ),
                )
            }
        }

        // 逐回合卡片：一回合一张，兵力 / 折损 / 士气 / 补给按阵营成行，附地理裁决。
        deck.cards.forEach { card ->
            column.addView(sectionTitle(context, "第 ${card.turn} 回合"))
            card.sideLines.forEach { line ->
                val text = "${line.sideName}　兵力 ${fmt(line.strengthBefore)}→" +
                    "${fmt(line.strengthAfter)}　折损 ${fmt(line.strengthLoss)}" +
                    "　士气 ${line.moraleBefore.label()}→${line.moraleAfter.label()}" +
                    "　补给 ${fmt(line.supplyBefore)}→${fmt(line.supplyAfter)}"
                column.addView(bodyLine(context, text))
            }
            card.geoLines.forEach { geo -> renderGeoLine(context, column, geo) }
            card.note?.let { column.addView(noteLine(context, it)) }
            card.stateLabel?.let { column.addView(noteLine(context, it)) }
            card.objective?.let { objective ->
                column.addView(noteLine(context, "本回合目标：${objectiveStatus(objective)}"))
                renderObjective(context, column, objective, "　")
            }
        }

        // 兜底告警：缺回合 / 内核阻断 / 数据不足逐项明示，不跳过、不抹平。
        deck.warnings.forEach { column.addView(noteLine(context, "⚠ $it")) }

        // 整局无卡片且无告警：显式空态行，不允许面板留空白。
        if (deck.cards.isEmpty() && deck.warnings.isEmpty()) {
            column.addView(noteLine(context, "回合推演暂缺，沙盘推演为准"))
        }
        return scroll
    }

    /** 单阵营四路地理裁决行：路况 / 航路 / 补给 / 地形，逐路取内核结论。 */
    private fun renderGeoLine(context: Context, column: LinearLayout, geo: BattleGeoBridge.GeoLineVerdict) {
        column.addView(bodyLine(context, "—— ${geo.sideName} ——"))
        when (val roadway = geo.roadway) {
            is BattleGeoBridge.RoadwayVerdict.Passable -> column.addView(
                noteLine(context, "路况　${roadway.weatherLabel}·${roadway.roadwayLabel}　系数 ${fmt(roadway.coefficient)}"),
            )
            is BattleGeoBridge.RoadwayVerdict.Impassable ->
                column.addView(noteLine(context, "路况　受阻：${roadway.reason}"))
            is BattleGeoBridge.RoadwayVerdict.Unknown ->
                column.addView(noteLine(context, "路况　不足：${roadway.reason}"))
        }
        when (val route = geo.route) {
            is BattleGeoBridge.RouteVerdict.Marched ->
                column.addView(noteLine(context, "航路　推进：${route.reason}"))
            is BattleGeoBridge.RouteVerdict.Encamped ->
                column.addView(noteLine(context, "航路　宿营：${route.reason}"))
            is BattleGeoBridge.RouteVerdict.Blocked ->
                column.addView(noteLine(context, "航路　受阻：${route.reason}"))
            is BattleGeoBridge.RouteVerdict.Unknown ->
                column.addView(noteLine(context, "航路　不足：${route.reason}"))
        }
        when (val supply = geo.supply) {
            is BattleGeoBridge.SupplyVerdict.Sufficient ->
                column.addView(noteLine(context, "补给　充足：${supply.reason}"))
            is BattleGeoBridge.SupplyVerdict.Tight ->
                column.addView(noteLine(context, "补给　临界：${supply.reason}"))
            is BattleGeoBridge.SupplyVerdict.Starving ->
                column.addView(noteLine(context, "补给　断粮：${supply.reason}"))
            is BattleGeoBridge.SupplyVerdict.Cut ->
                column.addView(noteLine(context, "补给　断线：${supply.reason}"))
            is BattleGeoBridge.SupplyVerdict.Unknown ->
                column.addView(noteLine(context, "补给　不足：${supply.reason}"))
        }
        when (val terrain = geo.terrain) {
            BattleGeoBridge.TerrainVerdict.Clear -> column.addView(noteLine(context, "地形　通视"))
            is BattleGeoBridge.TerrainVerdict.Occluded ->
                column.addView(noteLine(context, "地形　遮蔽：${terrain.typeLabel}　高差 ${fmt(terrain.heightDiffM)} 米"))
            is BattleGeoBridge.TerrainVerdict.Unknown ->
                column.addView(noteLine(context, "地形　不足：${terrain.reason}"))
        }
    }

    /** 目标条件递归渲染：根条件一行，子条件缩进；待定条件不补默认未达成。 */
    private fun renderObjective(
        context: Context,
        column: LinearLayout,
        objective: BattleGeoBridge.ObjectiveVerdict,
        indent: String,
    ) {
        val who = objective.side ?: objective.target ?: "—"
        column.addView(
            noteLine(
                context,
                "$indent${typeLabel(objective.type)}　$who　${objectiveStatus(objective)}　${objective.basis}",
            ),
        )
        objective.children.forEach { child ->
            renderObjective(context, column, child, "$indent　")
        }
    }

    private fun objectiveStatus(objective: BattleGeoBridge.ObjectiveVerdict): String = when (objective.held) {
        true -> "成立"
        false -> "未成立"
        null -> "待定"
    }

    private fun typeLabel(type: VictoryType): String = when (type) {
        VictoryType.ANNIHILATE -> "歼灭"
        VictoryType.CAPTURE -> "夺城"
        VictoryType.DEFEND -> "守备"
        VictoryType.ESCAPE -> "脱走"
        VictoryType.REACH_POINT -> "抵达"
        VictoryType.ROUT -> "击溃"
        VictoryType.COMPOUND -> "组合"
    }

    private fun sectionTitle(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(TEXT_MAIN)
        textSize = 13f
        setPadding(0, 12, 0, 4)
    }

    private fun bodyLine(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(TEXT_MAIN)
        textSize = 12.5f
        setPadding(0, 2, 0, 2)
    }

    private fun noteLine(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(TEXT_MUTED)
        textSize = 12f
        setPadding(0, 2, 0, 2)
    }

    private fun fmt(value: Double): String = "%.1f".format(value)

    private fun Morale.label(): String = when (this) {
        Morale.HIGH -> "高昂"
        Morale.STEADY -> "平稳"
        Morale.WAVERING -> "动摇"
        Morale.BROKEN -> "溃散"
    }
}
