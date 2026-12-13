package io.legado.app.ui.book.source.manage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookSourceCheckState
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.model.Debug
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkMotion
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.motion.InkMotion

/**
 * 落文 · 书源管理列表行（绢帛卡 + 暖金描边；替代旧 BookSourceAdapter / item_book_source.xml）。
 *
 * 行内信息与旧适配器逐项对齐：名称(分组)、域名归组标题、启用开关、发现角标、JS 角标、
 * 校验状态 / 实时校验文案、书架引用数、更多操作入口。点击热区 ≥48dp；颜色只取既有 token，
 * 不内联 hex。禁用态不靠整行透明度表达，改由字色 / 轨道 / 描边分级区分。
 */
@Composable
fun SourceManageRow(
    source: BookSourcePart,
    selected: Boolean,
    inSelectionMode: Boolean,
    showHostHeader: Boolean,
    hostLabel: String,
    showCheckStatus: Boolean,
    showBookshelfCount: Boolean,
    bookshelfCount: Int,
    onToggleSelect: () -> Unit,
    onOpenEdit: () -> Unit,
    onToggleEnable: (Boolean) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        if (showHostHeader) {
            BasicTextLine(
                text = hostLabel,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(start = ComponentTokens.spaceSm, top = ComponentTokens.spaceSm, bottom = ComponentTokens.spaceXs),
            )
        }

        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        // 按压微缩：近临界阻尼，松手即回正，不留可见过冲（InkMotion.pressSpring 口径）。
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.985f else 1f,
            animationSpec = InkMotion.pressSpring(),
            label = "sourceRowPress",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    width = if (selected) ComponentTokens.borderWidth * 1.5f else ComponentTokens.borderWidth,
                    color = if (selected) ComponentTokens.brandGold else EasternTokens.goldStroke,
                    shape = RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { if (inSelectionMode) onToggleSelect() else onOpenEdit() },
                    onLongClick = onMore,
                )
                .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            // 选中态古铜左条：与加粗暖金描边一起区分选中，不依赖整行变色。
            if (selected) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(ComponentTokens.tagRadius))
                        .background(ComponentTokens.brandCopper),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                BasicTextLine(
                    text = source.getDisPlayNameGroup(),
                    style = TextStyle(
                        color = if (source.enabled) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )

                TagRow(source, showCheckStatus, showBookshelfCount, bookshelfCount)

                BasicTextLine(
                    text = source.bookSourceUrl,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                    maxLines = 2,
                )
            }

            InkSwitch(checked = source.enabled, onToggle = onToggleEnable)
            MoreButton(onClick = onMore)
        }
    }
}

/** 角标 / 状态行：JS、发现、书架引用数走石青小签；校验状态按状态色落字。 */
@Composable
private fun TagRow(
    source: BookSourcePart,
    showCheckStatus: Boolean,
    showBookshelfCount: Boolean,
    bookshelfCount: Int,
) {
    val badges = mutableListOf<String>()
    if (source.hasJs) badges += stringResource(R.string.js_source_badge)
    if (source.hasExploreUrl) {
        badges += if (source.enabledExplore) {
            stringResource(R.string.tag_explore_enabled)
        } else {
            stringResource(R.string.tag_explore_disabled)
        }
    }
    if (showBookshelfCount) {
        badges += stringResource(R.string.source_bookshelf_count, bookshelfCount)
    }
    val statusLine = checkStatusLine(source, showCheckStatus)

    Row(
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            TagLabel(
                text = badge,
                enabled = source.enabled,
            )
        }
        if (statusLine != null) {
            BasicTextLine(
                text = statusLine,
                style = TextStyle(
                    color = checkStatusColor(source.checkStatus),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

/** 石青小签：bgOverlay 底 + tagRadius；禁用态字色退到 tertiary，不压整行透明度。 */
@Composable
private fun TagLabel(text: String, enabled: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            .background(ComponentTokens.bgOverlay)
            .padding(horizontal = ComponentTokens.spaceXs, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextLine(
            text = text,
            style = TextStyle(
                color = if (enabled) ComponentTokens.stoneBlue else ComponentTokens.textTertiary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Serif,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun checkStatusLine(source: BookSourcePart, showCheckStatus: Boolean): String? {
    val liveMsg = if (Debug.isChecking) Debug.debugMessageMap[source.bookSourceUrl].orEmpty() else ""
    if (liveMsg.isNotEmpty()) return liveMsg
    if (!showCheckStatus) return null
    val status = when (source.checkStatus) {
        BookSourceCheckState.PASSED -> stringResource(R.string.source_check_passed)
        BookSourceCheckState.FAILED -> stringResource(R.string.source_check_failed)
        BookSourceCheckState.UNCHECKABLE -> stringResource(R.string.source_check_uncheckable)
        else -> stringResource(R.string.source_check_needed)
    }
    return if (source.checkDetail.isBlank()) status else "$status：${source.checkDetail}"
}

private fun checkStatusColor(status: String): Color = when (status) {
    BookSourceCheckState.PASSED -> ComponentTokens.brandGold
    BookSourceCheckState.FAILED -> ComponentTokens.textAccent
    BookSourceCheckState.UNCHECKABLE -> ComponentTokens.textTertiary
    else -> ComponentTokens.textSecondary
}

/** 更多操作入口：40dp 触达区，三点石青灰。 */
@Composable
private fun MoreButton(onClick: () -> Unit) {
    val gesture = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .combinedClickable(
                interactionSource = gesture,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ComponentTokens.textSecondary),
                )
            }
        }
    }
}

/** 轻量文本行：统一 Serif / 字族与省略口径，避免散落 TextStyle。 */
@Composable
private fun BasicTextLine(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
