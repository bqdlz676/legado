package io.legado.app.ui2.backuppage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.legado.app.ui2.backuppage.state.RestorePreviewUi
import io.legado.app.ui2.backuppage.state.formatBackupBytes
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 备份包信息卡：时间、件数、体积、版本四行；版本不匹配时顶部出暖金警示条。
 *
 * 状态与点击后果：
 *  - [preview] 为待恢复包；[currentVersion] 为当前应用版本，不一致时由
 *    [RestorePreviewUi.mismatchWarning] 出提示，色板取 warn 槽；
 *  - 本卡只读，不发起恢复；点按交上层接线层弹确认。
 */
@Composable
fun RestorePreviewCard(
    preview: RestorePreviewUi,
    currentVersion: String,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val warning = preview.mismatchWarning(currentVersion)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (warning != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(spec.palette.warn).copy(alpha = WARN_BAR_ALPHA), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = warning,
                    style = TextStyle(color = Color(spec.palette.gold1), fontSize = 13.sp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(spec.palette.paperRaised), RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InfoRow("备份时间", preview.createdAt)
            InfoRow("条目数", "${preview.itemCount} 条")
            InfoRow("包体积", formatBackupBytes(preview.totalBytes))
            InfoRow("应用版本", preview.appVersion.ifBlank { "未知" })
        }
    }
}

/** 单行信息：左标签副文案色，右取值主文案色。 */
@Composable
private fun InfoRow(label: String, value: String) {
    val spec = LocalSkin.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 13.sp),
        )
        BasicText(
            text = value,
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp),
        )
    }
}

/** 警示条底色透明度：暖金压在纸面上，不盖过正文。 */
private const val WARN_BAR_ALPHA = 0.16f
