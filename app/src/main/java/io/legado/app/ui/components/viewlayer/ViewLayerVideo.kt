package io.legado.app.ui.components.viewlayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.rememberInkGesture

/**
 * 视频控制器外层 UI · 归并自旧 gsyVideo 布局：
 *  - [InkVideoControllerBar]：`video_layout_controller`（普通态）/
 *    `video_layout_controller_full`（全屏态），两档由 [fullscreen] 区分；
 *  - [InkFloatingController]：`video_layout_floating`（悬浮窗）。
 *
 * 〔引擎边界〕播放器表面（surface_container / DanmakuView / 解码视图）仍由 gsyVideo
 * AndroidView 包裹，不在本组件内重建；本层只重写控制器按钮、进度条与文案编排。
 */

/** 控制器动作回调集合：状态上行、事件下行，组件不持有播放器实例。 */
@Composable
fun InkVideoControllerBar(
    current: String,
    total: String,
    progress: Float,
    playing: Boolean,
    fullscreen: Boolean,
    modifier: Modifier = Modifier,
    danmakuOn: Boolean = true,
    onPlayPause: () -> Unit = {},
    onFullscreen: () -> Unit = {},
    onToggleDanmaku: () -> Unit = {},
    onEpisode: () -> Unit = {},
    onSpeed: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(EasternTokens.ink.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ControllerGlyph(if (playing) "❚❚" else "▶", onPlayPause)
        BasicText(
            text = current,
            style = TextStyle(color = EasternTokens.paper, fontSize = 12.sp, fontFamily = FontFamily.SansSerif),
        )
        ControllerProgress(
            progress = progress,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        BasicText(
            text = total,
            style = TextStyle(color = EasternTokens.paper, fontSize = 12.sp, fontFamily = FontFamily.SansSerif),
        )
        if (fullscreen) {
            ControllerText("选集", onEpisode)
            ControllerText("倍速", onSpeed)
            ControllerText(if (danmakuOn) "关弹幕" else "开弹幕", onToggleDanmaku)
        }
        ControllerGlyph("⛶", onFullscreen)
    }
}

/** 悬浮窗控制器：关闭 / 全屏 / 播放暂停 + 底部细线进度。 */
@Composable
fun InkFloatingController(
    onClose: () -> Unit,
    onFullscreen: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
    playing: Boolean = false,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ControllerGlyph("✕", onClose)
            ControllerGlyph(if (playing) "❚❚" else "▶", onPlayPause)
            ControllerGlyph("⛶", onFullscreen)
        }
        ControllerProgress(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun ControllerGlyph(label: String, onClick: () -> Unit) {
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = EasternTokens.paper, fontSize = 14.sp, fontFamily = FontFamily.SansSerif),
        )
    }
}

@Composable
private fun ControllerText(label: String, onClick: () -> Unit) {
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = EasternTokens.paper, fontSize = 13.sp, fontFamily = FontFamily.SansSerif),
        )
    }
}

@Composable
private fun ControllerProgress(progress: Float, modifier: Modifier = Modifier) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(1.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(EasternTokens.paper.copy(alpha = 0.25f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(1.5.dp)
                .background(ComponentTokens.brandGold),
        )
    }
    Spacer(Modifier.width(0.dp))
}
