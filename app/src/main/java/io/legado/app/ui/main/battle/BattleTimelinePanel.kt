package io.legado.app.ui.main.battle

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.main.BattleGeoBridge
import io.legado.app.ui.main.ReplayCard
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 回合时间线面板（战况块之一）。
 *
 * 逐回合推进成时间线：折叠行给兵力 / 折损 / 推进里程与余粮；点回合展开该回合细节——
 * 逐方士气 · 补给全态、四路地理裁决、本回合城池易手、目标条件求值与内核备注。
 * 关键帧 / 终局判定 / 全局目标求值 / 城池易手全表 / 兜底告警逐项可见；空 deck 出显式空态，
 * 不留白块。
 *
 * 纯展示：回合数据来自 [BattleReplayBridge] 装配的 [ReplayDeck]；本件不造战果、不随机。
 */
@Composable
fun BattleTimelinePanel(deck: ReplayDeck, modifier: Modifier = Modifier) {
    var expandedTurn by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BattleSectionTitle(stringResource(R.string.battle_timeline_title))

        // 关键帧带：开战 / 转折 / 失守 / 终局，逐帧一行。
        deck.keyframes.forEach { BattleNoteLine(it) }

        // 终局判定：命中终局口径才出，无终局不冒充「战果吻合」。
        deck.outcomeLabel?.let { BattleBodyLine(stringResource(R.string.battle_outcome, it)) }

        // 全局目标条件求值：根条件一行，子条件缩进；待定不补默认未达成。
        deck.objective?.let { ObjectiveLine(it, "") }

        if (deck.cards.isEmpty()) {
            BattleNoteLine(stringResource(R.string.battle_timeline_empty))
        } else {
            deck.cards.forEach { card ->
                TurnCard(
                    card = card,
                    expanded = expandedTurn == card.turn,
                    onToggle = {
                        expandedTurn = if (expandedTurn == card.turn) null else card.turn
                    },
                )
            }
        }

        // 全局城池易手全表：按回合顺序展开；无易手落兜底行。
        if (deck.cityChanges.isNotEmpty()) {
            BattleSectionTitle(stringResource(R.string.battle_city_changes))
            deck.cityChanges.forEach { change ->
                BattleBodyLine(
                    "城 ${change.cityName}　" +
                        "${change.fromName ?: "无主"} → ${change.toName ?: "无主"}" +
                        "（第 ${change.turn} 回合）",
                )
            }
        }

        // 兜底告警：缺回合 / 内核阻断 / 数据不足逐项明示，不跳过、不抹平。
        deck.warnings.forEach { WarnNoteRow(it) }
    }
}

/** 告警备注行：线性告警矢量图标 + 备注文案；替代旧版前置告警字形。 */
@Composable
private fun WarnNoteRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.ic_ink_warn),
            contentDescription = stringResource(R.string.shared_warn_desc),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        BattleNoteLine(text)
    }
}

/** 单回合卡片：折叠给兵力 / 折损 / 推进；展开给全态细节。 */
@Composable
private fun TurnCard(
    card: ReplayCard,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    // 皮肤色板组合期读一次：回合号前景走描金基准槽 gold2；点击语义与旧版一致，不挂 ripple 指示。
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .battlePanelGlass(battlePanelShape)
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BattleBodyLine(stringResource(R.string.battle_turn_label, card.turn), color = Color(palette.gold2))
            card.stateLabel?.let { BattleNoteLine(it) }
        }

        // 折叠行：逐方兵力前后落主行；折损落次行，长指标不在一行拼排（G-6 两级拆分）。
        card.sideLines.forEach { line ->
            BattleMetricRow(
                main = "${line.sideName}　兵力 ${fmt1(line.strengthBefore)}→" +
                    fmt1(line.strengthAfter),
                sub = "折损 ${fmt1(line.strengthLoss)}",
            )
        }
        card.geoLines.firstOrNull()?.route?.let { route ->
            BattleNoteLine(stringResource(R.string.battle_route_prefix, routeSummary(route)))
        }

        if (expanded) {
            // 展开细节：逐方士气 · 补给全态。
            card.sideLines.forEach { line ->
                BattleNoteLine(
                    "${line.sideName}　士气 ${line.moraleBefore.label()}→" +
                        "${line.moraleAfter.label()}　补给 ${fmt1(line.supplyBefore)}→" +
                        "${fmt1(line.supplyAfter)}",
                )
            }

            // 本回合城池易手。
            card.cityChanges.forEach { change ->
                BattleNoteLine(
                    "城 ${change.cityName}　${change.fromName ?: "无主"} → ${change.toName ?: "无主"}",
                )
            }

            // 本回合四路地理裁决：路况 / 路线 / 补给 / 地形逐方成行。
            card.geoLines.forEach { geo ->
                BattleNoteLine(stringResource(R.string.battle_geo_divider, geo.sideName))
                BattleNoteLine(roadwayLine(geo.roadway))
                BattleNoteLine(routeSummary(geo.route))
                BattleNoteLine(supplyLine(geo.supply))
                BattleNoteLine(terrainLine(geo.terrain))
            }

            // 本回合目标条件递归求值。
            card.objective?.let { obj ->
                BattleNoteLine(stringResource(R.string.battle_objective, objectiveStatus(obj.held)))
                ObjectiveLine(obj, "　")
            }

            card.note?.let { BattleNoteLine(it) }
        }
    }
}

/** 目标条件递归渲染：根条件一行，子条件缩进；待定条件不补默认未达成。 */
@Composable
private fun ObjectiveLine(obj: BattleGeoBridge.ObjectiveVerdict, indent: String) {
    val who = obj.side ?: obj.target ?: "—"
    BattleNoteLine(
        "$indent${victoryLabel(obj.type)}　$who　${objectiveStatus(obj.held)}　${obj.basis}",
    )
    obj.children.forEach { child -> ObjectiveLine(child, "$indent　") }
}

/** 士气档中文标注（与桥接层口径一致：高昂 / 平稳 / 动摇 / 溃散）。 */
private fun Morale.label(): String = when (this) {
    Morale.HIGH -> "高昂"
    Morale.STEADY -> "平稳"
    Morale.WAVERING -> "动摇"
    Morale.BROKEN -> "溃散"
}
