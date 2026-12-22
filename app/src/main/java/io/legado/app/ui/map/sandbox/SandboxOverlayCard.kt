package io.legado.app.ui.map.sandbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 共用磨砂浮层卡片口径：surfaceOverlay 半透叠色 + [ComponentTokens.cardRadius] 圆角 +
 * [ComponentTokens.borderWidth] 细边；沙盘信息卡 / 浮层签统一走这份，不再各写各的底色与圆角。
 *
 * 为什么收口到一份 modifier：浮层卡片曾各自取色 / 各自定圆角，磨砂浓度、描边粗细不一，
 * 同屏两张浮层看起来像两套皮；改动只集中在本文件，调肤感只动一处。
 */
@Composable
fun Modifier.sandboxOverlayCard(): Modifier {
    val palette = LocalSkin.current.palette
    val shape = RoundedCornerShape(ComponentTokens.cardRadius)
    return this
        .background(Color(palette.surfaceOverlay), shape)
        .border(ComponentTokens.borderWidth, Color(palette.gold1).copy(alpha = OVERLAY_BORDER_ALPHA), shape)
        .padding(ComponentTokens.spaceMd)
}

/** 浮层细边暖金不透明度：压在磨砂底上，只勾轮廓不抢内容。 */
private const val OVERLAY_BORDER_ALPHA: Float = 0.35f
