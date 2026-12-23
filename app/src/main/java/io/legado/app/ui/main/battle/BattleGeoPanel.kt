package io.legado.app.ui.main.battle

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 地理裁决面板（战况块之一）。
 *
 * 按全部回合聚合裁决（[BattleGeoAdjudication]）：逐方行军全程里程 / 宿营 / 受阻回合、
 * 补给末档与断粮回合、地形遮蔽全程最大高差、路况末回合系数；数据不足态如实标注，
 * 不猜可通 / 通畅。纯展示：裁决行来自全程聚合，本件不造结论。
 */
@Composable
fun BattleGeoPanel(deck: ReplayDeck, modifier: Modifier = Modifier) {
    val summary = remember(deck) { BattleGeoAdjudication.adjudicate(deck) }
    // 皮肤色板组合期读一次：方名前景走描金基准槽 gold2；备注行由 BattleNoteLine 内部取次阶墨槽。
    val palette = LocalSkin.current.palette

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BattleSectionTitle(stringResource(R.string.battle_geo_title, summary.totalTurns))

        if (summary.sides.isEmpty()) {
            BattleNoteLine(stringResource(R.string.battle_geo_insufficient))
        }

        summary.sides.forEach { side ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .battlePanelGlass(battlePanelShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BattleBodyLine(side.sideName, color = Color(palette.gold2))
                BattleNoteLine(side.routeText)
                BattleNoteLine(side.supplyText)
                BattleNoteLine(terrainText(side.occluded, side.maxHeightDiffM))
                BattleNoteLine(side.roadwayText)
                BattleNoteLine(side.basis)
            }
        }

        summary.missing.forEach { WarnNoteRow(it) }
        BattleNoteLine(summary.basisNote)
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

/** 地形遮蔽全程结论：任一回合遮蔽即遮蔽，取最大高差；无遮蔽落通视。 */
private fun terrainText(occluded: Boolean, maxDiff: Double?): String = when {
    occluded && maxDiff != null -> "地形　遮蔽：高差 ${fmt1(maxDiff)} 米"
    occluded -> "地形　遮蔽：高差未登记"
    else -> "地形　通视"
}
