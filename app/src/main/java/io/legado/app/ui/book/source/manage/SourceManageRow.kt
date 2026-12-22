package io.legado.app.ui.book.source.manage

import android.net.Uri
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookSourceCheckState
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.model.Debug
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinPalette

/**
 * 落文 · 书源管理列表行（绢帛卡 + 暖金描边；替代旧 BookSourceAdapter / item_book_source.xml）。
 *
 * 行内信息与旧适配器逐项对齐：名称(分组)、域名归组标题、启用开关、发现角标、JS 角标、
 * 校验状态 / 实时校验文案、书架引用数、更多操作入口。点击热区 ≥48dp；颜色只取当前皮肤
 * [LocalSkin] 色板槽位，不内联 hex；禁用态不靠整行透明度表达，改由字色 / 轨道 / 描边分级区分。
 * 圆角 / 间距 / 线宽等几何档位仍收口 [ComponentTokens]，本件不另起私有数值。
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
    // 皮肤色板组合期只读一次：底色 / 描边 / 文字随当前皮肤走；LocalSkin 是 CompositionLocal，只能在组合期求值里读，不进普通方法。
    val palette = LocalSkin.current.palette
    Column(modifier.fillMaxWidth()) {
        if (showHostHeader) {
            BasicTextLine(
                text = hostLabel,
                style = TextStyle(
                    // 分组标题取副文茶褐槽 textSecondary，与列表分组层级口径一致。
                    color = Color(palette.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                    fontWeight = FontWeight.Medium,
                ),
                // 归组标题上下间距走组件库间距档，几何值不内联。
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
                // 行面取浮起纸槽 paperRaised（卡片 / 行浮起面口径），替换旧静态 bgSurface；换肤随当前皮肤走。
                .background(Color(palette.paperRaised))
                .border(
                    width = if (selected) ComponentTokens.borderWidth * 1.5f else ComponentTokens.borderWidth,
                    // 选中态走粗描边槽 strokeStrong；未选中走发丝描边槽 strokeHairline（承接旧 EasternTokens.goldStroke 金 45% 细线职责）。
                    color = if (selected) Color(palette.strokeStrong) else Color(palette.strokeHairline),
                    shape = RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { if (inSelectionMode) onToggleSelect() else onOpenEdit() },
                    // 空选状态下长按本行即勾选首条并进入多选；选择模式内长按同样走 toggle，与点按口径一致。
                    onLongClick = onToggleSelect,
                )
                .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            // 选中态古铜左条：取深金三阶 gold3（承接旧 brandCopper 深金职责），与加粗描边一起区分选中，不依赖整行变色。
            if (selected) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(ComponentTokens.tagRadius))
                        .background(Color(palette.gold3)),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                BasicTextLine(
                    text = source.getDisPlayNameGroup(),
                    style = TextStyle(
                        // 启用取正文墨 textPrimary；禁用退副文 textSecondary，禁用分级只改字色，不压整行透明度。
                        color = if (source.enabled) Color(palette.textPrimary) else Color(palette.textSecondary),
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )

                TagRow(source, showCheckStatus, showBookshelfCount, bookshelfCount, palette)

                // F-16：副行只展示站点域名；完整 URL 收进长按 / 更多菜单，单行省略不折两行。
                val sourceHost = Uri.parse(source.bookSourceUrl).host ?: source.bookSourceUrl
                BasicTextLine(
                    text = sourceHost,
                    style = TextStyle(
                        // 域名 / URL 取三级灰褐 textTertiary，层级低于标题与角标。
                        color = Color(palette.textTertiary),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                    maxLines = 1,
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
    palette: SkinPalette,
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
                palette = palette,
            )
        }
        if (statusLine != null) {
            BasicTextLine(
                text = statusLine,
                style = TextStyle(
                    color = checkStatusColor(source.checkStatus, palette),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 石青小签：surfaceOverlay 底 + tagRadius；禁用态字色退到 tertiary，不压整行透明度。 */
@Composable
private fun TagLabel(text: String, enabled: Boolean, palette: SkinPalette) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            // 小签底取浮层叠色槽 surfaceOverlay（承接旧 bgOverlay 茶玻底职责）。
            .background(Color(palette.surfaceOverlay))
            .padding(horizontal = ComponentTokens.spaceXs, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextLine(
            text = text,
            style = TextStyle(
                // 启用取提示蓝 info（承接旧石青 stoneBlue 提示色职责）；禁用退三级 textTertiary，不压整行透明度。
                color = if (enabled) Color(palette.info) else Color(palette.textTertiary),
                fontSize = 11.sp,
                fontFamily = InkFonts.composeFamily,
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

/**
 * 校验状态落色：纯函数只吃传入的 [SkinPalette] 槽位，不读 CompositionLocal；
 * 状态分支与旧件逐条一致，不在本函数里做换肤之外的语义改动。
 */
private fun checkStatusColor(status: String, palette: SkinPalette): Color = when (status) {
    // 通过取品牌金 gold1（承接旧 brandGold 暖金职责）。
    BookSourceCheckState.PASSED -> Color(palette.gold1)
    // 失败取朱砂强调 accent（承接旧 textAccent 职责）。
    BookSourceCheckState.FAILED -> Color(palette.accent)
    // 不可校验取三级灰褐 textTertiary。
    BookSourceCheckState.UNCHECKABLE -> Color(palette.textTertiary)
    // 其余（待校验）取副文茶褐 textSecondary。
    else -> Color(palette.textSecondary)
}

/** 更多操作入口：承接原长按弹出的单条操作 Sheet；触达区取最小触控档，三点石青灰。 */
@Composable
private fun MoreButton(onClick: () -> Unit) {
    // 三点 glyph 取副文茶褐 textSecondary；组合期读一次色板，不进绘制回调。
    val palette = LocalSkin.current.palette
    InkIconButton(
        onClick = onClick,
        modifier = Modifier.size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(palette.textSecondary)),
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
