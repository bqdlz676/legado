package io.legado.app.core.text.layout.excerptstyle

/**
 * 引文缩进算式：基础缩进之上按嵌套层数逐层内收，超过上限压到上限；纯几何计算，不绑渲染。
 *
 * @property indentPx 归一后的缩进（px）；越界与超限均已兜底，恒不小于 0。
 * @property tooDeep 目标缩进超过上限、被压到上限的留痕；嵌套太深会把正文挤成一字一行，故必须封顶。
 * @property assumed 上限缺失（maxIndentPx ≤0）、回落为不限缩进的留痕；区分「给定上限」与「本件假设不限」。
 * @property invalid 上限入参非法被兜底的标记。
 */
data class IndentResult(
    val indentPx: Int,
    val tooDeep: Boolean,
    val assumed: Boolean,
    val invalid: Boolean,
)

/**
 * 缩进量算件。尺寸由调用方注入，本件不测量字形、不读版心宽。
 */
class Indent {

    /**
     * 量算一段引文的缩进。
     *
     * 递进口径：第 0 层缩一个基础缩进；每深一层再加一个基础缩进（每层加一层缩进）。
     *
     * @param spec 归一后的引文规格；层数取 [QuoteSpec.nestedLevel]。
     * @param baseIndentPx 第一层基础缩进（px）；负值钳到 0，避免负缩进把正文推出版心。
     * @param maxIndentPx 缩进硬上限（px）；≤0 视为上限缺失，回落为不限并标 [IndentResult.assumed]。
     */
    fun indent(spec: QuoteSpec, baseIndentPx: Int, maxIndentPx: Int): IndentResult {
        val safeBase = baseIndentPx.coerceAtLeast(0)
        val level = spec.nestedLevel.coerceAtLeast(0)
        var target = safeBase + level * safeBase

        val invalidLimit = maxIndentPx <= 0
        var tooDeep = false
        val assumed = invalidLimit

        // 上限缺失时不做封顶：没有可信上限，硬压反而可能把嵌套引文误压成单层。
        if (!invalidLimit && target > maxIndentPx) {
            tooDeep = true
            target = maxIndentPx
        }

        return IndentResult(
            indentPx = target.coerceAtLeast(0),
            tooDeep = tooDeep,
            assumed = assumed,
            invalid = invalidLimit,
        )
    }
}
