package io.legado.app.core.text.layout.seal

/**
 * 刻法反相关系回执：逐格「字口是否填墨」，与字格一一对应。
 *
 * @property inkFilled 每格是否填墨；顺序与入参字格相同。
 * @property empty 入参字格为空时为真，[inkFilled] 同步为空列表。
 */
data class SealInvertResult(
    val inkFilled: List<Boolean>,
    val empty: Boolean,
)

/**
 * 阳刻 / 阴刻互换口径：朱文（阳刻）字实底虚，字口着朱填墨；白文（阴刻）剔字留底，
 * 字口剔白不着墨。两种刻法对同一批字格的填墨标记恰好逐位相反，本件只算这层反相关系。
 *
 * 〔空文口径〕字格列表为空直接回空列表并标 [SealInvertResult.empty]，不凭空补墨位。
 */
object SealInvert {

    /**
     * 按刻法逐格判定字口填墨。
     *
     * @param cells 排版后的字格；空列表判空。
     * @param style 刻法：朱文字口填墨，白文字口留白。
     */
    fun invert(cells: List<SealCell>, style: SealStyle): SealInvertResult {
        if (cells.isEmpty()) {
            return SealInvertResult(emptyList(), empty = true)
        }
        val inkFilled = cells.map { style == SealStyle.ZHU_WEN }
        return SealInvertResult(inkFilled, empty = false)
    }
}
