package io.legado.app.core.host.gutterblank

/**
 * 排版空态判定主机。
 *
 * 覆盖三类空态：画布过小、字号为零、行高小于字号；每类给出文案键与整数建议值。
 *
 * 判定优先级（先命中先返回，避免多态互相覆盖）：
 * 1. 几何与符号合法性：宽高非正、字号或行高为负 → Failed；
 * 2. 字号为零 → 建议恢复默认字号；
 * 3. 行高小于字号 → 建议 1.4 倍字号行高；
 * 4. 画布宽不足两字、或高不足一字 → 建议最小画布宽。
 *
 * 纯 JVM：整数比较，Long 中间量，无平台依赖、无协程、不读时钟。
 */
class GutterBlankHost {

    /** 默认建议字号（像素），字号为零时给出。 */
    private val defaultFontSize = 18L

    /** 依据模型输入判定空态，返回四态之一。
     * 判定按固定优先级逐级收口，先命中先返回，避免多类空态同时命中时文案互相覆盖。 */
    fun resolve(model: GutterBlankModel): GutterBlankState {
        val width = model.canvasWidth
        val height = model.canvasHeight

        if (width <= 0L || height <= 0L) {
            return GutterBlankState.Failed(
                "画布宽高必须为正：width=$width height=$height"
            )
        }
        if (model.fontSize < 0) {
            return GutterBlankState.Failed(
                "字号不能为负：fontSize=${model.fontSize}"
            )
        }
        if (model.lineHeight < 0) {
            return GutterBlankState.Failed(
                "行高不能为负：lineHeight=${model.lineHeight}"
            )
        }

        val fontSize = model.fontSize
        if (fontSize == 0) {
            val stats = GutterBlankStats(
                copyKey = "gutter.blank.font.zero",
                suggestedValue = defaultFontSize
            )
            return GutterBlankState.Empty(stats, "字号为零，建议恢复默认字号 $defaultFontSize")
        }

        val lineHeight = model.lineHeight
        if (lineHeight < fontSize) {
            val suggested = suggestLineHeight(fontSize)
            val stats = GutterBlankStats(
                copyKey = "gutter.blank.line.short",
                suggestedValue = suggested
            )
            return GutterBlankState.Empty(
                stats,
                "行高 $lineHeight 小于字号 $fontSize，建议行高 $suggested"
            )
        }

        val minWidth = suggestMinWidth(fontSize)
        if (width < minWidth || height < fontSize.toLong()) {
            val stats = GutterBlankStats(
                copyKey = "gutter.blank.canvas.small",
                suggestedValue = minWidth
            )
            return GutterBlankState.Empty(
                stats,
                "画布过小：width=$width height=$height，建议最小宽 $minWidth"
            )
        }

        val stats = GutterBlankStats(
            copyKey = "gutter.blank.none",
            suggestedValue = 0L
        )
        return GutterBlankState.Ready(stats)
    }

    /** 行高建议值：字号的 1.4 倍，百分数整除取整。 */
    private fun suggestLineHeight(fontSize: Int): Long {
        return fontSize.toLong() * 140L / 100L
    }

    /** 画布最小宽建议：按两个方块字宽预留。 */
    private fun suggestMinWidth(fontSize: Int): Long {
        return fontSize.toLong() * 2L
    }
}
