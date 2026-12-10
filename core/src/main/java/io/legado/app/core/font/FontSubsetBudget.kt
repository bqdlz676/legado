package io.legado.app.core.font

import kotlin.math.round

/** 覆盖率小数位比例：双精度落 6 位，避免展示层二次四舍五入产生漂移。 */
private const val COVERAGE_SCALE: Double = 1_000_000.0

/**
 * 字体子集预算（core 纯 JVM 内核，零平台依赖）。
 *
 * 为什么存在：总纲 A8 性能红线要求「字体子集≤200KB」；本件只做字符级集合取舍——
 * 给定字符频次表与每字预估字节，按预算贪心选入子集字符，产出选入集 / 淘汰集 /
 * 覆盖缺口。本件不解析字体文件、不构造平台句柄、不读全局状态、不读时钟；
 * 真正的字形子集化与字体打包归视觉侧装配层，这里只给「该收哪些字」的确定性结论。
 *
 * 选入优先级（高 → 低）：
 *  1. 强制字：ASCII 可打印 95 字 + 六个全角常用标点，不受频次影响；
 *  2. GB2312 一级常用字（[CharTier.LEVEL_1]）；
 *  3. 二级次常用字（[CharTier.LEVEL_2]）；
 *  4. 生僻字（[CharTier.RARE]）；
 *  同级按频次降序，频次平手按输入原序（同输入必得同结论，纯函数可复现）。
 *
 * 贪心口径：按优先级顺序逐字累积字节；单字装不下即淘汰该字并停止后续装入，
 * 剩余字符全部进淘汰集（一阶贪心，不做回溯置换；若日后出现「大高字挤掉小常用字」
 * 的质量诉求，可在本纯函数入口上升级，调用方分型不变）。
 */
object FontSubsetBudget {

    /** 子集体积红线（字节）：口径出自总纲 A8「字体子集≤200KB」。 */
    const val BUDGET_BYTES: Int = 200 * 1024

    /**
     * ASCII 可打印字符（0x20 空格 ~ 0x7E 波浪号，共 95 个）：
     * 西文、数字、半角标点与排版空白是任何正文都绕不开的兜底字符，强制优先。
     */
    val ASCII_PRINTABLE: Set<String> =
        (0x20..0x7E).map { it.toChar().toString() }.toSet()

    /** 六个全角常用标点：中文断句骨架，缺一则正文读感断裂，强制优先。 */
    val COMMON_PUNCTUATION: List<String> = listOf("，", "。", "！", "？", "；", "：")

    /** 强制字全集（ASCII 可打印 ∪ 六个全角标点）；对外只读，防止调用方改写预算口径。 */
    val FORCED_CHARS: Set<String> = ASCII_PRINTABLE + COMMON_PUNCTUATION

    /**
     * 按预算规划子集字符。
     *
     * 为什么收口在本入口：频次表与强制字集只由上层注入，本入口不就地改写；去重、排序与
     * 超预算判定只随本入口推进，同输入规划结论一致。
     *
     * @param entries 字符频次表；空表落 [FontBudgetResult.NoCharacters]。
     * @param budgetBytes 子集体积上限（字节）；≤0 落 [FontBudgetResult.InvalidBudget]。
     * @return 显式分型结果；非法输入不抛异常、不返回 null，原因与明细全部带进分支。
     */
    fun plan(entries: List<CharEntry>, budgetBytes: Int = BUDGET_BYTES): FontBudgetResult {
        if (entries.isEmpty()) return FontBudgetResult.NoCharacters
        if (budgetBytes <= 0) return FontBudgetResult.InvalidBudget(budgetBytes)

        val badSize = entries.mapIndexedNotNull { index, e ->
            if (e.estimatedBytes <= 0) EntryOffender(e.char, index, e.estimatedBytes) else null
        }
        if (badSize.isNotEmpty()) return FontBudgetResult.InvalidCharSize(badSize)

        val badChar = entries.mapIndexedNotNull { index, e ->
            if (e.char.isBlank()) EntryOffender(e.char, index, e.estimatedBytes) else null
        }
        if (badChar.isNotEmpty()) return FontBudgetResult.InvalidChar(badChar)

        val distinct = dedupe(entries)
        val forcedEntries = distinct.entries.filter { it.char in FORCED_CHARS }
        val forcedTotalBytes = forcedEntries.sumOf { it.estimatedBytes }
        if (forcedTotalBytes > budgetBytes) {
            return FontBudgetResult.ForcedOverflow(
                budgetBytes = budgetBytes,
                forcedTotalBytes = forcedTotalBytes,
                details = forcedOverflowDetails(forcedEntries, budgetBytes),
            )
        }

        val ordered = selectionOrder(distinct)
        val selected = mutableListOf<CharEntry>()
        val rejected = mutableListOf<CharEntry>()
        var usedBytes = 0
        var stopped = false
        for (entry in ordered) {
            if (stopped) {
                rejected += entry
                continue
            }
            if (usedBytes + entry.estimatedBytes <= budgetBytes) {
                selected += entry
                usedBytes += entry.estimatedBytes
            } else {
                rejected += entry
                stopped = true
            }
        }

        val rejectedInOriginalOrder = rejected.sortedBy { distinct.firstIndex.getValue(it.char) }
        val coverage = coverageOf(selected.size, distinct.entries.size)
        return FontBudgetResult.Selected(
            selected = selected.toList(),
            rejected = rejectedInOriginalOrder,
            duplicates = distinct.duplicates,
            usedBytes = usedBytes,
            budgetBytes = budgetBytes,
            coverage = coverage,
        )
    }

