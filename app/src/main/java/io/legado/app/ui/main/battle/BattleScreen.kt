package io.legado.app.ui.main.battle

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.main.ReplayDeck

/**
 * 战役沙盘 Compose 根屏（ui/main/battle 独占）。
 *
 * 空间口径：底层 AndroidView 挂 Three.js 沙盘 WebView；底部磨砂面板列浮于其上，自上而下
 * 概览头 → 回合时间线 → 战役相位 → 史实对照 → 地理裁决。面板毛玻璃走组件库 [frostGlass]
 * 口径（绢帛半透底 + 暖金 1dp 描边 + 层模糊），进场走 [EasternTokens.panelSpring] 弹簧，
 * 不用固定时长 tween。
 *
 * 纯展示层：名册 / 推演 / 裁决数据由 [BattleReplayBridge] 等桥接层装配为 [ReplayDeck] 传入；
 * 本屏不造战果、不随机、不读时钟；空 deck / 缺数据逐项出显式空态标注，不留白块。
 *
 * @param onWebAttached WebView 装配完成回写宿主
 * @param jsHost JS 桥宿主（GyroBridge），工厂内挂到 WebView
 * @param deck 整局回放装配结果（卡片 / 相位 / 史实对照 / 台账 / 拓扑 / 断面 / 地理裁决）
 * @param headerText 概览头文案（元数据 + 对阵 + 战报）
 * @param url 沙盘入口 URL
 */
@Composable
fun BattleScreen(
    onWebAttached: (WebView) -> Unit,
    jsHost: Any,
    deck: ReplayDeck,
    headerText: String,
    url: String,
    modifier: Modifier = Modifier,
) {
    val enter = rememberSpringEnter(visible = true, spec = EasternTokens.panelSpring())

    Box(
        modifier = modifier
            .fillMaxSize()
            .androidViewBackground(),
    ) {
        // 底层沙盘：Three.js 地形 / 棋子 / 兵锋箭头；JS 桥 GyroBridge 在工厂内挂载。
        AndroidView(
            factory = { context ->
                buildSandtableWebView(context, url, jsHost, onWebAttached)
            },
            modifier = Modifier.fillMaxSize(),
        )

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

/** 沙盘 WebView 装配：配置 / JS 桥 / 入口 URL 与旧版原生壳逐项对齐。 */
@SuppressLint("SetJavaScriptEnabled")
private fun buildSandtableWebView(
    context: Context,
    url: String,
    jsHost: Any,
    onWebAttached: (WebView) -> Unit,
): WebView {
    val w = WebView(context)
    w.setBackgroundColor(Color.BLACK)
    w.layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    w.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        @Suppress("DEPRECATION")
        allowFileAccess = true
        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = true
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = true
        mediaPlaybackRequiresUserGesture = false
        cacheMode = WebSettings.LOAD_NO_CACHE
    }
    w.webChromeClient = WebChromeClient()
    w.webViewClient = WebViewClient()
    // 仓内此前无任何 JS 桥：GyroHost 供 gyro.js 每帧拉取姿态四元数（与旧版同名同口径）。
    w.addJavascriptInterface(jsHost, "GyroBridge")
    onWebAttached(w)
    w.loadUrl(url)
    return w
}
