package io.legado.app.help.person.ner

import io.legado.app.help.person.PersonProfile

/**
 * KNOW-NER-01 · 内置轻量中文 NER 抽取器（纯 JVM，不依赖 Context / 资产 / 网络）。
 *
 * 链路（总规格 §6.1）：
 * 1. 词表人名（宿主注入的 D2 在册称呼 + 保底专名）最长匹配；未入词表的新人名走
 *    「姓氏 + 1~2 字名」规则识别，覆盖现代小说未入词典的角色；
 * 2. 段内共现统计，同段两两计边；两人名之间的动词片段交 [NerRelationType] 判关系类型；
 * 3. 分层：出场 ≤ 3 次为路人不进图；其余按出场章节占比 >30% 主角 / >10% 重要配角；
 * 4. 空章节 / 抽不出人 → [NerGraph.empty] 空态卡，不崩、不塞假人。
 *
 * 边界口径：
 * - 本层只给规则与计数，身份 / 生卒 / 称谓仍归 D2 [PersonProfile]；规则名未入档时 identity 留空；
 * - 不引第三方分词 / 序列标注模型；规则识别宁可漏报不误伤，误判由低频路人分层过滤兜底；
 * - 宿主装配时把 `PersonDirectory.allRecords().flatMap { it.allCallNames }` 注入 [lexicon]，
 *   与古籍抽取器词表来源保持一致。
 */
object NerPersonExtractor {

    /** 主角占比阈值：出场章节占比 > 30%。 */
    const val LEAD_RATIO: Double = 0.30

    /** 重要配角占比阈值：出场章节占比 > 10%。 */
    const val SUPPORTING_RATIO: Double = 0.10

    /** 路人命中上限：全文 ≤ 3 次不进关系图。 */
    const val MINOR_MAX_HITS: Int = 3

    /** 常见姓氏（单姓为主；复姓由词表覆盖）。规则识别只在姓氏位起切，避免把普通词切成人名。 */
    private val SURNAMES = setOf(
        "王", "李", "张", "刘", "陈", "杨", "黄", "赵", "吴", "周", "徐", "孙", "马", "朱",
        "胡", "郭", "何", "林", "罗", "高", "郑", "梁", "谢", "宋", "唐", "许", "韩", "冯",
        "邓", "曹", "彭", "曾", "肖", "田", "董", "潘", "袁", "蔡", "蒋", "余", "杜", "叶",
        "程", "苏", "魏", "吕", "丁", "任", "沈", "姚", "卢", "姜", "崔", "钟", "谭", "陆",
        "汪", "范", "金", "石", "廖", "贾", "夏", "韦", "方", "白", "邹", "孟", "熊", "秦",
        "邱", "江", "尹", "薛", "闫", "段", "雷", "侯", "龙", "史", "陶", "黎", "贺", "顾",
        "毛", "郝", "龚", "邵", "万", "钱", "严", "覃", "武", "戴", "莫", "孔", "向", "汤",
    ).map { it[0] }.toSet()

    /** 名位禁用字：紧随姓氏后若是这些字，多为动 / 虚词，不切人名。 */
    private val GIVEN_STOP = setOf(
        "的", "了", "在", "是", "和", "与", "着", "也", "都", "就", "不", "人", "上", "下",
        "中", "大", "小", "来", "去", "说", "看", "听", "想", "把", "被", "让", "向", "从",
        "又",
    ).map { it[0] }.toSet()

