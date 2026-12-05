package io.legado.app.core.a2.bitset2

/**
 * 分段坐标辅助件：下标 ↔ 词位 / 词内位 的分解规则集中在此，内核件只做集合运算。
 *
 * 为什么单拆：移位口径（64 位一词、低 6 位为词内位）在 set / clear / rank / select
 * 四处重复出现；口径散点容易在一处改成 32 位而其余漏改，故收口为纯函数辅助件。
 */
internal object BitSeg2 {

    /** 每词位数：Long 占 64 位。 */
    const val BITS_PER_WORD = 64

    /** 下标所在词序号（右移 6 位）。 */
    fun wordOf(index: Int): Int = index ushr 6

    /** 下标对应词内掩码（低 6 位为词内位）。 */
    fun bitMask(index: Int): Long = 1L shl (index and 63)

    /** 词表长度对应的位容量。 */
    fun spanOf(words: Int): Int = words * BITS_PER_WORD

    /** 词内 0..bit  inclusive 掩码；bit=63 时返回全 1，避免 1L shl 64 回绕。 */
    fun maskUpTo(bit: Int): Long =
        if (bit >= 63) -1L else (1L shl (bit + 1)) - 1L
}
