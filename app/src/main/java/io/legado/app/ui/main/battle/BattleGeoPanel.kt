package io.legado.app.ui.main.battle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.main.BattleGeoBridge
import io.legado.app.ui.main.ReplayDeck

/**
 * 地理裁决面板（战况块之一，逐方可展开）。
 *
 * 末回合运行态逐方折四路裁决：天气 / 道路对行军速度的影响（路况系数）、行军路线（推进里程 /
 * 余粮 / 宿营 / 受阻）、补给线评估（充足 / 临界 / 断粮 / 断线）、地形遮蔽（通视 / 遮蔽高差）。
 * 每方一块磨砂卡，点方展开四路明细；数据不足态如实标注，不猜可通 / 通畅。
 *
 * 纯展示：四路视图来自 [BattleGeoBridge.assess] 逐回合裁决收口到末回合；本件不造裁决结论。
 */
@Composable
fun BattleGeoPanel(deck: ReplayDeck, modifier: Modifier = Modifier) {
    var expandedSide by remember { mutableStateOf<String?>(null) }
    val geoLines = deck.cards.lastOrNull()?.geoLines.orEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BattleSectionTitle("地理裁决")

        if (geoLines.isEmpty()) {
            BattleNoteLine("地理裁决数据不足，待名册地形 / 天候登记后补裁")
            return
        }

        geoLines.forEach { geo ->
            GeoSideCard(
                geo = geo,
                expanded = expandedSide == geo.sideId,
                onToggle = {
                    expandedSide = if (expandedSide == geo.sideId) null else geo.sideId
                },
            )
        }
    }
}

/** 单方阵地理裁决卡：折叠给方名；展开给路况 / 路线 / 补给 / 地形四路明细。 */
@Composable
private fun GeoSideCard(
    geo: BattleGeoBridge.GeoLineVerdict,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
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
            BattleBodyLine(geo.sideName, color = EasternTokens.gold)
            BattleNoteLine(if (expanded) "收起 ▲" else "展开 ▼")
        }

        if (expanded) {
            BattleNoteLine(roadwayLine(geo.roadway))
            BattleNoteLine(routeSummary(geo.route))
            BattleNoteLine(supplyLine(geo.supply))
            BattleNoteLine(terrainLine(geo.terrain))
        }
    }
}
