package io.legado.app.ui.video.ink

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
// awaitPointerEventScope 是 PointerInputScope 的成员，不是可 import 的顶层符号
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.model.VideoPlay
import io.legado.app.ui.book.read.ink.InkTokens
import kotlinx.coroutines.delay

/**
 * 落文 · 视频 Compose 新壳（ui/video/ink 独占）。
 *
 * 壳层只负责视觉与手势：播放 / 暂停 / 进度 / 倍速 / 全屏 / 重试全部经 [VideoControllerBridge]
 * 落到 gsy 内核；内核播放链路与弹幕逻辑不在本包改动。
 *
 * 视觉口径：绢帛暗底、墨色层次、暖金 1.5dp 细线、磨砂浮层、克制 spring 动效、宋体标题；
 * 不使用 Material 水波纹、大圆角卡片与彩色实心按钮。
 */
@Composable
fun VideoInkShell(
    bridge: VideoControllerBridge,
    title: String,
    onBack: () -> Unit,
    onOpenChapter: () -> Unit,
    qualities: List<String> = emptyList(),
    onQualityPick: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val state = bridge.state

    var controlsVisible by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(VideoPanelKind.None) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    var sizePx by remember { mutableStateOf(IntSize(1, 1)) }
    var zone by remember { mutableStateOf(VideoGestureZone.LeftBrightness) }
    var brightness by remember { mutableStateOf(Float.NaN) }
    var volume by remember { mutableStateOf(-1) }
    var speedBeforeLongPress by remember { mutableStateOf(1f) }
    var tip by remember { mutableStateOf("") }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    // 轮询进度：500ms 回读内核位置 / 时长；拖动期间不回读，时间轴走本地预览，避免指针来回跳。
    LaunchedEffect(Unit) {
        while (true) {
            bridge.refreshProgress()
            delay(500)
        }
    }

    // 起播超时看门狗：未 prepared 且未出错即由桥接层计时；成功 / 出错后取消，重试重置状态后重新计时。
    LaunchedEffect(state.prepared, state.error) {
        bridge.armStartTimeout()
    }

    // 播放中静置 3s 自动收起控制条与面板；暂停 / 出错 / 完成时保持展开，方便用户操作。
    LaunchedEffect(state.playing, controlsVisible, panel) {
        if (state.playing && controlsVisible && panel == VideoPanelKind.None) {
            delay(3000)
            controlsVisible = false
        }
    }

    val baseFraction = if (state.durationMs > 0) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else 0f
    val shownFraction = if (dragging) dragFraction.coerceIn(0f, 1f) else baseFraction
    val previewMs = (dragFraction.coerceIn(0f, 1f) * state.durationMs).toLong()

    val gestureModifier = Modifier
        .onSizeChanged { sizePx = it }
        // 单击切换控制条显隐；双击直切播放 / 暂停。
        .pointerInput(Unit) {
            detectTapGestures(
                onDoubleTap = {
                    bridge.togglePlay()
                    controlsVisible = true
                },
                onTap = {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) panel = VideoPanelKind.None
                },
            )
        }
        // 左右滑拖动进度；起拖即展开控制条，落点抬手后 seek 到预览位置。
        // 注：横向检测器的拖动回调形参名是 onHorizontalDrag，dragAmount 为单轴 Float（非 Offset）。
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    controlsVisible = true
                },
                onHorizontalDrag = { _, dragAmount ->
                    dragFraction += dragAmount / sizePx.width.coerceAtLeast(1).toFloat()
                },
                onDragEnd = {
                    bridge.seekTo(previewMs)
                    dragging = false
                },
                onDragCancel = { dragging = false },
            )
        }
        // 上下滑：左半亮度、右半音量；分区在起拖瞬间按触点横坐标锁定，拖动中不换区。
        // 注：纵向检测器的拖动回调形参名是 onVerticalDrag，dragAmount 为单轴 Float（非 Offset）。
        .pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { zone = zoneOf(it.x, sizePx.width.toFloat()) },
                onVerticalDrag = { _, dragAmount ->
                    if (zone == VideoGestureZone.LeftBrightness) {
                        if (brightness.isNaN()) {
                            brightness = currentBrightness(context).let { b -> if (b >= 0f) b else 0.5f }
                        }
                        brightness = (brightness - dragAmount / sizePx.height.coerceAtLeast(1))
                            .coerceIn(0.02f, 1f)
                        applyBrightness(context, brightness)
                        tip = "亮度 ${(brightness * 100).toInt()}"
                    } else {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        if (volume < 0) {
                            volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        }
                        volume = (volume - (dragAmount / sizePx.height.coerceAtLeast(1)) * maxVol)
                            .toInt()
                            .coerceIn(0, maxVol)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
                        tip = "音量 $volume/$maxVol"
                    }
                },
                onDragEnd = { tip = "" },
                onDragCancel = { tip = "" },
            )
        }
        // 长按倍速：抬起后恢复长按前的原速；与内核长按倍速口径一致，倍数取 VideoPlay.longPressSpeed。
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id) ?: continue
                    speedBeforeLongPress = state.speed
                    val lpSpeed = VideoPlay.longPressSpeed / 10f
                    bridge.applySpeed(lpSpeed)
                    tip = "${lpSpeed}× 倍速播放中"
                    waitForUpOrCancellation()
                    bridge.applySpeed(speedBeforeLongPress)
                    tip = ""
                }
            }
        }

    Box(Modifier.fillMaxSize().background(Color.Black).then(gestureModifier)) {
        TopBar(
            visible = controlsVisible,
            title = title,
            onBack = onBack,
            onChapter = onOpenChapter,
            onSpeed = {
                panel = if (panel == VideoPanelKind.Speed) VideoPanelKind.None else VideoPanelKind.Speed
            },
            onFullscreen = bridge::toggleFullscreen,
        )

        CenterSeal(
            visible = controlsVisible || !state.playing,
            playing = state.playing,
            onClick = bridge::togglePlay,
        )

        BottomBar(
            visible = controlsVisible,
            fraction = shownFraction,
            currentMs = if (dragging) previewMs else state.positionMs,
            totalMs = state.durationMs,
            speed = state.speed,
            hasClarity = qualities.isNotEmpty(),
            onSpeed = {
                panel = if (panel == VideoPanelKind.Speed) VideoPanelKind.None else VideoPanelKind.Speed
            },
            onClarity = {
                panel = if (panel == VideoPanelKind.Clarity) VideoPanelKind.None else VideoPanelKind.Clarity
            },
            onNext = bridge::nextEpisode,
        )

        when (panel) {
            VideoPanelKind.Speed -> SpeedPanel(
                current = state.speed,
                onPick = { bridge.applySpeed(it); panel = VideoPanelKind.None },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 104.dp, end = 16.dp),
            )

            VideoPanelKind.Clarity -> ClarityPanel(
                qualities = qualities,
                current = null,
                onPick = { onQualityPick(it); panel = VideoPanelKind.None },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 104.dp, end = 16.dp),
            )

            VideoPanelKind.None -> Unit
        }

        if (tip.isNotBlank()) {
            TipBadge(
                text = tip,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 132.dp),
            )
        }

        if (!state.prepared && !state.error) {
            LoadingSeal(Modifier.align(Alignment.Center))
        }

        if (state.error) {
            ErrorOverlay(
                message = state.message.ifBlank { "播放失败，请重试" },
                onRetry = bridge::retry,
            )
        }
    }
}

