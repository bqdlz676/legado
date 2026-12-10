package io.legado.app.core.dict

/**
 * 多来源词典候选聚合纯函数内核：把一批来自不同词典的同名候选按词名归一合并、
 * 按来源优先级取胜者、跨词典同释义去重，收成 [DictCandidateState] 五态结论。
 *
 * 为什么存在：同一段文字常被多个词典同时命中——同一词条在甲词典是常用义、乙词典是
 * 古籍义，两条候选若原样堆给上层，展示层既要自己判同名、又要自己排优先级。本件把
 * 这条聚合规则收成无状态纯函数：同输入两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态，可并发调用。
 *
 * 〔合并口径〕
 * 1. 词名归一：去首尾空白 → 全角数字 / 字母 / 全角空格转半角 → 内部连续空白压一 →
 *    大小写折叠；归一后相同即视为同名（全角半角、大小写差异不另立词条）。
 * 2. 同名分组：按归一分组键聚合，组内保留优先级最高者（数字小者）；同优先级保首现。
 * 3. 被压留痕：同名被压候选逐条进事件，被压条数计入 `suppressedCount`，不丢计数。
 * 4. 释义去重：同一分组内跨词典释义文本完全相同的只留首现，其余进释义去重事件。
 * 5. 上限截断：合并后存活候选超 [DictCandidateLimits.MAX_CANDIDATES] 按首现次序截断，
 *    落 [DictCandidateState.Capped]；被截候选逐条留痕。
 * 6. 非法拒绝：空名 / 超长名 / 负释义条数整批落 [DictCandidateState.Rejected]，
 *    不猜意图、不降级成默认候选。
 *
 * 〔稳定性〕分组与输出次序一律按输入首现次序（`LinkedHashMap` + 稳定比较），
 * 禁依赖 hash 序；打乱输入次序，胜者与存活集合一致。
 *
 * 〔分工边界〕本件只做候选聚合；不查词典、不解析原文、不做义项档位排序（那是
 * [DictSenseRanker]）、不接查词链路与历史栈（ui/dict 侧）。
 */
object DictCandidateMerger {

    /**
     * 聚合入口：把原始候选序列转为 sealed 结论。
     *
     * @param input 上游各词典回包的原始候选；空列表落 [DictCandidateState.Empty]
     * @return 五态之一：[DictCandidateState.Merged] / [DictCandidateState.AllDuplicates] /
     *         [DictCandidateState.Capped] / [DictCandidateState.Rejected] /
     *         [DictCandidateState.Empty]
     */
    fun merge(input: List<DictCandidate>): DictCandidateState {
        if (input.isEmpty()) {
            return DictCandidateState.Empty(reason = "输入候选集为空，无词条可合并")
        }

        // 先验闸：任一条非法即整批拒绝，逐条记 offense，不先合并再挑错。
        val offenses = input.mapNotNull { validate(it) }
        if (offenses.isNotEmpty()) {
            return DictCandidateState.Rejected(
                reason = "存在 ${offenses.size} 条非法候选（空名 / 超长名 / 负释义条数），整批拒绝",
                offenses = offenses,
            )
        }

        val events = mutableListOf<DictCandidateEvent>()
        events += DictCandidateEvent.Submitted(input.size)

        // 分组：归一键 → 候选序列；LinkedHashMap 保首现次序，禁依赖 hash 序。
        val groups = LinkedHashMap<String, MutableList<DictCandidate>>()
        for (candidate in input) {
            val key = normalizeKey(candidate.name)
            groups.getOrPut(key) { mutableListOf() } += candidate
        }

        val merged = mutableListOf<MergedCandidate>()
        var suppressedCandidates = 0
        val duplicateKeys = mutableListOf<String>()

        for ((key, group) in groups) {
            if (group.size > 1) duplicateKeys += key

            // 组内选优：优先级数字小者胜；同优先级按首现次序（稳定），不引随机序。
            val indexed = group.withIndex().toList()
            val winnerEntry = indexed
                .sortedWith(compareBy({ it.value.priority }, { it.index }))
                .first()
            val winner = winnerEntry.value
            val losers = indexed.filter { it.index != winnerEntry.index }.map { it.value }
            suppressedCandidates += losers.size

            // 释义跨词典去重：文本完全相同只留首现；胜者释义在前，败者按首现次序补入。
            val senses = mutableListOf<String>()
            val seenSense = HashSet<String>()
            fun addSenses(candidate: DictCandidate) {
                for (sense in candidate.senses) {
                    if (!seenSense.add(sense)) {
                        events += DictCandidateEvent.SenseSuppressed(key, candidate.sourceId, sense)
                    } else {
                        senses += sense
                    }
                }
            }
            addSenses(winner)
            for (loser in losers) addSenses(loser)

            val suppressedSources = mutableListOf<String>()
            for (loser in losers) {
                suppressedSources += loser.sourceId
                events += DictCandidateEvent.SameNameSuppressed(
                    key = key,
                    keptSource = winner.sourceId,
                    suppressedSource = loser.sourceId,
                )
            }

            merged += MergedCandidate(
                name = winner.name.trim(),
                normalizedKey = key,
                sourceId = winner.sourceId,
                priority = winner.priority,
                senseCount = senses.size,
                senses = senses.toList(),
                suppressedSources = suppressedSources.toList(),
            )
        }

        // 全重复判定：非空输入且每个分组键都出现 ≥2 次（没有单现键）。
        val allDuplicates = merged.isNotEmpty() && merged.all { candidate ->
            groups[candidate.normalizedKey]!!.size > 1
        }

        // 上限截断：按首现次序保留前 N 条，被截逐条进事件，不静默丢。
        if (merged.size > DictCandidateLimits.MAX_CANDIDATES) {
            val kept = merged.take(DictCandidateLimits.MAX_CANDIDATES)
            val dropped = merged.drop(DictCandidateLimits.MAX_CANDIDATES)
            for (droppedCandidate in dropped) {
                events += DictCandidateEvent.CandidateTruncated(
                    key = droppedCandidate.normalizedKey,
                    sourceId = droppedCandidate.sourceId,
                )
            }
            return DictCandidateState.Capped(
                candidates = kept,
                totalCount = merged.size,
                cappedCount = dropped.size,
                events = events.toList(),
            )
        }

        return if (allDuplicates) {
            DictCandidateState.AllDuplicates(
                duplicateKeys = duplicateKeys.toList(),
                candidates = merged.toList(),
                suppressedCount = suppressedCandidates,
                events = events.toList(),
            )
        } else {
            DictCandidateState.Merged(
                candidates = merged.toList(),
                candidateCount = merged.size,
                suppressedCount = suppressedCandidates,
                events = events.toList(),
            )
        }
    }

