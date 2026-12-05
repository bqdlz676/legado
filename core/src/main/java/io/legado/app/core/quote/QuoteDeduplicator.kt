package io.legado.app.core.quote

import io.legado.app.core.quote.DedupRejectReason.BLANK_BOOK_ID
import io.legado.app.core.quote.DedupRejectReason.BLANK_TEXT
import io.legado.app.core.quote.DedupRejectReason.NEGATIVE_CHAPTER_INDEX

/**
 * 重复摘录去重与合并纯函数内核（零平台依赖）。
 *
 * 为什么归 core：同一书章内反复划词产生的重复摘录、长句包住短句的包含摘录，其判等与
 * 归并是给定记录后的纯规则判定；本件不读网络、不读写存储、不起线程、不读系统时钟
 * （时间戳只从入参 [QuoteExcerptRecord.timestamp] 来），不持有任何界面类型。落批注、
 * 导出、卡片回显一律归后置接线层，本件只出封闭结论 [DedupState]。
 *
 * 〔处理顺序，固定不变〕
 * 1. 校验：文本空白 → 书 id 空白 → 章下标负值，首个失败即返回 [DedupState.Rejected]；
 *    顺序固定保证同输入两次调用走同一分支、结果确定。
 * 2. 分组：按 `(bookId, chapterIndex)` 归组；跨书、跨章永不合并。
 * 3. 完全相同去重：组内归一文本逐字相等判重，保留最新时间戳；并列按 id 字典序兜底。
 * 4. 包含关系合并：同组内短串被长串归一文本包含时合并入长串，累计来源次数与来源 id；
 *    短串短于 [MIN_COMPARABLE_LENGTH] 不参与包含判定；链式包含逐层并入最长串。
 * 5. 稳定排序：按章下标、归一文本、书 id、id 升序输出；不依赖哈希遍历序。
 *
 * 〔守恒与幂等〕保留条数 + 移除条数 == 合法输入条数；同输入两次调用逐字段一致；
 * 合并只累计来源信息，不丢任何来源 id。
 */
object QuoteDeduplicator {

    /**
     * 去重合并入口：校验 → 分组 → 完全相同去重 → 包含合并 → 稳定排序输出。
     *
     * @param excerpts 待处理摘录序列；空序列落 [DedupState.NoDuplicates] 空表
     * @return 封闭状态：已去重 / 无需去重 / 拒绝
     */
    fun deduplicate(excerpts: List<QuoteExcerptRecord>): DedupState {
        excerpts.forEach { record ->
            val normalized = normalizeText(record.text)
            if (normalized.isEmpty()) {
                return DedupState.Rejected(
                    reasonCode = BLANK_TEXT,
                    reason = "摘录文本为空白或全空白；须上层补有效摘录后再去重",
                    rejectedId = record.id,
                )
            }
            if (record.bookId.isBlank()) {
                return DedupState.Rejected(
                    reasonCode = BLANK_BOOK_ID,
                    reason = "书 id 为空白；摘录身份缺失，无法回源到具体书",
                    rejectedId = record.id,
                )
            }
            if (record.chapterIndex < 0) {
                return DedupState.Rejected(
                    reasonCode = NEGATIVE_CHAPTER_INDEX,
                    reason = "章下标为负值（${record.chapterIndex}）；章节定位非法，不按 0 兜底",
                    rejectedId = record.id,
                )
            }
        }

        if (excerpts.isEmpty()) {
            return DedupState.NoDuplicates(emptyList())
        }

        val groups = LinkedHashMap<Pair<String, Int>, MutableList<QuoteExcerptRecord>>()
        excerpts.forEach { record ->
            groups.getOrPut(record.bookId to record.chapterIndex) { mutableListOf() }.add(record)
        }

        val retained = mutableListOf<DedupedExcerpt>()
        var removedCount = 0

        groups.values.forEach { group ->
            val afterExact = dedupExact(group)
            val afterContainment = mergeContainment(afterExact)
            removedCount += group.size - afterContainment.size
            retained.addAll(afterContainment)
        }

        val sorted = retained.sortedWith(STABLE_COMPARATOR)
        return if (removedCount == 0) {
            DedupState.NoDuplicates(sorted)
        } else {
            DedupState.Deduplicated(
                retained = sorted,
                retainedCount = sorted.size,
                removedCount = removedCount,
            )
        }
    }

    /**
     * 按 [DedupEvent.Submit] 推进；事件口径与 [deduplicate] 一致。
     */
    fun submit(event: DedupEvent.Submit): DedupState = deduplicate(event.excerpts)

