package io.legado.app.ui.main.battle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui.main.BattleOutlookBridge
import io.legado.app.ui.main.BattlePhaseBridge
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 战役相位面板（战况块之一）。
 *
 * 相位阶段条：名册 `phases[]` 登记的对峙 / 接战 / 围城 / 火攻…逐相成行，标注回合区间与
 * 主动作；点相位展开史实叙述 / 出处 / 各方基准士气 · 疲劳 / 归属回合事件。相位表缺位出
 * 显式空态，不把残缺相位冒充连续战局。
 *
 * 纯展示：相位视图来自 [BattlePhaseBridge.parsePhases]；本件不造相位、不随机、不读时钟。
 */
@Composable
fun BattlePhasePanel(phases: List<BattlePhaseBridge.PhaseView>, modifier: Modifier = Modifier) {
    var expandedIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BattleSectionTitle("战役相位")

        if (phases.isEmpty()) {
            BattleNoteLine("名册未登记战役相位表，相位事件暂缺")
            return
        }

        phases.forEachIndexed { index, phase ->
            PhaseCard(
                phase = phase,
                expanded = expandedIndex == index,
                onToggle = {
                    expandedIndex = if (expandedIndex == index) null else index
                },
            )
        }
    }
}

/** 单相位卡片：折叠给相位名 · 回合区间 · 动作；展开给叙述 / 出处 / 基准态 / 事件。 */
@Composable
private fun PhaseCard(
    phase: BattlePhaseBridge.PhaseView,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    // 皮肤色板组合期读一次：相位标题前景走描金基准槽 gold2；点击语义与旧版一致，不挂 ripple 指示。
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .battlePanelGlass(battlePanelShape)
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val action = if (phase.action.isBlank()) "" else "　动作 ${phase.action}"
        BattleBodyLine(
            "${phase.phase}（回合 ${phase.start}–${phase.end}）$action",
            color = Color(palette.gold2),
        )

        if (expanded) {
            phase.note?.let { BattleNoteLine(it) }
            phase.source?.let { BattleNoteLine("出处：$it") }

            // 各方相位基准态：士气档 · 疲劳值。
            phase.states.forEach { state ->
                BattleNoteLine(
                    "　${state.sideId}　士气 ${state.morale.label()}　疲劳 ${fmt1(state.fatigue)}",
                )
            }

            // 归属事件：按回合挂入所属相位区间。
            phase.events.forEach { event ->
                val turn = event.trigger.turn ?: -1
                BattleNoteLine(
                    "　· 第 $turn 回合 ${BattleOutlookBridge.actionLabel(event.action)}：${event.reason}",
                )
            }
        }
    }
}

/** 士气档中文标注（与桥接层口径一致）。 */
private fun Morale.label(): String = when (this) {
    Morale.HIGH -> "高昂"
    Morale.STEADY -> "平稳"
    Morale.WAVERING -> "动摇"
    Morale.BROKEN -> "溃散"
}