/** 顶栏：返回印纹 + 宋体标题 + 选集 / 倍速 / 全屏入口；隐藏时整体淡出，不留占位灰条。 */
@Composable
private fun TopBar(
    visible: Boolean,
    title: String,
    onBack: () -> Unit,
    onChapter: () -> Unit,
    onSpeed: () -> Unit,
    onFullscreen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(InkTokens.BG_OVERLAY.copy(alpha = if (visible) 0.55f else 0f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SealButton(onClick = onBack) {
            BasicText(
                text = "‹",
                style = TextStyle(
                    color = InkTokens.BG_PAGE,
                    fontSize = 22.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        BasicText(
            text = title,
            style = TextStyle(
                color = InkTokens.BG_PAGE,
                fontSize = 16.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            ),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (visible) {
            TopBarChip("选集", onChapter)
            TopBarChip("倍速", onSpeed)
            SealButton(onClick = onFullscreen) {
                FullscreenGlyph()
            }
        }
    }
}

/** 顶栏文字入口：暖金细描边小胶囊，不填实心色。 */
@Composable
private fun TopBarChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(InkTokens.BRAND_GOLD.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = InkTokens.BRAND_GOLD,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                letterSpacing = 1.sp,
            ),
        )
    }
}

/** 中央印纹按钮：磨砂暗圆盘 + 暖金描边，spring 缩放浮现。 */
@Composable
private fun CenterSeal(
    visible: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
) {
    val scale = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 360f),
        label = "centerSealScale",
    ).value
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (visible) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale)
                    .clip(RoundedCornerShape(50))
                    .background(InkTokens.BG_OVERLAY.copy(alpha = 0.72f))
                    .clickable(onClick = onClick)
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(50)),
                ) {
                    if (playing) {
                        // 暂停双竖条：墨色底上暖金双柱，圆头端点。
                        val barW = size.width * 0.18f
                        val gap = size.width * 0.16f
                        val left = size.width / 2 - gap / 2 - barW
                        val right = size.width / 2 + gap / 2
                        drawRoundRect(
                            color = InkTokens.BRAND_GOLD,
                            topLeft = androidx.compose.ui.geometry.Offset(left, size.height * 0.18f),
                            size = androidx.compose.ui.geometry.Size(barW, size.height * 0.64f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2, barW / 2),
                        )
                        drawRoundRect(
                            color = InkTokens.BRAND_GOLD,
                            topLeft = androidx.compose.ui.geometry.Offset(right, size.height * 0.18f),
                            size = androidx.compose.ui.geometry.Size(barW, size.height * 0.64f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2, barW / 2),
                        )
                    } else {
                        // 播放三角：暖金实心，右侧留出视觉重心。
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width * 0.28f, size.height * 0.2f)
                            lineTo(size.width * 0.82f, size.height * 0.5f)
                            lineTo(size.width * 0.28f, size.height * 0.8f)
                            close()
                        }
                        drawPath(path, InkTokens.BRAND_GOLD)
                    }
                }
            }
        }
    }
}

