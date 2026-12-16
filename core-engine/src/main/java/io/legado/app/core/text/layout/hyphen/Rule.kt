package io.legado.app.core.text.layout.hyphen

/**
 * 断点合法性裁决：对单个候选断点做准入判定。
 *
 * 〔划界〕本件只判「这个位置能不能断」，不排候选顺序、不插连字符；
 * 候选提取归 [Syllable]，插入归 [Insert]，整词下沉归 [Fallback]。
 */
object Rule {

    /** 裁决规格：两侧最少保留字母数；默认 2，行首行尾不留单字母。 */
    data class Spec(val minSide: Int = DEFAULT_MIN_SIDE) {
        companion object {
            /** 两侧下限默认值：低于此数的断点不成断。 */
            const val DEFAULT_MIN_SIDE: Int = 2
        }
    }

    /** 裁决结果：[ALLOW] 可断；其余为拒绝 / 特殊口径标记。 */
    enum class Verdict {
        /** 合法音节断点，允许在此断。 */
        ALLOW,

        /** 任一侧字母数低于 [Spec.minSide]，行首 / 行尾会留孤字母。 */
        TOO_SHORT,

        /** 断在首字母大写的专名之前（cut==1 且首字母大写），保护专名起首不被孤立。 */
        CAP_GUARD,

        /** 断在词内已有连字符处：复合词自带断点，优先于音节断点。 */
        NATIVE,

        /** 上一行已断，本行再断会形成连续两行连字符，拒绝。 */
        DOUBLE_BREAK,
    }

    /** 词内硬连字符：复合词自带断点标记。 */
    private const val NATIVE_HYPHEN: Char = '-'

    /**
     * 裁决单个断点。
     *
     * @param word 原词；[cut] 半开上界，断在 `word[cut-1]` 与 `word[cut]` 之间。
     * @param spec 断点规格；[prevLineBroke] 上一行是否已在词间断过。
     */
    fun allowed(
        word: String,
        cut: Int,
        spec: Spec = Spec(),
        prevLineBroke: Boolean = false,
    ): Verdict {
        if (cut <= 0 || cut >= word.length) return Verdict.TOO_SHORT

        // 自带连字符处断：复合词的固有断点，优先于音节规则与两侧下限。
        if (word[cut - 1] == NATIVE_HYPHEN || word[cut] == NATIVE_HYPHEN) return Verdict.NATIVE

        val leftLetters = word.substring(0, cut).count { it.isLetter() }
        val rightLetters = word.substring(cut).count { it.isLetter() }
        if (cut == 1 && word[0].isUpperCase()) return Verdict.CAP_GUARD
        if (leftLetters < spec.minSide || rightLetters < spec.minSide) return Verdict.TOO_SHORT

        if (prevLineBroke) return Verdict.DOUBLE_BREAK
        return Verdict.ALLOW
    }
}