    /** 去重留痕：同字保留首次出现条目，后续重复项只进痕迹表，不进选入 / 淘汰集。 */
    private fun dedupe(entries: List<CharEntry>): DistinctView {
        val firstIndex = LinkedHashMap<String, Int>()
        val distinct = mutableListOf<CharEntry>()
        val traceMap = LinkedHashMap<String, MutableList<Int>>()
        entries.forEachIndexed { index, e ->
            if (firstIndex.containsKey(e.char)) {
                traceMap.getOrPut(e.char) { mutableListOf() } += index
            } else {
                firstIndex[e.char] = index
                distinct += e
            }
        }
        val duplicates = traceMap.map { (char, repeats) ->
            DuplicateTrace(char = char, firstIndex = firstIndex.getValue(char), duplicateIndices = repeats)
        }
        return DistinctView(distinct, firstIndex, duplicates)
    }

    /** 强制字明细：按强制字规范顺序逐条累计字节，超支点一并列出，不静默丢弃强制字。 */
    private fun forcedOverflowDetails(
        forcedEntries: List<CharEntry>,
        budgetBytes: Int,
    ): List<ForcedOverflowItem> {
        var cumulative = 0
        return forcedEntries
            .sortedBy { forcedRank(it.char) }
            .map {
                cumulative += it.estimatedBytes
                ForcedOverflowItem(
                    char = it.char,
                    estimatedBytes = it.estimatedBytes,
                    cumulativeBytes = cumulative,
                    exceedsBudget = cumulative > budgetBytes,
                )
            }
    }

    /** 排定装入顺序：强制字在前（按规范定义序），其后分级、同级频次降序、平手按原序。 */
    private fun selectionOrder(view: DistinctView): List<CharEntry> {
        val forced = view.entries.filter { it.char in FORCED_CHARS }.sortedBy { forcedRank(it.char) }
        val rest = view.entries
            .filter { it.char !in FORCED_CHARS }
            .sortedWith(
                compareBy(
                    { tierRank(it.tier) },
                    { -it.frequency },
                    { view.firstIndex.getValue(it.char) },
                ),
            )
        return forced + rest
    }

    /** 字级排序权重：一级常用字最靠前，生僻字最靠后。 */
    private fun tierRank(tier: CharTier): Int = when (tier) {
        CharTier.LEVEL_1 -> 0
        CharTier.LEVEL_2 -> 1
        CharTier.RARE -> 2
    }

    /** 强制字规范序：ASCII 按码点升序，六个全角标点接在其后按声明序。 */
    private fun forcedRank(char: String): Int {
        if (char in ASCII_PRINTABLE) return char[0].code
        val punctuationIndex = COMMON_PUNCTUATION.indexOf(char)
        return 0x7F + punctuationIndex.coerceAtLeast(0)
    }

    /** 覆盖率 = 选入字符数 / 去重后输入总数，四舍五入保留 6 位小数。 */
    private fun coverageOf(selectedCount: Int, distinctTotal: Int): Double {
        if (distinctTotal == 0) return 0.0
        val ratio = selectedCount.toDouble() / distinctTotal
        return round(ratio * COVERAGE_SCALE) / COVERAGE_SCALE
    }

    /** 去重后的内部视图：条目保序、首现索引表、重复痕迹表，供排序与覆盖率口径共用。 */
    private class DistinctView(
        val entries: List<CharEntry>,
        val firstIndex: Map<String, Int>,
        val duplicates: List<DuplicateTrace>,
    )
}

