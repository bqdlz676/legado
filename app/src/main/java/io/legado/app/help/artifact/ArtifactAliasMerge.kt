package io.legado.app.help.artifact

import java.util.LinkedHashMap

/**
 * 名物别名归并与正名择定纯 JVM 函数（A 段写码期纯新增，只落本文件与对应单测）。
 *
 * 分工：W118 [PersonDisambiguator] 管人物同人异名归并 / 重名消歧，本件只做名物别名归并，
 * 不判人物；W132 `GlyphSearchKey` 管检索键生成，本件字形相等口径自实现，不引用 W132 符号；
 * W135 [ArtifactTaxonomyTree] 管分类构树，本件不分类、不走层级。
 *
 * 归并口径（两两判同一，规则前置拦截后置）：逐字相同 → 字符集相同（去重排序逐位一致，本件自实现）
 * → 一方为另一方前缀且长度差 ≤ [PREFIX_MAX_LENGTH_DIFF] 视作简称 → 剥敬称前后缀后核心相同 →
 * 字号 / 号表同键。规则皆不中不归并；多条目输入里未与任何条目坐实同一的独立条目
 * 落 [AliasMergeResult.Degraded] 未决留痕，不并入干净归并；别名跨两组重复 → 歧义留痕，不猜正名。
 * 正名择定：频次降序 → 笔画少（内置小表，未收录记 0）→ 字典序；别名并集首见顺序，正名不入别名。
 *
 * 纯 JVM：不 import Android / Compose / ui，不联网；繁简 / 异体 / 字号 / 笔画均内置小常量表，
 * 只覆盖古籍名物高频用例，全量对照表属后续数据片，不在本单扩充。
 */
object ArtifactAliasMerge {

    // ---- 阈值常量（集中一处，改口径只改这里并回读 KDoc 依据） ----

    /** 条目数上界；超出视为表污染 / 批量坏数据，入口显式拒绝而非硬并一长串组。 */
    const val MAX_ENTRIES: Int = 256

    /** 简称前缀长度差上界：一方是另一方前缀且字数差 ≤ 此值才视作简称；超过则可能是不同条目。 */
    const val PREFIX_MAX_LENGTH_DIFF: Int = 2

    // ---- 内置表（常量集中区；来源口径与局限见各表 KDoc） ----

    /**
     * 敬称前缀表：称呼前的亲昵 / 排行前缀，归并时先剥一层再比核心。
     * 口径：古籍与白话称谓中常见的排行 / 亲昵前缀子集；未收录的前缀不剥，避免误删专名首字。
     */
    val HONORIFIC_PREFIXES: List<String> = listOf("老", "大", "小", "阿")

    /**
     * 敬称后缀表：称呼后的尊称后缀，归并时先剥一层再比核心；长后缀（先生 / 夫子 / 大人）
     * 排在短后缀（公 / 君 / 子 / 氏）之前，避免先剥短后缀留下残字。
     */
    val HONORIFIC_SUFFIXES: List<String> = listOf("先生", "夫子", "大人", "翁", "叟", "公", "君", "子", "氏")

    /**
     * 异体字 → 正体表。来源口径：取古籍名物高频异体 / 俗字子集，参照《异体字表》常用条目；
     * 局限：未做全量字级校订，未收录异体不猜归正体，落字符集 / 前缀等其余规则或不归并。
     */
    val VARIANT_TABLE: Map<Char, Char> = mapOf(
        '峯' to '峰', '羣' to '群', '牀' to '床', '蹤' to '踪', '眞' to '真',
        '衆' to '众', '夠' to '够', '堃' to '坤', '喆' to '哲', '邨' to '村',
        '巖' to '岩', '桺' to '柳', '灋' to '法',
    )

