package io.legado.app.core.quotecanvas.canvas

/**
 * 引文画布的纯数值描述：宽、高、内边距（单位 px）。
 * 不持有任何系统绘制对象/视图实例，便于在纯 JVM 层做尺寸规划与单测。
 */
data class QuoteCanvas(
    val width: Int,
    val height: Int,
    val padding: Int
)
