package io.legado.app.ui.components.list

import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 单行文本族列表项。
 *
 * 归并自旧布局：`item_1line_text_and_close`、`item_1line_text_and_del`、
 * `item_text_common`、`item_log`、`item_login_label`。骨架：一行主文 + 可选尾部动作槽位。
 *
 * 成员差异只在尾部槽位（无 / 关闭 / 删除）与是否独立成段（下拉项 / 日志行 / 登录标签），
 * 字号、行距、颜色全部走 [ComponentTokens] 令牌，组件内不抄裸色值。
 */
enum class PlainTrailing {
    /** 无尾部槽位（纯文本行）。 */
    NONE,

    /** 尾部关闭槽位（旧 `ic_baseline_close`）。 */
    CLOSE,

    /** 尾部删除槽位（旧 `ic_clear_all`）。 */
    DELETE,
}

/**
 * @param label 主文案；空串由宿主兜底空态，组件不抛异常。
 * @param trailing 尾部槽位类型。
 * @param trailingPainter 尾部图标画笔；null 时槽位留空（快照态常用）。
 * @param standalone 独立文本段：不画行 ripple、纵向留白按标签行口径。
 * @param centered 文本居中（旧 `item_text_common` 居中口径）。
 * @param onClick 整行点击。
 * @param onTrailing 尾部槽位点击；null 表示尾部不可点。
 */
@Composable
fun PlainTextRow(
    label: String,
    modifier: Modifier = Modifier,
    trailing: PlainTrailing = PlainTrailing.NONE,
    trailingPainter: Painter? = null,
    standalone: Boolean = false,
    centered: Boolean = false,
    onClick: () -> Unit = {},
    onTrailing: (() -> Unit)? = null,
) {
    // J-7 通用触感：文本行 / 尾部槽位轻击档；空回调被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (standalone) {
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                } else {
                    Modifier
                        .clickable(onClick = {
                            hapticCue(HapticCue.TAP)
                            onClick()
                        })
                        // J-11 合并后代：整行由标题文本统一朗读。
                        .semantics(mergeDescendants = true) {}
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
    ) {
        Box(Modifier.weight(1f)) {
            BasicText(
                text = label,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    fontWeight = FontWeight.Normal,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (trailing != PlainTrailing.NONE) {
            Spacer(Modifier.size(8.dp))
            val painter = trailingPainter
            if (painter != null) {
                androidx.compose.foundation.Image(
                    painter = painter,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ComponentTokens.textSecondary),
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(enabled = onTrailing != null) {
                            hapticCue(HapticCue.TAP)
                            onTrailing?.invoke()
                        },
                )
            }
        }
    }
}
