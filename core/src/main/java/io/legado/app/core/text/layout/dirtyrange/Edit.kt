package io.legado.app.core.text.layout.dirtyrange

/**
 * 一次正文编辑：落在哪章、改动哪段字符区间、净增删多少字。deltaChars 为正=增字、
 * 为负=删字、0=纯格式改（字号 / 字体 / 行距），三类都要算受影响页。
 *
 * 〔钳制〕fromChar <0 判 [invalid] 并钳到 0，标 [clamped]：负偏移是脏数据，钳住不抛。
 * 〔反向〕toChar < fromChar 标 [reversed] 并交换两端留痕：触点顺序不保证先左后右。
 * 〔原地〕deltaChars == 0 标 [inPlace]：纯格式改动不改字数，受影响页口径与增删一致。
 */
data class Edit(
    val chapterIndex: Int,
    val fromChar: Int,
    val toChar: Int,
    val deltaChars: Int,
    val invalid: Boolean = false,
    val clamped: Boolean = false,
    val reversed: Boolean = false,
    val inPlace: Boolean = false,
) {

    companion object {

        /** 构造入口：坏偏移钳到合法域，颠倒换位，标记逐项留痕；输出恒 from ≤ to。 */
        fun of(
            chapterIndex: Int,
            fromChar: Int,
            toChar: Int,
            deltaChars: Int,
        ): Edit {
            val invalid = chapterIndex < 0 || fromChar < 0
            var clamped = false
            var lo = fromChar
            if (lo < 0) {
                clamped = true
                lo = 0
            }
            var hi = toChar
            val reversed = hi < lo
            if (reversed) {
                val swap = lo
                lo = hi
                hi = swap
            }
            val inPlace = deltaChars == 0
            return Edit(
                chapterIndex = chapterIndex,
                fromChar = lo,
                toChar = hi,
                deltaChars = deltaChars,
                invalid = invalid,
                clamped = clamped,
                reversed = reversed,
                inPlace = inPlace,
            )
        }
    }
}