    /**
     * 繁体 → 简体表。来源口径：取古籍名物高频繁简对子子集，参照《简化字总表》常用条目；
     * 局限：只做单字映射，不处理简繁一对多（如「后 / 後」）的语境分化，未收录字保留原字形。
     */
    val TRADITIONAL_TABLE: Map<Char, Char> = mapOf(
        '書' to '书', '龍' to '龙', '鳳' to '凤', '國' to '国', '學' to '学',
        '說' to '说', '話' to '话', '詩' to '诗', '詞' to '词', '門' to '门',
        '問' to '问', '見' to '见', '觀' to '观', '雲' to '云', '後' to '后',
        '裡' to '里', '麵' to '面', '臺' to '台', '體' to '体', '畫' to '画',
        '筆' to '笔', '紙' to '纸', '網' to '网', '線' to '线', '車' to '车',
        '馬' to '马', '魚' to '鱼', '鳥' to '鸟', '長' to '长', '關' to '关',
        '開' to '开',
    )

    /**
     * 字号 / 号 → 归并组键表：同一人物的本名 / 字 / 号映射到同一组键，两标签组键相同即判同。
     * 口径：内置六位古籍高频人物对子作样例；局限：本表只服务样例与回归测试，真实人物字号
     * 由上层档案注入，本件不内置人物年谱库、不联网查字号。
     */
    val STYLE_COURTESY_TABLE: Map<String, String> = mapOf(
        "诸葛亮" to "ZHUGE_LIANG", "孔明" to "ZHUGE_LIANG", "卧龙" to "ZHUGE_LIANG",
        "苏轼" to "SU_SHI", "子瞻" to "SU_SHI", "东坡居士" to "SU_SHI",
        "李白" to "LI_BAI", "太白" to "LI_BAI", "青莲居士" to "LI_BAI",
        "杜甫" to "DU_FU", "子美" to "DU_FU", "少陵野老" to "DU_FU",
        "白居易" to "BAI_JUYI", "乐天" to "BAI_JUYI", "香山居士" to "BAI_JUYI",
        "陶渊明" to "TAO_YUANMING", "元亮" to "TAO_YUANMING", "五柳先生" to "TAO_YUANMING",
    )

    /**
     * 单字笔画表（正名并列择定时取笔画少用）。来源口径：参考《现代汉语通用字笔顺规范》常用
     * 高频字简化登记；局限：未收录字笔画记 0 参与并列排序，不声称字学定论，全量笔画库另单扩充。
     */
    val STROKE_TABLE: Map<Char, Int> = mapOf(
        '孔' to 4, '明' to 8, '诸' to 10, '葛' to 12, '亮' to 9,
        '苏' to 7, '轼' to 13, '子' to 3, '瞻' to 18, '坡' to 8,
        '居' to 8, '士' to 3, '东' to 5, '山' to 3, '高' to 10,
        '水' to 4, '浒' to 9, '传' to 6, '史' to 5, '记' to 5,
        '评' to 7, '林' to 8, '三' to 3, '国' to 8, '演' to 13,
        '义' to 3, '红' to 6, '楼' to 13, '梦' to 11, '石' to 5,
        '头' to 5, '情' to 11, '僧' to 14, '录' to 8, '峰' to 10,
        '书' to 4, '院' to 9, '龙' to 5, '凤' to 4,
    )

