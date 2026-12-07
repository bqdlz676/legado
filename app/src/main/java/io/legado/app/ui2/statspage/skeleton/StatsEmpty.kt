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
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 统计页空态：三选一文案 + 重试触点，不允许只画插画不出路。
 *
 * 接受三类 [reason]：
 *  -「还没开始读」：尚无任何阅读记录；
 *  -「数据未同步」：本地记录待与云端合并；
 *  -「该时间段无记录」：当前区间内没有阅读分钟。
 * [reason] 空白时兜底为「还没开始读」。下方始终给「重新同步」按钮，触发 [onRetry]。
 * 颜色取皮肤色板，不硬编码；无数据时本件是唯一可见内容，不留空白屏。
 */
@Composable
fun StatsEmpty(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val headline = reason.ifBlank { DEFAULT_REASON }
    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = headline,
            style = TextStyle(color = Color(spec.palette.textPrimary)),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = emptyHint(headline),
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
                text = "重新同步",
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
        }
    }
}

/** 按空态成因给一句副提示；未匹配到已知文案时给通用兜底。 */
private fun emptyHint(reason: String): String = when (reason) {
    REASON_NO_BOOK -> "翻开第一本书后，这里会记下你的阅读轨迹。"
    REASON_NOT_SYNCED -> "联网后会把本地记录合并到统计里。"
    REASON_NO_RANGE -> "换个区间看看，或稍后再来。"
    else -> "记录整理好后会显示在这里。"
}

private const val DEFAULT_REASON = "还没开始读"
private const val REASON_NO_BOOK = "还没开始读"
private const val REASON_NOT_SYNCED = "数据未同步"
private const val REASON_NO_RANGE = "该时间段无记录"
