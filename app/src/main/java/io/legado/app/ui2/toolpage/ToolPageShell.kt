package io.legado.app.ui2.toolpage

import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.viewlayer.DynamicSlotState
import io.legado.app.ui.components.viewlayer.InkDynamicSlot
import io.legado.app.ui.components.viewlayer.InkTitleBar

/**
 * 低频工具页共用壳：Compose 顶栏 + 三档浮层（加载中 / 失败可重试 / 空态），正文大件仍由各页保留的原 View 承担。
 *
 * 边界（换皮口径）：
 * - 只接管顶栏与浮层的视觉；解码器 / 编辑器生命周期、导入队列、文件解析一律留在各 Activity，不搬进 Compose。
 * - 颜色只取当前皮肤板与组件令牌，屏内不内联 hex、不引 Material 固定色。
 * - [body] 承接保留的正文大件（WebView / 代码编辑器 / 播放器 Surface / 导入列表）；浮层仅在非就绪态覆盖其上。
 * - 壳正文区透明，不替旧正文 View 铺不透明底色；页面纸底由各页按皮肤板落到旧根 View。
 */

/**
 * 页面三档 + 就绪态。纯 JVM 枚举，可在无 Compose 环境下单测分类。
 */
enum class ToolPageState {
    /** 加载中：正文尚未出流，浮层画加载指示。 */
    Loading,

    /** 失败可重试：出错文案 + 重试动作，重试回灌各页既有加载链路。 */
    Error,

    /** 空 / 无内容：引导文案，不挂重试。 */
    Empty,

    /** 就绪：正文大件可见，浮层退场。 */
    Ready,
    ;

    companion object {
        /**
         * 由各页既有信号分类档位（纯 JVM，不读 Compose 状态）。
         * 优先级：失败 > 加载中 > 空态 > 就绪；同一时刻只显一档浮层。
         */
        fun classify(
            loading: Boolean,
            hasError: Boolean,
            empty: Boolean,
        ): ToolPageState = when {
            hasError -> Error
            loading -> Loading
            empty -> Empty
            else -> Ready
        }
    }
}

/** 顶栏 / 浮层编排所需的页面状态；业务状态仍归各 Activity，壳只渲染与回传回调。 */
data class ToolPageChrome(
    /** 顶栏标题，来自各页 Intent 附加或既有 string 资源。 */
    val title: String,
    /** 顶栏右侧动作（溢出菜单归各页既有 options 链路，壳只回传点击）。 */
    val actions: List<ToolAction> = emptyList(),
    /** 系统返回回调，回传各页既有返回 / 退出链路。 */
    val onBack: () -> Unit = {},
    /** 当前档位。 */
    val state: ToolPageState = ToolPageState.Ready,
    /** 浮层文案：加载 / 失败 / 空态共用，文案沿用既有 string 资源。 */
    val message: String = "",
    /** 失败重试回调；其它档位忽略。 */
    val onRetry: () -> Unit = {},
)

/**
 * 把壳作为透明覆盖层挂到旧根 View：顶栏与浮层走 Compose，[binding.root] 下的正文大件原样保留。
 *
 * 适用：既无 setContent 入口、正文又是旧 View 的 Activity。覆盖层铺满旧根，不替换根布局，
 * 也不挪走正文控件；旧标题栏由各页隐藏，避免与壳顶栏重复。
 */
fun ViewGroup.attachToolPageShell(buildChrome: () -> ToolPageChrome) {
    val overlay = ComposeView(context)
    overlay.setContent {
        ToolPageShell(chrome = buildChrome())
    }
    addView(overlay, ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    ))
}

/**
 * 工具页整壳：顶栏贴顶 + 正文槽（透明）+ 非就绪浮层居中覆盖。
 *
 * @param chrome 顶栏与浮层状态
 * @param body 保留的正文大件槽；壳不持有其解码器 / 编辑器 / 列表生命周期
 */
@Composable
fun ToolPageShell(
    chrome: ToolPageChrome,
    modifier: Modifier = Modifier,
    body: @Composable () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        body()
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(),
        ) {
            InkTitleBar(
                title = chrome.title,
                onBack = chrome.onBack,
                actions = chrome.actions,
            )
        }
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            when (chrome.state) {
                ToolPageState.Ready -> Unit
                ToolPageState.Loading -> InkDynamicSlot(
                    state = DynamicSlotState.LOADING,
                    message = chrome.message,
                    onRetry = chrome.onRetry,
                )
                ToolPageState.Error -> InkDynamicSlot(
                    state = DynamicSlotState.ERROR,
                    message = chrome.message,
                    onRetry = chrome.onRetry,
                )
                ToolPageState.Empty -> InkEmptyState(
                    message = chrome.message,
                )
            }
        }
    }
}
