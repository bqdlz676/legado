package io.legado.app.ui.book.audio

import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.dirror.lyricviewx.LyricViewX
import io.legado.app.R
import io.legado.app.model.BookCover
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui.widget.image.CircleImageView

/**
 * 落文 · 音频播放页（旧 View 九页 Compose 装配第一页样板）。
 *
 * 业务数据流仍归 [AudioPlayActivity] / [AudioPlayViewModel] / `AudioPlay`；本屏只承接画面装配：
 * 封面、标题、歌词、章节副标题、章节进度、时长、进度条（含缓冲）、定时 / 倍速 / 上一章 / 播放暂停 /
 * 下一章 / 播放模式 / 章节列表，以及顶栏溢出菜单。播放控制、定时器、Service 回调实现不随本屏搬迁。
 *
 * 颜色只取 [LocalSkin] 色板与 [ComponentTokens]，本子域不内联 hex，不引 MaterialTheme / M3 默认样式。
 */

/** 页面档位：空态（无书 / 无章节）/ 加载态（正在拉取）/ 无播放态（有书但已停）/ 就绪态（会话活动）。 */
enum class AudioPlayStage { EMPTY, LOADING, IDLE, READY }

/**
 * 纯函数：由宿主观察到的真值解析页面档位。供 JVM 测试直调，不依赖 Compose UI test。
 *
 * 口径（与旧 Activity 视图分支一致）：
 * - 正在加载优先出 LOADING；
 * - 无书或章节数 ≤ 0 出 EMPTY；
 * - 有书但会话未活动（停止）出 IDLE；
 * - 会话活动（播放 / 暂停）出 READY。
 */
fun resolveAudioPlayStage(
    hasBook: Boolean,
    chapterCount: Int,
    loading: Boolean,
    active: Boolean,
): AudioPlayStage = when {
    loading -> AudioPlayStage.LOADING
    !hasBook || chapterCount <= 0 -> AudioPlayStage.EMPTY
    !active -> AudioPlayStage.IDLE
    else -> AudioPlayStage.READY
}

/** 旧 View 控件清点条目：[legacyId] 对齐旧布局 / 旧绑定 id，[slot] 为本屏装配槽位。 */
data class AudioPlayControl(
    val legacyId: String,
    val slot: String,
    val label: String,
)

/**
 * 旧 View 控件清点清单（20 个页面控件 + 11 个菜单动作）。
 *
 * 清单是迁移对账的唯一口径：旧布局每一个控件 / 菜单项都必须在本屏有对应槽位，测试按此核对不漏控件。
 */
object AudioPlayControls {

    val inventory: List<AudioPlayControl> = listOf(
        AudioPlayControl("iv_bg", "模糊背景封面", "背景层"),
        AudioPlayControl("vw_bg", "暗色遮罩", "背景层"),
        AudioPlayControl("title_bar", "标题栏（书名）", "顶栏"),
        AudioPlayControl("tv_timer", "定时标签", "控制栏 · 定时"),
        AudioPlayControl("tv_speed", "倍速标签", "控制栏 · 倍速"),
        AudioPlayControl("iv_cover", "圆形封面", "封面区"),
        AudioPlayControl("lyricViewX", "歌词区", "歌词区"),
        AudioPlayControl("tv_sub_title", "章节副标题", "封面区"),
        AudioPlayControl("tv_chapter_index", "章节进度", "封面区"),
        AudioPlayControl("tv_dur_time", "当前时长", "进度条"),
        AudioPlayControl("player_progress", "播放进度条（含缓冲）", "进度条"),
        AudioPlayControl("tv_all_time", "总时长", "进度条"),
        AudioPlayControl("iv_timer", "定时按钮", "控制栏"),
        AudioPlayControl("iv_speed_control", "倍速按钮", "控制栏"),
        AudioPlayControl("iv_skip_previous", "上一章", "控制栏"),
        AudioPlayControl("fab_play_stop", "播放 / 暂停（长按停止）", "控制栏"),
        AudioPlayControl("progress_loading", "加载圈", "控制栏 · 播放钮"),
        AudioPlayControl("iv_skip_next", "下一章", "控制栏"),
        AudioPlayControl("iv_play_mode", "播放模式", "控制栏"),
        AudioPlayControl("iv_chapter", "章节列表", "控制栏"),
        AudioPlayControl("menu_custom_btn", "自定义按钮", "溢出菜单"),
        AudioPlayControl("menu_change_source", "换源", "溢出菜单"),
        AudioPlayControl("menu_login", "登录", "溢出菜单"),
        AudioPlayControl("menu_wake_lock", "唤醒锁", "溢出菜单"),
        AudioPlayControl("menu_copy_audio_url", "复制音频地址", "溢出菜单"),
        AudioPlayControl("menu_audio_cache_folder", "缓存目录", "溢出菜单"),
        AudioPlayControl("menu_audio_cache_range", "缓存范围", "溢出菜单"),
        AudioPlayControl("menu_clear_current_audio_cache", "清理当前缓存", "溢出菜单"),
        AudioPlayControl("menu_edit_source", "编辑源", "溢出菜单"),
        AudioPlayControl("menu_skip_credits", "跳过片头片尾", "溢出菜单"),
        AudioPlayControl("menu_log", "日志", "溢出菜单"),
    )
}