    /**
     * 抽取整本。
     *
     * @param chapters 章节标题 → 正文；空列表回落空态
     * @param bookName 书名，写入图谱出口
     * @param lexicon  已知人名词表（D2 在册称呼 + 保底专名）；可空集合
     */
    fun extract(
        chapters: List<Pair<String, String>>,
        bookName: String,
        lexicon: Set<String> = emptySet(),
    ): NerGraph {
        if (chapters.isEmpty()) return NerGraph.empty(bookName)

        val totalChapters = chapters.size
        val hits = HashMap<String, Int>(512)
        val chapterSet = HashMap<String, MutableSet<String>>(512)
        val appearances = HashMap<String, MutableList<NerAppearance>>(512)
        val pairWeight = HashMap<String, Int>(1024)
        val pairLabel = HashMap<String, String>(256)
        val pairChapters = HashMap<String, MutableSet<String>>(256)

        val lexiconByFirst = lexicon.filter { it.length in 2..5 }.groupBy { it[0] }

        for ((title, body) in chapters) {
            for (para in splitParagraphs(body)) {
                val paraHits = findPersonHits(para, lexiconByFirst)
                if (paraHits.isEmpty()) continue
                val names = paraHits.map { it.first }.distinct()

                for (name in names) {
                    hits[name] = (hits[name] ?: 0) + 1
                    chapterSet.getOrPut(name) { LinkedHashSet(4) }.add(title)
                    val list = appearances.getOrPut(name) { ArrayList(12) }
                    if (list.size < 12) list.add(NerAppearance(title, para.trim().take(120)))
                }

                if (names.size >= 2) {
                    for (i in names.indices) {
                        for (j in i + 1 until names.size) {
                            val key = keyOf(names[i], names[j])
                            pairWeight[key] = (pairWeight[key] ?: 0) + 1
                            pairChapters.getOrPut(key) { LinkedHashSet(4) }.add(title)
                        }
                    }
                    // 关系标签：同段两人名之间的动词片段
                    for (i in paraHits.indices) {
                        for (j in i + 1 until paraHits.size) {
                            val a = paraHits[i]
                            val b = paraHits[j]
                            if (a.first == b.first || b.second.first < a.second.first) continue
                            val between = para.substring(
                                (a.second.last + 1).coerceAtMost(para.length),
                                b.second.first.coerceAtLeast(0),
                            )
                            val label = NerRelationType.label(between)
                            pairLabel.putIfAbsent(keyOf(a.first, b.first), label)
                        }
                    }
                }
            }
        }

        if (hits.isEmpty()) return NerGraph.empty(bookName)

        val nodes = hits.entries.map { (name, count) ->
            val chaptersPresent = chapterSet[name]?.size ?: 0
            val ratio = if (totalChapters > 0) chaptersPresent.toDouble() / totalChapters else 0.0
            val tier = tierOf(count, ratio)
            NerNode(
                id = name,
                name = name,
                tier = tier,
                hits = count,
                chapterCount = chaptersPresent,
                ratio = ratio,
                appearances = appearances[name].orEmpty(),
                identity = PersonProfile.profileOf(name)?.identity.orEmpty(),
            )
        }.filter { it.tier.inGraph }
            .sortedByDescending { it.hits }

        val nodeIds = nodes.map { it.id }.toSet()
        val edges = pairWeight.entries
            // 边两端都必须在图内：任一节点已被路人分层滤除，不出悬空边
            .filter {
                val parts = it.key.split('\u0001')
                parts[0] in nodeIds && parts[1] in nodeIds
            }
            .sortedByDescending { it.value }
            .map { (k, w) ->
                val parts = k.split('\u0001')
                val relation = pairLabel[k] ?: NerRelationType.COOCCUR
                NerEdge(
                    source = parts[0],
                    target = parts[1],
                    weight = w,
                    relation = relation,
                    hostile = NerRelationType.isHostile(relation),
                    chapters = (pairChapters[k] ?: emptySet()).take(6),
                )
            }

        if (nodes.isEmpty()) return NerGraph.empty(bookName)
        return NerGraph(nodes, edges, bookName)
    }

    /** 分层：≤3 次路人；其余按章节占比 30% / 10% 两档；占比不足 10% 亦归路人。 */
    private fun tierOf(hits: Int, ratio: Double): NerTier = when {
        hits <= MINOR_MAX_HITS -> NerTier.MINOR
        ratio > LEAD_RATIO -> NerTier.LEAD
        ratio > SUPPORTING_RATIO -> NerTier.SUPPORTING
        else -> NerTier.MINOR
    }

    /** 段内人名命中：词表最长匹配优先，姓氏规则补未入词表的新人名。 */
    private fun findPersonHits(
        para: String,
        lexiconByFirst: Map<Char, List<String>>,
    ): List<Pair<String, IntRange>> {
        val hits = ArrayList<Pair<String, IntRange>>(8)
        val used = BooleanArray(para.length)

        for (i in para.indices) {
            val cands = lexiconByFirst[para[i]] ?: continue
            for (w in cands) {
                if (para.startsWith(w, i)) {
                    val canonical = PersonProfile.canonical(w)
                    hits.add(canonical to IntRange(i, i + w.length - 1))
                    for (k in i until i + w.length) used[k] = true
                    break
                }
            }
        }

        // 规则补漏：姓氏 + 1~2 字名；跳过已被词表占用的字位
        for (i in para.indices) {
            if (used[i] || para[i] !in SURNAMES) continue
            val given = givenNameAt(para, i + 1) ?: continue
            val name = para.substring(i, i + 1 + given.length)
            hits.add(PersonProfile.canonical(name) to IntRange(i, i + given.length))
            for (k in i..i + given.length) used[k] = true
        }

        return hits.distinctBy { it.first to it.second.first }.sortedBy { it.second.first }
    }

    /** 名位切分：1~2 个汉字，首字不在停用字表；越界 / 停用返 null。 */
    private fun givenNameAt(para: String, start: Int): String? {
        if (start >= para.length) return null
        val first = para[start]
        if (!first.isHanzi() || first in GIVEN_STOP) return null
        val one = first.toString()
        if (start + 1 >= para.length) return one
        val second = para[start + 1]
        if (second.isHanzi() && second !in GIVEN_STOP) return one + second
        return one
    }

    private fun Char.isHanzi(): Boolean = this in '\u4e00'..'\u9fff'

    /** 按空行 / 换行切段；过长段截 300 字，避免一句话切碎共现。 */
    private fun splitParagraphs(text: String): List<String> {
        val list = ArrayList<String>(text.length / 80 + 8)
        val clean = text.replace('\r', '\n').replace("　", " ")
        for (raw in clean.split('\n')) {
            val t = raw.trim()
            if (t.length < 6) continue
            if (t.length <= 400) {
                list.add(t)
            } else {
                var i = 0
                while (i < t.length) {
                    val end = (i + 300).coerceAtMost(t.length)
                    list.add(t.substring(i, end))
                    i = end
                }
            }
        }
        return list
    }

    private fun keyOf(a: String, b: String) = if (a < b) "$a\u0001$b" else "$b\u0001$a"
}
