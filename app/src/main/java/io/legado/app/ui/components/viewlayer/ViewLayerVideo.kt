package io.legado.app.ui.components.viewlayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 视频播放外层 · 落文画面层（R54）。
 *
 * 分层口径（同 [ViewLayerScreens] 章节屏）：宿主 GSY 表面 / 解码视图仍是 AndroidView，
 * 本层只重写控制器编排、三态空态、选集浮层与分辨率烙印；不持有播放器实例，不创建解码器，
 * 不读缓冲参数。宿主尚未整体切 Compose 时，本层作为 token 原生目标画面层交付，
 * 既有 XML 控制器在宿主切换前继续承接触控与时序。
 *
 * 色值只取 [ComponentTokens] / [LocalSkin] 当前皮肤色板既有派生；
 * 动效走 spring 物理（[InkMotion.sheetSpring] / [rememberSpringEnter]），不新增固定时长补间；
 * 触控热区统一 ≥48dp；图标只用既有矢量资源，不内联 emoji。
 */

/** 外层纯状态：由宿主把 GSY / 解码表面状态映射成不可变快照下行，本层不回查播放器。 */
data class VideoPlayerShellState(
    val titleLabel: String = "",
    val playing: Boolean = false,
    val currentLabel: String = "00:00",
    val totalLabel: String = "00:00",
    /** 已播比例，0..1，越界由轨道夹取。 */
    val progress: Float = 0f,
    val speedLabel: String = "倍速",
    val danmakuOn: Boolean = false,
    val episodes: List<String> = emptyList(),
    val selectedEpisode: Int = -1,
    /** 真实解码输出宽×高；空串表示尺寸未知，烙印隐藏。 */
    val resolutionLabel: String = "",
    val loading: Boolean = false,
    val error: Boolean = false,
    val errorMessage: String = "",
    val emptyEpisodes: Boolean = false,
    val sheetVisible: Boolean = false,
)

/**
 * 播放器外壳：顶栏（标题 + 分辨率烙印）→ 底栏（控制条）→ 三态浮层 → 选集半屏。
 *
 * @param onSeek 跳转回调，参数为已夹取的 0..1 比例；拖动 / 点按语义与既有控制器一致。
 * @param onRetry 失败重试；宿主回灌既有起播链路，本层不重建播放器。
 */
