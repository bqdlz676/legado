package io.legado.app.core.text.layout.dirtyrange

/**
 * 分页表中的一页：0-based 页号 + 本页覆盖的章内字符区间 [startChar, endChar)。
 *
 * 〔无效口径〕startChar <0 或 endChar < startChar 判 [invalid]：脏页区间不参与受影响页
 * 计算——脏表一旦被算进区间，好页会被连带重排，增量重排反而比整本重排更费。
 * 〔空页口径〕endChar == startChar 标 [emptyPage]：空页可保留在分页表，但不纳入区间。
 */
data class Page(
    val pageIndex: Int,
    val startChar: Int,
    val endChar: Int,
) {

    /** 区间起终点不成序：负起点或终点早于起点，属脏页表。 */
    val invalid: Boolean get() = startChar < 0 || endChar < startChar

    /** 起止重合：空页，保留备查但不承接字符、不进区间。 */
    val emptyPage: Boolean get() = !invalid && endChar == startChar

    /** 字符落在本页半开区间 [startChar, endChar)；无效 / 空页不承接任何字符。 */
    fun contains(char: Int): Boolean {
        if (invalid || emptyPage) return false
        return char in startChar until endChar
    }
}