/** 底部控制条：时间轴（暖金 1.5dp 细线 + 墨点游标）+ 倍速 / 清晰度 / 下一集入口。 */
@Composable
private fun BottomBar(
    visible: Boolean,
    fraction: Float,
    currentMs: Long,
    totalMs: Long,
    speed: Float,
    hasClarity: Boolean,
    onSpeed: () -> Unit,
    onClarity: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InkTokens.BG_OVERLAY.copy(alpha = if (visible) 0.55f else 0f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text = formatTime(currentMs),
                style = TextStyle(
                    color = InkTokens.BG_PAGE,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            TimelineCanvas(
                fraction = fraction,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
            )
            BasicText(
                text = formatTime(totalMs),
                style = TextStyle(
                    color = InkTokens.TEXT_TERTIARY,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BottomBarChip("倍速 ${speed}×", onSpeed)
            if (hasClarity) BottomBarChip("清晰度", onClarity)
            Spacer(Modifier.weight(1f))
            BottomBarChip("下一集", onNext)
        }
    }
}

/** 时间轴 Canvas：暖金 1.5dp 细线，已走段提亮，墨点游标压在触点上。 */
@Composable
private fun TimelineCanvas(fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val lineHeight = 1.5.dp.toPx()
        val y = size.height / 2f
        val endX = size.width
        // 未读段：云灰细线垫底；已读段暖金覆盖。
        drawLine(
            color = InkTokens.TEXT_TERTIARY.copy(alpha = 0.45f),
            start = androidx.compose.ui.geometry.Offset(0f, y),
            end = androidx.compose.ui.geometry.Offset(endX, y),
            strokeWidth = lineHeight,
            cap = StrokeCap.Round,
        )
        val playedX = endX * fraction.coerceIn(0f, 1f)
        drawLine(
            color = InkTokens.BRAND_GOLD,
            start = androidx.compose.ui.geometry.Offset(0f, y),
            end = androidx.compose.ui.geometry.Offset(playedX, y),
            strokeWidth = lineHeight,
            cap = StrokeCap.Round,
        )
        // 墨点游标：直径 10dp，暖金细环描边，压在已读段末端。
        val thumbR = 5.dp.toPx()
        drawCircle(
            color = InkTokens.TEXT_PRIMARY,
            radius = thumbR,
            center = androidx.compose.ui.geometry.Offset(playedX, y),
        )
        drawCircle(
            color = InkTokens.BRAND_GOLD,
            radius = thumbR,
            center = androidx.compose.ui.geometry.Offset(playedX, y),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** 底部小入口：暖金描边胶囊，文字宋体。 */
@Composable
private fun BottomBarChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(InkTokens.BRAND_GOLD.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = InkTokens.BG_PAGE,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                letterSpacing = 1.sp,
            ),
        )
    }
}

/** 圆形印纹按钮：暖金细环，内容由调用方给。 */
@Composable
private fun SealButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(50))
            .background(InkTokens.BRAND_GOLD.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 全屏 glyph：四角括弧，暖金描边自绘，不引位图资源。 */
@Composable
private fun FullscreenGlyph() {
    Canvas(modifier = Modifier.size(20.dp)) {
        // drawLine 只收 strokeWidth: Float，无 style 形参；Stroke 描边样式仅用于 drawPath/drawCircle。
        val lineWidth = 1.5.dp.toPx()
        val inset = size.width * 0.18f
        // 左上 / 右下括弧
        drawLine(
            color = InkTokens.BG_PAGE,
            start = androidx.compose.ui.geometry.Offset(inset, inset * 2),
            end = androidx.compose.ui.geometry.Offset(inset, inset),
            strokeWidth = lineWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = InkTokens.BG_PAGE,
            start = androidx.compose.ui.geometry.Offset(inset, inset),
            end = androidx.compose.ui.geometry.Offset(inset * 2, inset),
            strokeWidth = lineWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = InkTokens.BG_PAGE,
            start = androidx.compose.ui.geometry.Offset(size.width - inset, size.height - inset * 2),
            end = androidx.compose.ui.geometry.Offset(size.width - inset, size.height - inset),
            strokeWidth = lineWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = InkTokens.BG_PAGE,
            start = androidx.compose.ui.geometry.Offset(size.width - inset, size.height - inset),
            end = androidx.compose.ui.geometry.Offset(size.width - inset * 2, size.height - inset),
            strokeWidth = lineWidth,
            cap = StrokeCap.Round,
        )
    }
}

/** 手势反馈浮签：磨砂小胶囊，居中偏上；亮度 / 音量 / 长按倍速共用。 */
@Composable
private fun TipBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(InkTokens.BG_OVERLAY.copy(alpha = 0.82f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = InkTokens.BG_PAGE,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                letterSpacing = 1.sp,
            ),
        )
    }
}

