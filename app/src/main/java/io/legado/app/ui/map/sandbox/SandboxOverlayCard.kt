package io.legado.app.ui.map.sandbox

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.map.mapOverlayCard

/**
 * 沙盘浮层卡片口径：委托舆图共用磨砂规格 [mapOverlayCard]。
 *
 * 保留本符号仅为既有沙盘 / 回放调用点的源码兼容；磨砂底、发丝描边、圆角与内距真值都在
 * [mapOverlayCard] 单点维护，本件不再另取色 / 另定圆角。新浮层直接用 [mapOverlayCard]。
 */
@Composable
fun Modifier.sandboxOverlayCard(): Modifier = this.mapOverlayCard()
