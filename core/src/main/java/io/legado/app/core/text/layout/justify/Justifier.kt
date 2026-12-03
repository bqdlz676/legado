package io.legado.app.core.text.layout.justify

/**
 * 行内对齐器：Left / Justify / Center / Right 四种模式；纯几何分配，字宽由输入注入。
 *
 * 〔拉伸裁决口径〕
 *  - 段尾行不拉伸；单字成行不拉伸；无候选位不拉伸。
 *  - 候选位仅两类：汉字与汉字之间；汉字标点之后的空白。拉丁 / 数字间隙不可伸。
 *  - 单处拉伸 ≤ 半字宽；超出总容量即回退左对齐并标 [JustifyResult.overflow]，不在字间硬挤出洞。
 *  - 缩进不占拉伸预算：拉伸目标宽 = 可用宽 − 本行左缩进。
 */
object Justifier {

    /** 对齐模式。 */
    enum class AlignMode {

        /** 左对齐：字间贴排，余量留行末。 */
        LEFT,

        /** 两端对齐：候选位均摊余量；段尾行 / 单字 / 超限不拉伸。 */
        JUSTIFY,

        /** 居中：整行在版心内居中，余量两侧均分。 */
        CENTER,

        /** 右对齐：整行靠版心右沿，余量留行首。 */
        RIGHT,
    }

    /** 单处拉伸上限：半字宽；超过即判超限，防止字间出现可见空洞。 */
    const val MAX_STRETCH_RATIO: Float = 0.5f

    /**
     * 对齐一行。
     *
     * @param input 行输入（字符槽、段首段尾标记、可用宽、字宽注入）。
     * @param mode 对齐模式，默认两端对齐。
     * @param indent 缩进策略，默认顶格不缩。
     * @param spacing 混排间隙策略，默认开启。
     * @param charWidth 参考字宽：混排间隙与半字宽上限都以它为基准（正文标准字号字宽）。
     */
    fun align(
        input: JustifyInput,
        mode: AlignMode = AlignMode.JUSTIFY,
        indent: Indent.Policy = Indent.Policy(0, hanging = false),
        spacing: MixedSpacing.Policy = MixedSpacing.Policy.ENABLED,
        charWidth: Float,
    ): JustifyResult {
        val slots = input.line
        val n = slots.size
        if (n == 0) {
            return JustifyResult(emptyList(), input.availableWidth, stretched = false, overflow = false, stretchAmount = 0f)
        }

        val leftOffset = indent.resolve(input.isParagraphStart, charWidth)
        val bodyWidth = input.availableWidth - leftOffset

        val widths = slots.map { input.widthOf(it) }
        val gaps = FloatArray(n)
        for (i in 0 until n - 1) {
            gaps[i] = MixedSpacing.gap(slots[i], slots[i + 1], charWidth, spacing)
        }
        var rawContentWidth = 0f
        for (i in 0 until n) rawContentWidth += widths[i] + gaps[i]

        val slack = bodyWidth - rawContentWidth

        // 候选位收集：仅 JUSTIFY、非段尾、多字行才参与拉伸裁决。
        val candidates = LinkedHashSet<Int>()
        if (mode == AlignMode.JUSTIFY && !input.isParagraphEnd && n > 1) {
            for (i in 0 until n - 1) {
                if (isStretchable(slots[i], slots[i + 1])) candidates.add(i)
            }
        }

        var stretched = false
        var overflow = false
        var perSite = 0f
        var stretchAmount = 0f

        if (candidates.isNotEmpty() && slack > 0f) {
            val maxPerSite = MAX_STRETCH_RATIO * charWidth
            val capacity = candidates.size * maxPerSite
            if (slack > capacity) {
                // 超限：放弃两端对齐，回退左对齐，留痕交调度层裁决（缩字号 / 减字 / 容忍余量）。
                overflow = true
            } else {
                perSite = slack / candidates.size
                stretchAmount = slack
                stretched = true
            }
        }

        val anchor = when (mode) {
            AlignMode.LEFT -> leftOffset
            AlignMode.CENTER -> leftOffset + slack.coerceAtLeast(0f) / 2f
            AlignMode.RIGHT -> leftOffset + slack.coerceAtLeast(0f)
            AlignMode.JUSTIFY -> leftOffset
        }

        val layout = ArrayList<SlotLayout>(n)
        var x = anchor
        for (i in 0 until n) {
            val stretch = if (stretched && candidates.contains(i)) perSite else 0f
            val gap = gaps[i] + stretch
            layout.add(SlotLayout(slots[i], x, widths[i], gap))
            x += widths[i] + gap
        }
        val laidOutWidth = x - leftOffset
        return JustifyResult(
            slots = layout,
            trailingSlack = bodyWidth - laidOutWidth,
            stretched = stretched,
            overflow = overflow,
            stretchAmount = stretchAmount,
        )
    }

    /**
     * 拉伸位判定：汉字间互通；标点后空白可伸；其余邻接（含汉字—拉丁、数字—字母）不可伸。
     */
    private fun isStretchable(a: CharSlot, b: CharSlot): Boolean {
        val cjkA = a.kind == CharKind.HANZI || a.kind == CharKind.HANZI_PUNCT
        val cjkB = b.kind == CharKind.HANZI || b.kind == CharKind.HANZI_PUNCT
        return (cjkA && cjkB) || (a.kind == CharKind.HANZI_PUNCT && b.kind == CharKind.WHITESPACE)
    }
}
