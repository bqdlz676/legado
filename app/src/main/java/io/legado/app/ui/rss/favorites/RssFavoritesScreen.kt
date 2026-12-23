package io.legado.app.ui.rss.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.RssStar
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold

/**
 * 落文 · 收藏夹（Compose 自绘壳）。
 *
 * 对应旧 `RssFavoritesActivity` + `RssFavoritesAdapter`：
 * 分组横滑 chips + 书卷条目列表；条目点击进阅读，长按删除；顶栏动作删当前分组 / 清空收藏。
 *
 * 兜底：分组为空或条目为空 → 空态文案，不允许空白崩屏。
 * 图片口径：缩略图暂走素绢占位块（与详情 `CoverPane` 同口径，第三方图片库接线留待后续图层）。
 */
@Composable
fun RssFavoritesScreen(
    title: String,
    groups: List<String>,
    currentGroup: String,
    stars: List<RssStar>,
    deleteGroupLabel: String,
    deleteAllLabel: String,
    onBack: () -> Unit,
    onGroupSelect: (String) -> Unit,
    onRead: (RssStar) -> Unit,
    onDelete: (RssStar) -> Unit,
    onDeleteGroup: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    ToolPageScaffold(
        title = title,
        onBack = onBack,
        actions = listOf(
            ToolAction(label = deleteGroupLabel, onClick = onDeleteGroup, danger = true),
            ToolAction(label = deleteAllLabel, onClick = onDeleteAll, danger = true),
        ),
    ) {
        Column(Modifier.fillMaxSize()) {
            if (groups.size > 1) {
                GroupChips(
                    groups = groups,
                    currentGroup = currentGroup,
                    onSelect = onGroupSelect,
                )
                Spacer(Modifier.height(ComponentTokens.spaceXs))
            }
            if (stars.isEmpty()) {
                InkEmptyState(message = "暂无收藏", modifier = Modifier.fillMaxWidth())
            } else {
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(stars, key = { it.link.ifBlank { it.title } }) { star ->
                        StarRow(
                            star = star,
                            onClick = { onRead(star) },
                            onLongClick = { onDelete(star) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupChips(
    groups: List<String>,
    currentGroup: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        groups.forEach { group ->
            val selected = group == currentGroup
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                    .background(if (selected) ComponentTokens.bgOverlay else ComponentTokens.bgSurface)
                    .combinedClickable(
                        enabled = true,
                        onClick = { onSelect(group) },
                        onLongClick = {},
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = group,
                    style = TextStyle(
                        // R78：选中遮罩落在浅纸背板上，朱砂 1.61 不达 3.0；选中标签改深墨（遮罩浅纸 5.55），未选保持茶褐次级。
                        color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

@Composable
private fun StarRow(
    star: RssStar,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThumbnailPlaceholder(title = star.title)
        Spacer(Modifier.width(ComponentTokens.spaceSm))
        Column(Modifier.weight(1f)) {
            androidx.compose.foundation.text.BasicText(
                text = star.title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            if (!star.pubDate.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                androidx.compose.foundation.text.BasicText(
                    text = star.pubDate!!,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ThumbnailPlaceholder(title: String) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = title.firstOrNull()?.toString() ?: "·",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 20.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
