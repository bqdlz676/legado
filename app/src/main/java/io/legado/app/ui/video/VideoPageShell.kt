package io.legado.app.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.viewlayer.DynamicSlotState
import io.legado.app.ui.components.viewlayer.InkDynamicSlot
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 视频播放页墨壳。GSY 表面 / 解码视图仍是旧 View，由 Activity 经 AndroidView 挂进 [body]；
 * 本层只编排顶栏、播控条与三档浮层，不持有播放器、不创建解码器。颜色只取 ComponentTokens /
 * LocalSkin 色板，不内联 hex、不引 Material3；触达区 ≥ MIN_TOUCH_TARGET_DP；墨触走 rememberInkGesture。
 * 旧页无独立字幕 / 音轨选择入口（仅 EventBus 回灌标题），本壳不造该入口。
 */

/** 缓冲加载中 / 失败可重试 / 空剧集 / 就绪；纯 JVM 枚举，无 Compose 环境可单测。 */
enum class VideoPageStage {
    LOADING, ERROR, EMPTY, READY, ;

    companion object {
        // 优先级：失败 > 加载中 > 空态 > 就绪；同一时刻只显一档浮层。纯 JVM，不读 Compose 状态。
        fun classify(loading: Boolean, hasError: Boolean, empty: Boolean): VideoPageStage = when {
            hasError -> ERROR
            loading -> LOADING
            empty -> EMPTY
            else -> READY
        }
    }
}

/** 外壳编排快照：业务真值归 Activity，壳只渲染与回传回调。 */
data class VideoPageUi(
    val title: String = "",
    val message: String = "",
    val stage: VideoPageStage = VideoPageStage.LOADING,
    val playing: Boolean = false,
    val currentLabel: String = "00:00",
    val totalLabel: String = "00:00",
    val progress: Float = 0f,
    val speedLabel: String = "倍速",
)

/** 整壳：顶栏贴顶 → 正文槽 → 播控条贴底 → 非就绪浮层居中；[body] 由宿主经 AndroidView 挂表面。 */
@Composable
fun VideoPageShell(
    ui: VideoPageUi,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSpeed: () -> Unit,
    onFullscreen: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    body: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().background(ComponentTokens.bgPage)) {
        body()
        Column(modifier = Modifier.fillMaxWidth()) { VideoTopBar(title = ui.title, onBack = onBack) }
        VideoControlBar(
            ui = ui,
            onPlayPause = onPlayPause,
            onSeek = onSeek,
            onSpeed = onSpeed,
            onFullscreen = onFullscreen,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        Box(modifier = Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
            when (ui.stage) {
                VideoPageStage.READY -> Unit
                VideoPageStage.LOADING -> InkDynamicSlot(DynamicSlotState.LOADING, ui.message, onRetry)
                VideoPageStage.ERROR -> InkDynamicSlot(DynamicSlotState.ERROR, ui.message, onRetry)
                VideoPageStage.EMPTY -> InkEmptyState(message = ui.message.ifBlank { "暂无剧集" }, compact = true)
            }
        }
    }
}

/** 顶栏：返回 + 衬线标题；返回触达区 ≥48dp，不挂 Material ripple。 */
@Composable
private fun VideoTopBar(title: String, onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .background(Color(palette.paperBase))
            .padding(horizontal = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val backGesture = rememberInkGesture(enabled = true, onClick = onBack)
        Box(
            modifier = Modifier
                .size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .then(backGesture.gestureModifier),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "←",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 18.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 17.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(start = ComponentTokens.spaceSm),
        )
    }
}

/** 播控条：播放/暂停 + 时间 + 进度轨道 + 倍速 + 全屏；弹幕/选集归既有 GSY 控制器链路。 */
@Composable
private fun VideoControlBar(
    ui: VideoPageUi,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSpeed: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(palette.scrim))
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(ui.currentLabel, style = timeTextStyle)
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            VideoSeekTrack(progress = ui.progress, onSeek = onSeek, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            BasicText(ui.totalLabel, style = timeTextStyle)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            BarIconButton(
                icon = if (ui.playing) R.drawable.ic_pause_24dp else R.drawable.ic_play_24dp,
                contentDescription = "play_pause",
                onClick = onPlayPause,
            )
            Spacer(Modifier.weight(1f))
            BarTextEntry(label = ui.speedLabel, onClick = onSpeed)
            BarIconButton(R.drawable.ic_fullscreen, "fullscreen", onFullscreen)
        }
    }
}

private val timeTextStyle: TextStyle
    get() = TextStyle(
        color = ComponentTokens.textPrimary,
        fontSize = 12.sp,
        fontFamily = InkFonts.composeSansFamily,
    )

/** 进度轨道：暖金已播段 + 次阶轨道；点按/拖动按落点比例回调，比例夹取 0..1。 */
@Composable
private fun VideoSeekTrack(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = progress.coerceIn(0f, 1f)
    var trackWidth by remember { mutableStateOf(0) }
    Box(
        modifier = modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .onSizeChanged { trackWidth = it.width }
            .pointerInput(trackWidth) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.let { change ->
                            if (change.pressed && trackWidth > 0) {
                                onSeek((change.position.x / trackWidth.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(4.dp)
                .clip(RoundedCornerShape(2.dp)).background(ComponentTokens.colorDivider),
        )
        Box(
            Modifier.fillMaxWidth(fraction).height(4.dp)
                .clip(RoundedCornerShape(2.dp)).background(ComponentTokens.brandGold),
        )
        val thumbStart = with(LocalDensity.current) {
            (fraction * trackWidth).coerceAtLeast(0f).toDp()
        }
        Box(
            Modifier.padding(start = thumbStart).size(ComponentTokens.thumbRadius)
                .clip(RoundedCornerShape(50)).background(ComponentTokens.textPrimary),
        )
    }
}

/** 48dp 图标入口：既有矢量资源，绢帛染色；不挂 Material ripple。 */
@Composable
private fun BarIconButton(icon: Int, contentDescription: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(Color(palette.textPrimary)),
            modifier = Modifier.size(24.dp),
        )
    }
}

/** 48dp 文案入口（倍速）：绢帛字胶囊口径。 */
@Composable
private fun BarTextEntry(label: String, onClick: () -> Unit) {
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .height(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            .then(gesture.gestureModifier)
            .padding(horizontal = ComponentTokens.spaceMd),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
