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
 * 目录空态：三档文案按 [reason] 区分——
 * 含「搜索 / result」为搜索无结果；含「解析 / parse」为解析失败；其余为尚无目录。
 * 三档均带重试键，点击回调 [onRetry]；空态屏上必有文案与动作，不留空白页。
 */
@Composable
fun TocEmpty(reason: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val message = when {
        reason.contains("搜索") || reason.contains("result", ignoreCase = true) ->
            "搜索无结果，换个关键词试试"
        reason.contains("解析") || reason.contains("parse", ignoreCase = true) ->
            "解析失败，章节尚未成稿"
        else -> "尚无目录"
    }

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
                .border(1.dp, Color(spec.palette.strokeStrong), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "空",
                style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 20.sp),
            )
        }
        BasicText(
            text = message,
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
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
