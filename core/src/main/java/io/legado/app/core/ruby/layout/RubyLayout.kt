package io.legado.app.core.ruby.layout

/**
 * 注音夹批 · 叠排门面（纯 JVM 编排，零平台依赖）。
 *
 * 校验顺序：空序列闸 → 行宽闸 → 字形几何闸 → 交 [RubyArrange] 推演。任一非法维度落
 * [RubyLayoutResult.InsufficientData]，禁 `null` 兜底、禁静默猜默认位置；时间戳由 nowMs 注入。
 */
object RubyLayout {

    /**
     * 叠排封闭结果：排入 / 数据不足 两态互斥，禁 `null`。
     */
    sealed class RubyLayoutResult {

        /**
         * 已排入：完成逐字叠排与折行；压缩 / 换行 / 超宽计数见 [ArrangeResult]。
         */
        data class Laid(val arrange: RubyArrange.ArrangeResult) : RubyLayoutResult()

        /**
         * 数据不足 / 规格非法：空序列、行宽非正、字身宽非正、注音宽为负等；
         * 上层须先补数据再排，不得猜默认几何兜底。
         */
        data class InsufficientData(val reason: String) : RubyLayoutResult()
    }

    /**
     * 对一行字形出叠排决策。
     * @param glyphs 字形 + 注音序列。
     * @param lineWidth 可用行宽（同度量单位）。
     * @param nowMs 上层注入的时间戳（毫秒）；本门面不读系统钟。
     */
    fun layout(
        glyphs: List<RubyGlyph>,
        lineWidth: Float,
        nowMs: Long,
    ): RubyLayoutResult {
        // 闸 1：空序列无槽可排；不产空行占位，交上层补正文。
        if (glyphs.isEmpty()) {
            return RubyLayoutResult.InsufficientData(
                "字形序列为空：无注音槽可排；须上层补正文字形后再叠排",
            )
        }
        // 闸 2：行宽非正，折行与槽宽累加无从算起。
        if (lineWidth <= 0f) {
            return RubyLayoutResult.InsufficientData(
                "行宽 $lineWidth（≤ 0），几何非法；须上层回传正行宽",
            )
        }
        // 闸 3：字身宽必须为正；注音宽只允许非负（0 表示无有效注音）。
        glyphs.forEachIndexed { index, glyph ->
            if (glyph.glyphWidth <= 0f) {
                return RubyLayoutResult.InsufficientData(
                    "第 $index 字「${glyph.char}」字身宽 ${glyph.glyphWidth}（≤ 0），几何非法",
                )
            }
            if (glyph.rubyWidth < 0f) {
                return RubyLayoutResult.InsufficientData(
                    "第 $index 字「${glyph.char}」注音宽 ${glyph.rubyWidth}（负），几何非法",
                )
            }
        }

        val arrange = RubyArrange.arrange(glyphs, lineWidth, nowMs)
        return RubyLayoutResult.Laid(arrange)
    }
}
