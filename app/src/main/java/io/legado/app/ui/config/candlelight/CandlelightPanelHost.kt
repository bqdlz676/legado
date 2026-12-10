package io.legado.app.ui.config.candlelight

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.constant.PreferKey
import io.legado.app.help.candlelight.CandlelightGradient
import io.legado.app.ui.book.read.ink.CandlelightOverlay
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkSwitch
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import kotlin.math.roundToInt

/**
 * 烛光渐变设置小面板宿主：B3 设置页「烛光渐变」注册行点击后挂起。
 *
 * 面板口径：
 *  - 开关 + 强度拖拽落 SP（[PreferKey.candlelightEnabled] / [PreferKey.candlelightIntensity]），
 *    状态源唯一在持久化层，面板不持第二份布尔；
 *  - 预览区直接消费内核 [CandlelightGradient.Params]，与阅读页叠加层同一套参数口径，实时随
 *    开关 / 强度刷新；
 *  - 只做渲染层叠加，不碰排版 / 翻页 / 字体链；预览底色取宣纸 token [InkTokens.BG_PAGE]。
 */
@Composable
fun CandlelightPanelHost(onBack: () -> Unit) {
    val context = LocalContext.current
    // 系统返回键：先关面板槽位（onBack 由设置页宿主清槽位），回到分组列表；
    // 分组列表层再返回交主壳 BackHandler 收口，面板不直接退壳。
    BackHandler { onBack() }
    var enabled by remember {
        mutableStateOf(context.getPrefBoolean(PreferKey.candlelightEnabled, false))
    }
    var intensity by remember {
        mutableStateOf(
            context.getPrefInt(
                PreferKey.candlelightIntensity,
                CandlelightGradient.DEFAULT_INTENSITY_PERCENT,
            ).coerceIn(0, 100),
        )
    }

    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    val previewParams = remember(enabled, intensity, previewSize) {
        CandlelightGradient.compute(
            sourceX = 0f,
            sourceY = 0f,
            widthPx = previewSize.width,
            heightPx = previewSize.height,
            intensity = intensity / 100f,
            enabled = enabled,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        BasicText(
            text = "烛光渐变",
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = "左上 2800K 暖光，可开关、强度可调；仅渲染层叠加，不影响排版与翻页。",
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
        )
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = "启用烛光",
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp),
                )
                BasicText(
                    text = if (enabled) "已开启暖光叠加" else "已关闭，平光无叠加",
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
                )
            }
            InkSwitch(
                checked = enabled,
                onToggle = { next ->
                    enabled = next
                    context.putPrefBoolean(PreferKey.candlelightEnabled, next)
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "强度",
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp),
                modifier = Modifier.width(56.dp),
            )
            CandlelightSlider(
                percent = intensity,
                onPercentChange = { next ->
                    intensity = next
                    context.putPrefInt(PreferKey.candlelightIntensity, next)
                },
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = "$intensity%",
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
                modifier = Modifier.width(48.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        BasicText(
            text = "实时预览",
            style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(0.dp)
                .onSizeChanged { previewSize = it },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(InkTokens.BG_PAGE, RectangleShape),
            )
            CandlelightOverlay(params = previewParams, modifier = Modifier.fillMaxSize())
        }

        Spacer(Modifier.height(16.dp))
        InkButton(
            text = "返回",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.GHOST,
        )
    }
}

/**
 * 强度拖拽滑杆：点击跳转 / 横向拖动改值，百分制 0..100 由调用方钳制落盘。
 * 轨道与滑块均取 token 色，不套 Material Slider。
 */
@Composable
private fun CandlelightSlider(
    percent: Int,
    onPercentChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var trackSize by remember { mutableStateOf(IntSize.Zero) }
    val fraction = (percent / 100f).coerceIn(0f, 1f)
    val knobDp = 26.dp

    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { trackSize = it }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = if (trackSize.width > 0) offset.x / trackSize.width else 0f
                    onPercentChange((f.coerceIn(0f, 1f) * 100f).roundToInt())
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    val f = if (trackSize.width > 0) change.position.x / trackSize.width else 0f
                    onPercentChange((f.coerceIn(0f, 1f) * 100f).roundToInt())
                }
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(8.dp)
                .background(InkTokens.COLOR_DIVIDER, RectangleShape),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset {
                    IntOffset(
                        (fraction * (trackSize.width - with(LocalDensity.current) { knobDp.toPx() }))
                            .roundToInt(),
                        0,
                    )
                }
                .size(knobDp)
                .background(InkTokens.BRAND_GOLD, RectangleShape),
        )
    }
}
