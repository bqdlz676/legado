package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.R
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
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui.config.b3.A11yPreferenceBridge

/**
 * 阅读底栏（契约第五节：底栏 60dp 用 Compose 全吃）。
 *
 * 磨砂底（组件库 [frostGlass] 真实层模糊 + 暖金描边）+ 顶部细分隔线；进度 = 蚕丝金线 +
 * 朱砂圆点，点按轨道跳转。按钮统一走 [InkIconButton] 墨触，不写 ripple。收起态缩成 4dp 金线。
 *
 * 取色口径：颜色只从 [ComponentTokens] 与 [LocalSkin.current.palette] 取，本件不写裸 hex；
 * 进出场只走组件库弹簧入场（[rememberSpringEnter] / [springEnter]），不另手搓曲线。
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
    // 颜色一律走当前皮肤色板：未提供 skin 时 LocalSkin 回落默认绢帛墨金，避免在组件内钉死浅色值。
    val palette = LocalSkin.current.palette

    // 底栏是半屏式面板，圆角取组件库 sheet 档，与顶栏磨砂带同一圆角口径，不另立圆角值。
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
        // 截图 / headless 宿主未装配：偏好取不到时不挂监听，避免空宿主解引用把底栏帧带崩；真实宿主路径行为不变。
        val prefs = runCatching { context.defaultSharedPreferences }.getOrNull()
        val listener =
            android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
                if (changed == SfxModePrefStore.PREF_KEY) mode = InkSoundPool.currentMode
            }
        prefs?.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs?.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // 进出场进度：0 = 收起金线态，1 = 底栏落定；大行程起落取 sheet 弹簧档（InkMotion.sheetSpring）。
    // 首帧按当前 visible 落初值，避免快照 / 首帧把已展开的底栏先渲染成透明；离场段进度回 0，
    // 由下方早期分支决定摘子树时机。透明度 / 上浮位移由 springEnter 层派生，不在屏内另写曲线。
    val enter = rememberSpringEnter(visible = visible, spec = InkMotion.sheetSpring<Float>())
    val enterProgress = enter.progress

    if (!visible && enterProgress <= 0.001f) {
        // 收起态：缩成一条 4dp 金线；金饰取皮肤 gold1（描金一阶），与顶栏金饰同槽。
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(Color(palette.gold1)),
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(InkTokens.BOTTOM_BAR_HEIGHT)
            .springEnter(enter)
            // X63：磨砂保底 tint 用同色系表面色覆盖，深色皮肤下底栏不留浅色割裂块；0.72 透明度与顶栏一致。
            .frostGlass(shape = barShape)
            .background(ComponentTokens.bgSurface.copy(alpha = ComponentTokens.surfaceTintAlpha), barShape)
            // 描边宽走组件库 borderWidth（1dp），与顶栏描边厚度对齐；描边色取皮肤 gold1 暖金。
            .border(ComponentTokens.borderWidth, Color(palette.gold1), barShape),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BarAction(
                label = stringResource(R.string.chapter_list),
                icon = R.drawable.ic_toc,
                description = A11yPreferenceBridge.labelFor("reader.toc", stringResource(R.string.chapter_list)),
                onClick = onCatalog,
                testTag = "ll_catalog",
            )

            ProgressTrack(
                progress = clamped,
                onSeek = onSeek,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = ComponentTokens.spaceXl),
            )

            // 朗读三态文案（D1）：Idle「朗读」/ Reading「暂停」/ Paused「续播」，由壳按状态位传。
            BarAction(
                label = ttsLabel,
                icon = R.drawable.ic_volume_up,
                description = ttsLabel,
                onClick = onTts,
                onLongClick = onTtsLongClick,
                testTag = "ll_read_aloud",
            )
            BarAction(
                label = stringResource(R.string.reader_menu_more),
                icon = R.drawable.ic_menu,
                description = A11yPreferenceBridge.labelFor("reader.menu", stringResource(R.string.reader_menu_more)),
                onClick = onMenu,
            )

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

        // 顶部分隔线：取组件库 colorDivider（墨色低透细线），不另立金 / 墨第二套分隔值。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ComponentTokens.borderWidth)
                .background(ComponentTokens.colorDivider)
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
    // F-12：线框图标槽位（目录 / 更多 / 朗读）；为空时回落文字标签。
    icon: Int? = null,
    // F-12：读屏播报文案；缺省回落标签文字。
    description: String? = null,
) {
    val palette = LocalSkin.current.palette
    InkIconButton(
        onClick = {
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_TAP_BUTTON)
            onClick()
        },
        onLongClick = onLongClick,
        contentDescription = description,
        modifier = Modifier
            // 测试定位物：由调用方传入旧菜单条目 id，仅承载测试匹配，不改视觉/行为。
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = description ?: label
            }
            .padding(horizontal = ComponentTokens.space10),
    ) {
        Box(modifier = Modifier.padding(vertical = ComponentTokens.spaceSm, horizontal = ComponentTokens.spaceSm)) {
            if (icon != null) {
                // F-12：线框图标 + 小标签（朗读三态文案仍可见；图标装饰语义置空，读屏走 BarAction 描述）。
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(icon),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(ComponentTokens.textSecondary),
                        modifier = Modifier.size(20.dp),
                    )
                    if (label.isNotBlank()) {
                        Spacer(Modifier.height(1.dp))
                        BasicText(
                            text = label,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = ComponentTokens.fontSize10,
                                color = ComponentTokens.textSecondary,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                BasicText(
                    text = label,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize13,
                        // 工具按钮文案属次级文字，取 textSecondary 档；不压到三级弱化档。
                        color = ComponentTokens.textSecondary,
                    ),
                )
            }
        }
    }
}

/**
 * D27 三态扬声器按钮（底栏最右端）。符号随 [mode] 切换；点击经同源状态位循环切态，
 * 不持有本地开关布尔。视觉与 [BarAction] 同口径，走 [InkIconButton] 墨触，不写 ripple。
 *
 * 为什么接这里：底栏最右端是 D27 全 App 音效三态的唯一可见入口，原先占位 emoji 字形
 * 表意不稳；切片-24 的 `AUDIO_STATES` 三枚矢量图正好对应全响 / 仅音效 /
 * 已静音三态，按 [InkSfxIcons.iconFor] 落位，读屏播报沿用三态 toast 文案。
 */
