package io.legado.app.ui.main.bookshelf

/**
 * 落文 · 竖排书名的行数适配（N-070，纯 JVM）
 *
 * 为什么要有它：书架卡片的书名是「竖排字列 + 书名即封面」（切片-10），字数上限由 [verticalTitle] 收在 5 字 + 省略号。
 * 但字号会随系统字体缩放走：无障碍 200% 时 22sp 变 44sp，5 个字在 72dp 的竖列预算里放不下，
 * 结果是最下面一两个字被卡片边缘硬裁——「看不全书名」比「显示省略号」更糟，也没有任何提示。
 *
 * 判据边界：
 * - 预算按「可用高度 dp ÷ (行高 sp × 字体缩放)」向下取整，至少 1 行（极端小卡 + 超大字体时仍显示首字 + 省略号）。
 * - 放不下时把最后一格换成省略号，而不是空白或硬裁；能放下时原文照排，不额外加省略号（不制造假截断）。
 * - 本对象只做纯数学，不读 Compose 状态，可直接单测。
 */
object ShelfTitleFit {

    /** 截断标记：中文竖排习惯用单字符省略号，不用「...」。 */
    const val ELLIPSIS: String = "…"

    /**
     * 竖排最多能放几行（= 几个字）。
     *
     * @param availableHeightDp 竖列可用高度（dp），本卡片取与朱砂进度竖线同高的预算。
     * @param lineHeightSp 单行行高（sp，含行距）。
     * @param fontScale 系统字体缩放（`LocalDensity.current.fontScale`，200% 时为 2.0）。
     */
    fun maxVerticalLines(availableHeightDp: Float, lineHeightSp: Float, fontScale: Float): Int {
        if (availableHeightDp <= 0f || lineHeightSp <= 0f || fontScale <= 0f) return 1
        val perLine = lineHeightSp * fontScale
        return (availableHeightDp / perLine).toInt().coerceAtLeast(1)
    }

    /**
     * 按行数上限折出竖排字列；放不下时末位用省略号占位。
     *
     * @param chars 已经过 [verticalTitle] 归一（去空白、已带「…」）的字列。
     * @param maxLines 由 [maxVerticalLines] 算出的上限。
     */
    fun fitVertical(chars: List<String>, maxLines: Int): List<String> {
        if (chars.isEmpty()) return chars
        if (maxLines <= 1) return if (chars.size == 1) chars else listOf(chars.first(), ELLIPSIS)
        if (chars.size <= maxLines) return chars
        // 原字列本身可能已以「…」结尾（verticalTitle 的 5 字截断），先去掉再按预算重截，避免「…… 两个省略号」。
        val body = if (chars.last() == ELLIPSIS) chars.dropLast(1) else chars
        return if (body.size <= maxLines) body else body.take(maxLines - 1) + ELLIPSIS
    }
}
