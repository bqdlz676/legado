package io.legado.app.ui2.importpage.skeleton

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
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 导入页空态：三选一文案 + 重试触点，不允许只画插画不出路。
 *
 * 接受三类 [reason]：
 *  - [REASON_NO_PICK]：还没选文件；
 *  - [REASON_NO_TXT]：没有可导入的 txt；
 *  - [REASON_EMPTY_DIR]：该目录为空。
 * [reason] 空白时兜底为「还没选文件」。下方始终给「重新选择」按钮，触发 [onRetry]。
 * 颜色取皮肤色板，不硬编码；无数据时本件是唯一可见内容，不留空白屏。
 */
@Composable
fun ImportEmpty(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val headline = reason.ifBlank { REASON_NO_PICK }
    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = headline,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 16.sp * spec.type.scale,
            ),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = emptyHint(headline),
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 13.sp * spec.type.scale,
            ),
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
                text = "重新选择",
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
        }
    }
}

/** 按空态成因给一句副提示；未匹配到已知文案时给通用兜底。 */
private fun emptyHint(reason: String): String = when (reason) {
    REASON_NO_PICK -> "从下方入口挑一个来源，或粘贴链接 / 文本片段。"
    REASON_NO_TXT -> "放宽文件名正则，或换个目录再扫一次。"
    REASON_EMPTY_DIR -> "目录里暂时没有可读书籍，换个位置看看。"
    else -> "整理好后会显示在这里。"
}

const val REASON_NO_PICK = "还没选文件"
const val REASON_NO_TXT = "没有可导入的 txt"
const val REASON_EMPTY_DIR = "该目录为空"
