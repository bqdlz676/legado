package io.legado.app.core.font

import java.lang.Character

/**
 * 字体「缺字回退链与不可覆盖兜底裁决」纯 JVM 内核（A 段纯新增，零平台依赖，不加载真实字体文件）。
 *
 * 为什么存在：正文遇生僻字 / 异体字 / emoji / 扩展区字，当前字体画不出来时，本件按候选字体链逐级
 * 相邻下探，裁决「每个码位落在哪套字体、回退第几级、是否不可覆盖、建议替代成什么字」，并把整段
 * 需切换字体的相邻同字体区间合并回传。本件只出裁决结果，不出文件路径 / 平台句柄，不读字体文件、
 * 网络、时钟，不做真实字形度量。
 *
 * 〔与既有件分工〕`core/port/FontResolvePolicy.kt` 装配链序与冲突告警，不管单字覆盖判定；
 * `core/compute/FontFallbackChain.kt` 做单字符字重 / 变体最近距离匹配（覆盖表为 `Set<Char>`），
 * 本件按整段文本、以码位区间表判定，不做字重 / 变体距离轴；`core/font/TypefacePairing.kt` 管
 * 三档族名 / 字重 / 字号配对，具体缺字裁决归本件。
 *
 * 〔回退链表（逐级相邻下探，命中即停，禁止主字体直跳兜底）〕主字体（链首下标 0）→ 回退1（下标 1）
 * → 回退2（下标 2）→ … → 系统兜底（链尾标识）→ 不可覆盖（显式列清单，不静默变方框）。替代字
 * 只作兜底建议，不占用链上级次。
 *
 * 〔规格锚点〕unicode-range 分片、正文常用 2500 字首屏子集 ≤200KB：`docs/落文-规格切片/切片-14-字体系统.md:7`；
 * CJK subset 分片加载：`docs/落文-规格切片/切片-03-设计token与四层框架.md:230`；冷僻字兜底 / 字量
 * 4~5 万：`docs/落文-规格切片/切片-03-设计token与四层框架.md:203`。缺字回退级数与不可覆盖裁决口径
 * 规格未单列，属本件兜底取值（见常量表与边界口径）。
 *
 * 〔边界口径〕sealed 五态互斥，禁 `null` 兜底、禁抛异常、禁静默降级：空文本 / 空链 / 标识空白 /
 * 覆盖表全缺落 [FallbackResolution.InsufficientData]；孤立代理半符落 [FallbackResolution.NotAcceptable]；
 * 其余按不可覆盖占比落 Normal / PartiallyNonOverridable / AllNonOverridable。
 */
object FontFallbackResolver {

    // ---- 常量集中区：改口径只改这里，并回读上方 KDoc 依据 ----

    /** 系统兜底标识：与 `core/port/FontResolvePolicy.kt:21` 的链尾系统兜底口径对齐；视觉侧映射到系统字体族。 */
    const val SYSTEM_FALLBACK_ID: String = "system-serif"

    /** 方框缺字标记（U+25A1）：不可覆盖字符上层须显式出框；本件只回传标记，不把缺字画成空白。 */
    val MISSING_MARK: Char = '□'

    /** 字体链长度上限（含本值）；与 `core/compute/FontFallbackChain.kt:40` 同一口径，超出显式拒绝不截断。 */
    const val MAX_CHAIN_LENGTH: Int = 16

    /** Unicode 合法码位下界（含本值）。 */
    private const val MIN_CODEPOINT: Int = 0

    /** Unicode 合法码位上界（含本值，U+10FFFF）；越界区间不参与覆盖判定。 */
    private const val MAX_CODEPOINT: Int = 0x10FFFF