/** 播放页只读快照：字段全部取自宿主观察到的 `AudioPlay` / ViewModel 真值，本屏不另立可变状态。 */
data class AudioPlayUiState(
    val title: String,
    val coverPath: String?,
    val coverSourceOrigin: String?,
    val subtitle: String,
    val chapterIndex: String?,
    val durTime: String,
    val allTime: String,
    val progress: Int,
    val buffer: Int,
    val maxProgress: Int,
    val speedLabel: String?,
    val timerLabel: String?,
    val playIconRes: Int,
    val prevEnabled: Boolean,
    val nextEnabled: Boolean,
    val playModeIconRes: Int,
    val loading: Boolean,
    val speedAvailable: Boolean,
    val hasBook: Boolean,
    val chapterCount: Int,
    val active: Boolean,
    /** 宿主裁定后是否有可用歌词（解析出非空时间轴行）；false 落「无歌词」占位。 */
    val lyricPresent: Boolean = false,
)

/** 页面文案（宿主按既有 string 资源解析后透传，本屏不直写文案字面量）。 */
data class AudioPlayLabels(
    val loading: String,
    val emptyMessage: String,
    val timer: String,
    val speed: String,
    val previous: String,
    val next: String,
    val playMode: String,
    val chapterList: String,
    val play: String,
    val pause: String,
)

/** 播放页动作回调：实现归宿主 Activity，本屏只做触发。 */
data class AudioPlayActions(
    val onBack: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onStopLongClick: () -> Unit,
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onPlayMode: () -> Unit,
    val onChapterList: () -> Unit,
    val onTimer: () -> Unit,
    val onSpeed: () -> Unit,
    val onSeek: (Int) -> Unit,
    val onSeekFinish: (Int) -> Unit,
)

/**
 * 音频播放屏装配。
 *
 * @param state 只读播放快照
 * @param labels 既有 string 资源解析出的文案
 * @param actions 控制动作回调
 * @param menuActions 溢出菜单动作（旧 options menu 条目逐条承接）
 * @param onLyricViewReady 宿主取回歌词 View 实例，歌词解析 / 高亮实现仍归宿主
 */
@Composable
fun AudioPlayScreen(
    state: AudioPlayUiState,
    labels: AudioPlayLabels,
    actions: AudioPlayActions,
    menuActions: List<ToolAction>,
    onLyricViewReady: (LyricViewX) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    val stage = resolveAudioPlayStage(
        hasBook = state.hasBook,
        chapterCount = state.chapterCount,
        loading = state.loading,
        active = state.active,
    )
    var menuOpen by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase)),
    ) {
        Column(Modifier.fillMaxSize()) {
            AudioPlayTopBar(
                title = state.title,
                menuActions = menuActions,
                menuOpen = menuOpen,
                onToggleMenu = { menuOpen = !menuOpen },
                onDismissMenu = { menuOpen = false },
                onBack = actions.onBack,
            )
            when (stage) {
                AudioPlayStage.LOADING -> LoadingStage(labels.loading)
                AudioPlayStage.EMPTY -> InkEmptyState(
                    message = labels.emptyMessage,
                    modifier = Modifier.fillMaxWidth(),
                )

                AudioPlayStage.IDLE, AudioPlayStage.READY -> PlaybackStage(
                    state = state,
                    labels = labels,
                    actions = actions,
                    onLyricViewReady = onLyricViewReady,
                )
            }
        }
    }
}

