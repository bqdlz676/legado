package io.legado.app.core.text.layout.vertical

/**
 * 竖排逐列布局：给定文本与度量规格，逐字分配列号、纵向区间与标点槽位；只出几何，不做绘制。
 *
 * 为什么归 core：列内下行、满高换列、标点在字格内的上下档位，都是纯几何与规则判定；不读
 * 资产、不联网、不依赖横排断行 / 分页 / 行内对齐任何一件，本包内自洽。
 *
 * 〔列序口径〕自右起 column = 0，逐字向下排满一列后向左换列；列号单调不减，换列处增 1。
 *
 * 〔标点口径〕句读（，。、；：！？…—·）在字格内纵向居中；引号分两档：开引号「『“‘居右上档，
 * 闭引号」』”’居右下档；档位只给几何倾向，具体缩比与墨色归渲染接线层。
 */
object VerticalLayout {

    /** 标点在字格内的纵向档位。 */
    enum class GlyphSlot {
        /** 格内居中：句读与普通正文字身的默认基线。 */
        CENTER,

        /** 右上档：开引号在字格右上角起笔。 */
        RAISED,

        /** 右下档：闭引号在字格右下角收笔。 */
        LOWERED,
    }

    /** 单个已落位字符：落点几何 + 字形 + 槽位 + 是否标点。 */
    data class PlacedChar(
        val point: VerticalPoint,
        val char: Char,
        val slot: GlyphSlot,
        val isPunctuation: Boolean,
    )

    /** 一次布局的封闭结果：落位序列、所用规格与兜底留痕。 */
    data class VerticalLayoutResult(
        val chars: List<PlacedChar>,
        val metrics: VerticalMetrics,
        val warnings: List<String>,
    )

    /** 句读集合：格内居中。 */
    private val SENTENCE_PUNCTUATION = setOf(
        '，', '。', '、', '；', '：', '！', '？', '…', '—', '·',
    )

    /** 开引号：右上档。 */
    private val OPEN_QUOTES = setOf('「', '『', '“', '‘')

    /** 闭引号：右下档。 */
    private val CLOSE_QUOTES = setOf('」', '』', '”', '’')

    /**
     * 布局入口：空串直返空结果；规格非法时退化为单列纵向累计并留 warning，不抛异常。
     * 合法规格下按容量逐字换列，每个字的 yStart 由所在行号乘纵向步距得出。
     */
    fun layout(text: CharSequence, metrics: VerticalMetrics): VerticalLayoutResult {
        if (text.isEmpty()) {
            return VerticalLayoutResult(emptyList(), metrics, emptyList())
        }

        if (!metrics.isValid) {
            // 非法规格不进换列逻辑：全部压在 column 0 逐行累计，warning 交给接线层排查；
            // 本分支保证非法输入也不崩、不丢字。
            val fallback = text.mapIndexed { i, c -> placeOne(c, i, 0, i, metrics) }
            return VerticalLayoutResult(fallback, metrics, listOf("metrics-invalid: layout degraded to single column"))
        }

        val capacity = metrics.columnCapacity
        val placed = ArrayList<PlacedChar>(text.length)
        for (i in text.indices) {
            val column = i / capacity
            val row = i % capacity
            placed += placeOne(text[i], i, column, row, metrics)
        }
        return VerticalLayoutResult(placed, metrics, emptyList())
    }

    /** 单字落位：列号、纵向区间与槽位一次定齐。 */
    private fun placeOne(char: Char, index: Int, column: Int, row: Int, metrics: VerticalMetrics): PlacedChar {
        val yStart = row * metrics.rowPitch
        val point = VerticalPoint(
            column = column,
            yStart = yStart,
            yEnd = yStart + metrics.charHeight,
            charIndex = index,
        )
        return PlacedChar(
            point = point,
            char = char,
            slot = slotOf(char),
            isPunctuation = isPunctuation(char),
        )
    }

    /** 标点槽位：开引号右上、闭引号右下、其余居中。 */
    private fun slotOf(char: Char): GlyphSlot = when {
        OPEN_QUOTES.contains(char) -> GlyphSlot.RAISED
        CLOSE_QUOTES.contains(char) -> GlyphSlot.LOWERED
        else -> GlyphSlot.CENTER
    }

    /** 是否标点：句读与引号都算标点，供悬挂 / 挤压规则识别。 */
    private fun isPunctuation(char: Char): Boolean =
        SENTENCE_PUNCTUATION.contains(char) ||
                OPEN_QUOTES.contains(char) ||
                CLOSE_QUOTES.contains(char)
}