    /**
     * 归并主入口：按 [AliasMergeResult] 四态返回结论。
     *
     * 分支顺序即拦截优先级：条目表空 → 条目超上限 → 正名空白 → 别名空白 → 两两判同并查集
     * 归组 → 跨组别名冲突（[AliasMergeResult.Ambiguous]）→ 表覆盖不足未决标签
     * （[AliasMergeResult.Degraded]）→ 否则 [AliasMergeResult.Merged]。
     */
    fun merge(entries: List<AliasEntry>): AliasMergeResult {
        // 边界分支一：条目表为空；没有任何快照可并，区别于「有条目但判不成同一」。
        if (entries.isEmpty()) {
            return AliasMergeResult.InsufficientData("条目表为空，无可归并的名物别名")
        }

        // 边界分支二：条目数超上限；批量坏数据 / 表污染在此拦截，不硬并一长串组。
        if (entries.size > MAX_ENTRIES) {
            return AliasMergeResult.InsufficientData(
                "条目数 ${entries.size} 超上限 $MAX_ENTRIES，拒绝归并：请分批灌入或先清洗重复条目",
            )
        }

        // 边界分支三：正名空白；无立档锚点，不取别名 / 敬称冒充主名。
        val blankNameIndexes = entries.mapIndexedNotNull { index, entry ->
            index.takeIf { entry.name.isBlank() }
        }
        if (blankNameIndexes.isNotEmpty()) {
            return AliasMergeResult.InsufficientData(
                "第 ${blankNameIndexes.joinToString("、") { (it + 1).toString() }} 条正名空白，" +
                    "拒绝归并：每条目须有非空主名",
            )
        }

        // 边界分支四：别名空白；空串 / 纯空白别名不进并集，整条拒绝以免混入伪别名。
        val blankAlias = entries.mapIndexedNotNull { index, entry ->
            val bad = entry.aliases.indexOfFirst { it.isBlank() }
            if (bad >= 0) index to bad else null
        }
        if (blankAlias.isNotEmpty()) {
            val detail = blankAlias.joinToString("、") { (entryIndex, aliasIndex) ->
                "第 ${entryIndex + 1} 条第 ${aliasIndex + 1} 个别名"
            }
            return AliasMergeResult.InsufficientData("$detail 空白，拒绝归并：别名不得为空串 / 纯空白")
        }

        // 归一化每条目：主名 + 别名清单；归一后空串在上方空白分支已拦截。
        val normalized = entries.map { entry ->
            NormalizedEntry(
                name = normalize(entry.name),
                aliases = entry.aliases.map(::normalize),
                occurrences = entry.occurrences.coerceAtLeast(1),
            )
        }

        // 并查集：条目为节点，任一对标签判同即并到同一组。
        val union = UnionFind(normalized.size)
        for (i in normalized.indices) {
            for (j in i + 1 until normalized.size) {
                if (entriesSame(normalized[i], normalized[j])) {
                    union.union(i, j)
                }
            }
        }

        val groups = buildGroups(normalized, union)
        val conflicts = detectConflicts(normalized, union)

        // 歧义：同一别名跨两个未归并组出现；不猜正名，两组原样保留交人工裁决。
        if (conflicts.isNotEmpty()) {
            return AliasMergeResult.Ambiguous(
                groups = groups,
                conflicts = conflicts,
                reason = "存在 ${conflicts.size} 个别名跨两组重复出现，归并口径不足以判定同一实体，" +
                    "须人工裁决后再并组",
            )
        }

        val unresolved = collectUnresolved(normalized, groups)
        if (unresolved.isNotEmpty()) {
            return AliasMergeResult.Degraded(
                groups = groups,
                reason = "标签「${unresolved.joinToString("、")}」未能与同批条目坐实同一" +
                    "（未被字号表收录 / 含笔画表未登记字 / 规则皆不中），未决对未强行归并；" +
                    "已确定的组照常返回，待全量字表片补入后复核",
            )
        }

        val dropped = collectDropped(groups)
        return AliasMergeResult.Merged(groups = groups, dropped = dropped)
    }

    // ---- 内部实现 ----

    /**
     * 条目两两判同：主名 ↔ 主名、主名 ↔ 别名互含判同条目；别名 ↔ 别名同串属跨组冲突信号，
     * 不据此并组（交 [detectConflicts] 留痕交人工裁决）。
     */
    private fun entriesSame(a: NormalizedEntry, b: NormalizedEntry): Boolean {
        val namesA = listOf(a.name)
        val namesB = listOf(b.name)
        val nameHit = namesA.any { na -> (namesB + b.aliases).any { nb -> sameLabel(na, nb) } }
        val aliasNameHit = a.aliases.any { la -> namesB.any { nb -> sameLabel(la, nb) } }
        return nameHit || aliasNameHit
    }

