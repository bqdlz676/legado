package io.legado.app.ui.map

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui2.skin.compose.LocalSkin

/** 顶栏返回件：按压微缩放 + 金辉泛色，不挂 Material ripple；热区与读屏名保留。 */
@Composable
internal fun ShellBackButton(onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "map-shell-back-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "map-shell-back-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onBack,
            )
            // 读屏念「←」是没有意义的字符；这里给它一个动作名。
            .semantics { contentDescription = "返回" }
            .padding(end = ComponentTokens.spaceLg, top = ComponentTokens.spaceLg, bottom = ComponentTokens.spaceLg),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "←",
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 18.sp,
            ),
        )
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
    }
}

/** 视图切换 chip（五槽共用）：暖金选中 / 茶褐未选；高频点选走气泡弹簧高亮。 */
@Composable
internal fun ShellChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    // 读屏前缀：同一个 chip 组件既用于「视图」也用于「中国/世界区」，
    // 若都念成「视图中国」，视障用户会以为存在一个叫「中国」的视图。
    prefix: String = "视图",
    // 可选前置图标：仅 2D/3D/地球仪三枚 MAP_MODES 传入；null 时保持原纯文字 chip，可点区域与字号不变。
    iconRes: Int? = null,
) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val chipAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = shellSpring(),
        label = "map-shell-chip-alpha",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "map-shell-chip-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "map-shell-chip-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            // 48dp 高热区：10dp 内距在 14sp 下只有 32dp 左右可点，小屏点不中。
            // 用 heightIn 不用 height：200% 字号时文字涨到 28sp，死高会裁员字形上半截。
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics {
                // 读屏要能念出「这是哪个槽、现在是不是当前槽」；只说名字，用户不知道自己切没切过去。
                contentDescription = if (active) "$prefix$label·当前" else "$prefix$label"
                if (active) selected = true
            }
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(
                Color(palette.gold1).copy(alpha = 0.08f + 0.20f * chipAlpha),
            )
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .padding(horizontal = ComponentTokens.spaceLg),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    // 图标随选中态取金饰 / 次级墨色，与文字同一档位，不另立色值。
                    colorFilter = ColorFilter.tint(
                        if (active) Color(palette.gold1) else Color(palette.textSecondary)
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            BasicText(
                text = label,
                style = TextStyle(
                    color = if (active) Color(palette.gold1) else Color(palette.textSecondary),
                    // 13sp 破 14sp 字号下限（§4.2.4）：顶栏 chip 也是正文级信息，弱化靠颜色。
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
        // 色弱可辨：选中态除了暖金底色与字色，再压一条 2dp 暖金下划线（形状线索）。
        // 只靠色相差时，红绿色弱用户在浅绢底上分不出「当前槽」和「普通槽」。
        if (active) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .width(16.dp)
                    .height(2.dp)
                    .background(Color(palette.gold1)),
            )
        }
    }
}