    /**
     * 完全相同去重：组内归一文本逐字相等判重，保留最新时间戳；时间戳并列按 id
     * 字典序小者保留。归一键分组用 [LinkedHashMap] 保输入先后，不依赖哈希遍历序。
     */
    private fun dedupExact(group: List<QuoteExcerptRecord>): List<DedupedExcerpt> {
        val byNormalized = LinkedHashMap<String, MutableList<QuoteExcerptRecord>>()
        group.forEach { record ->
            byNormalized.getOrPut(normalizeText(record.text)) { mutableListOf() }.add(record)
        }
        return byNormalized.values.map { bucket ->
            // 时间戳降序取最新；并列按 id 字典序升序取小者。排序后取首条，避免降序比较器被 maxWith 反向解读。
            val kept = bucket.sortedWith(
                compareByDescending<QuoteExcerptRecord> { it.timestamp }.thenBy { it.id },
            ).first()
            DedupedExcerpt(
                record = kept,
                sourceCount = bucket.size,
                sourceIds = bucket.map { it.id },
            )
        }
    }

    /**
     * 包含关系合并：短串被长串归一文本包含时并入长串，累计来源次数与来源 id。
     * 短串短于 [MIN_COMPARABLE_LENGTH] 不做包含判定；候选长串按归一长度降序、
     * 文本升序确定处理优先级，链式包含逐层并入最长串；并列取文本字典序小者。
     */
    private fun mergeContainment(items: List<DedupedExcerpt>): List<DedupedExcerpt> {
        val registry = LinkedHashMap<String, DedupedExcerpt>()
        items.forEach { entry -> registry[normalizeText(entry.record.text)] = entry }

        val absorbed = mutableSetOf<String>()
        val orderedKeys = registry.keys.sortedWith(
            compareByDescending<String> { it.length }.thenBy { it },
        )

        orderedKeys.forEach { shortKey ->
            if (shortKey in absorbed) return@forEach
            if (shortKey.length < MIN_COMPARABLE_LENGTH) return@forEach

            val container = registry.keys
                .filter { candidate ->
                    candidate != shortKey &&
                        candidate !in absorbed &&
                        candidate.length >= MIN_COMPARABLE_LENGTH &&
                        phraseContains(candidate, shortKey)
                }
                .sortedWith(
                    compareByDescending<String> { it.length }.thenBy { it },
                ).firstOrNull()
                ?: return@forEach

            val short = registry.getValue(shortKey)
            val long = registry.getValue(container)
            val merged = long.copy(
                sourceCount = long.sourceCount + short.sourceCount,
                sourceIds = long.sourceIds + short.sourceIds,
            )
            registry[container] = merged
            absorbed.add(shortKey)
        }

        return registry.values
            .filterNot { normalizeText(it.record.text) in absorbed }
            .toList()
    }

    /**
     * 子串包含的数字边界守卫：短串在长串内命中时，匹配段两侧若仍续接数字，则视为编号前缀
     * 撞车（如「重复摘录1」是「重复摘录10」的数字前缀），不判包含；两侧为中文 / 标点 /
     * 串首尾时按朴素子串判定。防编号后缀把不同摘录误并进长串，中文短语包含口径不变。
     */
    private fun phraseContains(longText: String, shortText: String): Boolean {
        var from = 0
        while (true) {
            val at = longText.indexOf(shortText, from)
            if (at < 0) return false
            val before = at - 1
            val after = at + shortText.length
            val leftOk = before < 0 || !longText[before].isDigit()
            val rightOk = after >= longText.length || !longText[after].isDigit()
            if (leftOk && rightOk) return true
            from = at + 1
        }
    }

    /**
     * 摘录文本归一：连续空白折叠为单个半角空格、去首尾空白；纯函数，同输入逐字一致。
     * 不归一大小写、不做繁简 / 全半角折叠。
     */
    private fun normalizeText(raw: String): String {
        val builder = StringBuilder(raw.length)
        var pendingWhitespace = false
        raw.forEach { ch ->
            if (ch in DEDUP_WHITESPACE_CHARS) {
                pendingWhitespace = true
            } else {
                if (pendingWhitespace && builder.isNotEmpty()) builder.append(' ')
                pendingWhitespace = false
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    /** 稳定排序比较器：章下标 → 归一文本 → 书 id → id 升序；并列全部落确定兜底键。 */
    private val STABLE_COMPARATOR = compareBy<DedupedExcerpt>(
        { it.record.chapterIndex },
        { normalizeText(it.record.text) },
        { it.record.bookId },
        { it.record.id },
    )
}