    /**
     * 两标签判同一；规则顺序即优先级：逐字相同 → 字形归一相同 → 字符集相同 → 前缀简称 →
     * 剥敬称核心相同 → 字号表同键。规则皆不中返回 false，不按相似度猜同。
     */
    private fun sameLabel(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true

        val ga = glyphNormalize(a)
        val gb = glyphNormalize(b)
        if (ga == gb) return true

        if (charSet(ga) == charSet(gb)) return true

        if (isPrefixShort(ga, gb) || isPrefixShort(gb, ga)) return true

        val ha = stripHonorific(ga)
        val hb = stripHonorific(gb)
        if (ha.isNotEmpty() && ha == hb) return true

        val keyA = STYLE_COURTESY_TABLE[ga]
        val keyB = STYLE_COURTESY_TABLE[gb]
        if (keyA != null && keyA == keyB) return true

        return false
    }

    /** 文本归一：去首尾空白、剥书名号 / 角括号、删内部空白；不归字形、不转大小写。 */
    internal fun normalize(raw: String): String = raw
        .trim()
        .removeSurrounding("《", "》")
        .removeSurrounding("〈", "〉")
        .filterNot { it.isWhitespace() }

    /** 字形归一：逐字先查异体表归正，再查繁简表归简；未收录字保留原字形。 */
    private fun glyphNormalize(raw: String): String = raw.map { ch ->
        VARIANT_TABLE[ch] ?: TRADITIONAL_TABLE[ch] ?: ch
    }.joinToString("")

    /** 字符集签名：去重后排序拼接；两串字符集合相同即判同（不依赖次序，容连绵词 / 倒序异写）。 */
    private fun charSet(raw: String): String = raw.toSortedSet().joinToString("")

    /** 前缀简称：短串是长串前缀，且字数差 ≤ [PREFIX_MAX_LENGTH_DIFF]；短串非空。 */
    private fun isPrefixShort(longer: String, shorter: String): Boolean {
        if (shorter.isEmpty() || longer.length <= shorter.length) return false
        if (!longer.startsWith(shorter)) return false
        return longer.length - shorter.length <= PREFIX_MAX_LENGTH_DIFF
    }

    /** 剥一层敬称前缀与后缀；剥后核心为空则返回原串，避免把单字尊称剥成空串。 */
    private fun stripHonorific(raw: String): String {
        var core = raw
        HONORIFIC_PREFIXES.firstOrNull { core.startsWith(it) }?.let { core = core.removePrefix(it) }
        HONORIFIC_SUFFIXES.firstOrNull { core.endsWith(it) }?.let { core = core.removeSuffix(it) }
        return core.ifEmpty { raw }
    }

    /** 笔画合计：未收录字记 0；并列择定时只在已收录字之间比笔画，未收录不猜笔画数。 */
    private fun strokeCount(raw: String): Int = raw.sumOf { STROKE_TABLE[it] ?: 0 }

    /** 按并查集根分组，构组内频次、成员与别名并集；组序按正名字典序，保证结果确定可复现。 */
    private fun buildGroups(entries: List<NormalizedEntry>, union: UnionFind): List<AliasGroup> {
        val byRoot = LinkedHashMap<Int, MutableList<Int>>()
        entries.indices.groupByTo(byRoot) { union.find(it) }

        return byRoot.values.map { memberIndexes ->
            val freq = LinkedHashMap<String, Int>()
            val members = mutableListOf<String>()
            val aliases = mutableListOf<String>()

            memberIndexes.forEach { idx ->
                val entry = entries[idx]
                if (entry.name !in members) members += entry.name
                freq[entry.name] = (freq[entry.name] ?: 0) + entry.occurrences
                entry.aliases.forEach { alias ->
                    freq[alias] = (freq[alias] ?: 0) + 1
                }
            }

            val canonical = pickCanonical(freq)
            freq.keys.filter { it != canonical }.forEach { label ->
                if (label !in aliases) aliases += label
            }
            AliasGroup(
                canonical = canonical,
                aliases = aliases.toList(),
                members = members.toList(),
                frequency = freq.toMap(),
            )
        }.sortedBy { it.canonical }
    }

