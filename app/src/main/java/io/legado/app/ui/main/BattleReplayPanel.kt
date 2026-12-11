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

        // 战役相位：名册 phases[] 逐相呈现，事件按回合挂入所属相位；无相位表落兜底行。
        column.addView(sectionTitle(context, "战役相位"))
        if (deck.phases.isEmpty()) {
            column.addView(noteLine(context, "名册未登记战役相位表，相位事件暂缺"))
        } else {
            deck.phases.forEach { phase -> renderPhase(context, column, phase) }
        }

        // 史实伤亡对照：推演累计损耗 vs 史实区间，标区间内 / 偏高 / 偏低 / 无基准；缺基准逐项列明。
        deck.casualty?.let { casualty -> renderCasualty(context, column, casualty) }

        // 占领回合台账：易手回合 + 连续占领回合 + 夺城阈值是否达成；无登记落显式数据不足行。
        column.addView(sectionTitle(context, "占领回合台账"))
        if (deck.ledger.isEmpty()) {
            column.addView(noteLine(context, "名册未登记据点易手记录，台账暂缺"))
        } else {
            deck.ledger.forEach { entry -> renderCaptureEntry(context, column, entry) }
        }

        // 粮道拓扑连通性：供足 / 短缺 / 断供孤岛 / 数据不足，逐节点缺口与命门边留痕。
        deck.topology?.let { topology -> renderTopology(context, column, topology) }

        // 水体 / 海峡断面：渡口涉渡连通 / 阻断 / 未登记水体断面；海峡无登记数据如实标注。
        deck.crossing?.let { crossing -> renderCrossing(context, column, crossing) }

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

    /** 单相位渲染：相位名 + 回合区间 + 主动作 + 史实叙述 / 出处 + 阵营基准态 + 归属事件。 */
    private fun renderPhase(
        context: Context,
        column: LinearLayout,
        phase: BattlePhaseBridge.PhaseView,
    ) {
        column.addView(
            bodyLine(
                context,
                "${phase.phase}（回合 ${phase.start}–${phase.end}）" +
                    if (phase.action.isBlank()) "" else "　动作 ${phase.action}",
            ),
        )
        phase.note?.let { column.addView(noteLine(context, it)) }
        phase.source?.let { column.addView(noteLine(context, "出处：$it")) }
        phase.states.forEach { state ->
            column.addView(
                noteLine(
                    context,
                    "　${state.sideId}　士气 ${state.morale.label()}　疲劳 ${fmt(state.fatigue)}",
                ),
            )
        }
        phase.events.forEach { event ->
            val turn = event.trigger.turn ?: -1
            column.addView(
                noteLine(
                    context,
                    "　· 第 $turn 回合 ${BattleOutlookBridge.actionLabel(event.action)}：${event.reason}",
                ),
            )
        }
    }

    /** 史实伤亡对照：逐阵营推演损耗 vs 史实区间，标区间内 / 偏高 / 偏低 / 无基准与依据。 */
    private fun renderCasualty(
        context: Context,
        column: LinearLayout,
        casualty: BattleOutlookBridge.CasualtyVerdict,
    ) {
        column.addView(sectionTitle(context, "史实伤亡对照（${casualty.state}）"))
        casualty.reason?.let { column.addView(noteLine(context, "依据：$it")) }
        casualty.missing.forEach { column.addView(noteLine(context, "缺：$it")) }
        casualty.rows.forEach { row ->
            val range = when {
                row.minLoss != null && row.maxLoss != null ->
                    "史实区间 ${fmt(row.minLoss)}–${fmt(row.maxLoss)}"
                else -> "无史实区间"
            }
            val level = row.level?.let { "（$it）" } ?: ""
            column.addView(
                bodyLine(
                    context,
                    "${row.sideName}　推演损耗 ${fmt(row.actualLoss)}　$range　${row.verdict}$level",
                ),
            )
            column.addView(noteLine(context, row.basis))
        }
        casualty.deviations.forEach { column.addView(noteLine(context, "偏差：$it")) }
    }

    /** 占领台账单条：易手回合 + 连续占领回合 + 阈值达成；无登记据点落数据不足行。 */
    private fun renderCaptureEntry(
        context: Context,
        column: LinearLayout,
        entry: BattleOutlookBridge.CaptureEntry,
    ) {
        if (entry.turn < 0) {
            column.addView(noteLine(context, entry.basis))
            return
        }
        val held = entry.heldTurns?.let { "$it" } ?: "?"
        val met = when (entry.thresholdMet) {
            true -> "已达夺城阈值"
            false -> "未达夺城阈值"
            null -> "待定"
        }
        column.addView(
            bodyLine(
                context,
                "城 ${entry.cityName}　${entry.fromName ?: "无主"} → ${entry.toName ?: "无主"}" +
                    "（第 ${entry.turn} 回合）　连续占领 $held 回合 / 阈值 ${entry.threshold}　$met",
            ),
        )
        column.addView(noteLine(context, entry.basis))
    }

    /** 粮道拓扑结论：供足 / 短缺 / 断供孤岛 / 数据不足，缺口与命门边逐行留痕。 */
    private fun renderTopology(
        context: Context,
        column: LinearLayout,
        topology: BattleOutlookBridge.TopologyVerdict,
    ) {
        column.addView(sectionTitle(context, "粮道拓扑（${topology.state}）"))
        column.addView(noteLine(context, topology.reason))
        topology.gaps.forEach { column.addView(noteLine(context, "缺口：$it")) }
        topology.cuts.forEach { column.addView(noteLine(context, "命门：$it")) }
        column.addView(noteLine(context, topology.basis))
    }

    /** 水体 / 海峡断面结论：渡口涉渡连通 / 阻断 / 未登记水体断面，海峡无登记数据如实标注。 */
    private fun renderCrossing(
        context: Context,
        column: LinearLayout,
        crossing: BattleOutlookBridge.CrossingVerdict,
    ) {
        column.addView(sectionTitle(context, "水体 / 海峡断面（${crossing.state}）"))
        column.addView(noteLine(context, crossing.reason))
        crossing.segments.forEach { column.addView(noteLine(context, it)) }
        column.addView(noteLine(context, crossing.basis))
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
