package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxMode
import io.legado.app.audio.SfxModePrefStore
import io.legado.app.audio.SfxModeToast
import io.legado.app.utils.defaultSharedPreferences

/**
 * 阅读底栏（契约第五节：底栏 60dp 用 Compose 全吃）。
 *
 * 纸面 [InkTokens.bgSurface] 底 + 顶部细分隔线；进度 = 蚕丝金线 + 朱砂圆点，
 * 点按轨道跳转。按钮统一走 [InkIconButton] 墨触，不写 ripple。
 * 收起态缩成 4dp 金线。
 */
@Composable
fun InkBottomBar(
    visible: Boolean,
    progress: Float,
    onCatalog: () -> Unit,
    onTts: () -> Unit,
    onMenu: () -> Unit,
    // 对照阅读入口：仅做导航回调（拉起 ParallelReadingActivity），不读/写阅读进度、字号、主题、翻页模式；
    // 适用条件：竖排壳底栏与既有目录/朗读/更多同级，走同一 BarAction 墨触写法，不另造菜单框架。
    onParallelReading: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val context = LocalContext.current

    // D27 三态同源：绑定持久化桩口；本地态初值取自同一状态位，不另存第二份开关值。
    LaunchedEffect(Unit) { InkSoundPool.bindModeStore(SfxModePrefStore) }
    var mode by remember { mutableStateOf(InkSoundPool.currentMode) }

    // 设置页镜像 → 底栏：监听同一偏好键，回调只重读状态位（不写、不缓存第二份）；
    // 为什么用偏好监听而不是事件总线：两处本就是同一键的两个视图，监听键变更不会漏改。
    DisposableEffect(context) {
        val prefs = context.defaultSharedPreferences
        val listener =
            android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
                if (changed == SfxModePrefStore.PREF_KEY) mode = InkSoundPool.currentMode
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    if (!visible) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(InkTokens.brandGold),
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(InkTokens.BOTTOM_BAR_HEIGHT)
            .background(InkTokens.bgSurface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BarAction("目录", onClick = onCatalog)

            ProgressTrack(
                progress = clamped,
                onSeek = onSeek,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            )

            BarAction("朗读", onClick = onTts)
            // 对照阅读：与「朗读」「更多」同级的直出动作，点击只把事件回传宿主 Activity 拉起对照面板；
            // 本层不持有目标 Activity、不做取数，章节正文/批注由 ParallelReadingActivity 自 ReadBook 只读。
            BarAction("对照阅读", onClick = onParallelReading)
            BarAction("更多", onClick = onMenu)

            // D27 阅读底栏最右端三态扬声器：点一下循环切 🔊/🔈/🔇，toast 浮出当前态文案。
            SfxToggleButton(
                mode = mode,
                onClick = {
                    // 这里刻意不播 tap_button：本按钮就是音效总闸，按下去先响一声再关掉会像「关了还在响」。
                    // 反馈改由图标三态变化 + toast 文案承担。
                    val next = InkSoundPool.cycleMode()
                    mode = next
                    // 同设置页口径：1s 自动消失，而不是平台 SHORT 的 ≈2s。
                    SfxModeToast.show(context, next.toastLabel)
                },
            )
        }

        // 顶部分隔线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(InkTokens.colorDivider)
                .align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun BarAction(label: String, onClick: () -> Unit) {
    InkIconButton(onClick = onClick, modifier = Modifier.padding(horizontal = 10.dp)) {
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = InkTokens.textSecondary,
                ),
            )
        }
    }
}

/**
 * D27 三态扬声器按钮（底栏最右端）。符号随 [mode] 切换；点击经同源状态位循环切态，
 * 不持有本地开关布尔。视觉与 [BarAction] 同口径，走 [InkIconButton] 墨触，不写 ripple。
 */
@Composable
private fun SfxToggleButton(mode: SfxMode, onClick: () -> Unit) {
    InkIconButton(onClick = onClick, modifier = Modifier.padding(horizontal = 10.dp)) {
        Box(
            modifier = Modifier
                .padding(vertical = 8.dp, horizontal = 4.dp)
                // 三态可见符号是 emoji，读屏读出来只有「喇叭」两个字：补一句人话描述当前档位，
                // 与沙盘喇叭（ReplayScreen）同口径，判据 6 的「三态都有 contentDescription」两处一致。
                .semantics { contentDescription = "音效反馈：${mode.toastLabel}；点一下切换" },
        ) {
            BasicText(
                text = mode.glyph,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = InkTokens.textSecondary,
                ),
            )
        }
    }
}

@Composable
private fun ProgressTrack(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var trackWidth by remember { mutableStateOf(1f) }
    val dotRadius = 5.dp

    Box(
        modifier = modifier
            .height(24.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = if (trackWidth > 0f) {
                        (offset.x / trackWidth).coerceIn(0f, 1f)
                    } else 0f
                    onSeek(fraction)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            onDraw = {
                trackWidth = size.width
                val cy = size.height / 2f
                val lineH = 2.dp.toPx()
                // 蚕丝金线轨道
                drawLine(
                    color = InkTokens.brandGold,
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = lineH,
                )
                // 已读段铜色加深
                drawLine(
                    color = InkTokens.brandCopper,
                    start = Offset(0f, cy),
                    end = Offset(size.width * progress, cy),
                    strokeWidth = lineH,
                )
                // 朱砂圆点浮线上 2dp
                val cx = (trackWidth * progress)
                    .coerceIn(dotRadius.toPx(), trackWidth - dotRadius.toPx())
                drawCircle(
                    color = InkTokens.textAccent,
                    radius = dotRadius.toPx(),
                    center = Offset(cx, cy),
                )
            },
        )
    }
}
