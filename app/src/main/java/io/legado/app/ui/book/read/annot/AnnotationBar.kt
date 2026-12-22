package io.legado.app.ui.book.read.annot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.legado.app.help.annot.ANNOTATION_BAR_FADE_MS
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 阅读页章句注释壳层（规格 §8「注释 / 批注播放」UI 件）。
 *
 * 三件：右上角「注」图标（灰 = 本章无注 / 石青 = 有注可开）、底部注释条（磨砂纸白底 +
 * 金线上边 + 12sp 墨色横排注文）、长按弹出的注本多选小面板。配色只取 [LocalSkin] 皮肤板
 * 与 [ComponentTokens]，不写裸 hex；动效时长唯一真源 [ANNOTATION_BAR_FADE_MS]。
 *
 * 〔引擎边界〕本层不读排版实体；当前偏移命中结果由宿主解析后经状态件回灌，注文关键词点击
 * 仍走既有 [io.legado.app.help.annot.AnnotationKeywordRouter]，本层不另造气泡协议。
 */

// ── 度量常量（既有 token 无对应档位，集中在此具名并注释，不在调用处写裸 dp / sp） ──

/** 注释条高度 40dp：规格 §8「毛玻璃底 40dp 高」；组件库高度阶梯无此窄条档，保留具名私有。 */
private val AnnotationBarHeight: Dp = 40.dp

/** 条体注文字号：转发组件库 fontSize12 档，不在本件另写 sp 字面量。 */
private val AnnotationBarTextSize: TextUnit = ComponentTokens.fontSize12

/** 图标单字标签字号：转发组件库 fontSize13 档（对齐顶栏既有 13sp 标签档）。 */
private val AnnotationIconTextSize: TextUnit = ComponentTokens.fontSize13

/** 面板条目勾选圆点直径：转发组件库 spaceMd（8dp）间距档。 */
private val AnnotationDotSize: Dp = ComponentTokens.spaceMd

/** 面板最大宽度：长注本名不顶破屏心；组件库宽度阶梯无此窄面板档，保留具名私有。 */
private val AnnotationPanelMaxWidth: Dp = 168.dp

/**
 * 右上角「注」图标。
 *
 * @param enabled 注释条已开启态。
 * @param hasNote 本章是否有注释数据；false 置灰（三级墨色），true 取石青。
 * @param onClick 点按：开 / 关注释条。
 * @param onLongClick 长按：开合注本选择面板。
 */
@Composable
fun AnnotationCornerIcon(
    enabled: Boolean,
    hasNote: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    val iconColor = when {
        !hasNote -> Color(palette.textTertiary)
        enabled -> ComponentTokens.stoneBlue
        else -> ComponentTokens.stoneBlue.copy(alpha = 0.55f)
    }
    InkIconButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.semantics { this.contentDescription = "注释" },
    ) {
        BasicText(
            text = "注",
            style = TextStyle(
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                fontSize = AnnotationIconTextSize,
                color = iconColor,
            ),
        )
    }
}

/**
 * 底部注释条：磨砂纸白底 + 金线上边，横排 12sp 墨色注文。
 *
 * 偏移轮替节奏（规格 §8）：新偏移 → 条体 [ANNOTATION_BAR_FADE_MS] 淡出 → 宿主解析新注 →
 * 同长淡入；条内注文替换走 [Crossfade] 同长交叉渐变。无注文时整条不进组合树。
 *
 * @param text 已拼接注文；空串不渲染。
 * @param visible 总开关在场态（无注文时即使在场也收起）。
 * @param onTextClick 点注文：交宿主走既有关键词词典链路。
 */
@Composable
fun AnnotationBottomBar(
    text: String,
    visible: Boolean,
    onTextClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible && text.isNotBlank(),
        enter = fadeIn(tween(ANNOTATION_BAR_FADE_MS)),
        exit = fadeOut(tween(ANNOTATION_BAR_FADE_MS)),
        modifier = modifier,
    ) {
        val palette = LocalSkin.current.palette
        val shape = RoundedCornerShape(
            topStart = ComponentTokens.sheetRadius,
            topEnd = ComponentTokens.sheetRadius,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(AnnotationBarHeight)
                .frostGlass(shape = shape)
                // 磨砂保底 tint：与顶栏 / 底工具条同一 0.72 表面透明度，深色皮肤不留浅色割裂块。
                .background(ComponentTokens.bgSurface.copy(alpha = 0.72f), shape),
        ) {
            // 金线上边：描金一阶 gold1，线宽复用组件库 borderWidth。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ComponentTokens.borderWidth)
                    .background(Color(palette.gold1)),
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = ComponentTokens.spaceMd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Crossfade(
                    targetState = text,
                    animationSpec = tween(ANNOTATION_BAR_FADE_MS),
                ) { current ->
                    BasicText(
                        text = current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                            fontSize = AnnotationBarTextSize,
                            color = Color(palette.textPrimary),
                        ),
                        modifier = Modifier.clickable(onClick = onTextClick),
                    )
                }
            }
        }
    }
}

/**
 * 注本多选小面板：长按「注」图标弹出；条目点按勾选 / 反勾选，再点注文条目不收起面板。
 *
 * @param available 可用注本标签（去重保序）。
 * @param selected 已勾选标签；空集表示全选。
 * @param onToggle 勾选状态翻转回调。
 */
@Composable
fun AnnotationEditionPanel(
    available: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(ANNOTATION_BAR_FADE_MS)),
        exit = fadeOut(tween(ANNOTATION_BAR_FADE_MS)),
        modifier = modifier,
    ) {
        val palette = LocalSkin.current.palette
        FrostPanel {
            Column(
                modifier = Modifier
                    .widthIn(max = AnnotationPanelMaxWidth)
                    .padding(vertical = ComponentTokens.spaceSm),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                if (available.isEmpty()) {
                    PanelRow(label = "本章暂无注本", checked = false, onToggle = null)
                } else {
                    available.forEach { label ->
                        PanelRow(
                            label = label,
                            checked = label in selected || selected.isEmpty(),
                            onToggle = { onToggle(label) },
                        )
                    }
                }
            }
        }
    }
}

/** 单条注本行：圆点勾选标记 + 注本名；无勾选回调时为纯展示行。 */
@Composable
private fun PanelRow(
    label: String,
    checked: Boolean,
    onToggle: (() -> Unit)?,
) {
    val palette = LocalSkin.current.palette
    val action = onToggle
    Row(
        modifier = Modifier
            .then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        Box(
            modifier = Modifier
                .size(AnnotationDotSize)
                .background(
                    if (checked) ComponentTokens.stoneBlue else Color(palette.textTertiary),
                    RoundedCornerShape(AnnotationDotSize / 2),
                ),
        )
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                fontSize = AnnotationBarTextSize,
                color = Color(palette.textPrimary),
            ),
        )
    }
}
