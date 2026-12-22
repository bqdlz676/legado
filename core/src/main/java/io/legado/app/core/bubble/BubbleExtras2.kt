package io.legado.app.core.bubble

/**
 * FU-103 气泡字段补全纯 JVM 内核（对照组 2 号件）：从出场序列补三类气泡字段——
 * 同场人物、常见词前缀、首末次出场定位。本件只做聚合与排序，不读档案库、不读词典
 * 文件、不起线程、不接平台 API。
 *
 * 〔对照组说明〕同域既有 [BubbleContextEnricher] 吃一章正文与命中词，算字符距离与
 * 正文二三字组合；本件吃跨章出场序列，算同章共现章数、词表前缀切分与首末章行定位。
 * 两件输入面与口径不同，并存对照，互不替代、互不改写。
 *
 * 〔输入约定〕`occurrences` 为当前语境下的混合出场序列；序列首条写法即目标人物，
 * 其余写法为同书在场人物。`partnersOf` 由上层注入候选同场名单（名册 / 别名组归并结果），
 * `lexiconMaxMatch` 由上层注入词表最长匹配函数；本件不持有词表与名册状态。
 *
 * 〔三类口径〕
 * - 同场人物：候选名单里与目标共享至少一章者；按共现章数降序，章数相同按总出场条数
 *   降序，再按写法字典序收口，取 [topN]；无同场返回空表，不塞占位字符串。
 * - 常见词前缀：目标名字交给 `lexiconMaxMatch` 切出的最长词；无命中或名单字返回空表。
 * - 首末次出场：序列里最小 / 最大的 (章序号, 行号)；单次出场时首末同处。
 *
 * 〔边界口径〕空序列返回首末 null、两类清单空表；topN ≤ 0 同场清单截断为空。
 * 禁 null 兜底冒充数据、禁静默降级。
 */

/** 同场人物默认返回条数：气泡同场栏一屏可并列的经验上限。 */
const val DEFAULT_TOP_N2: Int = 5

/**
 * 补全入口（2 号对照组）。
 *
 * @param occurrences 混合出场序列：写法 + 出场定位；首条写法为目标人物。
 * @param partnersOf 候选同场名单注入函数；入参为目标写法，返回候选写法清单。
 * @param lexiconMaxMatch 词表最长匹配注入函数；入参为名字，命中返最长前缀词，未命中返 null。
 * @param topN 同场人物返回条数上限；≤0 按空清单收口。
 */
fun computeBubbleExtras2(
    occurrences: List<Pair<String, Appearance2>>,
    partnersOf: (String) -> List<String>,
    lexiconMaxMatch: (String) -> String?,
    topN: Int = DEFAULT_TOP_N2,
): BubbleExtras2 {
    if (occurrences.isEmpty()) {
        return BubbleExtras2(
            sameScenePartners = emptyList(),
            commonPrefixes = emptyList(),
            first = null,
            last = null,
        )
    }

    val targetName = occurrences.first().first
    val targetAppearances = occurrences.filter { it.first == targetName }
    val targetChapters = targetAppearances.map { it.second.chapterIndex }.toSet()

    val partners = sameScenePartners2(occurrences, targetName, targetChapters, partnersOf, topN)
    val prefixes = commonPrefixes2(targetName, lexiconMaxMatch)
    // targetAppearances 非空（由 occurrences.first 过滤而来），minWith/maxWith 返回非空，去安全调用。
    val first = targetAppearances.minWith(APPEARANCE_ORDER2).second
    val last = targetAppearances.maxWith(APPEARANCE_ORDER2).second

    return BubbleExtras2(
        sameScenePartners = partners,
        commonPrefixes = prefixes,
        first = first,
        last = last,
    )
}

// ---- 内部实现 ----

/** 同场候选：共享章数 >0 者；排序共现章数降序 → 总条数降序 → 写法字典序；topN 截断。 */
private fun sameScenePartners2(
    occurrences: List<Pair<String, Appearance2>>,
    targetName: String,
    targetChapters: Set<Int>,
    partnersOf: (String) -> List<String>,
    topN: Int,
): List<String> {
    if (topN <= 0) return emptyList()
    val byName = occurrences.groupBy { it.first }
    val candidates = partnersOf(targetName)
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != targetName }
        .distinct()

    val entries = candidates.mapNotNull { name ->
        val records = byName[name] ?: return@mapNotNull null
        val shared = records.map { it.second.chapterIndex }.toSet()
            .intersect(targetChapters).size
        if (shared == 0) null else PartnerEntry2(name, shared, records.size)
    }

    return entries.sortedWith(
        compareByDescending<PartnerEntry2> { it.sharedChapters }
            .thenByDescending { it.totalAppearances }
            .thenBy { it.name },
    ).take(topN).map { it.name }
}

/** 前缀：名单字不切；匹配函数返 null 即空表；命中收进单元素清单，保持返回类型一致。 */
private fun commonPrefixes2(
    name: String,
    lexiconMaxMatch: (String) -> String?,
): List<String> {
    if (name.length <= 1) return emptyList()
    val matched = lexiconMaxMatch(name) ?: return emptyList()
    if (matched.isBlank()) return emptyList()
    return listOf(matched)
}

/** 出场定位排序键：先章序号、再行号；同章同行保留输入次序。 */
private val APPEARANCE_ORDER2: Comparator<Pair<String, Appearance2>> =
    compareBy({ it.second.chapterIndex }, { it.second.lineIndex })

/** 候选同场条目内部记录；仅用于排序，不外露。 */
private data class PartnerEntry2(
    val name: String,
    val sharedChapters: Int,
    val totalAppearances: Int,
)

/**
 * 一处出场定位（不可变纯数据；与 FU-122 出场持久化结构同源的 2 号对照形）。
 *
 * @param chapterIndex 章节序号；0 起或 1 起由上层约定，本件不换算。
 * @param lineIndex 行号；同上。
 */
data class Appearance2(
    val chapterIndex: Int,
    val lineIndex: Int,
)

/**
 * 气泡字段补全结论（不可变纯数据，2 号对照形）。
 *
 * @param sameScenePartners 同场人物写法清单；无同场为空表。
 * @param commonPrefixes 词表切出的最长前缀词清单；无命中为空表。
 * @param first 首次出场定位；空序列为 null。
 * @param last 末次出场定位；单次出场与 [first] 同处。
 */
data class BubbleExtras2(
    val sameScenePartners: List<String>,
    val commonPrefixes: List<String>,
    val first: Appearance2?,
    val last: Appearance2?,
)
