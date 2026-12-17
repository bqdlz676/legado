package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.LoaderDots

/**
 * 等待遮罩（旧 `dialog_wait` / `WaitDialog` 重写）。
 *
 * 视觉口径：茶玻磨砂遮罩压暗背景；居中是三个竖排云灰小点依次亮灭，600ms 一整圈循环，
 * 不放菊花 / 环形进度（切片-15「加载指示器：三个竖排云灰小点依次亮灭 600ms 循环，不放菊花」）。
 * 点数、循环时长均取自全局 [io.legado.app.ui.components.ComponentPalette]，不在组件内另造数值。
 *
 * 形参纪律：只收提示文案；不接 Context / ViewModel / SP / DAO / 位图。
 *
 * @param message 等待提示文案（旧 `tv_msg`）
 */
@Composable
fun WaitOverlay(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LoaderDots(
                modifier = Modifier.size(44.dp),
                dotSize = 6.dp,
                spacing = 10.dp,
            )
            Spacer(Modifier.height(16.dp))
            BasicText(
                message,
                style = TextStyle(
                    // R78：遮罩压在浅底活动页上，茶褐次级在遮罩浅纸仅 2.43 不达 3.0；前景改深墨（5.55）。
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}