    /**
     * 候选先验：空名 / 超长名 / 负释义条数判非法；合法返回 `null`。
     * 超长按归一后长度判，避免全角字符蒙混过闸。
     */
    private fun validate(candidate: DictCandidate): RejectionOffense? {
        val trimmed = candidate.name.trim()
        if (trimmed.isEmpty()) {
            return RejectionOffense(
                sourceId = candidate.sourceId,
                rawName = candidate.name,
                reason = "空名：词条名归一后为空白",
            )
        }
        val key = normalizeKey(candidate.name)
        if (key.length > DictCandidateLimits.MAX_NAME_LENGTH) {
            return RejectionOffense(
                sourceId = candidate.sourceId,
                rawName = candidate.name,
                reason = "超长名：归一后 ${key.length} 字符，超上限 ${DictCandidateLimits.MAX_NAME_LENGTH}",
            )
        }
        if (candidate.senseCount < 0) {
            return RejectionOffense(
                sourceId = candidate.sourceId,
                rawName = candidate.name,
                reason = "非法释义条数：${candidate.senseCount} 为负",
            )
        }
        return null
    }

    /**
     * 词名归一：全角数字 / 字母 / 全角空格转半角 → 去首尾空白 → 内部连续空白压一 →
     * 大小写折叠。归一结果即分组键；不改写字义、不做繁简 / 异体裁决（那是检索层职责）。
     */
    private fun normalizeKey(raw: String): String {
        val half = buildString(raw.length) {
            raw.forEach { ch -> append(halfWidth(ch) ?: ch) }
        }
        return half.trim().replace(Regex("\\s+"), " ").lowercase()
    }

    /** 全角字符 → 半角：全角空格 U+3000 → 半角空格；全角 ASCII 区减固定偏移；其余原样。 */
    private fun halfWidth(ch: Char): Char? {
        val code = ch.toInt()
        return when (code) {
            0x3000 -> ' '
            in 0xFF10..0xFF19, in 0xFF21..0xFF3A, in 0xFF41..0xFF5A -> Char(code - 0xFEE0)
            else -> null
        }
    }
}
