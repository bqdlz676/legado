package io.legado.app.ui.main.battle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui.map.crossing.model.CampaignDefinition

/**
 * 战役沙盘 Compose 根屏（ui/main/battle 独占）。
 *
 * 空间口径：底层 [BattleSandboxCanvas] Compose 侧 Canvas 立体沙盘（真实战役坐标 / 地形高度 /
 * 回合态势 / 行军路线 / 墨爆粒子）；底部磨砂面板列浮于其上，自上而下概览头 → 回合时间线 →
 * 战役相位 → 史实对照 → 地理裁决。面板毛玻璃走组件库 frostGlass 口径（绢帛半透底 +
 * 暖金 1dp 描边 + 层模糊），进场走 [EasternTokens.panelSpring] 弹簧，不用固定时长 tween。
 *
 * 纯展示层：名册 / 推演 / 裁决数据由 [BattleReplayBridge] 等桥接层装配为 [ReplayDeck] 传入；
 * 本屏不造战果、不随机、不读时钟；空 deck / 缺数据逐项出显式空态标注，不留白块。
 *
 * @param deck 整局回放装配结果（卡片 / 相位 / 史实对照 / 台账 / 拓扑 / 断面 / 地理裁决）
 * @param headerText 概览头文案（元数据 + 对阵 + 战报）
 * @param def 名册静态定义（坐标 / 地形 / 天候 / 阵营 / 军队），供沙盘层折回合态势
 */
@Composable
fun BattleScreen(
    deck: ReplayDeck,
    headerText: String,
    def: CampaignDefinition?,
    modifier: Modifier = Modifier,
) {
    val enter = rememberSpringEnter(visible = true, spec = EasternTokens.panelSpring())

    Box(
        modifier = modifier
            .fillMaxSize()
            .androidViewBackground(),
    ) {
        // 底层沙盘：Compose Canvas 立体地形 / 棋子 / 兵锋路线；回合态势按 deck 逐回合取。
        BattleSandboxCanvas(def = def, deck = deck, modifier = Modifier.fillMaxSize())

        // 底部战况面板：纵向可滚，磨砂浮层压在沙盘之上。
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .springEnter(enter)
                .battlePanelGlass(battlePanelShape)
                .verticalScroll(rememberPanelScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BattleHeaderBlock(headerText = headerText)
            BattleTimelinePanel(deck = deck)
            BattlePhasePanel(phases = deck.phases)
            BattleOutlookPanel(deck = deck)
            BattleGeoPanel(deck = deck)
        }
    }
}
