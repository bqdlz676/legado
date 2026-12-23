package io.legado.app.ui.config.diag

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.core.host.prefetchcalc.EstimateRule
import io.legado.app.core.host.prefetchblank.PfbKind
import io.legado.app.core.host.prefetchwin.WinDirection
import io.legado.app.core.host.reviewthread.ThreadPost
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.diag.bridge.BindingThreadBridge
import io.legado.app.ui.config.diag.bridge.BindthreadBridge
import io.legado.app.ui.config.diag.bridge.CpcbaseBridge
import io.legado.app.ui.config.diag.bridge.PomefruitBridge
import io.legado.app.ui.config.diag.bridge.PrefetchblankBridge
import io.legado.app.ui.config.diag.bridge.PrefetchbudgetBridge
import io.legado.app.ui.config.diag.bridge.PrefetchcalcBridge
import io.legado.app.ui.config.diag.bridge.PrefetchwinBridge
import io.legado.app.ui.config.diag.bridge.ReviewthreadBridge
import io.legado.app.ui.config.diag.bridge.VolumeTriStateBridge
import io.legado.app.ui.config.settings.SettingPanelTopBar

/**
 * 诊断面板宿主：把设置页注册行（[DiagnosticPanelRoute]）分发到对应 core Host 面板。
 *
 * 接线口径：
 *  - 注册点在 B3 设置页「其它」分组；点击经 `openDiagPanel(route)` 上交设置页宿主挂起本面板；
 *  - 面板内部构造对应桥，桥把默认 / 输入参数翻译成 core 事件；面板只回读 core 状态 / 统计做展示，
 *    不重复实现 core 判定规则；
 *  - 空态（core 尚未收到有效记录）落 [InkEmptyState] 兜底文案；失败态保留上次结果并显式提示
 *    core Failed reason，不留白页。本面板为只读诊断，不改任何既有业务流程。
 *
 * H-2 门控：本面板展示的是 core 规则 / 算法对照的合成 fixture 快照，与本机真实运行态无关；
 * 正式包（非 [BuildConfig.DEBUG]）不外露，仅调试包内可达，Release 落点占位空态不留白页。
 */
@Composable
fun DiagnosticPanelHost(route: DiagnosticPanelRoute, onBack: () -> Unit) {
    // H-2：Release 包不装配诊断对照面板；占位空态给出不可达原因，不崩、不留半屏。
    if (!BuildConfig.DEBUG) {
        Column(Modifier.fillMaxSize().padding(ComponentTokens.spaceXl)) {
            SettingPanelTopBar(title = route.title, onBack = onBack, subtitle = route.summary)
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            InkEmptyState(
                message = stringResource(R.string.debug_panel_only_debug),
                compact = true,
            )
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(ComponentTokens.spaceXl)
            // H-4：面板内容包纵向滚动容器，短屏 / 大字档下底部诊断块不被裁切。
            .verticalScroll(rememberScrollState()),
    ) {
        // H-1 / H-16：顶栏返回锚点 + 标题 / 副标题走组件 token 槽，不写裸字号。
        SettingPanelTopBar(title = route.title, onBack = onBack, subtitle = route.summary)
        Spacer(Modifier.height(ComponentTokens.spaceLg))
        when (route) {
            DiagnosticPanelRoute.NETWORK_FETCH_DIAG -> NetworkFetchPanel()
            DiagnosticPanelRoute.TOOLS_DIAG -> ToolsPanel()
        }
    }
}

/** 网络与抓取域：空态 / 预算 / 收益 / 窗口四 Host 并排诊断。 */
@Composable
private fun NetworkFetchPanel() {
    val blank = remember {
        PrefetchblankBridge().apply { show(PfbKind.SingleChapter, "卷一开篇", emptyList()) }
    }
    val budget = remember {
        PrefetchbudgetBridge().apply { allocate(freeMemKb = 4096, reservedKb = 256, nowMs = 1000L) }
    }
    val calc = remember {
        PrefetchcalcBridge().apply {
            estimate(
                rules = listOf(EstimateRule(0, 900, false), EstimateRule(1, 300, true)),
                speedPagesPerMin = 10,
                nowMs = 1000L,
            )
        }
    }
    val win = remember {
        PrefetchwinBridge().apply { resolve(center = 2, totalChapters = 8, direction = WinDirection.Both, nowMs = 1000L) }
    }
    DiagBlockRow(blank.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(budget.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(calc.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(win.diag())
}

/** 基础与工具件域：线装 / 锁线 / 度量 / 籽格 / 楼层 / 音量三态六 Host 诊断。 */
@Composable
private fun ToolsPanel() {
    val binding = remember {
        BindingThreadBridge().apply { inspect(holes = listOf(0.2f, 0.5f, 0.8f), pullDelta = 0.2f) }
    }
    val bind = remember {
        BindthreadBridge().apply { resolve(quires = 6, pagesPerSig = 8, threadDiameter = 4) }
    }
    val measure = remember {
        CpcbaseBridge().apply {
            measure(xs = listOf(0, 4, 4, 0), ys = listOf(0, 0, 3, 3), scalePermille = 1000, nowMs = 1000L)
        }
    }
    val fruit = remember {
        PomefruitBridge().apply { inspect(fruitDiameter = 12, seedCount = 9, nowMs = 1000L) }
    }
    val review = remember {
        ReviewthreadBridge().apply {
            build(
                posts = listOf(ThreadPost("1", "", "作者", "首帖"), ThreadPost("2", "1", "作者", "回复")),
                foldThreshold = 2,
                nowMs = 1000L,
            )
        }
    }
    val volume = remember { VolumeTriStateBridge() }
    DiagBlockRow(binding.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(bind.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(measure.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(fruit.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(review.diag())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    DiagBlockRow(volume.diag())
}

/** 单个 Host 诊断块：状态枚举 + 快照摘要 + 累计计数；空态 / 失败态落兜底文案。 */
@Composable
private fun DiagBlockRow(block: DiagBlock) {
    Column(Modifier.fillMaxSize()) {
        Row {
            BasicText(
                text = block.title,
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = ComponentTokens.fontSize15),
            )
            Spacer(Modifier.width(ComponentTokens.spaceMd))
            BasicText(
                text = block.stage,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize13),
            )
        }
        Spacer(Modifier.height(ComponentTokens.space6))
        when (block.stage) {
            "Empty" -> InkEmptyState(
                message = stringResource(R.string.diag_empty_records, block.title),
                compact = true,
            )
            "Failed" -> InkEmptyState(
                message = stringResource(R.string.diag_unavailable, block.title, block.reason),
                state = ComponentVisualState.OFFLINE,
                compact = true,
            )
            else -> {
                BasicText(
                    text = block.summary,
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize13),
                )
                block.stats.forEach { (key, value) ->
                    Row {
                        BasicText(
                            text = key,
                            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize13),
                        )
                        Spacer(Modifier.width(ComponentTokens.spaceLg))
                        BasicText(
                            text = value.toString(),
                            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = ComponentTokens.fontSize13),
                        )
                    }
                }
            }
        }
    }
}