/** 起播 / 缓冲加载：暖金细环呼吸脉冲，不转圈不 Material 进度条。 */
@Composable
private fun LoadingSeal(modifier: Modifier = Modifier) {
    val pulse = remember { Animatable(0.35f) }
    LaunchedEffect(Unit) {
        pulse.animateTo(
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        )
    }
    Box(modifier = modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(48.dp)) {
            drawCircle(
                color = InkTokens.BRAND_GOLD.copy(alpha = pulse.value * 0.9f),
                radius = size.minDimension / 2f,
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/** 失败覆盖层：墨色薄纱压底 + 可读文案 + 重试印纹按钮；不白屏、不留空态。 */
@Composable
private fun ErrorOverlay(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(InkTokens.BG_OVERLAY.copy(alpha = 0.86f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            BasicText(
                text = message,
                style = TextStyle(
                    color = InkTokens.BG_PAGE,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    lineHeight = 24.sp,
                ),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(InkTokens.BRAND_GOLD.copy(alpha = 0.16f))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                BasicText(
                    text = "重试",
                    style = TextStyle(
                        color = InkTokens.BRAND_GOLD,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    ),
                )
            }
        }
    }
}

/** 读取窗口当前亮度；未显式设置（跟随系统）返回 -1，由调用方落 0.5 兜底。 */
private fun currentBrightness(context: Context): Float =
    (context as? Activity)?.window?.attributes?.screenBrightness ?: -1f

/** 写窗口亮度；非法宿主（非 Activity）直接回落，不抛异常。 */
private fun applyBrightness(context: Context, value: Float) {
    val window = (context as? Activity)?.window ?: return
    val attrs = window.attributes
    attrs.screenBrightness = value
    window.attributes = attrs
}
