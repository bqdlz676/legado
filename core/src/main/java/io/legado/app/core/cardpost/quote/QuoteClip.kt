package io.legado.app.core.cardpost.quote

/**
 * 引文裁切 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：裁切成功 / 数据不足互斥，禁 `null` 兜底；省略号是否落头 / 落尾
 * 由布尔标记回传，展示拼装归接线层，本件不渲染卡面。
 */

/**
 * 裁切后的引文片段。
 * @param text 展示文本（保留正文 + 按标记拼好的省略号）。
 * @param headEllipsis 首部是否出省略号（尾锚点裁头时为 `true`）。
 * @param tailEllipsis 尾部是否出省略号（头锚点裁尾时为 `true`）。
 * @param retainedChars 保留正文字数（不含省略号）。
 * @param droppedChars 被裁掉的正文字数。
 * @param cutAtSentenceBoundary 是否按句界落刀；`false` 表示首句即超上限，走了硬切兜底。
 */
data class QuoteClip(
    val text: String,
    val headEllipsis: Boolean,
    val tailEllipsis: Boolean,
    val retainedChars: Int,
    val droppedChars: Int,
    val cutAtSentenceBoundary: Boolean,
)

/**
 * 裁切封闭结果：片段 / 数据不足 两态互斥，禁 `null`。
 */
sealed class QuoteCutResult {

    /**
     * 裁切完成。
     * @param clip 片段结果。
     */
    data class Clipped(
        val clip: QuoteClip,
    ) : QuoteCutResult()

    /**
     * 数据不足 / 配置非法：上限 ≤0 等；上层须先补配置再裁，不得猜默认上限兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : QuoteCutResult()
}
