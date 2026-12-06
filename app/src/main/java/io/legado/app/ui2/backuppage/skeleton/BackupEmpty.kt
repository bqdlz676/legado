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
 * 备份空态：三类成因各有兜底文案，不留只画插画不给出路的空白块。
 *
 * 状态与点击后果：
 *  - [reason] 取三键：[REASON_NO_BACKUP] 尚无备份、[REASON_FILE_MISSING] 文件缺失、
 *    [REASON_SCOPE_EMPTY] 未勾选范围；未知键原样展示，不崩；
 *  - 重试按钮一律走 [onRetry]：尚无备份回到范围选择，文件缺失重新扫描目录，
 *    范围为空回到范围列表勾选项。
 */
@Composable
fun BackupEmpty(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val text = when (reason) {
        REASON_NO_BACKUP -> "还没有备份，生成第一份备份吧"
        REASON_FILE_MISSING -> "备份文件缺失或已被移动"
        REASON_SCOPE_EMPTY -> "请先勾选要备份的范围"
        else -> reason
    }
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 15.sp),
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

/** 尚无备份：历史列表为空，引导生成首份。 */
const val REASON_NO_BACKUP = "no-backup"

/** 备份文件缺失：目录扫描到记录但实体文件已被移动或删除。 */
const val REASON_FILE_MISSING = "file-missing"

/** 范围全空：六个开关都未勾选，不允许发起备份。 */
const val REASON_SCOPE_EMPTY = "scope-empty"