/** 字符字级：对应 GB2312 两级常用字与表外生僻字，决定非强制字之间的装入优先级。 */
enum class CharTier {
    /** GB2312 一级常用字：正文骨架字，优先于二级与生僻。 */
    LEVEL_1,

    /** GB2312 二级次常用字：次于一级，优先于生僻。 */
    LEVEL_2,

    /** 生僻字 / 表外字：优先级最低，预算紧张时首先被淘汰。 */
    RARE,
}

/**
 * 单字条目（不可变）：频次与字节预估由调用方按字重给出（常用近似 2 字重 × 字宽），
 * 本件只消费，不反推字宽。
 *
 * @param char 单字符簇（码点级；扩展字符簇由调用方按簇传入）。
 * @param frequency 在正文里的出现频次；同级比较时越大越先装入。
 * @param tier 字级，见 [CharTier]。
 * @param estimatedBytes 该字在子集字体中的预估字节数；≤0 落入参非法分支。
 */
data class CharEntry(
    val char: String,
    val frequency: Long,
    val tier: CharTier,
    val estimatedBytes: Int,
)

/** 入参非法条目定位：带回原下标与非法数值，便于上层定位数据源问题，不做静默兜底。 */
data class EntryOffender(
    val char: String,
    val index: Int,
    val estimatedBytes: Int,
)

/** 重复字痕迹：同字多次出现时记录首现位置与全部重复下标，去重过程可回源审计。 */
data class DuplicateTrace(
    val char: String,
    val firstIndex: Int,
    val duplicateIndices: List<Int>,
)

/** 强制字超预算明细：单字字节与累计字节一并列出，[exceedsBudget] 标出首个超支点。 */
data class ForcedOverflowItem(
    val char: String,
    val estimatedBytes: Int,
    val cumulativeBytes: Int,
    val exceedsBudget: Boolean,
)

/**
 * 子集预算规划结论（sealed 分型）：成功态带选入 / 淘汰 / 覆盖缺口，其余分支各自
 * 携带原因与定位明细；不存在 null、不存在静默降级、不存在空白态。
 */
sealed interface FontBudgetResult {

    /**
     * 规划成功：预算内选出子集字符。
     *
     * @param selected 选入集（有序：强制字规范序在前，其后分级频次降序）。
     * @param rejected 淘汰集（按输入原序排列，与选入集互不重叠、不漏字）。
     * @param duplicates 重复字去重痕迹；重复副本既不在选入集也不在淘汰集。
     * @param usedBytes 选入集实际占用字节合计。
     * @param budgetBytes 本次规划使用的预算上限（字节）。
     * @param coverage 覆盖率 = 选入字符数 / 去重后输入总数，双精度保留 6 位。
     */
    data class Selected(
        val selected: List<CharEntry>,
        val rejected: List<CharEntry>,
        val duplicates: List<DuplicateTrace>,
        val usedBytes: Int,
        val budgetBytes: Int,
        val coverage: Double,
    ) : FontBudgetResult {

        /** 覆盖缺口 = 1 - 覆盖率，同样落 6 位；未覆盖的具体字符见 [rejected]。 */
        val coverageGap: Double get() = round((1.0 - coverage) * COVERAGE_SCALE) / COVERAGE_SCALE
    }

    /** 频次表为空：没有可规划的字符，不产出空选入集假装成功。 */
    object NoCharacters : FontBudgetResult

    /** 预算非法：上限 ≤0，无法做字节取舍，交调用方修正预算口径。 */
    data class InvalidBudget(val budgetBytes: Int) : FontBudgetResult

    /** 入参非法：存在预估字节 ≤0 的单字；[offenders] 逐条带回定位与数值。 */
    data class InvalidCharSize(val offenders: List<EntryOffender>) : FontBudgetResult

    /** 入参非法：存在空白 / 空串字符；[offenders] 逐条带回定位，不把空白当字符子集。 */
    data class InvalidChar(val offenders: List<EntryOffender>) : FontBudgetResult

    /**
     * 强制字已超预算：强制字合计字节超过上限，无法在不丢强制字的前提下成集；
     * [details] 列出规范序逐条累计明细，交上层放宽预算或改子集策略，不静默丢强制字。
     */
    data class ForcedOverflow(
        val budgetBytes: Int,
        val forcedTotalBytes: Int,
        val details: List<ForcedOverflowItem>,
    ) : FontBudgetResult
}
