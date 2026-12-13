package io.legado.app.ui.book.read.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxMode
import io.legado.app.audio.SfxModePrefStore
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.utils.toastOnUi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui.components.motion.InkMotion

/**
 * 阅读底栏（契约第五节：底栏 60dp 用 Compose 全吃）。
 *
 * 磨砂底（组件库 [frostGlass] 真实层模糊 + 暖金描边）+ 顶部细分隔线；进度 = 蚕丝金线 +
 * 朱砂圆点，点按轨道跳转。按钮统一走 [InkIconButton] 墨触，不写 ripple。收起态缩成 4dp 金线。
 */
@Composable
fun InkBottomBar(
    visible: Boolean,
    progress: Float,
    onCatalog: () -> Unit,
    onTts: () -> Unit,
    onMenu: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    ttsLabel: String = "朗读",
    onTtsLongClick: (() -> Unit)? = null,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val context = LocalContext.current
    // X63：底栏表面 / 文字 / 金线随当前预设色板，不再钉死冻结 token 浅色值。
    val palette = LocalD20Palette.current

    // X56 底栏磨砂：真实层模糊（frostGlass 统一 12dp 档）+ 暖金 1dp 描边；圆角取组件库 sheet 档。
    val barShape = RoundedCornerShape(
        topStart = ComponentTokens.sheetRadius,
        topEnd = ComponentTokens.sheetRadius,
    )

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

    // 进出进度：0 = 收起金线态，1 = 底栏落定；曲线走统一 sheet 弹簧（InkMotion.sheet）。
    // 首帧按当前 visible 落初值，避免快照 / 首帧把已展开的底栏先渲染成透明；后续开合由
    // LaunchedEffect 驱动弹簧滑行，离场段保留本体下滑淡出，不直接摘子树。
    // 命名避开形参 `progress`（阅读进度 0..1）：两者口径不同，不共用一个名字。
    val barProgress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        barProgress.animateTo(
            targetValue = if (visible) 1f else 0f,
            animationSpec = InkMotion.sheetSpring(),
        )
    }
    val barPx = with(LocalDensity.current) { InkTokens.BOTTOM_BAR_HEIGHT.toPx() }
    val enter = barProgress.value

    if (!visible && enter <= 0.001f) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(palette.gold),
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(InkTokens.BOTTOM_BAR_HEIGHT)
            .graphicsLayer {
                alpha = enter
                translationY = (1f - enter) * barPx
            }
            .frostGlass(shape = barShape)
            // X63：磨砂保底 tint 用预设同色系表面色覆盖，深色预设下底栏不留浅色割裂块。
            .background(palette.surface.copy(alpha = 0.72f), barShape)
            .border(1.dp, palette.gold, barShape),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BarAction("目录", onClick = onCatalog, testTag = "ll_catalog")

            ProgressTrack(
                progress = clamped,
                onSeek = onSeek,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            )

            // 朗读三态文案（D1）：Idle「朗读」/ Reading「暂停」/ Paused「续播」，由壳按状态位传。
            BarAction(
                ttsLabel,
                onClick = onTts,
                onLongClick = onTtsLongClick,
                testTag = "ll_read_aloud",
            )
            BarAction("更多", onClick = onMenu)

            // D27 阅读底栏最右端三态扬声器：点一下循环切 🔊/🔈/🔇，toast 浮出当前态文案。
            SfxToggleButton(
                mode = mode,
                onClick = {
                    val next = InkSoundPool.cycleMode()
                    mode = next
                    context.toastOnUi(next.toastLabel)
                },
            )
        }

        // 顶部分隔线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider)
                .align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun BarAction(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    testTag: String? = null,
) {
    val palette = LocalD20Palette.current
    InkIconButton(
        onClick = {
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_TAP_BUTTON)
            onClick()
        },
        onLongClick = onLongClick,
        modifier = Modifier
            // 测试定位物：由调用方传入旧菜单条目 id，仅承载测试匹配，不改视觉/行为。
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 10.dp),
    ) {
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = palette.muted,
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
    val palette = LocalD20Palette.current
    InkIconButton(onClick = onClick, modifier = Modifier.padding(horizontal = 10.dp)) {
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
            BasicText(
                text = mode.glyph,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = palette.muted,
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
    val palette = LocalD20Palette.current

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
                // 蚕丝金线轨道（金饰半透）
                drawLine(
                    color = palette.gold.copy(alpha = 0.5f),
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = lineH,
                )
                // 已读段金饰加深
                drawLine(
                    color = palette.gold,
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