@Composable
private fun SfxToggleButton(mode: SfxMode, onClick: () -> Unit) {
    InkIconButton(onClick = onClick, modifier = Modifier.padding(horizontal = ComponentTokens.space10)) {
        Box(modifier = Modifier.padding(vertical = ComponentTokens.spaceMd, horizontal = ComponentTokens.spaceSm)) {
            Image(
                painter = painterResource(InkSfxIcons.iconFor(mode)),
                // 图标与工具文案同级，同取 textSecondary 次级文字档；线色走 token 不写裸 hex。
                colorFilter = ColorFilter.tint(ComponentTokens.textSecondary),
                contentDescription = mode.toastLabel,
                modifier = Modifier.size(20.dp),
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
    val palette = LocalSkin.current.palette

    // A-3：按下即抓轨、拖动连续回传 fraction、松手落页；点按落点与拖拽同口径换算。
    fun fractionAt(x: Float): Float =
        if (trackWidth > 0f) (x / trackWidth).coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier
            .height(24.dp)
            // 进度条语义收口到 InkA11y.progressDescription：读法「已读 N%」，
            // 不在本层另写百分比格式化；NaN / 越界由描述函数夹取兜底。
            .semantics {
                contentDescription = InkA11y.progressDescription(progress)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onSeek(fractionAt(down.position.x))
                    drag(down.id) { change ->
                        onSeek(fractionAt(change.position.x))
                        change.consume()
                    }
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
                // 蚕丝金线轨道：金饰半透（0.5），已读段再叠实金。
                drawLine(
                    color = Color(palette.gold1).copy(alpha = 0.5f),
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = lineH,
                )
                // 已读段金饰加深
                drawLine(
                    color = Color(palette.gold1),
                    start = Offset(0f, cy),
                    end = Offset(size.width * progress, cy),
                    strokeWidth = lineH,
                )
                // 朱砂圆点浮线上 2dp：取组件库 textAccent 朱砂强调色，不与金色轨道混用。
                val cx = (trackWidth * progress)
                    .coerceIn(dotRadius.toPx(), trackWidth - dotRadius.toPx())
                drawCircle(
                    color = ComponentTokens.textAccent,
                    radius = dotRadius.toPx(),
                    center = Offset(cx, cy),
                )
            },
        )
    }
}
