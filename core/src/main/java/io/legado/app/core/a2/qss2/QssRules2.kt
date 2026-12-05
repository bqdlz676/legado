package io.legado.app.core.a2.qss2

/**
 * 引文括号表与层级规则辅助件（纯查表，无 IO、无线程、无可变全局）。
 *
 * 层级口径：外层「」为第 0 层；内层『』只能出现在外层之内，为第 1 层；
 * 再往里不再设第三层，错层 / 越界开引号由核心件记 BAD_DEPTH 并钳制入账。
 */
object QssRules2 {

    /** 开引号 → 闭引号配对表。 */
    private val OPEN_CLOSE: Map<Char, Char> = mapOf(
        '「' to '」',
        '『' to '』',
    )

    /** 开引号 → 层级（0 外层 / 1 内层）。 */
    private val OPEN_LEVEL: Map<Char, Int> = mapOf(
        '「' to 0,
        '『' to 1,
    )

    /** 是否开引号。 */
    fun isOpen(ch: Char): Boolean = OPEN_CLOSE.containsKey(ch)

    /** 是否闭引号。 */
    fun isClose(ch: Char): Boolean = OPEN_CLOSE.containsValue(ch)

    /** 开引号对应的闭引号；非开引号返 null。 */
    fun closeFor(ch: Char): Char? = OPEN_CLOSE[ch]

    /** 开引号层级；非开引号返 0。 */
    fun openLevel(ch: Char): Int = OPEN_LEVEL[ch] ?: 0

    /** 人读引号名（留痕用）。 */
    fun openName(ch: Char): String = when (ch) {
        '「' -> "「"
        '『' -> "『"
        else -> ch.toString()
    }

    /** 引注开括号。 */
    const val NOTE_OPEN: Char = '〔'

    /** 引注闭括号。 */
    const val NOTE_CLOSE: Char = '〕'

    /**
     * 按当前栈深推算该层应有的层级：空栈为 0 层（外层），栈深 1 为 1 层（内层）。
     * 更深的栈深在本口径里不允许，核心件据此判 BAD_DEPTH。
     */
    fun expectedLevel(depth: Int): Int = if (depth <= 0) 0 else 1
}
