package io.legado.app.core.ruby.layout

/**
 * 注音夹批 · 逐字叠排计算（纯 JVM，确定性；不读系统钟，时间戳由 nowMs 注入）。
 *
 * 排布顺序：逐字算槽宽 → 超宽判定 → 可压则压缩、压不动则注音两段换行 → 横向累加入行，
 * 放不下的槽另起一行。槽宽取双宽最大值，偏移按前序槽宽累加，保证行内不重叠。
 */
object RubyArrange {

    /**
     * 单次排布回执（不可变）。
     * @param lines 行序列；每行槽序与原字一致。
     * @param compressedCount 压缩槽总数（跨所有行，留痕对账）。
     * @param wrappedCount 注音两段换行槽总数（留痕对账）。
     * @param overflowCount 触发超宽判定的槽总数（压缩 / 换行均计入）。
     * @param recordedAtMs 上层注入的时间戳。
     */
    data class ArrangeResult(
        val lines: List<RubyLine>,
        val compressedCount: Int,
        val wrappedCount: Int,
        val overflowCount: Int,
        val recordedAtMs: Long,
    )

    /**
     * 对一行字形做叠排。门面已过几何闸，本件只做排布推演。
     * @param glyphs 字形 + 注音序列。
     * @param lineWidth 可用行宽（同一度量单位）。
     * @param nowMs 上层注入的时间戳。
     */
    fun arrange(glyphs: List<RubyGlyph>, lineWidth: Float, nowMs: Long): ArrangeResult {
        val lines = ArrayList<RubyLine>()
        var currentSlots = ArrayList<RubySlot>()
        var currentX = 0f
        var compressed = 0
        var wrapped = 0
        var overflowed = 0

        glyphs.forEach { glyph ->
            val decision = decideSlot(glyph)
            val slotW = decision.slotWidth

            // 行内容不下当前槽另起一行：行内不重叠是硬约束，宁可折行不挤入。
            if (currentSlots.isNotEmpty() && currentX + slotW > lineWidth + RubyWidths.EPSILON) {
                lines.add(finishLine(currentSlots, currentX))
                currentSlots = ArrayList()
                currentX = 0f
            }

            currentSlots.add(
                RubySlot(
                    glyph = glyph,
                    slotWidth = slotW,
                    offsetX = currentX,
                    mark = decision.mark,
                    note = decision.note,
                ),
            )
            currentX += slotW
            if (decision.mark == RubyMark.COMPRESSED) compressed++
            if (decision.mark == RubyMark.WRAPPED) wrapped++
            if (decision.overflowed) overflowed++
        }
        if (currentSlots.isNotEmpty()) lines.add(finishLine(currentSlots, currentX))

        return ArrangeResult(
            lines = lines,
            compressedCount = compressed,
            wrappedCount = wrapped,
            overflowCount = overflowed,
            recordedAtMs = nowMs,
        )
    }

    /** 单槽决策回执：槽宽、状态、留痕、是否曾超宽。 */
    private data class SlotDecision(
        val slotWidth: Float,
        val mark: RubyMark,
        val note: String,
        val overflowed: Boolean,
    )

    /**
     * 单槽宽度与状态决策。
     * 口径：未超宽原形叠排；超宽先算压缩系数，原始系数低于可读下限则改两段换行，
     * 换行后注音占竖向两行、横向只随字身宽，不再增宽。
     */
    private fun decideSlot(glyph: RubyGlyph): SlotDecision {
        if (!RubyWidths.overflows(glyph)) {
            return SlotDecision(
                slotWidth = RubyWidths.slotWidth(glyph),
                mark = RubyMark.PLAIN,
                note = "注音宽在比例阈值内，原形上下叠排",
                overflowed = false,
            )
        }

        val targetWidth = glyph.glyphWidth * RubyWidths.MAX_RUBY_RATIO
        val rawFactor = if (targetWidth <= RubyWidths.EPSILON) 0f else targetWidth / glyph.rubyWidth
        // 压不进可读下限：按音节折两段，横向不增宽。
        if (rawFactor < RubyWidths.MIN_COMPRESS_FACTOR - RubyWidths.EPSILON) {
            val (top, bottom) = RubyWidths.splitRuby(glyph)
            return SlotDecision(
                slotWidth = glyph.glyphWidth,
                mark = RubyMark.WRAPPED,
                note = "注音超宽且压缩低于可读下限，按音节折两段（上段「$top」下段「$bottom」）",
                overflowed = true,
            )
        }

        val factor = RubyWidths.compressFactor(glyph, targetWidth)
        val effRubyWidth = glyph.rubyWidth * factor
        return SlotDecision(
            slotWidth = kotlin.math.max(glyph.glyphWidth, effRubyWidth),
            mark = RubyMark.COMPRESSED,
            note = "注音超宽，压缩系数 $factor 后叠排",
            overflowed = true,
        )
    }

    /** 收尾一行：行宽取末槽偏移 + 槽宽；压缩 / 换行计数随行留痕。 */
    private fun finishLine(slots: List<RubySlot>, lineWidth: Float): RubyLine {
        return RubyLine(
            slots = slots,
            lineWidth = lineWidth,
            compressedCount = slots.count { it.mark == RubyMark.COMPRESSED },
            wrappedCount = slots.count { it.mark == RubyMark.WRAPPED },
        )
    }
}