    /**
     * 主入口：裁决一段文本在候选字体链上的逐码位落字结果。
     *
     * 为什么收口在本入口：覆盖表与候选链只由上层注入，本入口不就地改写；校验与逐级下探
     * 只随本入口推进，同输入重复裁决结论一致。
     *
     * @param text 待排版文本（可含中日韩、扩展区生僻字、emoji、标点、拉丁字母、数学符号、组合附加符号、CRLF）。
     * @param chain 按优先级降序的候选字体链；每个字体带码位覆盖区间表，由上层注入。
     * @param allowSystemFallback 是否允许系统兜底；关闭时链上未覆盖字符必须显式列入不可覆盖清单。
     * @param allowSubstitution 是否允许以替代字显示；关闭时替代表只留建议、不落替代标记。
     * @param substitutions 替代字表（原码位 → 替代码位）；由上层归一 / 检索层注入，本件不造表、不递归套表。
     * @return 五态封闭结论；不返回 `null`。
     */
    fun resolve(
        text: String,
        chain: List<FontCandidate>,
        allowSystemFallback: Boolean = true,
        allowSubstitution: Boolean = true,
        substitutions: Map<Int, Int> = emptyMap(),
    ): FallbackResolution {
        if (text.isEmpty()) return FallbackResolution.InsufficientData("文本为空：无码位可裁决；须上层回传有效文本")

        val illegal = validateChain(chain)
        if (illegal != null) return FallbackResolution.InsufficientData(illegal)

        val parsed = parseCodepoints(text)
        if (parsed.malformed) {
            return FallbackResolution.NotAcceptable("文本含孤立代理半符（畸形 UTF-16）：码位无法整体判定；须上层先做编码修复再解析")
        }

        val outcomes = judgeAll(parsed.codepoints, chain, allowSystemFallback, allowSubstitution, substitutions)
        val runs = mergeRuns(outcomes)
        val nonOverridable = outcomes.filter { it.nonOverridable }
        val conclusion = when {
            outcomes.all { it.nonOverridable } -> FallbackConclusion.AllNonOverridable
            nonOverridable.isNotEmpty() -> FallbackConclusion.PartiallyNonOverridable
            else -> FallbackConclusion.Normal
        }
        return pack(conclusion, outcomes, runs, nonOverridable)
    }

    // ---- 内部实现 ----

    // 链合法性校验：返回非空原因串即非法；校验顺序固定：空链 → 超长 → 标识 → 覆盖表。
    private fun validateChain(chain: List<FontCandidate>): String? {
        if (chain.isEmpty()) return "字体链为空：无可承接字体；须上层先经 FontResolvePolicy 装配非空链"
        if (chain.size > MAX_CHAIN_LENGTH) return "字体链长度 ${chain.size} 超上限 $MAX_CHAIN_LENGTH；须上层收敛回退候选"
        chain.forEachIndexed { index, face ->
            if (face.fontId.isBlank()) return "链第 ${index + 1} 条字体标识为空白；须上层回传有效字体标识"
        }
        // 仅当所有字体的区间表都为空才算覆盖表缺失；倒置区间属无效条目，归一阶段剔除，
        // 不应在准入阶段把整链判成数据不足。
        val allEmptyIntervals = chain.all { face -> face.intervals.isEmpty() }
        if (allEmptyIntervals) return "覆盖表缺失：链上 ${chain.size} 个字体覆盖区间全空；须上层注入真实覆盖表"
        return null
    }

    // 文本拆成码位序列；孤立高 / 低代理半符记畸形，不拆半个代理对冒充完整码位。
    private fun parseCodepoints(text: String): ParsedText {
        val codepoints = mutableListOf<Int>()
        var malformed = false
        var i = 0
        while (i < text.length) {
            val unit = text[i]
            when {
                unit.isHighSurrogate() -> {
                    if (i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                        codepoints += Character.toCodePoint(unit, text[i + 1]); i += 2
                    } else { malformed = true; i += 1 }
                }
                unit.isLowSurrogate() -> { malformed = true; i += 1 }
                else -> { codepoints += unit.code; i += 1 }
            }
        }
        return ParsedText(codepoints, malformed)
    }

