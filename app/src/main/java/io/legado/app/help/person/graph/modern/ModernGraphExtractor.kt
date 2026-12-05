package io.legado.app.help.person.graph.modern

import io.legado.app.core.relation.CharacterTier
import io.legado.app.core.relation.CharacterTierClassifier
import io.legado.app.core.relation.ModernNameRecognizer
import io.legado.app.core.relation.ModernRelationTags
import io.legado.app.help.person.graph.Appearance
import io.legado.app.help.person.graph.Edge
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node

/**
 * D15 现代文人物关系抽取分叉 · 产出与古籍同型 [Graph]，直接喂 D14 既有力模型与 Canvas。
 *
 * 路线 `docs/路线-D15-现代小说人物关系.md` §七：古籍走国号 / 称号 / 姓氏 / 谥号正则 +
 * D2 档案归并；现代文本件关闭整条古籍规则链——不查 CBDB、不锚年号、不读 `PersonProfile`
 * / `PersonDirectory`，身份弱抽取一期留空，生卒留空，别称弱归并不出则单独立条目。
 *
 * 三件关系识别（路线 §四）：
 *  - 段内两两共现次数 → 边 `weight`（段为单位，不按句切碎）；
 *  - 同段两名字间动词 → 标签（[ModernRelationTags]，未命中回落「同现」）；
 *  - 章节归属记入 `Edge.chapters` 与 `Appearance.chapter`，供出场时间轴按章落节点。
 *
 * 分层（[CharacterTierClassifier]）：仅主角 / 重要配角进关系图；路人（≤3 次）与清单档
 * （覆盖 ≤10%）不进图，可留全人物清单备查；本件不单独输出清单档，留待接线层按需取候选。
 *
 * 边界：空书 / 抽不到稳定人物返回空 [Graph]，不编造关系边（路线 §9.2 回退口径）；
 * 节点 / 边截断沿用 D14 现状口径（节点 60、边 220、出场段落 12 条），不另造新常数。
 */
object ModernGraphExtractor {

    /** 节点截断上限：沿用 D14 一层展示上限（路线 §5.2，30/60 口径差异登记待裁）。 */
    private const val MAX_NODES: Int = 60

    /** 边截断上限：沿用古籍抽取器现状 220（路线 §4.1）。 */
    private const val MAX_EDGES: Int = 220

    /** 每人保留出场段落上限：沿用现状 12 条。 */
    private const val MAX_APPEARANCES: Int = 12

    /** 每条边保留共现章节上限：沿用现状 6 条。 */
    private const val MAX_EDGE_CHAPTERS: Int = 6

    /**
     * @param chapters 章节标题 to 正文；正文为空的章节不计入分层分母 N。
     * @param bookName 来源书名，回填 [Graph.source]。
     */
    fun extract(chapters: List<Pair<String, String>>, bookName: String): Graph {
        val validChapters = chapters.filter { it.second.isNotBlank() }
        val totalChapters = validChapters.size

        val rawCount = HashMap<String, Int>(1024)
        val chapterSet = HashMap<String, MutableSet<String>>(1024)
        val appearanceMap = HashMap<String, MutableList<Appearance>>(1024)
        val pairWeight = HashMap<String, Int>(8192)
        val pairLabel = HashMap<String, String>(2048)
        val pairChapters = HashMap<String, MutableSet<String>>(2048)

        for ((title, body) in validChapters) {
            for (para in splitParagraphs(body)) {
                val hits = ModernNameRecognizer.findNames(para)
                if (hits.isEmpty()) continue
                val names = hits.map { it.name }.distinct()

                for (name in names) {
                    rawCount[name] = (rawCount[name] ?: 0) + 1
                    chapterSet.getOrPut(name) { LinkedHashSet(4) }.add(title)
                    val list = appearanceMap.getOrPut(name) { ArrayList(MAX_APPEARANCES) }
                    if (list.size < MAX_APPEARANCES) {
                        list.add(Appearance(title, para.trim().take(120)))
                    }
                }

                if (names.size < 2) continue

                // 段内两两共现计数（无序键去重，不画双向重边）。
                for (i in names.indices) {
                    for (j in i + 1 until names.size) {
                        val key = keyOf(names[i], names[j])
                        pairWeight[key] = (pairWeight[key] ?: 0) + 1
                        pairChapters.getOrPut(key) { LinkedHashSet(4) }.add(title)
                    }
                }

                // 区间动词打标：先命中者占先，putIfAbsent 口径沿用古籍层。
                for (i in hits.indices) {
                    for (j in i + 1 until hits.size) {
                        val a = hits[i]
                        val b = hits[j]
                        if (a.name == b.name) continue
                        val left = if (a.end <= b.start) a else b
                        val right = if (a.end <= b.start) b else a
                        val between = para.substring(
                            left.end.coerceAtMost(para.length),
                            right.start.coerceAtLeast(0),
                        )
                        ModernRelationTags.labelOf(between)?.let { tagged ->
                            pairLabel.putIfAbsent(keyOf(left.name, right.name), tagged.label)
                        }
                    }
                }
            }
        }

        // 分层：仅主角 / 重要配角进图；路人与清单档剔除。
        val included = rawCount.entries.mapNotNull { (name, count) ->
            val covered = chapterSet[name]?.size ?: 0
            val tier = CharacterTierClassifier.classify(count, covered, totalChapters)
            if (tier == CharacterTier.PROTAGONIST || tier == CharacterTier.SUPPORTING) {
                name to tier
            } else {
                null
            }
        }.toMap()

        val nodes = included.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, CharacterTier>> { rawCount[it.key] ?: 0 }
                    .thenBy { it.key },
            )
            .take(MAX_NODES)
            .map { (name, tier) ->
                Node(
                    id = name,
                    name = name,
                    // 现代文无国别：faction 位落分层标签（路线 §5.1）。
                    faction = CharacterTierClassifier.displayLabel(tier),
                    count = rawCount[name] ?: 0,
                    appearances = appearanceMap[name] ?: emptyList(),
                    identity = "",
                    lifeSpan = "",
                    aliases = emptyList(),
                )
            }

        val nodeIds = nodes.map { it.id }.toSet()
        val edges = pairWeight.entries
            .filter { entry ->
                val parts = entry.key.split('\u0001')
                parts[0] in nodeIds && parts[1] in nodeIds
            }
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key },
            )
            .take(MAX_EDGES)
            .map { (key, weight) ->
                val parts = key.split('\u0001')
                Edge(
                    source = parts[0],
                    target = parts[1],
                    weight = weight,
                    label = pairLabel[key] ?: "同现",
                    chapters = (pairChapters[key] ?: emptySet()).take(MAX_EDGE_CHAPTERS),
                )
            }

        return Graph(nodes, edges, bookName)
    }

    private fun keyOf(a: String, b: String) = if (a < b) "$a\u0001$b" else "$b\u0001$a"

    /** 按空行 / 单换行切段，段过长再截；口径沿用古籍层 splitParagraphs。 */
    private fun splitParagraphs(text: String): List<String> {
        val list = ArrayList<String>(text.length / 80 + 8)
        val clean = text.replace('\r', '\n').replace("　", " ")
        for (raw in clean.split('\n')) {
            val t = raw.trim()
            if (t.length < 6) continue
            if (t.length <= 300) {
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
}
