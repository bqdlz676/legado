package io.legado.app.ui2.settingspage.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * 设置保存失败错误态：展示错误说明，并提示草稿已保留。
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
    val spec = LocalSkin.current
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = msg,
            style = TextStyle(color = Color(spec.palette.warn), fontSize = 15.sp),
        )
        BasicText(
            text = "草稿已保留，重试不会丢失未保存改动",
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
        )
        Box(
            Modifier
                .background(Color(spec.palette.accent), RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clickable(onClick = onRetry),
        ) {
            BasicText(
                text = "重试保存",
                style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp),
            )
        }
    }
}