    // 区间归一：剔除倒置 / 越界区间，按起点排序，重叠或相邻区间并成一段，减少逐码位遍历。
    private fun normalize(intervals: List<CoverageInterval>): List<CoverageInterval> {
        val valid = intervals
            .filter { it.start <= it.end && it.start >= MIN_CODEPOINT && it.end <= MAX_CODEPOINT }
            .sortedBy { it.start }
        val merged = mutableListOf<CoverageInterval>()
        for (iv in valid) {
            val last = merged.lastOrNull()
            if (last != null && iv.start <= last.end + 1) {
                merged[merged.lastIndex] = last.copy(end = maxOf(last.end, iv.end))
            } else merged += iv
        }
        return merged
    }

    // 码位是否落在某段归一区间内；区间已按起点排序，起点超过码位即可提前退出。
    private fun covers(intervals: List<CoverageInterval>, codepoint: Int): Boolean {
        for (iv in intervals) {
            if (codepoint < iv.start) return false
            if (codepoint <= iv.end) return true
        }
        return false
    }

    // 逐码位裁决；组合附加符号跟随前一基字的落字结果。
    private fun judgeAll(
        codepoints: List<Int>, chain: List<FontCandidate>,
        allowSystemFallback: Boolean, allowSubstitution: Boolean, substitutions: Map<Int, Int>,
    ): List<CodepointOutcome> {
        val normalized = chain.map { it.fontId to normalize(it.intervals) }
        val outcomes = mutableListOf<CodepointOutcome>()
        codepoints.forEach { codepoint ->
            outcomes += judgeOne(codepoint, normalized, outcomes.lastOrNull(), allowSystemFallback, allowSubstitution, substitutions)
        }
        return outcomes
    }

    // 单码位裁决：链上逐级相邻下探，首个覆盖者命中即停；未覆盖再走替代 / 系统兜底 / 不可覆盖。
    private fun judgeOne(
        codepoint: Int, chain: List<Pair<String, List<CoverageInterval>>>, previous: CodepointOutcome?,
        allowSystemFallback: Boolean, allowSubstitution: Boolean, substitutions: Map<Int, Int>,
    ): CodepointOutcome {
        // 组合附加符号跟随前一基字；基字不可覆盖时附加符号同判不可覆盖。
        if (isCombiningMark(codepoint) && previous != null) {
            return previous.copy(codepoint = codepoint, label = labelOf(codepoint), attachedToPrevious = true)
        }

        val winner = chain.indexOfFirst { (_, intervals) -> covers(intervals, codepoint) }
        if (winner >= 0) {
            return CodepointOutcome(
                codepoint = codepoint, label = labelOf(codepoint), fontId = chain[winner].first,
                level = levelOf(winner), nonOverridable = false,
                substitution = substitutions[codepoint]?.let { labelOf(it) }, substituted = false,
            )
        }

        val replacement = substitutions[codepoint]
        val suggestion = replacement?.let { labelOf(it) }

        // 替代路径：只套一层替代表，防 A→B→A 成环；替代字在原链上重新按区间判定，不递归。
        if (allowSubstitution && replacement != null) {
            val subWinner = chain.indexOfFirst { (_, intervals) -> covers(intervals, replacement) }
            if (subWinner >= 0) {
                return CodepointOutcome(
                    codepoint = codepoint, label = labelOf(codepoint), fontId = chain[subWinner].first,
                    level = levelOf(subWinner), nonOverridable = false,
                    substitution = suggestion, substituted = true,
                )
            }
        }

        if (allowSystemFallback) {
            return CodepointOutcome(
                codepoint = codepoint, label = labelOf(codepoint), fontId = SYSTEM_FALLBACK_ID,
                level = FallbackLevel.SystemFallback, nonOverridable = false,
                substitution = suggestion, substituted = false,
            )
        }

        return CodepointOutcome(
            codepoint = codepoint, label = labelOf(codepoint), fontId = null,
            level = FallbackLevel.Unresolved, nonOverridable = true,
            substitution = suggestion, substituted = false,
        )
    }

