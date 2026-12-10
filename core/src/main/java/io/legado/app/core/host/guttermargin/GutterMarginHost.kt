package io.legado.app.core.host.guttermargin

/**
 * 版心留白测算主机。
 *
 * 由画布宽高、目标每行字数与字号，推导出左右页边距、版心宽与每行实际字数。
 *
 * 排版约定：
 * 1. 中文按方块字处理，单字宽取字号；行宽 = 目标字数 × 字号。
 * 2. 中间量一律用 Long，避免字数与字号相乘时 Int 溢出；除法前先判零。
 * 3. 左右均分剩余宽度，奇数余量落在右边距，左右差不超过 1px。
 * 4. 纯 JVM：不依赖 android / androidx / java.io / java.time / 协程。
 */
class GutterMarginHost {

    /**
     * 依据模型输入测算版心。返回四态之一，调用方不得假设必为 Ready。
     * 先判画布与字数合法性，再按单字宽折算行宽，避免字数字号相乘溢出到负边距。
     */
    fun resolve(model: GutterMarginModel): GutterMarginState {
        val width = model.canvasWidth
        val height = model.canvasHeight

        if (width <= 0L || height <= 0L) {
            return GutterMarginState.Failed(
                "画布宽高必须为正：width=$width height=$height"
            )
        }
        if (model.targetChars <= 0) {
            return GutterMarginState.Failed(
                "目标每行字数必须为正：targetChars=${model.targetChars}"
            )
        }

        val fontSize = model.fontSize
        if (fontSize <= 0) {
            return GutterMarginState.Empty(
                "字号为零，无法测量字宽：fontSize=$fontSize"
            )
        }
        if (fontSize > width) {
            return GutterMarginState.Empty(
                "画布窄于一字：width=$width fontSize=$fontSize"
            )
        }

        val charWidth = fontSize.toLong()
        val targetWidth = model.targetChars.toLong() * charWidth

        if (targetWidth >= width) {
            // 降级：目标行宽吃满或超出画布。按宽度可容字数收缩，左右不留白，
            // 剩余像素全部记入右边距，保证版心宽与字数自洽。
            val safeFit = fitCharsFor(width, charWidth)
            val fitWidth = safeFit.toLong() * charWidth
            val rest = width - fitWidth
            val stats = GutterMarginStats(
                marginLeft = 0L,
                marginRight = rest,
                textWidth = fitWidth,
                charsPerLine = safeFit
            )
            return GutterMarginState.Degraded(
                stats,
                "目标 ${model.targetChars} 字排不下，收缩为 $safeFit 字"
            )
        }

        val rest = width - targetWidth
        val margins = splitEvenly(rest)
        val stats = GutterMarginStats(
            marginLeft = margins.first,
            marginRight = margins.second,
            textWidth = targetWidth,
            charsPerLine = model.targetChars
        )
        return GutterMarginState.Ready(stats)
    }

    /** 剩余宽度左右均分；奇数余量记入右边距，两侧差值恒不超过 1。 */
    private fun splitEvenly(rest: Long): Pair<Long, Long> {
        val left = rest / 2L
        return left to (rest - left)
    }

    /** 按字宽折算宽度内可容纳的字数；字宽已由调用方判正，结果至少为 1。 */
    private fun fitCharsFor(width: Long, charWidth: Long): Int {
        val fit = (width / charWidth).toInt()
        return if (fit < 1) 1 else fit
    }
}