    /** 正名择定：频次降序 → 笔画少 → 字典序；三级排序全部确定，不依赖哈希序。 */
    private fun pickCanonical(freq: Map<String, Int>): String {
        return freq.keys.sortedWith(
            compareByDescending<String> { freq[it] ?: 0 }
                .thenBy { strokeCount(it) }
                .thenBy { it },
        ).first()
    }

    /** 跨组别名冲突：同一归一标签出现在两个及以上不同组，记冲突并附两组代表条目主名。 */
    private fun detectConflicts(
        entries: List<NormalizedEntry>,
        union: UnionFind,
    ): List<MergeAliasConflict> {
        val labelToRoots = LinkedHashMap<String, MutableSet<Int>>()
        entries.forEachIndexed { idx, entry ->
            val root = union.find(idx)
            (listOf(entry.name) + entry.aliases).forEach { label ->
                labelToRoots.getOrPut(label) { mutableSetOf() } += root
            }
        }

        val conflicts = mutableListOf<MergeAliasConflict>()
        labelToRoots.forEach { (label, roots) ->
            if (roots.size < 2) return@forEach
            // 冲突两组用代表条目主名标注；正名择定可能把两组都择到同一别名，故不拿正名做区分。
            val representatives = roots.map { entries[it].name }.distinct()
            if (representatives.size >= 2) {
                conflicts += MergeAliasConflict(
                    label = label,
                    groupA = representatives[0],
                    groupB = representatives[1],
                    reason = "别名「$label」同时挂在「${representatives[0]}」与「${representatives[1]}」两组，" +
                        "归并规则未判两者同一，留待人工裁决",
                )
            }
        }
        return conflicts.sortedBy { it.label }
    }

    /**
     * 未决标签：两类都留未决痕——① 未被字号表收录且含笔画表未登记字；② 多条目输入里
     * 未与任何条目坐实同一的单成员组（独立分态）。多成员组内标签已由规则坐实，剔除；
     * 单条目输入不存在同组对照，不因本表未覆盖而落降级。
     */
    private fun collectUnresolved(entries: List<NormalizedEntry>, groups: List<AliasGroup>): List<String> {
        val unresolved = mutableListOf<String>()
        // 单成员组标签：这些条目没有被任一归并规则与同批条目坐实同一。
        val singletonLabels = groups.filter { it.members.size == 1 }
            .flatMap { listOf(it.canonical) + it.aliases }
        val hasSibling = entries.size >= 2
        entries.forEach { entry ->
            val labels = listOf(entry.name) + entry.aliases
            labels.forEach { label ->
                val covered = label in STYLE_COURTESY_TABLE || label.all { it in STROKE_TABLE }
                val unmatchedSingleton = hasSibling && label in singletonLabels
                if ((!covered || unmatchedSingleton) && label !in unresolved) unresolved += label
            }
        }
        // 已并入多成员组的标签不算未决：组内同一性已由其余规则坐实。
        val multiMemberLabels = groups.filter { it.members.size >= 2 }
            .flatMap { listOf(it.canonical) + it.aliases }
        return unresolved.filter { it !in multiMemberLabels }
    }

    /** 组内重复登记标签：同一归一标签出现多次，重复件记入 dropped，不进别名并集。 */
    private fun collectDropped(groups: List<AliasGroup>): List<DroppedAlias> {
        val dropped = mutableListOf<DroppedAlias>()
        groups.forEach { group ->
            val seen = mutableSetOf<String>()
            (listOf(group.canonical) + group.aliases).forEach { label ->
                val occurrences = group.frequency[label] ?: 0
                if (occurrences > 1 && seen.add(label)) {
                    dropped += DroppedAlias(
                        label = label,
                        reason = "「$label」在组内重复登记 $occurrences 次，重复件并入别名并集，不单列",
                    )
                }
            }
        }
        return dropped.sortedBy { it.label }
    }

