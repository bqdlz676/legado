package io.legado.app.core.text.layout.reposition

/**
 * 阅读位置锚：章序 + 章内字符偏移 + 章内比例。
 *
 * 为什么锚带两个定位分量：字符偏移随正文稳定，是重排后重定位的主依据；比例只在
 * 字符侧失效（章被截短、偏移丢失）时兜底。三分量均 0-based，比例域 [0,1]。
 *
 * 〔无效口径〕chapterIndex <0 记 [invalid]；charOffset <0 钳 0 并记 [clamped] + [invalid]；
 * ratio 非有限数或越出 [0,1] 钳回端点并记 [clamped] + [invalid]。钳制不抛异常，
 * 上游脏数据只降级不崩。
 * 〔主备口径〕三分量齐全且有效时记 [charPrimary]：重定位先按字符偏移算，算不动再落比例。
 */
data class Anchor(
    val chapterIndex: Int,
    val charOffset: Int,
    val ratio: Double,
    val invalid: Boolean = false,
    val clamped: Boolean = false,
    val charPrimary: Boolean = false,
) {

    companion object {
        /** 比例合法域端点：首字符 0.0、章末 1.0。 */
        const val RATIO_MIN: Double = 0.0
        const val RATIO_MAX: Double = 1.0

        /** 构造入口：坏分量钳到合法域并置标记；有效且双分量齐全才标 [charPrimary]。 */
        fun of(chapterIndex: Int, charOffset: Int, ratio: Double): Anchor {
            var invalid = false
            var clamped = false

            var ci = chapterIndex
            if (ci < 0) {
                invalid = true
                ci = 0
            }

            var off = charOffset
            if (off < 0) {
                invalid = true
                clamped = true
                off = 0
            }

            var r = ratio
            if (!r.isFinite() || r < RATIO_MIN || r > RATIO_MAX) {
                invalid = true
                clamped = true
                r = if (r.isFinite()) r.coerceIn(RATIO_MIN, RATIO_MAX) else RATIO_MIN
            }

            return Anchor(
                chapterIndex = ci,
                charOffset = off,
                ratio = r,
                invalid = invalid,
                clamped = clamped,
                charPrimary = !invalid,
            )
        }
    }
}