    // 合并相邻同字体同层级区间；不可覆盖（fontId 为空）相邻段并为一段。
    private fun mergeRuns(outcomes: List<CodepointOutcome>): List<FontRun> {
        val runs = mutableListOf<FontRun>()
        outcomes.forEachIndexed { index, outcome ->
            val last = runs.lastOrNull()
            if (last != null && last.fontId == outcome.fontId && last.level == outcome.level) {
                runs[runs.lastIndex] = last.copy(endIndex = index, count = last.count + 1)
            } else {
                runs += FontRun(index, index, outcome.fontId, outcome.level, 1)
            }
        }
        return runs
    }

    // 链下标 → 命中层级：链首主字体，其余按链序记回退名次；替代 / 兜底另列。
    private fun levelOf(chainIndex: Int): FallbackLevel =
        if (chainIndex == 0) FallbackLevel.Primary else FallbackLevel.Fallback(rank = chainIndex)

    // 组合附加符号判定：松音 / 围合 / 间距组合标记三类跟随基字。
    private fun isCombiningMark(codepoint: Int): Boolean {
        val type = Character.getType(codepoint)
        return type == Character.NON_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    // 码位 → 展示标签：BMP 出单字符，astral 出完整代理对字符串；标签只作诊断回显。
    private fun labelOf(codepoint: Int): String = String(Character.toChars(codepoint))

    // 成功态载荷打包：三态共用逐码位结果 / 合并区间 / 不可覆盖计数与清单。
    private fun pack(
        conclusion: FallbackConclusion, outcomes: List<CodepointOutcome>,
        runs: List<FontRun>, nonOverridable: List<CodepointOutcome>,
    ): FallbackResolution {
        val payload = ResolutionPayload(
            outcomes = outcomes, runs = runs,
            nonOverridableCount = nonOverridable.size, nonOverridable = nonOverridable,
        )
        return when (conclusion) {
            FallbackConclusion.Normal -> FallbackResolution.Normal(payload)
            FallbackConclusion.PartiallyNonOverridable -> FallbackResolution.PartiallyNonOverridable(payload)
            FallbackConclusion.AllNonOverridable -> FallbackResolution.AllNonOverridable(payload)
        }
    }

    // 内部结论档位；不对外暴露，对外由 [FallbackResolution] 五态承载。
    private enum class FallbackConclusion { Normal, PartiallyNonOverridable, AllNonOverridable }

    // 解析中间载体：码位序列 + 畸形标记；畸形时不产出逐码位结果。
    private data class ParsedText(val codepoints: List<Int>, val malformed: Boolean)
}

/**
 * 覆盖码位区间（闭区间，含两端点）；`start > end` 视为倒置无效，归一阶段剔除，不参与覆盖判定。
 *
 * @param start 区间起始码位（含本值）。@param end 区间结束码位（含本值）。
 */
data class CoverageInterval(val start: Int, val end: Int)

/**
 * 链上一个候选字体（不可变纯数据）。
 *
 * @param fontId 字体标识；空白属键字段缺失，入口校验拦截。
 * @param intervals 覆盖码位区间表；空表 / 全倒置区间视同无覆盖，由上层从真实字体采集后注入。
 */
data class FontCandidate(val fontId: String, val intervals: List<CoverageInterval>)

/**
 * 单个码位落字结果（不可变纯数据）。
 *
 * @param codepoint Unicode 码位；代理对整体判定，单条对应一个完整码位。
 * @param label 码位展示标签（单字符或完整代理对字符串），供诊断回显。
 * @param fontId 承接字体标识；不可覆盖时为 `null`，由 [nonOverridable] 标明。
 * @param level 命中层级（主字体 / 回退N / 系统兜底 / 不可覆盖）。
 * @param nonOverridable 是否不可覆盖：链上未覆盖、系统兜底关闭、替代亦不可用。
 * @param substitution 替代字建议（标签）；未给出建议为 `null`。
 * @param substituted 是否实际落替代字；仅允许替代且替代字被某字体承接时为真。
 * @param attachedToPrevious 是否为跟随前一基字的组合附加符号。
 */
data class CodepointOutcome(
    val codepoint: Int,
    val label: String,
    val fontId: String?,
    val level: FallbackLevel,
    val nonOverridable: Boolean,
    val substitution: String?,
    val substituted: Boolean,
    val attachedToPrevious: Boolean = false,
)

/**
 * 合并后的连续同字体区间（码位序号闭区间，序号以拆出的码位序列计）。
 *
 * @param startIndex 起始码位序号（含）。@param endIndex 结束码位序号（含）。
 * @param fontId 区间字体标识；不可覆盖段为 `null`。@param level 区间命中层级。
 * @param count 区间内码位个数；恒等于 `endIndex - startIndex + 1`。
 */
data class FontRun(
    val startIndex: Int,
    val endIndex: Int,
    val fontId: String?,
    val level: FallbackLevel,
    val count: Int,
)

/**
 * 命中层级：主字体 / 回退名次 / 系统兜底 / 不可覆盖。层级只表达承接者在链上或兜底处置中的位置，
 * 不表达字重或变体是否精确（字重 / 变体距离轴归 `core/compute/FontFallbackChain.kt`）。
 */
sealed class FallbackLevel {

