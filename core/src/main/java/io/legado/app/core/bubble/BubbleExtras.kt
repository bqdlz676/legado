package io.legado.app.core.bubble

/**
 * FU-103 气泡字段补全纯 JVM 内核：从出场序列补三类气泡字段——同场人物、常见词前缀、
 * 首末次出场定位。本件只做聚合与排序，不读档案库 / 词典文件、不起线程、不接平台 API。
 *
 * 〔输入约定〕`occurrences` 为当前语境下的混合出场序列；序列首条写法即目标人物，
 * 其余写法为同书在场人物。`partnersOf` 由上层注入候选同场名单（名册 / 别名组归并结果），
 * `lexiconMaxMatch` 由上层注入词表最长匹配函数；本件不持有词表与名册状态。
 *
 * 〔三类口径〕
 * - 同场人物：候选名单里与目标共享至少一章者；按共现章数降序，章数相同按写法字典序
 *   收口，取 [topN]；无同场返回空表，不塞占位字符串。
 * - 常见词前缀：目标名字交给 `lexiconMaxMatch` 切出的最长词；无命中或名单字返回空表。
 * - 首末次出场：目标出场序列里最小 / 最大的 (章序号, 行号)；单次出场时首末同处。
 *
 * 〔边界口径〕空序列返回首末 null、两类清单空表；topN ≤ 0 同场清单截断为空；
 * 禁 null 兜底冒充数据、禁静默降级。
 */

/**
 * 一处出场定位（不可变纯数据）。
 *
 * @param chapterIndex 章节序号；0 起或 1 起由上层约定，本件不换算。
 * @param lineIndex 行号；同上。
 */
data class Appearance(
    val chapterIndex: Int,
    val lineIndex: Int,
)

/**
 * 气泡字段补全结论（不可变纯数据）。
 *
 * @param sameScenePartners 同场人物写法清单；无同场为空表。
 * @param commonPrefixes 词表切出的最长前缀词清单；无命中为空表。
 * @param first 首次出场定位；空序列为 null。
 * @param last 末次出场定位；单次出场与 [first] 同处。
 */
data class BubbleExtras(
    val sameScenePartners: List<String>,
    val commonPrefixes: List<String>,
    val first: Appearance?,
    val last: Appearance?,
)

/**
 * 补全入口。
 *
 * @param occurrences 混合出场序列：写法 + 出场定位；首条写法为目标人物。
 * @param partnersOf 候选同场名单注入函数；入参为目标写法，返回候选写法清单。
 * @param lexiconMaxMatch 词表最长匹配注入函数；入参为名字，命中返最长前缀词，未命中返 null。
 * @param topN 同场人物返回条数上限；≤0 按空清单收口。
 */
fun computeBubbleExtras(
    occurrences: List<Pair<String, Appearance>>,
    partnersOf: (String) -> List<String>,
    lexiconMaxMatch: (String) -> String?,
    topN: Int = 5,
): BubbleExtras {
    if (occurrences.isEmpty()) {
        return BubbleExtras(
            sameScenePartners = emptyList(),
            commonPrefixes = emptyList(),
            first = null,
            last = null,
        )
    }

    val targetName = occurrences.first().first
    val targetAppearances = occurrences.filter { it.first == targetName }.map { it.second }
    val targetChapters = targetAppearances.map { it.chapterIndex }.toSet()

    val partners = sameScenePartners(occurrences, targetName, targetChapters, partnersOf, topN)
    val prefixes = commonPrefixes(targetName, lexiconMaxMatch)
    val first = targetAppearances.minWith(APPEARANCE_ORDER)
    val last = targetAppearances.maxWith(APPEARANCE_ORDER)

    return BubbleExtras(
        sameScenePartners = partners,
        commonPrefixes = prefixes,
        first = first,
        last = last,
    )
}

// ---- 内部实现 ----

/** 同场候选：共享章数 >0 者；排序共现章数降序 → 写法字典序；topN 截断。 */
private fun sameScenePartners(
    occurrences: List<Pair<String, Appearance>>,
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
        if (shared == 0) null else PartnerEntry(name, shared)
    }

    return entries.sortedWith(
        compareByDescending<PartnerEntry> { it.sharedChapters }
            .thenBy { it.name },
    ).take(topN).map { it.name }
}

/** 前缀：名单字不切；匹配函数返 null 或空白即空表；命中收进单元素清单，保持返回类型一致。 */
private fun commonPrefixes(
    name: String,
    lexiconMaxMatch: (String) -> String?,
): List<String> {
    if (name.length <= 1) return emptyList()
    val matched = lexiconMaxMatch(name) ?: return emptyList()
    if (matched.isBlank()) return emptyList()
    return listOf(matched)
}

/** 出场定位排序键：先章序号、再行号；同章同行保留输入次序。 */
private val APPEARANCE_ORDER: Comparator<Appearance> =
    compareBy({ it.chapterIndex }, { it.lineIndex })

/** 候选同场条目内部记录；仅用于排序，不外露。 */
private data class PartnerEntry(
    val name: String,
    val sharedChapters: Int,
)