    /** 归一化后的条目快照（内部数据；主名 / 别名均已过 [normalize]）。 */
    private data class NormalizedEntry(
        val name: String,
        val aliases: List<String>,
        val occurrences: Int,
    )

    /** 轻量并查集：路径压缩 + 按根归并，仅服务本件组内归并，不暴露到结果类型。 */
    private class UnionFind(size: Int) {
        private val parent = IntArray(size) { it }

        /** 查根：路径压缩，保证同组节点最终挂到同一根下标。 */
        fun find(x: Int): Int {
            if (parent[x] != x) parent[x] = find(parent[x])
            return parent[x]
        }

        /** 并组：两节点根不同则挂并；同根不重复操作。 */
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }
    }
}

/**
 * 单条名物条目快照（注入只读；调用方构造，本件不扫库表、不联网）。
 *
 * @param name 条目主名（立档锚点）；空白入口显式拒绝。
 * @param aliases 别名清单（繁简 / 异体 / 简称 / 敬称 / 字号）；空白别名整条拒绝。
 * @param occurrences 主名出现次数；正名择定按此频次排序，小于 1 按 1 计。
 */
data class AliasEntry(
    val name: String,
    val aliases: List<String> = emptyList(),
    val occurrences: Int = 1,
)

/**
 * 归并后的一个名物组（不可变纯数据，可解释）。
 *
 * @param canonical 择定正名：频次最多 → 笔画少 → 字典序。
 * @param aliases 合并后别名并集；首见顺序，不含正名。
 * @param members 组内原条目主名清单；首见顺序，供回源到原始条目。
 * @param frequency 组内各标签出现次数；正名择定依据，随结果回传供上层复核。
 */
data class AliasGroup(
    val canonical: String,
    val aliases: List<String>,
    val members: List<String>,
    val frequency: Map<String, Int>,
)

/**
 * 跨组别名冲突记录（不可变纯数据）。
 *
 * @param label 跨组重复出现的别名。
 * @param groupA 其中一组的代表条目主名。
 * @param groupB 另一组的代表条目主名；两组均不被本件强行择一并组。
 * @param reason 冲突依据一句中文，说明两组成员与待裁决口径。
 */
data class MergeAliasConflict(
    val label: String,
    val groupA: String,
    val groupB: String,
    val reason: String,
)

/**
 * 被剔除的重复标签记录（不可变纯数据）。
 *
 * @param label 重复登记的标签。
 * @param reason 剔除依据一句中文；重复件并入别名并集，不单列成组。
 */
data class DroppedAlias(
    val label: String,
    val reason: String,
)

/**
 * 别名归并结论（sealed 四态；每个分支携带组清单或非空理由，禁 null 兜底 / 静默降级 / 空白态）。
 */
sealed interface AliasMergeResult {

    /** 归并成立：[groups] 为确定组清单，[dropped] 为组内重复登记标签留痕。 */
    data class Merged(
        val groups: List<AliasGroup>,
        val dropped: List<DroppedAlias>,
    ) : AliasMergeResult

    /** 歧义不猜：[groups] 保留两组原样，[conflicts] 逐条跨组别名冲突，[reason] 说明须人工裁决。 */
    data class Ambiguous(
        val groups: List<AliasGroup>,
        val conflicts: List<MergeAliasConflict>,
        val reason: String,
    ) : AliasMergeResult

    /** 表覆盖不足：[groups] 为已确定的组，[reason] 列未决标签与缺口口径；未强行归并。 */
    data class Degraded(
        val groups: List<AliasGroup>,
        val reason: String,
    ) : AliasMergeResult

    /** 数据 / 参数不足：条目表空、超上限、正名空白、别名空白；[reason] 非空带定位口径。 */
    data class InsufficientData(val reason: String) : AliasMergeResult
}