@Composable
fun VideoPlayerShell(
    state: VideoPlayerShellState,
    modifier: Modifier = Modifier,
    onPlayPause: () -> Unit = {},
    onSeek: (Float) -> Unit = {},
    onSpeed: () -> Unit = {},
    onOpenSheet: () -> Unit = {},
    onEpisodeSelect: (Int) -> Unit = {},
    onNext: () -> Unit = {},
    onToggleDanmaku: () -> Unit = {},
    onFullscreen: () -> Unit = {},
    onRetry: () -> Unit = {},
    onSheetDismiss: () -> Unit = {},
) {
    // 取当前皮肤色板：遮罩 / 前景 / 描边随皮肤走，屏内不写裸色值
    val palette = LocalSkin.current.palette
    // 面板升起弹簧走 InkMotion 半屏档（阻尼 0.72 / 刚度 320），不另填弹簧参数
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.sheetSpring())
    Box(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                // 茶玻遮罩：浮层背后压暗，alpha 由色板 scrim 槽自带
                .background(Color(palette.scrim))
                .springEnter(enter)
                .padding(horizontal = ComponentTokens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = state.titleLabel,
                style = TextStyle(
                    // 顶栏标题取皮肤主字色，随明暗皮肤切换
                    color = Color(palette.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (state.resolutionLabel.isNotBlank()) {
                ResolutionBadge(state.resolutionLabel)
            }
        }

        if (!state.error && !state.emptyEpisodes) {
            VideoControllerBar(
                state = state,
                onPlayPause = onPlayPause,
                onSeek = onSeek,
                onSpeed = onSpeed,
                onOpenSheet = onOpenSheet,
                onNext = onNext,
                onToggleDanmaku = onToggleDanmaku,
                onFullscreen = onFullscreen,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        if (state.loading && !state.error) {
            VideoLoadingOverlay(modifier = Modifier.align(Alignment.Center))
        }

        if (state.error) {
            VideoErrorOverlay(
                message = state.errorMessage,
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (state.emptyEpisodes) {
            VideoEmptyOverlay(modifier = Modifier.fillMaxSize())
        }

        VideoChapterSheet(
            visible = state.sheetVisible,
            episodes = state.episodes,
            selectedIndex = state.selectedEpisode,
            onSelect = onEpisodeSelect,
            onDismiss = onSheetDismiss,
        )
    }
}

/**
 * 底栏控制条的公开等价体：把扁平字段映射到 [VideoControllerBar] 的状态模型。
 * 只做参数适配、不新增视觉分支，保证截图/预览夹具与真实底栏同源。
 */
@Composable
fun InkVideoControllerBar(
    current: String,
    total: String,
    progress: Float,
    playing: Boolean,
    @Suppress("UNUSED_PARAMETER") fullscreen: Boolean,
    onEpisode: () -> Unit = {},
    onSpeed: () -> Unit = {},
    onToggleDanmaku: () -> Unit = {},
    onPlayPause: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    VideoControllerBar(
        state = VideoPlayerShellState(
            playing = playing,
            currentLabel = current,
            totalLabel = total,
            progress = progress,
        ),
        onPlayPause = onPlayPause,
        onSeek = {},
        onSpeed = onSpeed,
        onOpenSheet = onEpisode,
        onNext = {},
        onToggleDanmaku = onToggleDanmaku,
        onFullscreen = {},
        modifier = modifier,
    )
}

/** 底栏控制条：时间 + 进度轨道 + 播放 / 下一集 / 弹幕 / 选集 / 倍速 / 全屏。 */
@Composable
private fun VideoControllerBar(
    state: VideoPlayerShellState,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSpeed: () -> Unit,
    onOpenSheet: () -> Unit,
    onNext: () -> Unit,
    onToggleDanmaku: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：底栏遮罩与时间字色随皮肤走
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 茶玻遮罩：底栏背后压暗，alpha 由色板 scrim 槽自带
            .background(Color(palette.scrim))
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = state.currentLabel,
                style = TextStyle(
                    // 当前时间取皮肤主字色
                    color = Color(palette.textPrimary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            VideoSeekTrack(
                progress = state.progress,
                onSeek = onSeek,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            BasicText(
                text = state.totalLabel,
                style = TextStyle(
                    // 总时长取皮肤主字色
                    color = Color(palette.textPrimary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            BarIconButton(
                icon = if (state.playing) R.drawable.ic_pause_24dp else R.drawable.ic_play_24dp,
                contentDescription = "play_pause",
                onClick = onPlayPause,
            )
            BarIconButton(
                icon = R.drawable.ic_skip_next,
                contentDescription = "next_episode",
                onClick = onNext,
            )
            Spacer(Modifier.weight(1f))
            BarTextEntry(
                label = if (state.danmakuOn) "开弹幕" else "关弹幕",
                onClick = onToggleDanmaku,
            )
            BarTextEntry(label = "选集", onClick = onOpenSheet)
            BarTextEntry(label = state.speedLabel, onClick = onSpeed)
            BarIconButton(
                icon = R.drawable.ic_fullscreen,
                contentDescription = "fullscreen",
                onClick = onFullscreen,
            )
        }
    }
}

/** 进度轨道：暖金已播段 + 次阶轨道；拖动与点按都按落点比例回调，比例夹取在 0..1。 */
@Composable
private fun VideoSeekTrack(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：拖动圆点底色与金边随皮肤走
    val palette = LocalSkin.current.palette
    val fraction = progress.coerceIn(0f, 1f)
    var trackWidth by remember { mutableStateOf(0) }
    Box(
        modifier = modifier
            .heightIn(min = 25.dp)
            .onSizeChanged { trackWidth = it.width }
            .pointerInput(trackWidth) {
                // 点按落点与拖动轨迹都按落点比例回调；比例在轨道内夹取 0..1。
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
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.colorDivider),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.brandGold),
        )
        val thumbStart = with(LocalDensity.current) {
            (fraction * trackWidth).coerceAtLeast(0f).toDp()
        }
        Box(
            Modifier
                .padding(start = thumbStart)
                .size(ComponentTokens.thumbRadius)
                .clip(RoundedCornerShape(50))
                // 拖动圆点取皮肤主字色；描边取皮肤细金边槽
                .background(Color(palette.textPrimary))
                .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(50)),
        )
    }
}

/** 48dp 图标入口：既有矢量资源，绢帛染色；不挂 Material ripple。 */
@Composable
private fun BarIconButton(
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：图标染色随皮肤主字色走
    val palette = LocalSkin.current.palette
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            // 图标染色取皮肤主字色，不挂 Material ripple
            colorFilter = ColorFilter.tint(Color(palette.textPrimary)),
            modifier = Modifier.size(24.dp),
        )
    }
}

/** 48dp 文案入口：弹幕 / 选集 / 倍速；绢帛字，暖金描边胶囊口径。 */
@Composable
private fun BarTextEntry(
    label: String,
    onClick: () -> Unit,
) {
    // 取当前皮肤色板：胶囊文案取皮肤主字色
    val palette = LocalSkin.current.palette
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            .then(gesture.gestureModifier)
            .padding(horizontal = ComponentTokens.spaceMd),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 分辨率烙印：真实宽×高胶囊，茶玻墨底 + 暖金 1dp 描边；未知尺寸由宿主隐藏。 */
@Composable
private fun ResolutionBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：烙印金边与文案随皮肤走
    val palette = LocalSkin.current.palette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(ComponentTokens.bgOverlay)
            // 烙印描边取皮肤细金边槽
            .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.pillRadius))
            .padding(horizontal = ComponentTokens.spaceSm, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                // 烙印文案取皮肤主字色
                color = Color(palette.textPrimary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 缓冲 / 加载态：暖金三点 + 次阶衬线提示；不压触控入口。 */
@Composable
private fun VideoLoadingOverlay(
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：缓冲提示取三级辅助字色
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.sheetRadius))
            .frostGlass(RoundedCornerShape(ComponentTokens.sheetRadius))
            .padding(ComponentTokens.spaceBlock24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        InkLoadingDots(dotColor = ComponentTokens.textTertiary)
        Spacer(Modifier.height(ComponentTokens.spaceMd))
        BasicText(
            text = "缓冲中",
            style = TextStyle(
                // 缓冲提示取皮肤三级辅助字色
                color = Color(palette.textTertiary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 播放失败态：空态插图 + 文案 + 重试入口；重试回灌宿主既有起播链路。 */
@Composable
private fun VideoErrorOverlay(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：失败态整屏遮罩随皮肤 scrim 槽
    val palette = LocalSkin.current.palette
    Box(
        modifier = modifier
            // 茶玻遮罩：失败态背后压暗，alpha 由色板 scrim 槽自带
            .background(Color(palette.scrim))
            .padding(ComponentTokens.spaceBlock24),
        contentAlignment = Alignment.Center,
    ) {
        InkEmptyState(
            message = message.ifBlank { "播放失败" },
            actionLabel = "重试",
            onAction = onRetry,
            compact = true,
        )
    }
}

/** 无剧集 / 无章节兜底态：空态文案，不留白屏；数据回灌后由宿主摘层。 */
@Composable
private fun VideoEmptyOverlay(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(ComponentTokens.bgPage)
            .padding(ComponentTokens.spaceBlock24),
        contentAlignment = Alignment.Center,
    ) {
        InkEmptyState(
            message = "暂无剧集",
            compact = true,
        )
    }
}

/** 选集半屏：暖金描边胶囊纵向列表；选中暖金字，常态正文墨；浮层升起走面板弹簧。 */
@Composable
private fun VideoChapterSheet(
    visible: Boolean,
    episodes: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    // 取当前皮肤色板：选中金边 / 常态细金边随皮肤走
    val palette = LocalSkin.current.palette
    InkBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "选集",
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.6f)
                .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            itemsIndexed(episodes) { index, title ->
                val selected = index == selectedIndex
                val gesture = rememberInkGesture(enabled = true, onClick = { onSelect(index) })
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ComponentTokens.tagRadius))
                        .frostGlass(RoundedCornerShape(ComponentTokens.tagRadius))
                        .border(
                            ComponentTokens.borderWidth,
                            // 选中取皮肤描金槽，常态取皮肤细金边槽
                            if (selected) Color(palette.gold1) else Color(palette.strokeHairline),
                            RoundedCornerShape(ComponentTokens.tagRadius),
                        )
                        .then(gesture.gestureModifier)
                        .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
                ) {
                    BasicText(
                        text = title,
                        style = TextStyle(
                            color = if (selected) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 悬浮窗控制器：关闭 / 播放暂停 / 全屏 + 底部暖金细线进度。
 * 悬浮窗表面与拖动逻辑仍由宿主既有链路承接，本层只出视觉。
 */
@Composable
fun VideoFloatingController(
    playing: Boolean,
    progress: Float,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：悬浮窗顶栏遮罩随皮肤 scrim 槽
    val palette = LocalSkin.current.palette
    Box(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                // 茶玻遮罩：悬浮窗顶栏背后压暗，alpha 由色板 scrim 槽自带
                .background(Color(palette.scrim))
                .padding(horizontal = ComponentTokens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarIconButton(
                icon = R.drawable.ic_baseline_close,
                contentDescription = "close_floating",
                onClick = onClose,
            )
            Spacer(Modifier.weight(1f))
            BarIconButton(
                icon = R.drawable.ic_fullscreen,
                contentDescription = "fullscreen_floating",
                onClick = onFullscreen,
            )
        }

        BarIconButton(
            icon = if (playing) R.drawable.ic_pause_24dp else R.drawable.ic_play_24dp,
            contentDescription = "play_pause_floating",
            onClick = onPlayPause,
            modifier = Modifier.align(Alignment.Center),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .align(Alignment.BottomStart)
                .background(ComponentTokens.colorDivider),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(1.5.dp)
                    .background(ComponentTokens.brandGold),
            )
        }
    }
}
