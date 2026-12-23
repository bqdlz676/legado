package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
 * 图文行族列表项。
 *
 * 归并自旧布局：`item_search`、`item_change_source`、`item_import_book`、
 * `item_download`、`item_rule_sub`、`item_toc_regex`、`item_txt_toc_rule`、`item_rss_source`、
 * `item_highlight_rule`、`item_source_import`、`item_server_select`、`item_popup_action`、
 * `item_rss_read_record`。
 *
 * 骨架：左侧前导（复选 / 单选 / 封面 / 图标）+ 中间文案列（标题 / 副题 / 徽标 / 次级行）+
 * 尾部动作槽位（编辑 / 更多 / 删除 / 对勾 / 播放 / 文本动作）。成员差异只在前导类型、尾部槽位
 * 与次级行数量，骨架唯一。
 */
enum class InfoLeading {
    NONE,
    CHECKBOX,
    RADIO,
    COVER,
    ICON,
}

enum class InfoAction {
    EDIT,
    MORE,
    DELETE,
    CHECK,
    PLAY,
    EXPORT,
    OPEN,
}

/**
 * @param title 主标题。
 * @param subtitle 副题一行（作者 / 状态 / 类型徽标旁注），null 不画。
 * @param lines 次级文案行（末章 / 字数 / 响应时长 / 备注 / 记录链接），逐行 12sp。
 * @param leading 前导控件类型。
 * @param checked 复选 / 单选是否选中。
 * @param switchChecked 尾部开关是否点亮；false 且无开关动作时不画开关槽。
 * @param coverPainter 封面画笔（COVER 用）。
 * @param iconPainter 前导图标画笔（ICON 用）。
 * @param badges 徽标胶囊（分类 / 标签），单行换行。
 * @param actions 尾部动作集合。
 * @param progress 下载 / 导出进度 0f..1f；null 不画进度条。
 * @param actionLabel 文本动作文案（EXPORT / OPEN）；null 文本动作槽留空。
 * @param onRow 整行点击。
 * @param onAction 尾部动作回调。
 * @param onToggle 前导复选 / 单选切换回调。
 * @param onSwitch 尾部开关回调。
 */
@Composable
fun InfoRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    lines: List<String> = emptyList(),
    leading: InfoLeading = InfoLeading.NONE,
    checked: Boolean = false,
    switchChecked: Boolean = false,
    coverPainter: Painter? = null,
    iconPainter: Painter? = null,
    badges: List<String> = emptyList(),
    actions: Set<InfoAction> = emptySet(),
    progress: Float? = null,
    actionLabel: String? = null,
    onRow: () -> Unit = {},
    onAction: (InfoAction) -> Unit = {},
    onToggle: (() -> Unit)? = null,
    onSwitch: (() -> Unit)? = null,
) {
    // J-7 通用触感：图文行轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            // J-11 合并后代：行内信息图不单独播报，整行由标题 / 副标题统一朗读。
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (leading) {
                InfoLeading.CHECKBOX -> LeadingCheck(checked)
                InfoLeading.RADIO -> LeadingRadio(checked)
                InfoLeading.COVER -> CoverSlot(coverPainter)
                InfoLeading.ICON -> LeadingIcon(iconPainter)
                InfoLeading.NONE -> Unit
            }

            Column(
                modifier = Modifier.weight(1f).padding(
                    start = if (leading == InfoLeading.NONE) 0.dp else 10.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BasicText(
                    text = title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!subtitle.isNullOrEmpty()) {
                    BasicText(
                        text = subtitle,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (badges.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        badges.take(3).forEach { badge ->
                            Box(
                                modifier = Modifier
                                    .background(
                                        ComponentTokens.bgSurface,
                                        RoundedCornerShape(ComponentTokens.bubbleRadius),
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                BasicText(
                                    text = badge,
                                    style = TextStyle(
                                        color = ComponentTokens.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                lines.forEach { line ->
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (onSwitch != null) {
                Spacer(Modifier.size(8.dp))
                LeadingSwitch(switchChecked, onSwitch)
            }

            actions.forEach { action ->
                Spacer(Modifier.size(4.dp))
                ActionSlot(action, actionLabel) { onAction(action) }
            }
        }

        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(ComponentTokens.bgSurface, RoundedCornerShape(2.dp)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(ComponentTokens.brandGold, RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

@Composable
private fun LeadingCheck(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .background(
                if (checked) ComponentTokens.textAccent else Color.Transparent,
                RoundedCornerShape(4.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) RowGlyph(RowGlyph.CHECK, Color.White, Modifier.size(14.dp))
    }
}

@Composable
private fun LeadingRadio(checked: Boolean) {
    Box(
        modifier = Modifier.size(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(ComponentTokens.textAccent, androidx.compose.foundation.shape.CircleShape),
            )
        } else {
            Box(
                Modifier
                    .size(20.dp)
                    .background(Color.Transparent, androidx.compose.foundation.shape.CircleShape),
            )
        }
    }
}

@Composable
private fun CoverSlot(painter: Painter?) {
    if (painter != null) {
        androidx.compose.foundation.Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier
                .width(60.dp)
                .height(84.dp)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius)),
        )
    } else {
        Box(
            Modifier
                .width(60.dp)
                .height(84.dp)
                .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.bubbleRadius)),
        )
    }
}

@Composable
private fun LeadingIcon(painter: Painter?) {
    if (painter != null) {
        androidx.compose.foundation.Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun LeadingSwitch(checked: Boolean, onSwitch: () -> Unit) {
    // J-7 通用触感：尾部开关勾选档。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(22.dp)
            .clickable(onClick = {
                hapticCue(HapticCue.CHECK)
                onSwitch()
            })
            .background(
                if (checked) ComponentTokens.brandGold else ComponentTokens.bgSurface,
                androidx.compose.foundation.shape.CircleShape,
            ),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(horizontal = 2.dp)
                .size(18.dp)
                .background(ComponentTokens.bgPage, androidx.compose.foundation.shape.CircleShape),
        )
    }
}

@Composable
private fun ActionSlot(action: InfoAction, label: String?, onClick: () -> Unit) {
    // J-7 通用触感：尾部动作轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    when (action) {
        InfoAction.EXPORT, InfoAction.OPEN -> {
            if (!label.isNullOrEmpty()) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 13.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                    ),
                    modifier = Modifier
                        .clickable(onClick = {
                            hapticCue(HapticCue.TAP)
                            onClick()
                        })
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    maxLines = 1,
                )
            }

        }

        else -> {
            val glyph = when (action) {
                InfoAction.EDIT -> RowGlyph.EDIT
                InfoAction.MORE -> RowGlyph.MORE
                InfoAction.DELETE -> RowGlyph.DELETE
                InfoAction.CHECK -> RowGlyph.CHECK
                InfoAction.PLAY -> RowGlyph.PLAY
                else -> RowGlyph.MORE
            }
            RowGlyph(
                glyph = glyph,
                tint = ComponentTokens.textSecondary,
                modifier = Modifier
                    .size(32.dp)
                    .clickable(onClick = {
                        hapticCue(HapticCue.TAP)
                        onClick()
                    })
                    .padding(6.dp),
            )
        }
    }
}
