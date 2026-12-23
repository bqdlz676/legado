package io.legado.app.ui.map

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui2.skin.compose.LocalSkin

/** 平面模式启动卡：绢帛茶玻面 + 暖金入口文案，点击拉起既有平面地图 Activity。 */
@Composable
internal fun PlanarLaunchCard(onEnter: () -> Unit, onSwitchGlobe: () -> Unit) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised).copy(alpha = 0.6f))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.space2Xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "平面墨卡托",
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 18.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        Spacer(Modifier.size(ComponentTokens.spaceMd))
        BasicText(
            text = "古今地名舆图 · 瓦片链经 MercatorTilePipeline 收口换算",
            style = TextStyle(
                color = Color(palette.textSecondary),
                // 14sp 是字号下限（切片-27 §4.7.6）：12sp 在 200% 字号下仍偏小，且与正文不同档。
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Spacer(Modifier.size(ComponentTokens.spaceMd))
        // 兜底说明常驻而不是断网才出现：用户点进来之前就该知道平面图依赖在线瓦片，
        // 断网时能主动切地球仪（程序化底图，任何网络状态都成图），不会对着一片灰以为是 bug。
        BasicText(
            text = "平面图依赖在线瓦片；断网可先切「球面」，程序化底图离线也能看",
            style = TextStyle(
                color = Color(palette.textTertiary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Spacer(Modifier.size(ComponentTokens.spaceLg))
        Row(
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 主入口与兜底入口都给 48dp 热区：点不中比没有按钮更伤体感。
            LaunchAction(text = "进入平面地图", primary = true, onClick = onEnter)
            LaunchAction(text = "切到球面", primary = false, onClick = onSwitchGlobe)
        }
    }
}

/** 启动卡上的动作：48dp 热区 + 14sp，主次只差颜色 token，不另造字号档。 */
@Composable
internal fun LaunchAction(text: String, primary: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "map-shell-launch-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "map-shell-launch-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            // 热区下限 48dp 而不是死高 48dp：200% 字号下 14sp 会涨到 28sp，
            // 死高会把文字切掉半截（用户看到的是一行被削顶的字）。heightIn 让它长高、热区只增不减。
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (primary) Color(palette.gold1) else Color(palette.textSecondary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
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
