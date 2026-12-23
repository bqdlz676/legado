package io.legado.app.ui.map.replay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.map.SimControl
import io.legado.app.ui.map.SimControlIcons
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 回放底部仪表盘子件（切片-07 控制栏）：回合行 + 进度线 + 播放 / 单步 + 阶段铜点 + 收起金线。
 * 与宿主 [ReplayScreenHost] 同包；只读本壳状态，不持有导演实例之外的会话状态。
 */
@Composable
internal fun DashboardRow(director: ReplayDirector) {
    val palette = LocalSkin.current.palette
    val campaign = director.campaign
    val playing = director.playing
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            // 暂停态 / 播放态底栏底色可辨：播放取浮起纸底，暂停压表面色（G-8 状态差）。
            .background(if (playing) Color(palette.paperRaised) else ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "回合 ${director.turn.toInt()}/${campaign.rounds}",
                    style = TextStyle(
                        color = Color(palette.gold1),
                        fontSize = ComponentTokens.fontSize12,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Spacer(Modifier.width(ComponentTokens.spaceLg))
                ProgressLine(director.progress().toFloat(), dimmed = !playing)
            }
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 播放 / 暂停 / 单步：自绘文字按钮，不用 Material 图标与 ripple。
                PlayPauseButton(director)
                // 常驻状态文案：暂停 / 播放不只看 icon 切换（G-8）。
                BasicText(
                    text = stringResource(
                        if (playing) R.string.replay_status_playing else R.string.replay_status_paused,
                    ),
                    style = TextStyle(
                        color = if (playing) Color(palette.textSecondary)
                        else ComponentTokens.textTertiaryReadable,
                        fontSize = ComponentTokens.fontSize12,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Spacer(Modifier.width(ComponentTokens.spaceXl))
                PhaseCopperDots(director)
            }
        }
    }
}

@Composable
internal fun ProgressLine(progress: Float, dimmed: Boolean = false) {
    val palette = LocalSkin.current.palette
    // 暂停态进度线 / 圆点压暗一档：与播放态满幅金线拉开状态差（G-8）。
    val lineAlpha = if (dimmed) 0.45f else 1f
    val dotAlpha = if (dimmed) 0.45f else 1f
    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            color = Color(palette.gold3).copy(alpha = lineAlpha),
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1f,
        )
        // 朱砂圆点浮在线上方 2dp，不嵌在线上。
        drawCircle(
            color = Color(palette.warn).copy(alpha = dotAlpha),
            radius = 4f,
            center = Offset(
                size.width * progress.coerceIn(0f, 1f),
                size.height / 2 - ReplayConfig.PROGRESS_DOT_LIFT_DP.dp.toPx(),
            ),
        )
    }
}

/** 收起态金线：按压泛金辉覆盖，点击展开；按压不挂 Material ripple。 */
@Composable
internal fun CollapsedBar(onTap: () -> Unit) {
    val palette = LocalSkin.current.palette
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            // 收起态命中区抬到 20dp：视觉仍是 4dp 金线，粗手指 / 大字号下点得中。
            .heightIn(min = 20.dp)
            .semantics { contentDescription = "展开控制条" }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (pressed) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.glowWarm)),
            )
        }
        Canvas(Modifier.fillMaxWidth().height(ReplayConfig.COLLAPSED_BAR_DP.dp)) {
            drawLine(
                color = Color(palette.gold1),
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 1f,
            )
        }
        // 可见握把：居中圆角小条，收起态不止一条无意义细线，用户知道点这里展开。
        Box(
            Modifier
                .width(40.dp)
                .height(ReplayConfig.COLLAPSED_BAR_DP.dp)
                .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                .background(Color(palette.gold1)),
        )
    }
}

@Composable
internal fun PlayPauseButton(director: ReplayDirector) {
    val palette = LocalSkin.current.palette
    val playSource = remember { MutableInteractionSource() }
    val playPressed by playSource.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "replay-play-press",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 播放/暂停首槽：推演控制条图标随运行态取 PLAY/PAUSE；读屏名由 semantics 承担。
        Image(
            painter = painterResource(
                SimControlIcons.iconFor(if (director.playing) SimControl.PAUSE else SimControl.PLAY)
            ),
            // 播放态描金，暂停态压次级墨：图标与底色 / 文案一起拉开状态差（G-8）。
            colorFilter = ColorFilter.tint(
                if (director.playing) Color(palette.gold1) else Color(palette.textSecondary),
            ),
            contentDescription = null,
            modifier = Modifier
                .semantics { contentDescription = if (director.playing) "暂停回放" else "播放回放" }
                .graphicsLayer(scaleX = playScale, scaleY = playScale)
                .clickable(
                    interactionSource = playSource,
                    indication = null,
                ) {
                    if (director.playing) director.pause() else director.play()
                }
                .size(20.dp),
        )
        // 暂停态单步前进：下一回合槽位取 SIM_NEXT 图标。
        if (!director.playing) {
            Spacer(Modifier.width(ComponentTokens.spaceLg))
            val stepSource = remember { MutableInteractionSource() }
            val stepPressed by stepSource.collectIsPressedAsState()
            val stepScale by animateFloatAsState(
                targetValue = if (stepPressed) 0.96f else 1f,
                animationSpec = InkMotion.pressSpring(),
                label = "replay-step-press",
            )
            Image(
                painter = painterResource(SimControlIcons.iconFor(SimControl.NEXT)),
                colorFilter = ColorFilter.tint(Color(palette.textTertiary)),
                contentDescription = null,
                modifier = Modifier
                    .semantics { contentDescription = "下一回合" }
                    .graphicsLayer(scaleX = stepScale, scaleY = stepScale)
                    .clickable(
                        interactionSource = stepSource,
                        indication = null,
                    ) {
                        director.stepForward()
                    }
                    .size(18.dp),
            )
        }
    }
}

@Composable
internal fun PhaseCopperDots(director: ReplayDirector) {
    val palette = LocalSkin.current.palette
    val current = director.currentPhase()
    Row {
        director.campaign.phases.forEach { phase ->
            val active = phase == current
            Spacer(Modifier.width(ComponentTokens.spaceMd))
            Canvas(Modifier.size(ComponentTokens.spaceMd)) {
                drawCircle(
                    Color(if (active) palette.gold1 else palette.gold3),
                )
            }
        }
    }
}
