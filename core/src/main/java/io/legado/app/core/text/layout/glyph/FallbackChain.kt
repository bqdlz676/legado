package io.legado.app.core.text.layout.glyph

/**
 * 回退档：逐档命中的先后顺序即裁决顺序。
 */
enum class FallbackTier {

    /** 系统字体直接收录，原样显示。 */
    SYSTEM,

    /** 系统缺、内置字库收录，走内置字体回落。 */
    BUILTIN,

    /** 前两档都缺，异体/隐私区/兼容区码点经映射表归到正体。 */
    VARIANT_MAP,

    /** 任何档都未命中，无处可显，交兜底替换。 */
    UNRENDERABLE,
}

/**
 * 一个成组单元：基础码点 + 紧随其后的组合符（含代理对）整体成组，不拆成单个码点裁决。
 *
 * @property start 组首码点序偏移（0 起）。
 * @property endExclusive 组尾后一位的码点序偏移。
 * @property source 组内原文（含组合符），原样保留。
 * @property resolved 命中档后的展示文本；未命中为 null。
 * @property tier 命中档位。
 * @property renderable 是否有任一档接住。
 * @property baseCodePoint 基础码点；组合符不计入映射键。
 */
data class FallbackGroup(
    val start: Int,
    val endExclusive: Int,
    val source: String,
    val resolved: String?,
    val tier: FallbackTier,
    val renderable: Boolean,
    val baseCodePoint: Int,
)

/**
 * 缺字回退链：系统 → 内置 → 异体映射 → 无处可显。
 *
 * 成组口径：代理对（补充平面字）天然是一个码点；基础码点后紧跟的组合附加符
 * （重音、声调、叠韵符等）与基础字构成一个书写单元，拆开裁决会让组合符落空，
 * 故整组共用基础字的裁决结果。
 */
object FallbackChain {

    /**
     * @param text 待回退文本，可为空。
     * @param system 系统字体判定器。
     * @param builtin 内置字库判定器。
     * @param variantMap 异体/隐私区/兼容区码点 → 正体码点；空表跳过映射档，不抛异常。
     */
    fun plan(
        text: String,
        system: GlyphJudge,
        builtin: GlyphJudge,
        variantMap: Map<Int, Int>,
    ): List<FallbackGroup> {
        val groups = ArrayList<FallbackGroup>()
        var codePointOffset = 0
        var index = 0

        while (index < text.length) {
            val base = text.codePointAt(index)
            var end = index + Character.charCount(base)
            while (end < text.length && isCombiningMark(text.codePointAt(end))) {
                end += Character.charCount(text.codePointAt(end))
            }
            val source = text.substring(index, end)
            val outcome = resolve(base, system, builtin, variantMap)
            val groupCodePoints = countCodePoints(text, index, end)
            groups += FallbackGroup(
                start = codePointOffset,
                endExclusive = codePointOffset + groupCodePoints,
                source = source,
                resolved = outcome.resolved,
                tier = outcome.tier,
                renderable = outcome.renderable,
                baseCodePoint = base,
            )
            index = end
            codePointOffset += groupCodePoints
        }
        return groups
    }

    /** 单码点裁决结果；映射命中时携带正体文本。 */
    private data class Outcome(
        val resolved: String?,
        val tier: FallbackTier,
        val renderable: Boolean,
    )

    private fun resolve(
        codePoint: Int,
        system: GlyphJudge,
        builtin: GlyphJudge,
        variantMap: Map<Int, Int>,
    ): Outcome {
        if (system.contains(codePoint)) {
            return Outcome(String(Character.toChars(codePoint)), FallbackTier.SYSTEM, true)
        }
        if (builtin.contains(codePoint)) {
            return Outcome(String(Character.toChars(codePoint)), FallbackTier.BUILTIN, true)
        }
        val target = variantMap[codePoint]
        if (target != null) {
            // 映射档只负责把异体归到正体；正体自身是否被字库覆盖，由上层在渲染前再裁一次。
            return Outcome(String(Character.toChars(target)), FallbackTier.VARIANT_MAP, true)
        }
        return Outcome(null, FallbackTier.UNRENDERABLE, false)
    }

    /** 组合附加符判定：覆盖通用扩展、补充、符号组合与半组合符区间。 */
    private fun isCombiningMark(codePoint: Int): Boolean {
        return when (codePoint) {
            in 0x0300..0x036F,
            in 0x1AB0..0x1AFF,
            in 0x1DC0..0x1DFF,
            in 0x20D0..0x20FF,
            in 0xFE20..0xFE2F -> true
            else -> false
        }
    }

    private fun countCodePoints(text: String, start: Int, end: Int): Int {
        var count = 0
        var i = start
        while (i < end) {
            i += Character.charCount(text.codePointAt(i))
            count++
        }
        return count
    }
}
