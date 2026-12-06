package io.legado.app.ui2.backuppage.skeleton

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
 * 备份 / 恢复错误态：三类失败各有措辞，并提示草稿与已选范围保留。
 *
 * 状态与点击后果：
 *  - [reason] 取三键：[ERR_STORAGE] 空间不足、[ERR_CHECKSUM] 校验失败、[ERR_VERSION] 版本不兼容；
 *    未知键回退通用失败文案，不崩；
 *  - 重试经 [onRetry] 重新发起；已选范围与未完成包在重试路径上保留，本件不清理。
 */
@Composable
fun BackupError(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val text = when (reason) {
        ERR_STORAGE -> "存储空间不足，请清理后重试"
        ERR_CHECKSUM -> "备份校验失败，文件可能已损坏"
        ERR_VERSION -> "备份版本不兼容，无法恢复"
        else -> "操作失败，请重试"
    }
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = Color(spec.palette.warn), fontSize = 15.sp),
        )
        BasicText(
            text = "已选范围保留，重试不会丢失勾选",
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
        )
        Box(
            Modifier
                .background(Color(spec.palette.accent), RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clickable(onClick = onRetry),
        ) {
            BasicText(
                text = "重试",
                style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp),
            )
        }
    }
}

/** 空间不足：写入前余量低于包体积估算，先清理再重试。 */
const val ERR_STORAGE = "storage"

/** 校验失败：备份包摘要 / 压缩完整性未过，文件损坏或被截断。 */
const val ERR_CHECKSUM = "checksum"

/** 版本不兼容：备份包所属应用版本与当前版本跨主版本，拒绝恢复。 */
const val ERR_VERSION = "version"
