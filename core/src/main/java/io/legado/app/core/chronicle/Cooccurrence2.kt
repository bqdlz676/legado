package io.legado.app.core.chronicle

/**
 * FU-124 古籍共现抽取纯 JVM 内核（对照组 2 号件）：输入若干篇古籍段落文本与实体表，
 * 输出共现对（a, b, count, firstDoc, firstPos）；同段窗口可配（默认 ±1 段），去自配，
 * 按 count 降序、count 同则按 (a, b) 字典序稳定排序。
 *
 * 〔对照组说明〕同域既有 text/layout/cooccur 包吃上游已切好的提及跨度，按章分桶算
 * 距离档位与对数强度；本件吃原始段落文本与实体写法表，自行段内字面命中、段窗口配对，
 * 产出计数与首现位置。两件输入面不同，并存对照，互不改写。
 *
 * 〔配对口径〕按篇分桶，篇内按段序枚举段对 (p, q)，p ≤ q 且 q − p ≤ window：
 * 同段 p=q 配段内实体两两对；邻段 p<q 配两段实体交叉对。一个段对产生一次共现事件，
 * 同一对在不同段对重复出现时 count 累加；firstDoc / firstPos 取首次事件所在篇号与段号。
 * 实体写法按字面子串命中；自配（a == b）不计；pair 键字典序规整 (A, B)，
 * (X, Y) 与 (Y, X) 归同一条。
 *
 * 〔边界口径〕空文档、单段、全同实体、window=0（仅同段）均返回确定清单；
 * window 为负按 0 收口。本件不做分句分词与实体消歧，归上游排版 / 实体层。
 */
object Cooccurrence2 {

    /** 默认段窗口：目标段前后各 1 段内出现的实体视为共现。 */
    const val DEFAULT_WINDOW2: Int = 1

    /**
     * 抽取入口（2 号对照形）。
     *
     * @param docs 文档序列；每篇为段字符串清单，篇与篇之间不配对。
     * @param entities 实体写法表；写法在段内字面子串命中即算该段出现。
     * @param window 段窗口半径（段）；0 表示仅同段共现；负值按 0 收口。
     */
    fun extractCooccurrence2(
        docs: List<List<String>>,
        entities: Set<String>,
        window: Int = DEFAULT_WINDOW2,
    ): List<CooccurPair2> {
        val radius = if (window < 0) 0 else window
        if (docs.isEmpty() || entities.isEmpty()) return emptyList()

        val count = HashMap<Pair<String, String>, Int>()
        val firstAt = HashMap<Pair<String, String>, Pair<Int, Int>>()

        docs.forEachIndexed { docIndex, paragraphs ->
            val matched = paragraphs.map { paragraph ->
                entities.filter { entity -> entity.isNotEmpty() && paragraph.contains(entity) }
            }
            for (p in matched.indices) {
                for (q in p until matched.size) {
                    if (q - p > radius) break
                    val pairs = if (p == q) {
                        intraPairs2(matched[p])
                    } else {
                        crossPairs2(matched[p], matched[q])
                    }
                    for (pair in pairs) {
                        val key = pair.first to pair.second
                        count[key] = (count[key] ?: 0) + 1
                        if (key !in firstAt) firstAt[key] = docIndex to p
                    }
                }
            }
        }

        return count.map { (key, c) ->
            val (firstDoc, firstPos) = firstAt.getValue(key)
            CooccurPair2(
                a = key.first,
                b = key.second,
                count = c,
                firstDoc = firstDoc,
                firstPos = firstPos,
            )
        }.sortedWith(
            compareByDescending<CooccurPair2> { it.count }
                .thenBy { it.a }
                .thenBy { it.b },
        )
    }

    // ---- 内部实现 ----

    /** 同段两两对：实体去重后取无序对，键字典序规整。 */
    private fun intraPairs2(set: List<String>): List<Pair<String, String>> {
        val ids = set.distinct().sorted()
        val out = mutableListOf<Pair<String, String>>()
        for (x in ids.indices) {
            for (y in x + 1 until ids.size) {
                out += ids[x] to ids[y]
            }
        }
        return out
    }

    /** 交叉段对：两段实体配对；自配跳过；键字典序规整。 */
    private fun crossPairs2(
        pSet: List<String>,
        qSet: List<String>,
    ): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (a in pSet) {
            for (b in qSet) {
                if (a == b) continue
                out += if (a <= b) a to b else b to a
            }
        }
        return out.distinct()
    }
}

/**
 * 一条共现对（不可变纯数据，2 号对照形）。
 *
 * @param a 字典序较小的实体写法。
 * @param b 字典序较大的实体写法。
 * @param count 共现事件次数（段对累加）；同段多次出现只按一个段对计一次。
 * @param firstDoc 首次共现所在篇号（docs 下标）。
 * @param firstPos 首次共现所在段号（篇内段下标）。
 */
data class CooccurPair2(
    val a: String,
    val b: String,
    val count: Int,
    val firstDoc: Int,
    val firstPos: Int,
)
