package io.legado.app.core.index

import io.legado.app.core.index.IndexDedupState.COLUMN_KEY_UNKNOWN
import io.legado.app.core.index.IndexDedupState.MAX_ALIASES
import io.legado.app.core.index.IndexDedupState.STROKE_BUCKET_1_MAX
import io.legado.app.core.index.IndexDedupState.STROKE_BUCKET_2_MAX
import io.legado.app.core.index.IndexDedupState.STROKE_BUCKET_3_MAX

/**
 * 名物索引去重与分栏裁决纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一条候选 [IndexDedupState.IndexTerm] 与既有登记表后，「接纳新正条 /
 * 并入既有同族 / 同名异源并列 / 拒绝」以及「落哪一档分栏键」都是封闭规则判定；本件不做
 * 分词、不算笔画、不读时钟、不读全局状态、不持有视图状态，也不引用平台包与视觉层包
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。登记表的持久化与索引页渲染
 * 归接线层与展示层，本件只出裁决结论与条目快照。
 *
 * 〔裁决顺序，固定不变〕
 * 1. 空词条闸：归一正条为空 → [IndexDedupState.RejectReason.EMPTY_TERM] 拒绝；
 * 2. 别名上限闸：归一前非空别名数超 [MAX_ALIASES] → [IndexDedupState.RejectReason.TOO_MANY_ALIASES]
 *    拒绝，不截断别名表；
 * 3. 正条全等：归一正条命中既有键——来源重合并入，来源不重合两键 [IndexDedupState.DedupVerdict.Conflict]
 *    并列，不替选；
 * 4. 别名互指：候选正条 / 任一候选别名与既有正条或既有别名同族 → 并入既有键；
 * 5. 均不命中 → 接纳新正条，分栏键按首字笔顺档落档。
 *
 * 〔纯函数约束〕不就地改动入参表与入参条目；同输入两次调用结论逐字段一致；不抛运行时
 * 异常，非法输入一律落封闭 [IndexDedupState.DedupVerdict.Rejected] 分支。
 */
object IndexDeduper {

    /** 全角 ASCII 起点 U+FF01；与 `core.index.BodyIndexPlanner` 全半角口径同向。 */
    private const val FULLWIDTH_FIRST: Int = 0xFF01

    /** 全角 ASCII 终点 U+FF5E（不含全角空格 U+3000）。 */
    private const val FULLWIDTH_LAST: Int = 0xFF5E

    /** 全角 → 半角偏移量：U+FF01 − U+0021。 */
    private const val FULLWIDTH_OFFSET: Int = 0xFEE0

    /** 全角空格码位 U+3000；归一半角空格后再按连续空白压缩。 */
    private const val FULLWIDTH_SPACE: Int = 0x3000

    /** 连续空白压缩口径：词面内部空格压成一个，首尾裁掉。 */
    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * 逐条裁决：候选 [term] 对照既有 [registry]（键为归一正条），返回封闭四态之一。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；并入结果只以快照形式挂在裁决结论上，
     * 由接线层决定是否覆盖登记表同键条目。
     */
    fun adjudicate(
        term: IndexDedupState.IndexTerm,
        registry: Map<String, IndexDedupState.RegistryEntry>,
    ): IndexDedupState.DedupVerdict {
        val normHead = normalizeHead(term.head)

        // 闸一：空词条——空串、纯空白、归一后无字符一律拒绝，不进登记表。
        if (normHead.isEmpty()) {
            return IndexDedupState.DedupVerdict.Rejected(
                reason = IndexDedupState.RejectReason.EMPTY_TERM,
                message = "正条归一后为空，拒绝入表",
                rawHead = term.head,
                rawAliases = term.aliases,
            )
        }

        val rawAliasTexts = term.aliases.map { it.trim() }.filter { it.isNotEmpty() }

        // 闸二：别名上限——整条拒绝，不静默截断；原因码与原文别名表一并留痕。
        if (rawAliasTexts.size > MAX_ALIASES) {
            return IndexDedupState.DedupVerdict.Rejected(
                reason = IndexDedupState.RejectReason.TOO_MANY_ALIASES,
                message = "别名 ${rawAliasTexts.size} 条，超上限 $MAX_ALIASES，整条拒绝",
                rawHead = term.head,
                rawAliases = term.aliases,
            )
        }

        val normAliases = rawAliasTexts
            .map { normalizeHead(it) }
            .filter { it.isNotEmpty() }
            .distinct()
            .toSet()
        val normSource = normalizeSource(term.source)

        // 闸三：正条全等——同源并入，异源并列不替选。
        registry[normHead]?.let { existing ->
            return if (existing.sources.contains(normSource)) {
                IndexDedupState.DedupVerdict.MergedInto(
                    existingKey = existing.key,
                    merged = mergeEntry(existing, normHead, term.head.trim(), normAliases, normSource, term.weight),
                )
            } else {
                IndexDedupState.DedupVerdict.Conflict(
                    firstKey = existing.key,
                    secondKey = normHead,
                    head = term.head,
                )
            }
        }

        // 闸四：别名互指——正条挂既有别名，或别名挂既有正条 / 既有别名，均视为同族并入。
        val family = registry.values.firstOrNull { entry ->
            normHead in entry.aliases || normAliases.any { it == entry.key || it in entry.aliases }
        }
        if (family != null) {
            return IndexDedupState.DedupVerdict.MergedInto(
                existingKey = family.key,
                merged = mergeEntry(family, normHead, term.head.trim(), normAliases, normSource, term.weight),
            )
        }

        // 闸五：接纳新正条；分栏键按首字笔顺档落档，缺笔画落显式缺档键。
        val entry = IndexDedupState.RegistryEntry(
            key = normHead,
            head = term.head.trim(),
            aliases = normAliases,
            sources = setOf(normSource),
            weight = term.weight,
            columnKey = columnKey(term.strokeCount),
        )
        return IndexDedupState.DedupVerdict.Accepted(entry)
    }

