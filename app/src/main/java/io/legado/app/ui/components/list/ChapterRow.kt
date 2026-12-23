package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
 * 章节目录族列表项。
 *
 * 归并自旧布局：`item_chapter_list`（目录行：锁标 + 标题 + 时间 / 字数 + 尾部动作）、
 * `item_video_chapter`（100×50 章节卡）、`item_video_chapter_volume`（80×40 分卷卡）。
 * 后两件是同骨架的紧凑卡片变体，尺寸 / 字号由枚举区分。
 */
enum class ChapterVariant {
    /** 目录列表行（旧 `item_chapter_list`）。 */
    LIST,

    /** 视频章节卡 100×50（旧 `item_video_chapter`）。 */
    VIDEO_CHIP,

    /** 视频分卷卡 80×40（旧 `item_video_chapter_volume`）。 */
    VIDEO_VOLUME,
}

/**
 * @param title 章节名。
 * @param variant 列表 / 紧凑卡变体。
 * @param tag 时间 / 标签副行，null 不画。
 * @param wordCount 字数副行，null 不画。
 * @param locked 锁标（VIP 章节）是否点亮。
 * @param cached 缓存标记是否点亮。
 * @param checked 尾部对勾是否点亮。
 * @param expandable 是否带分卷展开箭头。
 * @param onRow 整行点击。
 * @param onExpand 展开箭头点击；null 箭头不可点。
 */
@Composable
fun ChapterRow(
    title: String,
    modifier: Modifier = Modifier,
    variant: ChapterVariant = ChapterVariant.LIST,
    tag: String? = null,
    wordCount: String? = null,
    locked: Boolean = false,
    cached: Boolean = false,
    checked: Boolean = false,
    expandable: Boolean = false,
    onRow: () -> Unit = {},
    onExpand: (() -> Unit)? = null,
) {
    when (variant) {
        ChapterVariant.LIST -> ListChapterRow(
            title = title,
            tag = tag,
            wordCount = wordCount,
            locked = locked,
            cached = cached,
            checked = checked,
            expandable = expandable,
            modifier = modifier,
            onRow = onRow,
            onExpand = onExpand,
        )

        ChapterVariant.VIDEO_CHIP -> VideoChip(
            title = title,
            width = 100.dp,
            height = 50.dp,
            fontSize = 12.sp,
            modifier = modifier,
            onRow = onRow,
        )

        ChapterVariant.VIDEO_VOLUME -> VideoChip(
            title = title,
            width = 80.dp,
            height = 40.dp,
            fontSize = 11.sp,
            modifier = modifier,
            onRow = onRow,
        )
    }
}

@Composable
private fun ListChapterRow(
    title: String,
    tag: String?,
    wordCount: String?,
    locked: Boolean,
    cached: Boolean,
    checked: Boolean,
    expandable: Boolean,
    modifier: Modifier,
    onRow: () -> Unit,
    onExpand: (() -> Unit)?,
) {
    // J-7 通用触感：目录行轻击档；空回调被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (locked) {
            RowGlyph(
                glyph = RowGlyph.LOCK,
                tint = ComponentTokens.textSecondary,
                modifier = Modifier.size(20.dp).padding(end = 8.dp),
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = title,
                // 章节标题走 TITLE 角色；15sp 为列表行既有字号覆盖。
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.TITLE,
                    ComponentTokens.textPrimary,
                    sizeSp = 15f,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!tag.isNullOrEmpty() || !wordCount.isNullOrEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!tag.isNullOrEmpty()) {
                        BasicText(
                            text = tag,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!wordCount.isNullOrEmpty()) {
                        BasicText(
                            text = wordCount,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (cached || checked) {
            RowGlyph(
                glyph = RowGlyph.CHECK,
                tint = ComponentTokens.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        if (expandable) {
            Spacer(Modifier.size(4.dp))
            RowGlyph(
                glyph = RowGlyph.EXPAND,
                tint = ComponentTokens.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(enabled = onExpand != null) {
                        hapticCue(HapticCue.TAP)
                        onExpand?.invoke()
                    },
            )
        }
    }
}

@Composable
private fun VideoChip(
    title: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier,
    onRow: () -> Unit,
) {
    // J-7 通用触感：视频章节卡轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = fontSize,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
