package io.legado.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 舆图浮层共用磨砂卡片规格（地球仪签排 / 沙盘信息卡 / 回放浮层同一套皮）。
 *
 * 口径：`surfaceOverlay` 半透叠色底 + 暖金发丝线描边 + [ComponentTokens.cardRadius] 圆角 +
 * [ComponentTokens.spaceMd] 内距；颜色全部走皮肤色板 token，不在调用侧写死色值。
 *
 * 为什么收口到一份 modifier：浮层卡片曾各自取色 / 各自定圆角，磨砂浓度、描边粗细不一，
 * 同屏两张浮层看起来像两套皮；调肤感只动本件一处。需要真高斯柔化背板的场景，
 * 走组件库 `FrostPanel` / `BackdropFrostPanel`，不在本 modifier 上叠前景内容指望背板被模糊。
 *
 * @param shape 卡片圆角，默认组件库卡片圆角档。
 * @param backgroundAlpha 磨砂底不透明度；1f 为色板原色，压低即更透底图。
 * @param borderAlpha 发丝描边不透明度；传 0f 即不描边。
 * @param contentPadding 内容内距，默认四周 spaceMd。
 */
@Composable
fun Modifier.mapOverlayCard(
    shape: Shape = RoundedCornerShape(ComponentTokens.cardRadius),
    backgroundAlpha: Float = 1f,
    borderAlpha: Float = OVERLAY_BORDER_ALPHA,
    contentPadding: PaddingValues = PaddingValues(ComponentTokens.spaceMd),
): Modifier {
    // 皮肤色板组合期读一次：LocalSkin 缺省回落绢帛墨金、未提供皮肤不抛异常；只读一次，不进绘制回调。
    val palette = LocalSkin.current.palette
    return this
        .background(Color(palette.surfaceOverlay).copy(alpha = backgroundAlpha.coerceIn(0f, 1f)), shape)
        .then(
            if (borderAlpha > 0f) {
                Modifier.border(
                    ComponentTokens.borderWidth,
                    Color(palette.gold1).copy(alpha = borderAlpha.coerceIn(0f, 1f)),
                    shape,
                )
            } else {
                Modifier
            },
        )
        .padding(contentPadding)
}

/** 浮层细边暖金不透明度：压在磨砂底上，只勾轮廓不抢内容。 */
private const val OVERLAY_BORDER_ALPHA: Float = 0.35f
