package io.legado.app.core.ruby.narrow

/**
 * 注音夹批 · 窄行降级决策（纯 JVM，确定性；降级留痕，永不留白）。
 *
 * 口径：行宽排得下字上注音则保留 [RubyMode.RUBY_ABOVE]；排不下则整体降为
 * [RubyMode.INLINE_NOTE] 行末夹批，被降级字数、缺口宽、成因全部留痕。夹批串恒由
 * 逐字缀接而成：有注音落「字(注音)」，无注音回落原字——任何字都不丢、不产空附注。
 */
object NarrowDowngrade {

    /**
     * 降级决策回执（不可变）。
     * @param mode 落定档位。
     * @param aboveWidth 字上注音模式需求宽（原值回传，供上层核对缺口口径）。
     * @param noteText 行末夹批串；字上注音档留空串，夹批档恒非空。
     * @param downgraded 是否发生降级；`true` 时 [downgradedCount] 为被降级字数。
     * @param downgradedCount 被降级字数（夹批档 = 序列字数；字上档 = 0）。
     * @param gapWidth 缺口宽（字上需求宽 - 行宽；无缺口为 0）。
     * @param reason 成因短句，任何分支留痕，禁空串静默降级。
     * @param recordedAtMs 上层注入的时间戳（取自规格 nowMs）；本件不读系统钟。
     */
    data class Decision(
        val mode: RubyMode,
        val aboveWidth: Float,
        val noteText: String,
        val downgraded: Boolean,
        val downgradedCount: Int,
        val gapWidth: Float,
        val reason: String,
        val recordedAtMs: Long,
    )

    /**
     * 对一行字形出降级决策。度量口径见 [NarrowMeasure]；几何闸由门面先过。
     */
    fun decide(glyphs: List<NarrowGlyph>, spec: NarrowSpec): Decision {
        val required = NarrowMeasure.requiredAboveWidth(glyphs)

        if (NarrowMeasure.fitsAbove(glyphs, spec)) {
            return Decision(
                mode = RubyMode.RUBY_ABOVE,
                aboveWidth = required,
                noteText = "",
                downgraded = false,
                downgradedCount = 0,
                gapWidth = 0f,
                reason = "行宽充足（含安全边距余量），保留字上注音",
                recordedAtMs = spec.nowMs,
            )
        }

        val gap = NarrowMeasure.gapWidth(spec, required)
        return Decision(
            mode = RubyMode.INLINE_NOTE,
            aboveWidth = required,
            noteText = buildNote(glyphs),
            downgraded = true,
            downgradedCount = glyphs.size,
            gapWidth = gap,
            reason = "行宽不足（缺口 $gap），字上注音整体降为行末夹批；注音随夹批保留，不留白",
            recordedAtMs = spec.nowMs,
        )
    }

    /**
     * 缀接行末夹批串：有注音落「字(注音)」，无注音回落原字。
     * 为什么逐字缀接：夹批须能回查到原字；无注音字也占位出现，避免夹批留白漏字。
     */
    fun buildNote(glyphs: List<NarrowGlyph>): String {
        if (glyphs.isEmpty()) return ""
        return glyphs.joinToString(" ") { glyph ->
            val ruby = glyph.rubyText.trim()
            if (ruby.isEmpty()) glyph.char.toString() else "${glyph.char}($ruby)"
        }
    }
}
