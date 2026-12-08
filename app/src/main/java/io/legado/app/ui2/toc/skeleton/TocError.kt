package io.legado.app.ui2.toc.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 目录错误态：主文案取 [msg]（空白原因回落兜底句），附离线目录提示——
 * 断网时本地已缓存的目录仍可回看；重试键点击回调 [onRetry]。
 * 错误态不隐藏原因：[msg] 原文上屏，仅做空白兜底，不吞异常信息。
 */
@Composable
fun TocError(msg: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val message = msg.ifBlank { "网络断开，暂时拉取不到目录" }

    Column(
        modifier = modifier
            .background(Color(spec.palette.paperBase))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .background(Color(spec.palette.paperRaised), CircleShape)
                .border(1.dp, Color(spec.palette.warn), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "!",
                style = TextStyle(color = Color(spec.palette.warn), fontSize = 22.sp),
            )
        }
        BasicText(
            text = message,
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
        )
        BasicText(
            text = "离线缓存的目录可在书架长按回看",
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
        )
        Box(
            Modifier
                .background(Color(spec.palette.paperRaised), CircleShape)
                .border(1.dp, Color(spec.palette.gold1), CircleShape)
                .clickable(onClick = onRetry)
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            BasicText(
                text = "重试",
                style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp),
            )
        }
    }
}