    /** 链首（下标 0）：主字体。 */
    data object Primary : FallbackLevel()

    /** 链上第 [rank] 个回退（rank ≥ 1，1 即回退1，依此类推）。 */
    data class Fallback(val rank: Int) : FallbackLevel()

    /** 系统兜底：链上无人覆盖，经允许后落链尾系统兜底标识。 */
    data object SystemFallback : FallbackLevel()

    /** 不可覆盖：链上无人覆盖、系统兜底关闭、替代亦不可用；须显式列入清单。 */
    data object Unresolved : FallbackLevel()

    /** 层级中文标签：主字体 / 回退N / 系统兜底 / 不可覆盖，供诊断与展示直接取用。 */
    val label: String
        get() = when (this) {
            Primary -> "主字体"
            is Fallback -> "回退$rank"
            SystemFallback -> "系统兜底"
            Unresolved -> "不可覆盖"
        }
}

/**
 * 成功态共用载荷：逐码位结果、合并区间、不可覆盖计数与清单。
 *
 * @param outcomes 逐码位落字结果，次序与文本码位序列一致。
 * @param runs 相邻同字体同层级合并后的区间列表。
 * @param nonOverridableCount 不可覆盖码位个数；恒等于 [nonOverridable] 长度。
 * @param nonOverridable 不可覆盖码位清单；空表表示全部可承接。
 */
data class ResolutionPayload(
    val outcomes: List<CodepointOutcome>,
    val runs: List<FontRun>,
    val nonOverridableCount: Int,
    val nonOverridable: List<CodepointOutcome>,
)

/**
 * 字体回退裁决封闭结果（sealed 五态互斥，禁 `null`）。
 *
 * 真实字体加载、覆盖表采集、字形度量与排版不在本件，归装配层与度量件。
 */
sealed class FallbackResolution {

    /** 正常：无不可覆盖码位（含经系统兜底 / 替代承接的情形，均不记不可覆盖）。 */
    data class Normal(val payload: ResolutionPayload) : FallbackResolution()

    /** 部分不可覆盖：既有可承接码位，也有不可覆盖码位。 */
    data class PartiallyNonOverridable(val payload: ResolutionPayload) : FallbackResolution()

    /** 全部不可覆盖：每个码位都不可覆盖；上层须逐字提示或缺字处置。 */
    data class AllNonOverridable(val payload: ResolutionPayload) : FallbackResolution()

    /** 数据 / 参数不足：空文本、空链、链超长、标识空白、覆盖表全缺；上层须先补数据再裁决，不得猜默认字体兜底。 */
    data class InsufficientData(val reason: String) : FallbackResolution()

    /** 不可受理：输入畸形（孤立代理半符），码位无法整体判定；须上层先做编码修复，本件不拆半个代理对。 */
    data class NotAcceptable(val reason: String) : FallbackResolution()
}
