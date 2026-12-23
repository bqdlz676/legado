package io.legado.app.ui.map.globe.host

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.relativity.RelativityAssets
import io.legado.app.ui.map.globe.relativity.RelativityDataset
import io.legado.app.ui.map.globe.relativity.RelativityDemoController
import io.legado.app.ui.map.globe.relativity.RelativityDemoOverlay

/**
 * 相对论四段序列演示 · 宿主挂载层（从 [GlobeScreenHost] 下沉，2026-12-15 宿主拆分红修复）。
 *
 * 〔承接哪一段〕原宿主内 R2 三处成块逻辑：① open 状态 / 数据集 / 控制器装配；② 顶栏
 * 「相对论」签；③ 壳内全屏覆盖层 + 返回键先收层。三者共享同一个 open 真值与控制器实例，
 * 下沉后仍由宿主在顶栏签排与画面层两个位置各调一行本层公开件，接线口径一字不改。
 *
 * 〔为什么从宿主下沉〕接入提交 b6984d397 把 R2 挂进壳后宿主实测 759 行，越过 D45 基线
 * 725 口径；本段是专题舞台装配（状态持有 + 入口签 + 覆盖层），与壳层职责（帧节拍 / 三棵
 * 手势 / 顶栏闭环 / Sheet 挂载）可干净切分，故整体下沉为本文件，宿主只留三处一行调用，
 * 不再把专题逻辑塞回壳（基线机检即防此回潮）。
 */

/**
 * 舞台状态持有者：open 开关与控制器实例合一。
 *
 * 适用条件：仅本宿主挂载层内部使用；控制器自持选中星 / 段序 / 暂停态，3D 球面与 2D 平面
 * 两处共用同一实例，不出现两套数（口径同原宿主内装配注释）。
 */
class RelativityStageState internal constructor(
    val controller: RelativityDemoController,
) {
    /** 覆盖层是否展开；false 时覆盖层整棵不挂，返回键也不拦截。 */
    var open: Boolean by mutableStateOf(false)
}

/**
 * 装配舞台状态：数据集走 DataAssets 包优先 / 内置回落，缺件落 EMPTY 兜底；
 * 控制器随数据集重建，与宿主原装配口径一致。
 */
@Composable
fun rememberRelativityStage(): RelativityStageState {
    val dataset = remember {
        runCatching { RelativityAssets.load() }.getOrNull() ?: RelativityDataset.EMPTY
    }
    val controller = remember(dataset) { RelativityDemoController(dataset) }
    return remember(dataset, controller) { RelativityStageState(controller) }
}

/**
 * 顶栏「相对论」签：点开壳内覆盖层，不起 Activity（与星图 / 回放 / 国学同排闭环口径）。
 * 热区口径同其余顶栏签：48dp 下限 + 读屏名；内距留给 padding，纵向热区交给 heightIn。
 */
@Composable
fun RelativityStageTab(state: RelativityStageState) {
    BasicText(
        text = "相对论",
        style = TextStyle(
            color = Color(GlobeTokens.brandGold),
            fontSize = 14.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .padding(start = 16.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "相对论四段序列演示" }
            .pointerInput(Unit) {
                detectTapGestures { state.open = true }
            },
    )
}

/**
 * 壳内全屏覆盖层：返回键先收层再退页，与星卡 / 月令卡同一分层口径；
 * 关闭意图只回写本地 open，不反写控制器段序与选中星。
 */
@Composable
fun RelativityStageOverlay(state: RelativityStageState) {
    BackHandler(enabled = state.open) { state.open = false }
    if (state.open) {
        RelativityDemoOverlay(
            controller = state.controller,
            onDismiss = { state.open = false },
        )
    }
}