    /**
     * 分栏键：按首字笔画数落笔顺档（栏一 1–4 / 栏二 5–8 / 栏三 9–12 / 栏四 13+）；
     * 笔画缺失或非正整数落 [COLUMN_KEY_UNKNOWN]，不猜默认栏、不返回 `null`。
     *
     * 档位阈值为兜底口径（规格切片无分栏条文），理由集中记在
     * [IndexDedupState.STROKE_BUCKET_1_MAX] KDoc；调档只改状态件常量与本件分档表。
     */
    fun columnKey(strokeCount: Int?): String {
        val count = strokeCount ?: return COLUMN_KEY_UNKNOWN
        if (count <= 0) return COLUMN_KEY_UNKNOWN
        val bucket = when {
            count <= STROKE_BUCKET_1_MAX -> 1
            count <= STROKE_BUCKET_2_MAX -> 2
            count <= STROKE_BUCKET_3_MAX -> 3
            else -> 4
        }
        return "栏$bucket"
    }

    /**
     * 词条归一：全角 ASCII / 全角空格归半角，ASCII 字母按 Unicode 简单小写折叠，
     * 连续空白压成一个并首尾裁掉；CJK 字符保留原样。归一结果是正条与别名的比较键。
     *
     * 确定性：不走区域性大小写规则；同串两次归一逐字符一致。
     */
    fun normalizeHead(raw: String): String {
        val folded = buildString {
            raw.forEach { c ->
                val code = c.code
                when {
                    code == FULLWIDTH_SPACE -> append(' ')
                    code in FULLWIDTH_FIRST..FULLWIDTH_LAST ->
                        append((code - FULLWIDTH_OFFSET).toChar().lowercaseChar())
                    c.isWhitespace() -> append(' ')
                    else -> append(c.lowercaseChar())
                }
            }
        }
        return WHITESPACE_RUN.replace(folded.trim(), " ")
    }

    /**
     * 来源标签归一：全角归半角、裁首尾与压连续空白；来源是分类标签，不做大小写折叠，
     * 避免把不同标签误并。
     */
    private fun normalizeSource(raw: String): String {
        val folded = buildString {
            raw.forEach { c ->
                val code = c.code
                when {
                    code == FULLWIDTH_SPACE -> append(' ')
                    code in FULLWIDTH_FIRST..FULLWIDTH_LAST -> append((code - FULLWIDTH_OFFSET).toChar())
                    c.isWhitespace() -> append(' ')
                    else -> append(c)
                }
            }
        }
        return WHITESPACE_RUN.replace(folded.trim(), " ")
    }

    /**
     * 并入既有同族：别名取并集、来源取并集、权重累加；展示名与分栏键沿用首登既有条目，
     * 同族不换栏、不覆盖首登名。
     */
    private fun mergeEntry(
        existing: IndexDedupState.RegistryEntry,
        incomingHeadKey: String,
        incomingHead: String,
        incomingAliases: Set<String>,
        incomingSource: String,
        incomingWeight: Int,
    ): IndexDedupState.RegistryEntry {
        // 候选正条名同时并入同族别名表；与既有主名相同的情形属同主名合并，不挂自别名。
        val headAsAlias = if (incomingHeadKey != existing.key) setOf(incomingHeadKey) else emptySet()
        return existing.copy(
            aliases = existing.aliases + incomingAliases + headAsAlias,
            sources = existing.sources + incomingSource,
            weight = existing.weight + incomingWeight,
            head = existing.head.ifEmpty { incomingHead },
        )
    }
}
