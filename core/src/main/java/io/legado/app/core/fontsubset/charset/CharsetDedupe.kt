package io.legado.app.core.fontsubset.charset

/**
 * 去重排序：把 token 序列收成去重升序码位表（纯 JVM，确定性；同输入两次结果逐位一致）。
 *
 * 〔规则〕
 *  - 畸形半符不进码位表，只计入 [CharsetSet.malformedHalves]；防止坏字符污染子集区间。
 *  - 去重按码位值相等；排序按码位升序，供区间切分件顺序扫描 / 二分命中使用。
 *  - 代理对个数按 astral 码位（≥ U+10000）计数；BMP 字不计代理对。
 */
object CharsetDedupe {

    /**
     * 由 token 序列产出去重升序字符集回执。
     * 输入为空且无畸形半符时返回 [CharsetSet.EMPTY]，不伪造默认字符。
     */
    fun collect(tokens: List<CharToken>): CharsetSet {
        val broken = tokens.count { it.isolatedHalf }
        val valid = tokens.filterNot { it.isolatedHalf }.map { it.codepoint }
        val distinct = valid.toSortedSet().toList()
        if (distinct.isEmpty() && broken == 0) return CharsetSet.EMPTY
        val pairs = distinct.count { it >= 0x10000 }
        return CharsetSet(
            codepoints = distinct,
            distinct = distinct.size,
            surrogatePairs = pairs,
            malformedHalves = broken,
            malformed = broken > 0,
        )
    }

    /** 裸码位列表去重升序；供不经过 token 层的调用方复用同一口径。 */
    fun sortedUnique(codepoints: List<Int>): List<Int> = codepoints.toSortedSet().toList()
}
