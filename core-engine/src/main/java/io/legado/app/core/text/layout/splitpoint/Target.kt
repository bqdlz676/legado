package io.legado.app.core.text.layout.splitpoint

/**
 * 分卷目标：份数与均分模式。
 *
 * 〔口径〕parts <1 归 1（切一份等于不切）标 [assumed]；byChars ≤0 归 0，0 表示按章数
 * 均分，>0 表示按字数均分。本层只承接目标口径，不读正文、不算切点。
 *
 * @property parts 切分份数；<1 回落 1。
 * @property byChars 字数模式开关；0 = 按章数均分，>0 = 按字数均分。
 * @property invalid 入参非法（份数 <1 或 byChars ≤0）。
 * @property assumed 回落假设采用。
 */
data class Target(
    val parts: Int,
    val byChars: Int,
    val invalid: Boolean,
    val assumed: Boolean,
) {

    /** 是否按字数均分模式。 */
    val byCharMode: Boolean get() = byChars > 0

    companion object {

        /**
         * 由申请值拼目标：份数与模式开关分别越界回落留痕。
         *
         * @param parts 切分份数；<1 归 1 标 [assumed]。
         * @param byChars 均分模式；≤0 归 0（按章数）标 [assumed]。
         */
        fun of(parts: Int, byChars: Int): Target {
            val partsAssumed = parts < 1
            val charsAssumed = byChars <= 0
            val normalizedParts = if (partsAssumed) 1 else parts
            val normalizedByChars = if (charsAssumed) 0 else byChars
            return Target(
                parts = normalizedParts,
                byChars = normalizedByChars,
                invalid = partsAssumed || charsAssumed,
                assumed = partsAssumed || charsAssumed,
            )
        }
    }
}
