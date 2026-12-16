package io.legado.app.core.text.layout.column

/**
 * 跨栏元素落位后的栏条切分结果（不可变纯数据）。
 *
 * @property front 前段矩形（跨栏带上方，阅读先到一侧）；不切、非法或前段耗尽时为 null。
 * @property back 后段矩形（跨栏带下方，阅读后到一侧）；耗尽、不切或后段耗尽时为 null。
 * @property collapsed 后段高度 ≤0，只留前段。
 * @property oversize 跨栏带高于整栏，不做切分，原栏条整体留在 [front]。
 * @property vertical 书写模式留痕；竖排方位翻转归接线层，本件几何不镜像 x。
 */
data class SpanSplitResult(
    val front: ColumnBox?,
    val back: ColumnBox?,
    val collapsed: Boolean,
    val oversize: Boolean,
    val vertical: Boolean,
) {

    /** 切分后矩形总数（前段 + 后段）。 */
    val rectangleCount: Int
        get() = (if (front != null) 1 else 0) + (if (back != null) 1 else 0)
}

/**
 * 跨栏切分器：跨栏标题 / 图版横贯各栏后，受影响栏条被带沿切成上下两段。
 * 本件只算两段矩形与留痕标记，不排文字、不画带形。
 */
object SpanSplit {

    /**
     * 把跨栏元素插入后切分受影响栏条。
     *
     * 〔切分口径〕带沿沿 y 轴：前段 `[topY, bandTop)`，后段 `[bandBottom, bottomY)`，
     * 半开区间与 [ColumnBox] 同系。带顶 / 带底先钳进栏条上下沿，越界不吐框外矩形。
     *
     * @param box 受影响栏矩形；非法（宽 ≤0）不切，直出空结果。
     * @param spanTopY 跨栏带上沿 y（版心坐标）。
     * @param spanHeightPx 跨栏带厚度（px，沿 y 轴）。
     * @param vertical 是否竖排；模式随结果留痕，两种模式切分轴一致为 y，x 镜像归上层。
     */
    fun split(
        box: ColumnBox,
        spanTopY: Int,
        spanHeightPx: Int,
        vertical: Boolean,
    ): SpanSplitResult {
        if (box.invalid) {
            return SpanSplitResult(
                front = null,
                back = null,
                collapsed = false,
                oversize = false,
                vertical = vertical,
            )
        }

        // 跨栏带高于整栏：栏条压不住，不切，原栏条整体保留，交上层降级为不跨栏。
        if (spanHeightPx > box.heightPx) {
            return SpanSplitResult(
                front = box,
                back = null,
                collapsed = false,
                oversize = true,
                vertical = vertical,
            )
        }

        val bandTop = spanTopY.coerceIn(box.topY, box.bottomY)
        val bandBottom = (spanTopY + spanHeightPx).coerceIn(box.topY, box.bottomY)

        val front = box.copy(bottomY = bandTop).takeIf { it.heightPx > 0 }
        val back = box.copy(topY = bandBottom).takeIf { it.heightPx > 0 }

        // 后段耗尽：只留前段，标 collapsed；前段耗尽属对称边界，只留后段、不标 collapsed。
        if (back == null) {
            return SpanSplitResult(
                front = front,
                back = null,
                collapsed = true,
                oversize = false,
                vertical = vertical,
            )
        }

        return SpanSplitResult(
            front = front,
            back = back,
            collapsed = false,
            oversize = false,
            vertical = vertical,
        )
    }
}
