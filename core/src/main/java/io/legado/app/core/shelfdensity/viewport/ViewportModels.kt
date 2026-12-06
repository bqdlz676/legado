package io.legado.app.core.shelfdensity.viewport

/**
 * 可见窗口 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：算成 / 数据不足互斥，禁 `null` 兜底；窗口绘制归接线层另单。
 */

/** 半露书脊吸附处置：未触发 / 吸附进窗 / 吸出窗口；三态互斥。 */
enum class ViewportSnap {
    /** 无半露书脊触发吸附，窗口按原始可见区间返回。 */
    NONE,

    /** 有半露书脊露出过半，窗口边缘外扩把它完整纳入。 */
    SNAP_IN,

    /** 有半露书脊露出不足半幅，将它从可见清单剔除。 */
    SNAP_OUT,
}

/**
 * 窗口坐标区间（不可变）。
 * @param startPx 左缘坐标（像素）；钳制后恒在 [0, contentWidthPx]。
 * @param endPx 右缘坐标（像素）；恒 ≥ [startPx]，且 ≤ 内容宽。
 */
data class ViewportWindow(
    val startPx: Int,
    val endPx: Int,
)

/**
 * 单窗口可见切片（不可变）。
 * @param window 钳制与吸附后的最终窗口区间。
 * @param firstIndex 可见首脊序号；无可见脊时为 -1。
 * @param lastIndex 可见末脊序号；无可见脊时为 -1。
 * @param visibleIds 可见书脊标识清单，次序与输入次序一致。
 * @param snap 半露吸附处置；SNAP_IN 优先于 SNAP_OUT 记录。
 * @param clamped 原始窗口是否曾被越界钳制；`true` 表示起点 / 终点触过边界。
 */
data class ViewportSlice(
    val window: ViewportWindow,
    val firstIndex: Int,
    val lastIndex: Int,
    val visibleIds: List<String>,
    val snap: ViewportSnap,
    val clamped: Boolean,
)

/** 封闭结果：算成 / 数据不足 两态互斥，禁 `null`。 */
sealed class ViewportResult {

    /** 已算成：可见切片齐备。 */
    data class Computed(
        val slice: ViewportSlice,
    ) : ViewportResult()

    /** 数据不足 / 规格非法：内容宽为负等；上层须先补布局数据，不得猜默认窗口兜底。 */
    data class InsufficientData(
        val reason: String,
    ) : ViewportResult()
}

/**
 * 批量窗口输入：一组待计算的原始窗口区间。
 * @param startPx 原始左缘（像素）；越界由门面钳制。
 * @param endPx 原始右缘（像素）。
 */
data class ViewportRequest(
    val startPx: Int,
    val endPx: Int,
)
