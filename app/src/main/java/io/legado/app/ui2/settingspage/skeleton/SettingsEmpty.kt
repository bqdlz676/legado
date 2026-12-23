package io.legado.app.ui2.settingspage.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 设置空态（落文语言）：三类成因各有兜底文案，不留只画插画不给出路的空白块。
 *
 * 状态与点击后果：
 *  - [reason] 取三键：`empty` 无可用设置、`read-failed` 读取失败、`search-empty` 搜索无结果；
 *    未知键原样展示，不崩。
 *  - 重试按钮一律走 [onRetry]：读取失败重新拉取，搜索无结果清空关键词，无可用设置回到默认分组。
 */
@Composable
fun SettingsEmpty(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = when (reason) {
        REASON_EMPTY -> "无可用设置"
        REASON_READ_FAILED -> "读取失败，点击重试"
        REASON_SEARCH_EMPTY -> "搜索无结果"
        else -> reason
    }
    Column(
        modifier = modifier
            .background(ComponentTokens.bgPage)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 15.sp),
        )
        InkButton(
            text = "重试",
            onClick = onRetry,
            variant = InkButtonVariant.PRIMARY,
        )
    }
}

/** 无可用设置：分组为空或尚未载入任何条目。 */
const val REASON_EMPTY = "empty"

/** 读取失败：拉取设置分组出错，重试重新拉取。 */
const val REASON_READ_FAILED = "read-failed"

/** 搜索无结果：关键词未命中任何标题 / 副标题，重试清空关键词。 */
const val REASON_SEARCH_EMPTY = "search-empty"