/** 顶栏：返回 + 书名 + 溢出菜单。 */
@Composable
private fun AudioPlayTopBar(
    title: String,
    menuActions: List<ToolAction>,
    menuOpen: Boolean,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalSkin.current.palette
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopBarButton(
                label = "←",
                desc = context.getString(R.string.back),
                onClick = onBack,
            )
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontSize = 17.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                maxLines = 1,
            )
            TopBarButton(
                label = "⋯",
                desc = context.getString(R.string.menu),
                onClick = onToggleMenu,
            )
        }
        if (menuOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissMenu,
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp, end = 8.dp)
                    .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                    .background(ComponentTokens.bgSurface)
                    .width(200.dp),
            ) {
                menuActions.forEach { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = action.enabled,
                                onClick = {
                                    onDismissMenu()
                                    action.onClick()
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = action.label,
                            style = TextStyle(
                                color = if (action.danger) {
                                    ComponentTokens.textAccent
                                } else {
                                    Color(palette.textSecondary)
                                },
                                fontSize = 14.sp,
                                fontFamily = InkFonts.composeSansFamily,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 顶栏文字形钮：48dp 触达区，自绘箭头 / 省略号。 */
@Composable
private fun TopBarButton(
    label: String,
    desc: String,
    onClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = desc }
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 20.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 加载态：暖金三点 + 加载文案，不允许空白。 */
@Composable
private fun LoadingStage(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        InkButton(
            text = label,
            variant = InkButtonVariant.SECONDARY,
            loading = true,
            enabled = false,
            onClick = {},
        )
    }
}

/** 有书档（IDLE / READY）：背景模糊封面 + 封面 + 歌词 + 章节信息 + 进度条 + 控制栏。 */
@Composable
private fun PlaybackStage(
    state: AudioPlayUiState,
    labels: AudioPlayLabels,
    actions: AudioPlayActions,
    onLyricViewReady: (LyricViewX) -> Unit,
) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverBlock(state = state)
        LyricHost(
            lyricPresent = state.lyricPresent,
            onLyricViewReady = onLyricViewReady,
        )
        BasicText(
            text = state.subtitle,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 16.sp,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        if (!state.chapterIndex.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = state.chapterIndex,
                style = TextStyle(
                    color = Color(palette.textTertiary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
        Spacer(Modifier.height(16.dp))
        ProgressRow(state = state, actions = actions)
        Spacer(Modifier.height(12.dp))
        ControlRow(
            state = state,
            labels = labels,
            actions = actions,
        )
    }
}

/**
 * 封面区：模糊背景 + 暗色遮罩 + 圆形封面。
 *
 * 环境退化口径：离线快照 / 无 Application 进程下 [BookCover] 静态初始化首触全局偏好即 NPE
 * （splitties appCtx 未初始化），同 JVM 再取该类连坐 NoClassDefFoundError。组合期先探测类是否可用：
 * 可用走真封面链路；不可用退化为绢纸圆形占位，不再触达 BookCover，帧不空白、不崩溃。
 * 真机 BookCover 恒可用，真封面加载与遮罩口径不变。
 */
@Composable
private fun CoverBlock(state: AudioPlayUiState) {
    val context = LocalContext.current
    val palette = LocalSkin.current.palette
    // 探测一次即锁定：离线环境类已标记初始化失败，重复探测只会复抛连坐错误。
    val coverReady = remember { runCatching { BookCover.toString() }.isSuccess }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (coverReady) {
            AndroidView(
                factory = { ctx -> ImageView(ctx) },
                update = { view ->
                    runCatching {
                        BookCover.loadBlur(
                            context = context,
                            path = state.coverPath,
                            sourceOrigin = state.coverSourceOrigin,
                        ).into(view)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(palette.scrim).copy(alpha = 0.36f)),
            )
            AndroidView(
                factory = { ctx -> CircleImageView(ctx) },
                update = { view ->
                    runCatching {
                        BookCover.load(
                            context = context,
                            path = state.coverPath,
                            sourceOrigin = state.coverSourceOrigin,
                        ).into(view)
                    }
                },
                modifier = Modifier
                    .size(200.dp)
                    .clip(CircleShape),
            )
        } else {
            // 离线占位：暗遮罩打底 + 绢纸圆面，圆心落书名首字，不引图片加载链路。
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(palette.scrim).copy(alpha = 0.36f)),
            )
            Box(
                Modifier
                    .size(200.dp)
                    .clip(CircleShape)
                    .background(ComponentTokens.bgSurface),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = state.title.firstOrNull()?.toString() ?: "篆",
                    style = TextStyle(
                        color = Color(palette.textTertiary),
                        fontSize = 40.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

/**
 * 歌词宿主：旧 LyricViewX 经 interop 承接；解析 / 高亮实现仍归宿主。
 *
 * 环境退化口径：LyricViewX 在 layoutlib 缺系统服务环境下构造即抛异常（静态初始化 / 构造器触达
 * 缺失服务）。组合期先构造一次探测：拿到真实例才挂 AndroidView 并回调宿主；构造失败退化为
 * 绢墨多行静态歌词占位，不留白、不崩溃。真机构造成功但宿主裁定无可用歌词时，落单行「无歌词」
 * 占位，不挂空视图；真歌词视图与就绪回调口径不变。
 */
@Composable
private fun LyricHost(
    lyricPresent: Boolean,
    onLyricViewReady: (LyricViewX) -> Unit,
) {
    val context = LocalContext.current
    // 探测一次即锁定：构造失败后不再重试该类，避免同 JVM 反复触发初始化连坐。
    val lyricView = remember { runCatching { LyricViewX(context) }.getOrNull() }
    when {
        lyricView == null -> LyricPlaceholder()
        !lyricPresent -> LyricEmptyPlaceholder()
        else -> AndroidView(
            factory = { lyricView.also(onLyricViewReady) },
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
        )
    }
}

/** 真机无歌词占位：单行三级墨色「无歌词」，不引歌词视图链路，不留白、不崩溃。 */
@Composable
private fun LyricEmptyPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "无歌词",
            style = placeholderLineStyle(ComponentTokens.textTertiary),
        )
    }
}

/** 离线歌词占位：三行绢墨衬线占位段，色槽取 ComponentTokens，不内联 hex。 */
@Composable
private fun LyricPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "────",
            style = placeholderLineStyle(ComponentTokens.textTertiary),
        )
        BasicText(
            text = "────────",
            style = placeholderLineStyle(ComponentTokens.textSecondary),
        )
        BasicText(
            text = "────",
            style = placeholderLineStyle(ComponentTokens.textTertiary),
        )
    }
}

/** 占位行文字样式：三级 / 二级墨色衬线，随宿主色槽走，不另造颜色。 */
private fun placeholderLineStyle(color: Color): TextStyle = TextStyle(
    color = color,
    fontSize = 14.sp,
    fontFamily = InkFonts.composeFamily,
)

/** 进度条行：当前时长 / 进度条（缓冲打底）/ 总时长。 */
@Composable
private fun ProgressRow(state: AudioPlayUiState, actions: AudioPlayActions) {
    val palette = LocalSkin.current.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = state.durTime,
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
        AudioSeekBar(
            progress = state.progress,
            buffer = state.buffer,
            max = state.maxProgress,
            enabled = state.active,
            onSeek = actions.onSeek,
            onSeekFinish = actions.onSeekFinish,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        )
        BasicText(
            text = state.allTime,
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 控制栏：定时 / 倍速 / 上一章 / 播放暂停 / 下一章 / 播放模式 / 章节列表。 */
@Composable
private fun ControlRow(
    state: AudioPlayUiState,
    labels: AudioPlayLabels,
    actions: AudioPlayActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlButton(
            iconRes = R.drawable.ic_timer_black_24dp,
            label = labels.timer,
            caption = state.timerLabel,
            onClick = actions.onTimer,
        )
        if (state.speedAvailable) {
            ControlButton(
                iconRes = R.drawable.ic_speed_control,
                label = labels.speed,
                caption = state.speedLabel,
                onClick = actions.onSpeed,
            )
        }
        ControlButton(
            iconRes = R.drawable.ic_skip_previous,
            label = labels.previous,
            enabled = state.prevEnabled,
            onClick = actions.onPrev,
        )
        PlayFab(
            iconRes = state.playIconRes,
            playLabel = labels.play,
            pauseLabel = labels.pause,
            loading = state.loading,
            onClick = actions.onTogglePlay,
            onLongClick = actions.onStopLongClick,
        )
        ControlButton(
            iconRes = R.drawable.ic_skip_next,
            label = labels.next,
            enabled = state.nextEnabled,
            onClick = actions.onNext,
        )
        ControlButton(
            iconRes = state.playModeIconRes,
            label = labels.playMode,
            onClick = actions.onPlayMode,
        )
        ControlButton(
            iconRes = R.drawable.ic_chapter_list,
            label = labels.chapterList,
            onClick = actions.onChapterList,
        )
    }
}

/** 次级控制钮：图标 + 标签，可选附加一行定时 / 倍速小标签。 */
@Composable
private fun ControlButton(
    iconRes: Int,
    label: String,
    caption: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .width(52.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = label,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(
                if (enabled) Color(palette.textPrimary) else Color(palette.textTertiary),
            ),
        )
        BasicText(
            text = label,
            style = TextStyle(
                color = if (enabled) Color(palette.textSecondary) else Color(palette.textTertiary),
                fontSize = 11.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            maxLines = 1,
        )
        if (!caption.isNullOrBlank()) {
            BasicText(
                text = caption,
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 10.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
                maxLines = 1,
            )
        }
    }
}

/** 主播放钮：圆形暖金底，长按停止；加载态叠三点。 */
@Composable
private fun PlayFab(
    iconRes: Int,
    playLabel: String,
    pauseLabel: String,
    loading: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(ComponentTokens.brandGold)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(if (loading) R.drawable.ic_pause_24dp else iconRes),
            contentDescription = if (iconRes == R.drawable.ic_pause_24dp) pauseLabel else playLabel,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(Color(palette.paperBase)),
        )
    }
}

/** 自绘横向进度条：轨道 + 缓冲段 + 已播段 + 拇指，拖动 / 点按回调节点归宿主。 */
@Composable
private fun AudioSeekBar(
    progress: Int,
    buffer: Int,
    max: Int,
    enabled: Boolean,
    onSeek: (Int) -> Unit,
    onSeekFinish: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    var trackWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val safeMax = max.coerceAtLeast(1)
    val playedFraction = (progress.toFloat() / safeMax).coerceIn(0f, 1f)
    val bufferFraction = (buffer.toFloat() / safeMax).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .onSizeChanged { trackWidth = it.width }
            .pointerInput(max, enabled) {
                detectTapGestures { offset ->
                    if (!enabled || trackWidth <= 0) return@detectTapGestures
                    val next = (offset.x / trackWidth.toFloat() * safeMax).toInt()
                        .coerceIn(0, safeMax)
                    onSeek(next)
                    onSeekFinish(next)
                }
            }
            .pointerInput(max, enabled) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (trackWidth > 0) {
                            onSeekFinish((playedFraction * safeMax).toInt())
                        }
                    },
                ) { change, _ ->
                    if (!enabled || trackWidth <= 0) return@detectHorizontalDragGestures
                    val next = (change.position.x / trackWidth.toFloat() * safeMax).toInt()
                        .coerceIn(0, safeMax)
                    onSeek(next)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(palette.strokeHairline)),
        )
        Box(
            Modifier
                .fillMaxWidth(bufferFraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(palette.strokeStrong)),
        )
        Box(
            Modifier
                .fillMaxWidth(playedFraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(palette.gold3)),
        )
        Box(
            Modifier
                .padding(start = with(density) { (playedFraction * trackWidth).toDp() })
                .size(16.dp)
                .clip(CircleShape)
                .background(Color(palette.gold1)),
        )
    }
}
