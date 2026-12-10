package io.legado.app.core.index

import io.legado.app.core.index.IndexSynonymState.MAX_ALIASES_PER_ENTRY
import io.legado.app.core.index.IndexSynonymState.RejectReason
import io.legado.app.core.index.IndexSynonymState.SynonymCandidate
import io.legado.app.core.index.IndexSynonymState.SynonymEvent
import io.legado.app.core.index.IndexSynonymState.SynonymResult

/**
 * 索引同义词聚合纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一个 [SynonymCandidate]，词条键空白闸、自并闸、重复别名闸、别名上限闸与
 * 字典序稳定排序都是封闭规则判定；本件不做分词、不读时钟、不读写存储、不起线程，不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。持久化与渲染归后置接线层。
 *
 * 〔闸门顺序，固定不变〕
 * 1. 键闸：词条键归一后为空 → [SynonymResult.Rejected]（[RejectReason.EMPTY_KEY]）留痕。
 * 2. 空白别名闸：别名归一后为空的不入表，发 [SynonymEvent.AliasBlank] 留痕，不计别名数。
 * 3. 自并闸：别名归一后与归一首选写法相同 → 整条拒绝（[RejectReason.ALIAS_EQUALS_PREFERRED]）。
 * 4. 重复闸：别名之间归一后相同 → 整条拒绝（[RejectReason.DUPLICATE_ALIAS]），重复原文列出。
 * 5. 上限闸：有效别名条数超 [MAX_ALIASES_PER_ENTRY] → 整条拒绝（[RejectReason.OVER_LIMIT]）。
 * 6. 排序：有效别名按归一字典序升序，归一相同再按原文升序；同键保首现序（稳定），不依赖 hash 序。
 *
 * 〔纯函数约束〕不就地改动入参表与入参候选；同输入两次调用结论逐字段一致（幂等）；
 * 不抛运行时异常，非法输入一律落封闭 [SynonymResult] 分支。
 *
 * 〔归一私有规则，W22 重复风险登记〕本件归一只服务于「别名 / 键 / 首选写法是否相等」的比较键，
 * 口径为首尾裁空白 + 连续空白压一 + ASCII 简单小写；与 `core/lang/TextNormalizer` 的正文清洗
 * （引号统一、破折号省略号、空行收敛等）分域，与同包 WB39 `IndexAliasMerger.normalize` 的
 * 全半角归一口径也不同；三处归一未来在索引页汇合时须由接线层核对比较键是否对齐。
 */
object IndexSynonymAggregator {

    /** 连续空白压缩口径：词面内部空白压成一个，首尾裁掉。 */
    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * 便捷入口：按词条键、首选写法与别名清单直接聚合。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出快照不可变，由接线层决定如何落表。
     */
    fun aggregate(entryKey: String, preferred: String, aliases: List<String>): SynonymResult =
        aggregate(SynonymCandidate(entryKey = entryKey, preferred = preferred, aliases = aliases))

