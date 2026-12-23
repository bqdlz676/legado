package io.legado.app.core.search.suggest.prefix

/**
 * 前缀输入归一：去首尾空白、内部分隔符折叠、长度上限截断。
 *
 * 为什么不分大小写：前缀匹配走 trie 的 startsWith，与历史归并的小写归一不同口径——输入
 * 原样进树，大小写敏感性由树结构保留；归一只负责清空白与截断，避免脏前缀顶出无意义分支。
 * 截断按字符位取前 maxLen，超长输入防爆树、防爆查询。
 */
object PrefixKey {

    /** 默认前缀长度上限；兜底：搜索框下拉前缀一般 2–6 字，32 留足余量。 */
    const val DEFAULT_MAX_LEN: Int = 32

    /** 内部分隔符折叠后的单空格。 */
    private const val COLLAPSED_SPACE = ' '

    /**
     * 字符级空白折叠：去首尾空白、内部连续空白（含全角空格 U+3000 等 Unicode 空白）
     * 折叠为单空格。不走 `\s` 正则：Java `\s` 默认不认全角空格，会漏折叠。
     */
    private fun foldSpaces(raw: String): String {
        val out = StringBuilder()
        var pendingSpace = false
        for (ch in raw) {
            if (ch.isWhitespace()) {
                if (out.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    out.append(COLLAPSED_SPACE)
                    pendingSpace = false
                }
                out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * 归一前缀。
     *
     * @param raw 原始输入串
     * @param maxLen 长度上限；≤ 0 直接返回空串
     */
    fun normalize(raw: String, maxLen: Int = DEFAULT_MAX_LEN): String {
        if (maxLen <= 0) return ""
        val folded = foldSpaces(raw)
        if (folded.isEmpty()) return ""
        return if (folded.length > maxLen) folded.substring(0, maxLen) else folded
    }
}
