package io.legado.app.ui.main.battle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkActionButton
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui.map.crossing.model.CampaignDefinition

/**
 * 战役沙盘 Compose 根屏（ui/main/battle 独占）。
 *
 * 空间口径：底层 [BattleSandboxCanvas] Compose 侧 Canvas 立体沙盘（真实战役坐标 / 地形高度 /
 * 回合态势 / 行军路线 / 墨爆粒子）；底部磨砂面板列浮于其上，自上而下概览头 → 回合时间线 →
 * 战役相位 → 史实对照 → 地理裁决。面板毛玻璃走组件库共享磨砂件 [battlePanelGlass]（绢帛半透底 +
 * 暖金 1dp 描边 + 层模糊），圆角档取 [battlePanelShape]（组件库 sheet 半径）；进场走
 * [rememberSpringEnter] / [springEnter] 弹簧，不用固定时长 tween。
 *
 * 纯展示层：名册 / 推演 / 裁决数据由 [BattleReplayBridge] 等桥接层装配为 [ReplayDeck] 传入；
 * 本屏不造战果、不随机、不读时钟；空 deck / 缺数据逐项出显式空态标注，不留白块。
 *
 * 视觉口径（绢帛 · 暖金）：页面纸底 [ComponentTokens.bgPage]；面板内边距 / 块间距走
 * [ComponentTokens.spaceXl] / [ComponentTokens.spaceLg]，圆角走组件库 sheet 档，不裸写 dp 与
 * 裸色值。本宿主无可点条目：可展开回合卡 / 相位卡的按压反馈在下游面板内部收口，宿主层不挂
 * clickable、不挂 Material ripple。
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
    // 页面进场 spring：面板自下方落定，透明度 / 微缩放 / 上浮位移由弹簧进度派生。
    val enter = rememberSpringEnter(visible = true)
    // 面板默认收为概览头一条摘要；点按展开各块（时间线 / 相位 / 对照 / 地理裁决），再点收起。
    var panelsExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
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
                .padding(
                    horizontal = ComponentTokens.spaceXl,
                    vertical = ComponentTokens.spaceLg,
                ),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
        ) {
            BattleHeaderBlock(headerText = headerText)
            if (panelsExpanded) {
                BattleTimelinePanel(deck = deck)
                BattlePhasePanel(phases = deck.phases)
                BattleOutlookPanel(deck = deck)
                BattleGeoPanel(deck = deck)
            }
            InkActionButton(
                label = if (panelsExpanded) "收起战况" else "展开战况",
                onClick = { panelsExpanded = !panelsExpanded },
            )
        }
    }
}
