package io.legado.app.core.a2.dash2

/**
 * 标点字形表（辅助件，纯字符查表，无 IO 无线程）。
 *
 * 为什么表与内核分开：哪些字符算间隔号、哪些句末标点可重复，是稳定字典；
 * 串长探测与改写是扫描过程；分开后字典可被回执、统计与测试各自复用。
 */
object DashGlyph2 {

    /** 规范间隔号（中点）。 */
    const val INTERPUNCT: Char = '·'

    /** 重复标点保留上限：句末标点最多留两枚。 */
    const val REPEAT_CAP: Int = 2

    /** 间隔号异写集合：中点 / 项目符号 / 片假名中点 / 数学点乘。 */
    private val INTERPUNCTS: Set<Char> = setOf('·', '•', '・', '∙')

    /** 可重复压缩的句末标点集合；破折、省略、间隔不在此列。 */
    private val TERMINAL_REPEATS: Set<Char> = setOf(
        '！', '？', '，', ',', '。', '；', ';', '：', ':'
    )

    /** 是否间隔号异写。 */
    fun isInterpunct(ch: Char): Boolean = ch in INTERPUNCTS

    /** 是否可重复压缩的句末标点。 */
    fun isTerminalRepeat(ch: Char): Boolean = ch in TERMINAL_REPEATS

    /** 归一并后的间隔号字形。 */
    fun canonicalInterpunct(): Char = INTERPUNCT
}
