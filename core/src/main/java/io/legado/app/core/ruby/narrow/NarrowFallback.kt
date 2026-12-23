package io.legado.app.core.ruby.narrow

/**
 * 注音夹批 · 窄行回退门面（纯 JVM 编排，零平台依赖）。
 *
 * 校验顺序：空序列闸 → 行宽闸 → 边距比例闸 → 字形几何闸 → 交 [NarrowDowngrade] 决策。
 * 任一非法维度落 [NarrowResult.InsufficientData]，禁 `null`、禁抛异常；时间戳随规格注入，
 * 门面不读系统钟、不打日志、不造随机。
 */
object NarrowFallback {

    /**
     * 窄行回退封闭结果：字上注音 / 行末夹批 / 数据不足 三态互斥，禁 `null`。
     */
    sealed class NarrowResult {

        /** 排得下：保留字上注音，决策回执见 [NarrowDowngrade.Decision]。 */
        data class Above(val decision: NarrowDowngrade.Decision) : NarrowResult()

        /** 排不下：已降为行末夹批；降级留痕见决策回执，夹批串恒非空。 */
        data class Note(val decision: NarrowDowngrade.Decision) : NarrowResult()

        /** 数据不足 / 规格非法：空序列、行宽非正、边距比例越界、字形宽非法等。 */
        data class InsufficientData(val reason: String) : NarrowResult()
    }

    /** 边距比例上限：预留边距不应超过半行宽，否则字上档永远不可达。 */
    private const val MAX_RESERVE_RATIO: Float = 0.5f

    /**
     * 对一行字形出窄行回退决策。
     * @param glyphs 字形 + 注音序列。
     * @param spec 行宽 / 边距比例 / 时间戳规格。
     */
    fun plan(glyphs: List<NarrowGlyph>, spec: NarrowSpec): NarrowResult {
        // 闸 1：空序列无字可批；不产空夹批占位，交上层补正文。
        if (glyphs.isEmpty()) {
            return NarrowResult.InsufficientData(
                "字形序列为空：无注音可排可批；须上层补正文字形",
            )
        }
        // 闸 2：行宽非正，缺口与余量无从算起。
        if (spec.lineWidth <= 0f) {
            return NarrowResult.InsufficientData(
                "行宽 ${spec.lineWidth}（≤ 0），几何非法；须上层回传正行宽",
            )
        }
        // 闸 3：安全边距比例只允许 [0, 0.5]；越界规格不猜默认值。
        if (spec.rubyReserveRatio < 0f || spec.rubyReserveRatio > MAX_RESERVE_RATIO) {
            return NarrowResult.InsufficientData(
                "边距比例 ${spec.rubyReserveRatio} 越界（允许 0 ~ $MAX_RESERVE_RATIO）；须上层修正规格",
            )
        }
        // 闸 4：字身宽必须为正；注音宽只允许非负（0 表示无有效注音）。
        glyphs.forEachIndexed { index, glyph ->
            if (glyph.glyphWidth <= 0f) {
                return NarrowResult.InsufficientData(
                    "第 $index 字「${glyph.char}」字身宽 ${glyph.glyphWidth}（≤ 0），几何非法",
                )
            }
            if (glyph.rubyWidth < 0f) {
                return NarrowResult.InsufficientData(
                    "第 $index 字「${glyph.char}」注音宽 ${glyph.rubyWidth}（负），几何非法",
                )
            }
        }

        val decision = NarrowDowngrade.decide(glyphs, spec)
        return when (decision.mode) {
            RubyMode.RUBY_ABOVE -> NarrowResult.Above(decision)
            RubyMode.INLINE_NOTE -> NarrowResult.Note(decision)
        }
    }
}
