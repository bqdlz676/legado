package io.legado.app.core.searchexpand.queryplan

/**
 * 查询规划纯 JVM 内核：把查询原文切分为词元，剔除内置小样本停用词；
 * 剔除后无存活词时回落全通过，不把查询裁成空串。
 *
 * 〔规划口径〕
 * 1. 空白折叠：`null` 按空串，半角 / 全角空白连续段压成单个空格、首尾裁掉；
 *    折叠后为空的请求落空态并留痕；
 * 2. 切分：连续 CJK 汉字为一个词元，连续拉丁字母 / 数字为一个词元；标点与空白只作分隔，不占词元；
 * 3. 停用词剔除：命中内置小样本表的词元标 `stopword` 不保留；拉丁词比较前小写折叠，原形回传；
 * 4. 回落全通过：剔除后存活词元为空时，全部片段放行标 `passAll`，停用词计数仍按回落前口径留痕；
 * 5. 词元次序：按切分位置升序，稳定确定性，不依赖哈希遍历次序。
 *
 * 〔边界〕空白原文、仅标点符号、全停用词均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持可变状态，可并发调用。
 */
object QueryPlanner {

    /**
     * 停用词小样本表（CJK）：内置常量，不读外部词表文件；样本只覆盖演示与单测口径。
     * 都是高频虚词，保留进检索会稀释命中相关性，故默认剔除。
     */
    private val CJK_STOPWORDS: Set<String> = setOf(
        "的", "了", "吗", "呢", "啊", "是", "在", "也", "都",
    )

    /** 停用词小样本表（拉丁，小写）：比较时对词元做小写折叠，故表内一律小写书写。 */
    private val LATIN_STOPWORDS: Set<String> = setOf(
        "the", "a", "an", "of", "to", "and",
    )

    /** 切分规则：连续汉字一段，连续拉丁字母 / 数字一段；其余字符（标点 / 空白）跳过。 */
    private val TOKEN_REGEX: Regex = Regex("[\\u4e00-\\u9fff]+|[A-Za-z0-9]+")

    /**
     * 规划入口：查询请求 → sealed 结论。
     *
     * @param query 查询请求；空白折叠与停用词剔除在本件内完成
     * @return [PlanOutcome.Planned] / [PlanOutcome.PassAll] / [PlanOutcome.Empty]
     */
    fun plan(query: PlanQuery): PlanOutcome {
        val folded = foldBlank(query.rawText)
        if (folded.isEmpty()) {
            // 空白查询直接落空态：记录原始下标与原文，不把全表当候选。
            return PlanOutcome.Empty(
                reason = "查询原文折叠后为空白，无可切分内容",
                droppedBlanks = listOf(DroppedSlot(query.originalIndex, query.rawText)),
            )
        }

        val matches = TOKEN_REGEX.findAll(folded).toList()
        if (matches.isEmpty()) {
            // 仅标点 / 符号：切不出有效词元，落空态并回源原文，避免上层把标点当检索词。
            return PlanOutcome.Empty(
                reason = "切分后无有效词元（仅标点或符号）",
                droppedBlanks = listOf(DroppedSlot(query.originalIndex, query.rawText)),
            )
        }

        // 停用词标记：拉丁词小写后查表，原形回传；位置下标即切分次序，确定性排序键。
        val tokens = matches.mapIndexed { index, match ->
            val text = match.value
            val stopword = isStopword(text)
            PlannedToken(
                originalIndex = query.originalIndex,
                text = text,
                position = index,
                kept = !stopword,
                reason = if (stopword) "stopword" else "keep",
            )
        }
        val stopwordCount = tokens.count { !it.kept }
        val alive = tokens.filter { it.kept }

        if (alive.isNotEmpty()) {
            return PlanOutcome.Planned(
                tokens = tokens,
                trace = Trace(
                    droppedBlanks = emptyList(),
                    stopwordCount = stopwordCount,
                    tokenCount = tokens.size,
                    fallbackPassAll = false,
                ),
            )
        }

        // 回落全通过：存活词为空时停用词一并放行；reason 改标 passAll，停用词计数保留回落前口径。
        val passed = tokens.map { it.copy(kept = true, reason = "passAll") }
        return PlanOutcome.PassAll(
            tokens = passed,
            trace = Trace(
                droppedBlanks = emptyList(),
                stopwordCount = stopwordCount,
                tokenCount = passed.size,
                fallbackPassAll = true,
            ),
        )
    }

    /** 停用词判定：CJK 全等查表；拉丁词小写折叠后查表，原形不被改写。 */
    private fun isStopword(text: String): Boolean =
        CJK_STOPWORDS.contains(text) || LATIN_STOPWORDS.contains(text.lowercase())

    /** 词面空白折叠：`null` 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。 */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }
}
