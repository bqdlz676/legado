package io.legado.app.core.shelfdensity.viewport

/**
 * 可见窗口输入快照（不可变纯数据；core 侧不读系统钟，布局度量由上层注入）。
 *
 * @param id 稳定标识；用于可见清单回传核对。
 * @param index 书脊在整条书架上的序号；吸附 / 钳制后次序仍按输入序号归并。
 * @param leftPx 书脊左缘坐标（像素，沿书架轴向）。
 * @param widthPx 书脊占宽（像素）；≤0 视为非法脊，可见计算时剔除。
 */
data class ViewportSpine(
    val id: String,
    val index: Int,
    val leftPx: Int,
    val widthPx: Int,
)
