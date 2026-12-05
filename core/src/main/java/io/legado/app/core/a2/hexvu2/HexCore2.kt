package io.legado.app.core.a2.hexvu2

/**
 * 十六进制转储内核：字节数组 ↔ 分组形态 / 连续形态两种十六进制串，纯函数无 IO 无线程。
 *
 * 口径：
 * - 分组形态按 [groupWidth] 字节切组，组内数码连续，组间单空格；连续形态无分隔。
 * - 解码大小写不敏感；分隔符可放行剔除；奇数个数码高位补 0 记 [HexMark2.ASSUMED]。
 * - 可逆性：[roundTrip] 先转储再解码，字节序列逐项相等方为真。
 */
object HexCore2 {

    /** 默认分组宽度：每组 1 字节（两位数码）。 */
    const val DEFAULT_GROUP_WIDTH: Int = 1

    /**
     * 字节数组转储。
     *
     * @param bytes 原始字节数组；负数按无符号 0..255 归一化
     * @param groupWidth 每组字节数；小于 1 夹取到 1，记 [HexMark2.CLAMPED]
     */
    fun dump(bytes: ByteArray, groupWidth: Int = DEFAULT_GROUP_WIDTH): HexDump2 {
        var width = groupWidth
        var mark = HexMark2.PLAIN
        var issue: String? = null
        if (width < 1) {
            width = 1
            mark = HexMark2.CLAMPED
            issue = "groupWidth 小于 1，夹取到 1 字节一组"
        }
        if (bytes.isEmpty()) {
            return HexDump2(emptyList(), "", "", width, mark, issue)
        }
        val values = bytes.map { it.toInt() and 0xFF }
        val compact = values.joinToString("") { byteToHexPair(it) }
        val tokens = values.chunked(width).map { group ->
            group.joinToString("") { byteToHexPair(it) }
        }
        val grouped = tokens.joinToString(" ")
        return HexDump2(values, grouped, compact, width, mark, issue)
    }

    /**
     * 数码串解码为字节序列。
     *
     * @param text 待解码串；大小写不敏感
     * @param allowSeparators 是否放行并剔除分隔符；false 时遇分隔符判非法并留下标
     * @return 解码回执；非法时 [HexParse2.bytes] 为空表，[HexParse2.invalidIndex] 留首个非法下标
     */
    fun parse(text: String, allowSeparators: Boolean = true): HexParse2 {
        if (text.isEmpty()) {
            return HexParse2(emptyList(), 0, -1, HexMark2.INVALID, "空串无可解码数码")
        }
        val digits = ArrayList<Int>()
        for (i in text.indices) {
            val c = text[i]
            if (isSeparator(c)) {
                if (!allowSeparators) {
                    return HexParse2(
                        bytes = emptyList(),
                        digitCount = 0,
                        invalidIndex = i,
                        mark = HexMark2.INVALID,
                        issue = "分隔符未放行：下标 $i",
                    )
                }
                continue
            }
            val v = digitValue(c)
            if (v < 0) {
                return HexParse2(
                    bytes = emptyList(),
                    digitCount = 0,
                    invalidIndex = i,
                    mark = HexMark2.INVALID,
                    issue = "非法十六进制字符：下标 $i",
                )
            }
            digits.add(v)
        }
        if (digits.isEmpty()) {
            return HexParse2(emptyList(), 0, -1, HexMark2.INVALID, "剔除分隔符后数码为空")
        }
        var mark = HexMark2.PLAIN
        var issue: String? = null
        val padded: List<Int> = if (digits.size % 2 != 0) {
            mark = HexMark2.ASSUMED
            issue = "数码数为奇数，高位补 0 凑整字节"
            listOf(0) + digits
        } else {
            digits
        }
        val out = ArrayList<Int>()
        var j = 0
        while (j < padded.size) {
            val hi = padded[j]
            val lo = padded[j + 1]
            out.add(((hi shl 4) or lo) and 0xFF)
            j += 2
        }
        return HexParse2(bytes = out, digitCount = digits.size, invalidIndex = -1, mark = mark, issue = issue)
    }

    /**
     * 可逆性校验：转储后按分组形态解码，逐字节比对。
     * 任一支路判非法即返回 false；空数组与空串双向视为可逆。
     */
    fun roundTrip(bytes: ByteArray): Boolean {
        val dump = dump(bytes)
        if (bytes.isEmpty()) return dump.grouped.isEmpty() && dump.compact.isEmpty()
        val parsed = parse(dump.grouped)
        if (parsed.mark == HexMark2.INVALID) return false
        return parsed.bytes == bytes.map { it.toInt() and 0xFF }
    }
}
