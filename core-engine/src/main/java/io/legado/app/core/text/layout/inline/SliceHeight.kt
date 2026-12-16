package io.legado.app.core.text.layout.inline

/**
 * 片段占高估算：正文片按正文行高，占位片按自身行数折算行高。
 *
 * 〔口径〕
 * - 单片高：正文片 = bodyRowHeight；占位片 = rows × rowPitch（rows 已是相对正文行的倍数）。
 * - 堆叠高（竖向流水预算用）：各片段高合计 = 正文行高 × 正文片数 + 各占位自身行高。
 * - 整行高：取最大片段高。为什么取最大而不是合计——占位元素可高于正文行
 *   （整图 / 整表跨多行），行内盒只要容下最高那块即可；合计是往下流水的预算，
 *   二者用途不同，不能互相替代。
 */
object SliceHeight {

    /** 单片占高；rowPitch 为一行占位折算高度，默认与正文行高同档。 */
    fun sliceHeight(
        slice: InlineSlice,
        bodyRowHeight: Float,
        rowPitch: Float = bodyRowHeight,
    ): Float =
        if (slice.kind == InlineKind.BODY) bodyRowHeight else slice.rows * rowPitch

    /** 堆叠高：各片段占高合计，供分页流水预算累计。 */
    fun stackedHeight(
        slices: List<InlineSlice>,
        bodyRowHeight: Float,
        rowPitch: Float = bodyRowHeight,
    ): Float {
        var total = 0f
        for (slice in slices) total += sliceHeight(slice, bodyRowHeight, rowPitch)
        return total
    }

    /** 整行高：所有片段中的最高值；空行取 0，不补虚高。 */
    fun lineHeight(
        slices: List<InlineSlice>,
        bodyRowHeight: Float,
        rowPitch: Float = bodyRowHeight,
    ): Float =
        slices.maxOfOrNull { sliceHeight(it, bodyRowHeight, rowPitch) } ?: 0f
}
