package io.legado.app.ui.main.battle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.main.BattleOutlookBridge
import io.legado.app.ui.main.ReplayDeck

/**
 * 史实对照面板（战况块之一）。
 *
 * 四块对照逐项上屏：史实伤亡区间比对（推演损耗 vs 史实区间，标区间内 / 偏高 / 偏低 / 无基准）、
 * 占领回合台账（易手回合 + 连续占领 + 夺城阈值）、粮道拓扑连通性（供足 / 短缺 / 断供孤岛 /
 * 数据不足）、水体 / 海峡断面（渡口涉渡连通 / 阻断 / 未登记）。缺基准 / 缺登记项逐项明示，
 * 不补默认连通 / 吻合结论。
 *
 * 纯展示：对照 / 台账 / 拓扑 / 断面视图来自 [BattleOutlookBridge]；本件不造战果、不猜胜败。
 */
@Composable
fun BattleOutlookPanel(deck: ReplayDeck, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BattleSectionTitle("史实对照")

        deck.casualty?.let { casualty -> CasualtyBlock(casualty) }

        LedgerBlock(deck.ledger)

        deck.topology?.let { topology -> TopologyBlock(topology) }

        deck.crossing?.let { crossing -> CrossingBlock(crossing) }
    }
}

/** 史实伤亡对照：逐阵营推演损耗 vs 史实区间；无基准 / 部分汇总 / 硬冲突 / 数据不足逐态接战。 */
@Composable
private fun CasualtyBlock(casualty: BattleOutlookBridge.CasualtyVerdict) {
    BattleSectionTitle("史实伤亡对照（${casualty.state}）")
    casualty.reason?.let { BattleNoteLine("依据：$it") }
    casualty.missing.forEach { BattleNoteLine("缺：$it") }

    casualty.rows.forEach { row ->
        val range = when {
            row.minLoss != null && row.maxLoss != null ->
                "史实区间 ${fmt1(row.minLoss)}–${fmt1(row.maxLoss)}"
            else -> "无史实区间"
        }
        val level = row.level?.let { "（$it）" } ?: ""
        // 两级拆分：主行阵营 + 推演损耗；次行史实区间与判定；依据另起备注行（G-6）。
        BattleMetricRow(
            main = "${row.sideName}　推演损耗 ${fmt1(row.actualLoss)}",
            sub = "$range　${row.verdict}$level",
        )
        BattleNoteLine(row.basis)
    }
    casualty.deviations.forEach { BattleNoteLine("偏差：$it") }
}

/** 占领回合台账：易手回合 + 连续占领回合 + 夺城阈值是否达成；无登记落显式占位行。 */
@Composable
private fun LedgerBlock(ledger: List<BattleOutlookBridge.CaptureEntry>) {
    BattleSectionTitle("占领回合台账")
    if (ledger.isEmpty()) {
        BattleNoteLine("名册未登记据点易手记录，台账暂缺")
        return
    }
    ledger.forEach { entry ->
        if (entry.turn < 0) {
            BattleNoteLine(entry.basis)
            return@forEach
        }
        val held = entry.heldTurns?.let { "$it" } ?: "?"
        val met = when (entry.thresholdMet) {
            true -> "已达夺城阈值"
            false -> "未达夺城阈值"
            null -> "待定"
        }
        // 两级拆分：主行城名 + 易手 + 回合；次行连续占领 / 阈值 / 达标态；依据另起备注行（G-6）。
        BattleMetricRow(
            main = "城 ${entry.cityName}　${entry.fromName ?: "无主"} → ${entry.toName ?: "无主"}" +
                "（第 ${entry.turn} 回合）",
            sub = "连续占领 $held 回合 / 阈值 ${entry.threshold}　$met",
        )
        BattleNoteLine(entry.basis)
    }
}

/** 粮道拓扑结论：供足 / 短缺 / 断供孤岛 / 数据不足，缺口与命门边逐行留痕。 */
@Composable
private fun TopologyBlock(topology: BattleOutlookBridge.TopologyVerdict) {
    BattleSectionTitle("粮道拓扑（${topology.state}）")
    BattleNoteLine(topology.reason)
    topology.gaps.forEach { BattleNoteLine("缺口：$it") }
    topology.cuts.forEach { BattleNoteLine("命门：$it") }
    BattleNoteLine(topology.basis)
}

/** 水体 / 海峡断面：渡口涉渡连通 / 阻断 / 未登记水体断面；海峡无登记数据如实标注。 */
@Composable
private fun CrossingBlock(crossing: BattleOutlookBridge.CrossingVerdict) {
    BattleSectionTitle("水体 / 海峡断面（${crossing.state}）")
    BattleNoteLine(crossing.reason)
    crossing.segments.forEach { BattleNoteLine(it) }
    BattleNoteLine(crossing.basis)
}