    /**
     * 聚合一个候选：经键闸、空白别名闸、自并闸、重复闸、上限闸后，返回封闭三态之一。
     *
     * 纯函数：不读时钟、不抛异常、不就地改候选与别名表；同输入两次调用逐字段一致。
     */
    fun aggregate(candidate: SynonymCandidate): SynonymResult {
        val events = mutableListOf<SynonymEvent>()
        val rawAliases = candidate.aliases.toList()

        // 闸一：词条键空白。
        val key = normalize(candidate.entryKey)
        if (key.isEmpty()) {
            events += SynonymEvent.KeyBlank(candidate.entryKey)
            return SynonymResult.Rejected(
                reason = RejectReason.EMPTY_KEY,
                message = "词条键归一后为空（空串 / 纯空白），无法聚合同义词",
                rawKey = candidate.entryKey,
                preferred = candidate.preferred,
                duplicates = emptyList(),
                excessAliases = emptyList(),
                events = events.toList(),
            )
        }

        val preferredNormalized = normalize(candidate.preferred)
        val displayPreferred = candidate.preferred.trim()
            .ifEmpty { candidate.entryKey.trim().ifEmpty { key } }

        // 闸二：空白别名剔除并留痕，不计入别名数。
        val validAliases = mutableListOf<String>()
        for (raw in rawAliases) {
            if (normalize(raw).isEmpty()) {
                events += SynonymEvent.AliasBlank(raw)
            } else {
                validAliases += raw
            }
        }

        // 闸三：自并——别名归一后与首选写法归一相同。
        val selfHits = validAliases.filter { normalize(it) == preferredNormalized }
        if (selfHits.isNotEmpty()) {
            selfHits.forEach { events += SynonymEvent.AliasEqualsPreferred(it, displayPreferred) }
            return SynonymResult.Rejected(
                reason = RejectReason.ALIAS_EQUALS_PREFERRED,
                message = "别名「${selfHits.first()}」与首选写法归一相同（自并），整条拒绝",
                rawKey = candidate.entryKey,
                preferred = displayPreferred,
                duplicates = emptyList(),
                excessAliases = emptyList(),
                events = events.toList(),
            )
        }

        // 闸四：重复别名——归一后相同；同组重复原文逐条列出，禁静默去重丢弃。
        val byNormalized = LinkedHashMap<String, MutableList<String>>()
        validAliases.forEach { raw ->
            byNormalized.getOrPut(normalize(raw)) { mutableListOf() } += raw
        }
        val repeatedGroups = byNormalized.filter { it.value.size > 1 }
        if (repeatedGroups.isNotEmpty()) {
            val duplicates = repeatedGroups.flatMap { it.value }
            repeatedGroups.forEach { (normalized, raws) ->
                raws.forEach { events += SynonymEvent.AliasDuplicate(it, normalized) }
            }
            return SynonymResult.Rejected(
                reason = RejectReason.DUPLICATE_ALIAS,
                message = "别名归一后重复（${duplicates.size} 条），重复原文已列出，整条拒绝",
                rawKey = candidate.entryKey,
                preferred = displayPreferred,
                duplicates = duplicates,
                excessAliases = emptyList(),
                events = events.toList(),
            )
        }

        // 闸五：别名数超上限；超限别名列出，不静默截断。
        if (validAliases.size > MAX_ALIASES_PER_ENTRY) {
            val excess = validAliases.drop(MAX_ALIASES_PER_ENTRY)
            events += SynonymEvent.OverLimit(validAliases.size, MAX_ALIASES_PER_ENTRY)
            return SynonymResult.Rejected(
                reason = RejectReason.OVER_LIMIT,
                message = "别名 ${validAliases.size} 条超上限 ${MAX_ALIASES_PER_ENTRY} 条，整条拒绝",
                rawKey = candidate.entryKey,
                preferred = displayPreferred,
                duplicates = emptyList(),
                excessAliases = excess,
                events = events.toList(),
            )
        }

        // 闸六：字典序稳定排序；归一相同再按原文升序，比较器不引入额外乱序。
        val sorted = validAliases.sortedWith(compareBy({ normalize(it) }, { it }))
        if (sorted.isEmpty()) {
            events += SynonymEvent.SingleForm(key)
            return SynonymResult.SingleForm(
                entryKey = key,
                preferred = displayPreferred,
                events = events.toList(),
            )
        }

        events += SynonymEvent.Aggregated(key, sorted.size)
        return SynonymResult.Aggregated(
            entryKey = key,
            preferred = displayPreferred,
            aliases = sorted,
            aliasCount = sorted.size,
            events = events.toList(),
        )
    }

    /**
     * 词面归一：连续空白压成一个并首尾裁掉，ASCII 字母按 Unicode 简单小写折叠，其余字符保留原样；
     * 归一结果是词条键、首选写法与别名的比较键。
     *
     * 确定性：不走区域性大小写规则、不做全半角转换；同串两次归一逐字符一致。
     */
    fun normalize(raw: String): String {
        val folded = buildString {
            raw.forEach { c ->
                when {
                    c.isWhitespace() -> append(' ')
                    else -> append(c.lowercaseChar())
                }
            }
        }
        return WHITESPACE_RUN.replace(folded.trim(), " ")
    }
}
