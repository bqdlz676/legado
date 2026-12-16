package io.legado.app.core.text.layout.glyph

/**
 * 兜底替换策略：无处可显的字怎么在正文序列里落位。
 */
enum class SubstituteMode {

    /** 保留原字符并打占位标记，不吞字；原文进正文，标记交渲染层画缺字底纹。 */
    KEEP_PLACEHOLDER,

    /** 原位换成方框占位；按 UTF-16 单元数补齐，不增减长度。 */
    BOX,

    /** 正文原位保留原字符，注音/提示走旁注层挂载，不插进正文序列。 */
    PHONETIC,
}

/**
 * 一处兜底替换留痕。
 *
 * @property codePointStart 组首码点序偏移，对齐 [FallbackGroup.start]。
 * @property codePointEndExclusive 组尾后一位码点序偏移。
 * @property utf16Start 组首 UTF-16 单元偏移，供分页锚点/选区/检索直接落位。
 * @property utf16EndExclusive 组尾后一位 UTF-16 单元偏移。
 * @property original 组内原文。
 * @property replacement 正文中实际落位的文本；长度与 original 严格相等。
 * @property mode 替换策略。
 * @property placeholder 是否为缺字占位；兜底命中即 true。
 * @property hint 注音或释义提示，仅旁注层消费，不进入正文文本。
 */
data class Substitution(
    val codePointStart: Int,
    val codePointEndExclusive: Int,
    val utf16Start: Int,
    val utf16EndExclusive: Int,
    val original: String,
    val replacement: String,
    val mode: SubstituteMode,
    val placeholder: Boolean,
    val hint: String?,
)

/**
 * 兜底替换结果。
 *
 * @property output 替换后全文；UTF-16 长度与原文严格相等。
 * @property substitutions 逐处替换留痕，按原文先后排列。
 */
data class SubstituteResult(
    val output: String,
    val substitutions: List<Substitution>,
)

/**
 * 兜底替换器。
 *
 * 长度口径（硬约束）：替换前后全文长度必须一致。为什么：分页结果、阅读锚点、
 * 选区边界、检索高亮都按字符偏移落位；正文一旦变长或变短，已有页码与偏移整体错位，
 * 旧书签指到别的字。因此本层只做「同长替换 + 元数据标注」，不删字、不插字、不把
 * 注音拼进正文。
 */
object Substitute {

    /**
     * @param text 原文，须与 [groups] 出自同一文本。
     * @param groups 回退链成组结果。
     * @param mode 兜底策略。
     * @param hints 基础码点 → 注音/释义；仅 PHONETIC 模式挂载，缺省为空表。
     * @param box 方框占位字符，默认空心方框；调用方可换成实心豆腐块样式。
     */
    fun apply(
        text: String,
        groups: List<FallbackGroup>,
        mode: SubstituteMode,
        hints: Map<Int, String> = emptyMap(),
        box: String = "□",
    ): SubstituteResult {
        val output = StringBuilder(text.length)
        val substitutions = ArrayList<Substitution>()
        var utf16Cursor = 0

        for (group in groups) {
            val sourceLength = group.source.length
            if (!group.renderable) {
                val replacement = when (mode) {
                    SubstituteMode.KEEP_PLACEHOLDER -> group.source
                    SubstituteMode.BOX -> box.repeat(sourceLength)
                    SubstituteMode.PHONETIC -> group.source
                }
                require(replacement.length == sourceLength) {
                    "单组替换长度必须与原组相等，原长 $sourceLength，替换长 ${replacement.length}"
                }
                substitutions += Substitution(
                    codePointStart = group.start,
                    codePointEndExclusive = group.endExclusive,
                    utf16Start = utf16Cursor,
                    utf16EndExclusive = utf16Cursor + sourceLength,
                    original = group.source,
                    replacement = replacement,
                    mode = mode,
                    placeholder = true,
                    hint = hints[group.baseCodePoint],
                )
                output.append(replacement)
            } else {
                output.append(group.source)
            }
            utf16Cursor += sourceLength
        }

        require(output.length == text.length) {
            "替换后全文长度必须与原文一致，原长 ${text.length}，替换长 ${output.length}"
        }
        return SubstituteResult(output.toString(), substitutions)
    }
}
