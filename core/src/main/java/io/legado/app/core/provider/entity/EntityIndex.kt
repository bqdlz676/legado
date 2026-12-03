package io.legado.app.core.provider.entity

import java.util.ArrayDeque

/**
 * 名物入库扫描索引：Aho-Corasick 自动机（自实现，不引外部库）。
 *
 * 为什么用 AC 而不是朴素子串匹配：入库正文逐章扫描时，名物关键词数百上千；朴素
 * `contains` 逐个关键词遍历正文是 O(N×M)，长章 + 重表会顶到毫秒级卡顿。AC 建机
 * O(Σpattern 长度)，扫描 O(N + K)（N 正文长度，K 命中条数），失败指针把回退均摊
 * 成常数次转移（F-06 / P-16）。
 *
 * 边界：
 *  - 只做整词子串命中，不做分词 / 边界判定；是否成词归上层上下文消歧。
 *  - 重名跨类全部保留：同一字符片段在多个类别在册时，输出多条 [Hit]，由调用方按
 *    类别消歧，索引层不合并、不丢弃。
 *  - 空机（无条目）扫描任意正文返回空集合，不抛异常。
 */
class EntityIndex private constructor(
    /** 转移表：节点 → 字符 → 子节点。 */
    private val go: List<HashMap<Char, Int>>,
    /** 失败指针：节点 → 回退节点。 */
    private val fail: IntArray,
    /** 输出表：节点 → 结束于该节点的全部标签（含失败链继承的后缀标签）。 */
    private val out: List<List<Label>>,
) {
    /** 一条命中：类别 + 条目名 + 正文起止下标（start 闭区间，end 开区间，与 Kotlin 下标口径一致）。 */
    data class Hit(
        val category: EntityCategory,
        val name: String,
        val start: Int,
        val end: Int,
    )

    /** 内部标签：挂在自动机节点上的一条模式串归属。 */
    internal data class Label(
        val category: EntityCategory,
        val name: String,
        val pattern: String,
    )

    /**
     * 扫描一段正文，返回全部名物命中；按 start / end / 类别名 / 条目名排序，保证同一份
     * 正文两次扫描结果次序确定（禁哈希遍历序参与输出）。
     */
    fun scan(text: String): List<Hit> {
        val hits = ArrayList<Hit>()
        var state = 0
        text.forEachIndexed { i, ch ->
            var next = go[state][ch]
            // 失败指针回退：每字符均摊常数次转移；回退到根仍无转移则落根。
            while (next == null && state != 0) {
                state = fail[state]
                next = go[state][ch]
            }
            state = next ?: 0
            for (label in out[state]) {
                val start = i - label.pattern.length + 1
                hits.add(Hit(label.category, label.name, start, i + 1))
            }
        }
        return hits.sortedWith(
            compareBy({ it.start }, { it.end }, { it.category.name }, { it.name }),
        )
    }

    /** 自动机构造器：先插模式串建 Trie，再 BFS 补失败指针并合并后缀输出。 */
    private class Builder {
        private val go = ArrayList<HashMap<Char, Int>>()
        private val fail = ArrayList<Int>()
        private val out = ArrayList<MutableList<Label>>()

        init {
            newNode() // 根节点 0
        }

        private fun newNode(): Int {
            go.add(HashMap())
            fail.add(0)
            out.add(ArrayList())
            return go.size - 1
        }

        /** 插入一条模式串；空 / 空白模式跳过（不进机，不产零长命中）。 */
        fun insert(label: Label) {
            if (label.pattern.isBlank()) return
            var node = 0
            for (ch in label.pattern) {
                node = go[node].getOrPut(ch) { newNode() }
            }
            out[node].add(label)
        }

        /** BFS 补失败指针：父节点先于子节点入队，失败链输出在父层已合并完毕。 */
        fun build(): EntityIndex {
            val queue = ArrayDeque<Int>()
            go[0].values.forEach { child ->
                fail[child] = 0
                queue.add(child)
            }
            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                // 继承失败节点的后缀输出：扫描时不必沿失败链逐条走，输出表一次取齐。
                out[u].addAll(out[fail[u]])
                for ((ch, v) in go[u]) {
                    var f = fail[u]
                    while (f != 0 && go[f][ch] == null) {
                        f = fail[f]
                    }
                    fail[v] = go[f][ch]?.takeIf { it != v } ?: 0
                    queue.add(v)
                }
            }
            return EntityIndex(go, fail.toIntArray(), out.map { it.toList() })
        }
    }

    companion object {
        /** 空机：无任何模式串；扫描恒返空集合，供装配缺失占位。 */
        fun empty(): EntityIndex = Builder().build()

        /**
         * 从条目清单建机：正名与别名各作一条模式串；别名与正名相同不重复插入。
         * 条目为空清单时返回空机，不抛异常。
         */
        fun build(entries: Iterable<EntityEntry>): EntityIndex {
            val builder = Builder()
            entries.forEach { entry ->
                builder.insert(Label(entry.category, entry.name, entry.name))
                val alias = entry.alias
                if (!alias.isNullOrBlank() && alias != entry.name) {
                    builder.insert(Label(entry.category, entry.name, alias))
                }
            }
            return builder.build()
        }
    }
}
