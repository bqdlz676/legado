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
 * 设置保存失败错误态（落文语言）：展示错误说明，并提示草稿已保留。
 *
 * 状态与点击后果：
 *  - [msg] 是失败原因（如「保存失败，配置未写入」）；
 *  - 重试经 [onRetry] 重新提交，未保存改动仍在草稿里，重试不丢；
 *  - 本件不清理草稿，清理动作由上层在保存成功后执行。
 */
@Composable
fun SettingsError(
    msg: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(ComponentTokens.bgPage)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = msg,
            style = TextStyle(color = ComponentTokens.textAccent, fontSize = 15.sp),
        )
        androidx.compose.foundation.text.BasicText(
            text = "草稿已保留，重试不会丢失未保存改动",
            style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
        )
        InkButton(
            text = "重试保存",
            onClick = onRetry,
            variant = InkButtonVariant.PRIMARY,
        )
    }
}
