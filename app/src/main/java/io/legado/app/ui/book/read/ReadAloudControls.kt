package io.legado.app.ui.book.read

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.dpToPx
import kotlin.math.roundToInt

/**
 * 朗读浮条（旧 View 绑定 / 旧布局 id 链已退役，本件为 Compose 承接）。
 *
 * 位置仍取安全视口分数（旋转后仍可达）；旧壳能力逐条保留：
 * 暂停/继续切换、回到朗读位置、从此处朗读、紧凑态（隐图标 / 短文案 / 单行）、
 * 底色透明度与暖描边、拖拽贴边、位置分数持久化、翻页累积自动隐藏、状态 save/restore。
 */
class ReadAloudControls(
    private val host: FrameLayout,
    private val refresh: () -> Unit,
) : SharedPreferences.OnSharedPreferenceChangeListener {

    private val context: Context = host.context
    private val prefs = context.defaultSharedPreferences

    // ── 旧壳真值字段（行为口径不变） ──
    private var menuVisible = false
    private var hidden = false
    private var movement = 0f
    private var wasFollowing = true
    private var running = false
    private var dragging = false

    // ── Compose 快照镜像 ──
    private var barVisible by mutableStateOf(false)
    private var showPause by mutableStateOf(true)
    private var compact by mutableStateOf(false)
    private var scale by mutableStateOf(1f)
    private var barWidthPx by mutableStateOf(0)
    private var barHeightPx by mutableStateOf(0)
    private var barOffsetX by mutableFloatStateOf(0f)
    private var barOffsetY by mutableFloatStateOf(0f)
    private var hostWidth by mutableStateOf(0)
    private var hostHeight by mutableStateOf(0)
    private var bgColor by mutableStateOf(0)
    private var fgColor by mutableStateOf(0)
    private var opacity by mutableStateOf(0.9f)
    private var pauseIconRes by mutableStateOf(R.drawable.ic_pause_24dp)
    private var pauseDescRes by mutableStateOf(R.string.pause)

    private val composeView = ComposeView(context)

    init {
        prefs.registerOnSharedPreferenceChangeListener(this)
        host.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        composeView.setContent { BarContent() }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (key?.startsWith("readAloudControls") == true) {
            if (key != PreferKey.readAloudControlsX && key != PreferKey.readAloudControlsY) reveal()
            else position()
        }
    }

    fun update(menuVisible: Boolean) {
        this.menuVisible = menuVisible
        val following = ReadAloud.followReadAloudPosition
        val isRun = BaseReadAloudService.isRun
        if (isRun != running || following && !wasFollowing) {
            hidden = false
            movement = 0f
        }
        running = isRun
        wasFollowing = following
        val pauseEnabled = following && prefs.getBoolean(PreferKey.readAloudControlsPause, true)
        val shouldShow = ReadAloudBarVisibility.shouldShow(
            isRun, following, menuVisible, pauseEnabled,
            prefs.getBoolean(PreferKey.readAloudControlsPosition, true),
        ) && !hidden
        barVisible = shouldShow
        if (!shouldShow) return
        showPause = pauseEnabled
        val background = context.bottomBackground
        val foreground = context.getPrimaryTextColor(ColorUtils.isColorLight(background))
        opacity = prefs.getInt(PreferKey.readAloudControlsOpacity, 90).coerceIn(0, 100) / 100f
        bgColor = background
        fgColor = foreground
        pauseIconRes = if (BaseReadAloudService.pause) R.drawable.ic_play_24dp else R.drawable.ic_pause_24dp
        pauseDescRes = if (BaseReadAloudService.pause) R.string.resume else R.string.pause
        updateSize(pauseEnabled)
        position()
    }

    private fun updateSize(pauseEnabled: Boolean) {
        val width = minOf(
            readAloudControlWidth(prefs).dpToPx(),
            (hostWidth - 32.dpToPx()).coerceAtLeast(85.dpToPx()),
        )
        scale = width / 288f.dpToPx()
        val height = (width / 6f).roundToInt().coerceAtLeast(1)
        barWidthPx = if (pauseEnabled) height else width
        barHeightPx = height
        compact = scale < .65f
    }

    fun onMovement(percentOfPage: Float) {
        if (!BaseReadAloudService.isRun || ReadAloud.followReadAloudPosition || menuVisible || hidden ||
            !prefs.getBoolean(PreferKey.readAloudControlsAutoHide, false) || percentOfPage <= 0f
        ) return
        movement += percentOfPage
        if (movement >= prefs.getInt(PreferKey.readAloudControlsThreshold, 100).coerceIn(10, 500)) {
            hidden = true
            refresh()
        }
    }

    fun reveal(resetPosition: Boolean = false) {
        hidden = false
        movement = 0f
        if (resetPosition) prefs.edit().remove(PreferKey.readAloudControlsX)
            .remove(PreferKey.readAloudControlsY).apply()
        refresh()
    }

    private fun safeBounds(): FloatArray {
        val insets = ViewCompat.getRootWindowInsets(host)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
        val left = (insets?.left ?: 0).toFloat()
        val top = (insets?.top ?: 0).toFloat()
        val right = (hostWidth - (insets?.right ?: 0) - barWidthPx).toFloat().coerceAtLeast(left)
        val bottom = (hostHeight - (insets?.bottom ?: 0) - barHeightPx).toFloat().coerceAtLeast(top)
        return floatArrayOf(left, top, right, bottom)
    }

    private fun position() {
        if (barWidthPx == 0 || hostHeight == 0 || dragging) return
        val (left, top, right, bottom) = safeBounds()
        val dock = prefs.getBoolean(PreferKey.readAloudControlsDock, false)
        var x = prefs.getFloat(PreferKey.readAloudControlsX, .5f)
        x = if (x.isFinite()) x.coerceIn(0f, 1f) else .5f
        if (dock) x = if (x < .5f) 0f else 1f
        val y = prefs.getFloat(PreferKey.readAloudControlsY, -1f)
        barOffsetX = left + (right - left) * x
        barOffsetY = if (y.isFinite() && y >= 0f) top + (bottom - top) * y.coerceIn(0f, 1f)
            else (bottom - 24.dpToPx()).coerceAtLeast(top)
    }

    // ── 动作出口：优先回宿主 Activity 既有出口；宿主缺失时回落模型层同口径调用 ──

    private fun activity() = context as? ReadBookActivity

    private fun onPauseToggle() {
        activity()?.onAloudBarPauseToggle() ?: run {
            if (BaseReadAloudService.pause) ReadAloud.resume(context) else ReadAloud.pause(context)
        }
    }

    private fun onBackToSpeech() {
        activity()?.onAloudBarBackToSpeech()
    }

    private fun onReadFromHere() {
        activity()?.onAloudBarReadFromHere() ?: ReadBook.readAloud()
    }

    private fun onPauseLongClick() {
        ReadAloud.stop(context)
    }

    fun save() = Bundle().apply {
        putBoolean("hidden", hidden)
        putFloat("movement", movement)
    }

    fun restore(state: Bundle?) {
        hidden = state?.getBoolean("hidden") ?: false
        movement = state?.getFloat("movement") ?: 0f
        running = BaseReadAloudService.isRun
        wasFollowing = ReadAloud.followReadAloudPosition
    }

    fun dispose() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        host.removeView(composeView)
    }

    @Composable
    private fun BarContent() {
        val density = LocalDensity.current
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    hostWidth = size.width
                    hostHeight = size.height
                },
        ) {
            if (!barVisible) return@Box
            LaunchedEffect(hostWidth, hostHeight, barVisible, showPause, compact) { position() }

            val bg = Color(bgColor)
            val fg = Color(fgColor)
            val strokeAlpha = if (AppConfig.isEInkMode) 1f else .25f
            val barWdp = with(density) { barWidthPx.toDp() }
            val barHdp = with(density) { barHeightPx.toDp() }
            val dragEnabled = prefs.getBoolean(PreferKey.readAloudControlsDrag, false)

            Box(
                Modifier
                    .offset { IntOffset(barOffsetX.roundToInt(), barOffsetY.roundToInt()) }
                    .width(barWdp)
                    .height(barHdp)
                    // 测试定位物：旧浮条容器 id read_aloud_float_bar_container，仅承载测试匹配，不改布局/行为。
                    .testTag("read_aloud_float_bar_container")
                    .pointerInput(dragEnabled, showPause, compact) {
                        if (dragEnabled) {
                            detectDragGestures(
                                onDragStart = { dragging = true },
                                onDrag = { change, dragAmount ->
                                    val (l, t, r, b) = safeBounds()
                                    barOffsetX = (barOffsetX + dragAmount.x).coerceIn(l, r)
                                    barOffsetY = (barOffsetY + dragAmount.y).coerceIn(t, b)
                                    change.consume()
                                },
                                onDragEnd = {
                                    val (l, t, r, b) = safeBounds()
                                    val fx = (barOffsetX - l) / (r - l).coerceAtLeast(1f)
                                    val fy = (barOffsetY - t) / (b - t).coerceAtLeast(1f)
                                    prefs.edit()
                                        .putFloat(PreferKey.readAloudControlsX, fx)
                                        .putFloat(PreferKey.readAloudControlsY, fy)
                                        .apply()
                                    dragging = false
                                    position()
                                },
                                onDragCancel = { dragging = false; position() },
                            )
                        }
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(barWdp)
                        .height(barHdp)
                        .clip(RoundedCornerShape(50))
                        .background(bg.copy(alpha = opacity))
                        .border(1.dp, fg.copy(alpha = strokeAlpha), RoundedCornerShape(50)),
                ) {
                    if (showPause) {
                        PauseButton(fg)
                    } else {
                        ActionItem(
                            iconRes = R.drawable.ic_read_aloud,
                            labelRes = if (compact) {
                                R.string.read_aloud_back_short
                            } else {
                                R.string.back_to_speaking_position
                            },
                            fg = fg,
                            onClick = ::onBackToSpeech,
                            rowTag = "ll_back_to_speech",
                            textTag = "tv_back_to_speech",
                        )
                        BarDivider(fg)
                        ActionItem(
                            iconRes = R.drawable.ic_play_24dp,
                            labelRes = if (compact) {
                                R.string.read_aloud_here_short
                            } else {
                                R.string.read_aloud_from_here
                            },
                            fg = fg,
                            onClick = ::onReadFromHere,
                            rowTag = "ll_read_from_here",
                            textTag = "tv_read_from_here",
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun PauseButton(fg: Color) {
        val density = LocalDensity.current
        val padDp = (12f * scale).dpToPx() / density.density
        Box(
            Modifier
                .size(with(density) { barHeightPx.toDp() })
                .combinedClickable(
                    onClick = ::onPauseToggle,
                    onLongClick = ::onPauseLongClick,
                )
                .padding(padDp.dp)
                // 测试定位物：旧暂停钮 id iv_pause_aloud；Role.Button 供读屏/测试识别为可点按钮。
                .testTag("iv_pause_aloud")
                .semantics { role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(pauseIconRes),
                contentDescription = context.getString(pauseDescRes),
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(fg),
            )
        }
    }

    @Composable
    private fun ActionItem(
        iconRes: Int,
        labelRes: Int,
        fg: Color,
        onClick: () -> Unit,
        rowTag: String? = null,
        textTag: String? = null,
    ) {
        val density = LocalDensity.current
        val padHdp = ((if (compact) 2f else 8f) * scale).dpToPx() / density.density
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .combinedClickable(onClick = onClick)
                .padding(horizontal = padHdp.dp, vertical = 0.dp)
                .then(if (rowTag != null) Modifier.testTag(rowTag) else Modifier),
        ) {
            if (!compact) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = context.getString(labelRes),
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(fg),
                )
                Spacer(Modifier.width(4.dp))
            }
            BasicText(
                text = context.getString(labelRes),
                modifier = if (textTag != null) Modifier.testTag(textTag) else Modifier,
                style = TextStyle(
                    color = fg,
                    fontSize = ((if (compact) 22f else 14f) * scale).sp,
                    fontFamily = FontFamily.Serif,
                ),
                maxLines = if (compact) 1 else 2,
            )
        }
    }

    @Composable
    private fun BarDivider(fg: Color) {
        val density = LocalDensity.current
        val dividerHdp = ((20f * scale).dpToPx() / density.density).coerceAtLeast(1f)
        Spacer(
            Modifier
                .width(1.dp)
                .height(dividerHdp.dp)
                .background(fg.copy(alpha = .3f))
                // 测试定位物：旧分隔线 id v_bar_divider，仅承载测试匹配，不改视觉/行为。
                .testTag("v_bar_divider"),
        )
    }
}

internal fun readAloudControlWidth(prefs: SharedPreferences): Int =
    prefs.getInt(
        PreferKey.readAloudControlsWidth,
        prefs.getInt(PreferKey.readAloudControlsSize, 48).coerceIn(48, 72) * 6,
    ).coerceIn(85, 432)
