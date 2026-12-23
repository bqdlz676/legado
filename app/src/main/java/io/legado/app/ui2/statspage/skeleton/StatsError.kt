package io.legado.app.ui2.statspage.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 统计页失败态：计算失败 / 断网两套措辞，不共用一段文案。
 *
 * 断网判定：[msg] 含「断网 / 离线 / 网络」任一关键词；标题用 warn 色，副文案说明统计暂存本地。
 * 其余视为计算失败：标题「计算失败」，副文案回显 [msg] 原文。底部给「重试」按钮触发 [onRetry]；
 * 不可重试的失败由接线层决定是否挂载本件。[msg] 空白时兜底「计算失败」，不留空标题。
 * 颜色取皮肤色板，不硬编码。
 */
@Composable
fun StatsError(
    msg: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val offline = OFFLINE_KEYWORDS.any { msg.contains(it) }
    val title = if (offline) "当前断网" else "计算失败"
    val sub = when {
        offline -> "统计暂存本地，联网后点击重试即可合并。"
        msg.isBlank() -> "统计过程出现异常，请稍后重试。"
        else -> msg
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.warn),
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = sub,
            style = TextStyle(color = Color(spec.palette.textSecondary)),
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .background(Color(spec.palette.accent))
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .clickable(onClick = onRetry),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "重试",
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
        }
    }
}

private val OFFLINE_KEYWORDS = listOf("断网", "离线", "网络")
