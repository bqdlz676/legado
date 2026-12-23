package io.legado.app.core.chronicle.gene2

/**
 * 父系链回溯结果。
 *
 * @param chain 自下而上祖先序列（含起点本人）；成环时截断到首次重复节点之前
 * @param cycle 回溯中回到已见节点（自环、两节点互指或更长回环）即 true
 */
data class LineageResult(val chain: List<String>, val cycle: Boolean)

/**
 * 父系谱回溯：给定 子→父 映射，从 [child] 向上列出祖先序列。
 *
 * 边界口径：映射缺父即止；遇环标 [LineageResult.cycle] 并截断，不无限循环；
 * 纯内存映射，不查库、不联网。节点 id 按字符串相等判定。
 */
object Lineage {

    /**
     * 回溯 [child] 的父系链。
     *
     * @param child 起点本人 id
     * @param parents 子 → 父 映射；缺键表示上溯无考
     */
    fun trace(child: String, parents: Map<String, String>): LineageResult {
        val chain = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        var current: String? = child
        var cycle = false
        while (current != null) {
            if (!seen.add(current)) {
                cycle = true
                break
            }
            chain += current
            current = parents[current]
        }
        return LineageResult(chain = chain, cycle = cycle)
    }
}
