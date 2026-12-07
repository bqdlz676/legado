package io.legado.app.core.bookthumb.slice

/**
 * 锚点定位器：把进度百分比换算成全文字符下标，越界百分比钳到 [0, 100]。
 *
 * 为什么独立成件：百分比钳位与下标推算属于纯算术，单列后可单独反例测试
 * （负百分比、超 100、空长度、单字符）；规划件只拿锚点排窗口，不掺定位口径。
 * 纯度闸：不读时钟、不读随机、不碰平台类型。
 */
internal object AnchorLocator {

    /**
     * 算锚点字符下标。
     *
     * 口径：下标 = 钳位后百分比 × (长度 - 1)，四舍五入取整；长度为 0 时防御按 1 处理，
     * 锚点恒为 0，不做除零。百分比 < 0 钳到 0、> 100 钳到 100，并在
     * [SliceAnchor.percentClamped] 留痕，避免上层误把越界入参当合法进度。
     *
     * @param textLen 全文字符长度；允许传 0（空文本防御）。
     * @param requestedPercent 入参进度百分比，可为任意实数。
     */
    fun locate(textLen: Int, requestedPercent: Double): SliceAnchor {
        // 钳位先于推算：越界值不参与比例乘法，保证同输入两次下标一致。
        val percent = requestedPercent.coerceIn(0.0, 100.0)
        val clamped = requestedPercent < 0.0 || requestedPercent > 100.0

        // 长度 0 时区间端点退化为 0，不能用 -1 参与乘法；长度 1 时比例恒落到 0。
        val lastIndex = (textLen - 1).coerceAtLeast(0)
        val rawIndex = Math.round(percent / 100.0 * lastIndex).toInt()
        val charIndex = rawIndex.coerceIn(0, lastIndex)

        return SliceAnchor(
            requestedPercent = requestedPercent,
            percent = percent,
            charIndex = charIndex,
            percentClamped = clamped,
        )
    }
}
