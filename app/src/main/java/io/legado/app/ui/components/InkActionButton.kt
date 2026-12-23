package io.legado.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.motion.InkMotion

/**
 * 墨触动作钮（组件库共享件，ui/main/chrono、ui/map/inspect、ui/map/replay、ui/main/battle 复用）。
 *
 * 口径与同仓 `MapShellChrome` 的可达性基准一致：
 *  - 最小可点热区 48dp（[ComponentSystemParams.MIN_TOUCH_TARGET_DP] 档），用 heightIn 不用死高，
 *    200% 字号下不裁字形；
 *  - 读屏角色 = [Role.Button]，动作名走 [contentDescription]，不把「← / ◀ / ▶ / ⏸」当文案念；
 *  - 按压走 [InkMotion.pressSpring] 微缩放，不挂 Material ripple；
 *  - 色值只取 [ComponentTokens]，可选矢量图标随次级墨色 tint，不另造色值。
 *
 * @param label 动作名（读屏名与正文一致）
 * @param onClick 点击回调
 * @param enabled 禁用态：手势闸阻止回调，视觉压次级档
 * @param iconRes 可选前置矢量图标；null 时只出文字
 */
@Composable
fun InkActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes iconRes: Int? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "ink-action-button-press",
    )
    // J-7 通用触感：动作钮轻击档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = {
                    hapticCue(HapticCue.TAP)
                    onClick()
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ComponentTokens.textSecondary),
                    modifier = Modifier.size(20.dp),
                )
            }
            BasicText(
                text = label,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = ComponentTokens.fontSize13,
                    fontFamily = InkFonts.composeFamily,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 墨触文字链接：透明底的可点文字，口径同 [InkActionButton]（48dp 热区 + 按钮角色 + 读屏名）。
 * 浅底上的金色前景取加深金变体 [ComponentTokens.brandGoldDeep]，主品牌金只留作图形 / 描边 / 填充。
 */
@Composable
fun InkTextLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "ink-text-link-press",
    )
    // J-7 通用触感：文字链接轻击档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = {
                    hapticCue(HapticCue.TAP)
                    onClick()
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.brandGoldDeep,
                fontSize = ComponentTokens.fontSize13,
                fontFamily = InkFonts.composeFamily,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
