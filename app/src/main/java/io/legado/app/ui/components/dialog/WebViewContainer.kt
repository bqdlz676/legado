package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * WebView 容器弹窗（旧 `dialog_web_view` / `BottomWebViewDialog` 壳重写）。
 *
 * 〔为什么保留互操作槽〕WebView 是平台原生控件，无法纯 Compose 绘制；新架构不另造网页渲染器，
 * 由宿主在 [webSlot] 内挂 `AndroidView`（工厂里创建 / 配置 WebView、加载 url 或 html），
 * 本组件只提供茶玻遮罩 + 磨砂面板 + 标题栏 + 关闭入口这套壳。JS 桥、文件选择、生命周期销毁
 * 仍归宿主编排层，组件内不持有 WebView 实例、不读 Context。
 *
 * 形参纪律：标题状态 + 关闭回调 + 平台槽；不接 Context / ViewModel / SP / DAO / 位图。
 *
 * @param title 标题栏文案
 * @param onClose 关闭弹窗
 * @param webSlot 宿主注入的 WebView 互操作槽（AndroidView）
 */
@Composable
fun WebViewContainer(
    title: String,
    onClose: () -> Unit,
    webSlot: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay),
        contentAlignment = Alignment.Center,
    ) {
        DialogPanel(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f),
            // 自带 fillMaxHeight + weight 的 Web 视图区：退出默认限高滚动，避免子级拿到无限高约束。
            scrollable = false,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        title,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 17.sp,
                            fontFamily = InkFonts.composeTitleFamily,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    DialogGhostButton(stringResource(R.string.close), onClick = onClose)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    webSlot()
                }
            }
        }
    }
}
