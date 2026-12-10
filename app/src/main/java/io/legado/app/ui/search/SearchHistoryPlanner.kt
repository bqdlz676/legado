package io.legado.app.ui.search

/**
 * WB279 · 搜索历史「单条记录」纯函数规划器（ui/search 层纯 JVM）。
 *
 * 为什么存在：搜索框要在下拉面板回显一份可再点的历史清单。一条新关键词进来时，需要裁决
 * 「收不收、重复要不要前移、超上限淘汰谁」；把这份裁决从 ViewModel / 面板抽成无状态纯函数：
 * 同一 `(history, keyword, limit)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变
 * 状态、不做持久化，可在单测里逐分支推演。
 *
 * 〔输入输出口径〕
 * - 输入：当前历史词面表 [history]（约定最近在前）+ 新关键词 [keyword] + 容量上限 [limit]；
 * - 输出：[SearchHistoryState]——新列表与淘汰项随态回报；拒绝态回读拒绝前快照；
 * - 本件只做历史列表的数值规划，不碰检索执行、召回匹配、结果高亮与面板展现（W22 分域）。
 *
 * 〔裁决顺序，按序执行，命中即落态〕
 * 1. 上限 ≤ 0：[SearchHistoryRejectReason.ILLEGAL_LIMIT]，先于词面校验，既有快照原样回读；
 * 2. 归一后为空（空白 / 仅空格 / 全角空格）：[SearchHistoryRejectReason.BLANK_KEYWORD]；
 * 3. 原始串超长：[SearchHistoryRejectReason.KEYWORD_OVERFLOW]，不静默截断；
 * 4. 归一后过短（单字词）：[SearchHistoryRejectReason.KEYWORD_TOO_SHORT]；
 * 5. 归一后与既有词条相等：旧位移除、新词置顶，条目数不变，落 [SearchHistoryState.Recorded]；
 * 6. 新词条置顶；条目数超上限时从尾位（最旧）起淘汰，被淘汰词随
 *    [SearchHistoryState.Truncated.evictedKeys] 逐条回报；未超上限落 [SearchHistoryState.Recorded]。
 *
 * 〔归一分工〕本件只做表层规整：全角 ASCII / 全角空格折半角、首尾空白裁去、内部连续空白
 * 压成单空格、大小写折叠；不做繁简 / 异体转换（归检索规整域既有件），不做字形容错。
 * 归一失败的形态全部走拒绝态，不夹取默认值、不静默降级、不返回 `null`。
 */
object SearchHistoryPlanner {

    /**
     * 规划入口：纯函数，不修改入参历史表，不做持久化。
     *
     * @param history 当前历史词面表；约定最近在前；`null` 元素按空白条目跳过的口径不适用——
     *        入参类型非空，调用方不得传 `null`
     * @param keyword 本次待记录的用户搜索词；原样留痕于拒绝态
     * @param limit 容量上限；默认 [SearchHistoryLimits.DEFAULT_MAX_ENTRIES]，≤ 0 显式拒绝
     * @return [SearchHistoryState.Recorded] / [SearchHistoryState.Truncated] /
     *         [SearchHistoryState.Rejected]；空历史上的首条记录落 [Recorded]
     */
    fun plan(
        history: List<String>,
        keyword: String,
        limit: Int = SearchHistoryLimits.DEFAULT_MAX_ENTRIES,
    ): SearchHistoryState {
        val previous = snapshotOf(history)

        if (limit <= 0) {
            return reject(
                previous,
                keyword,
                SearchHistoryRejectReason.ILLEGAL_LIMIT,
                "容量上限 $limit 非法（须 > 0），本次记录拒绝",
            )
        }

        val folded = foldKeyword(keyword)
        if (folded.isEmpty()) {
            return reject(
                previous,
                keyword,
                SearchHistoryRejectReason.BLANK_KEYWORD,
                "关键词为空白，不入历史",
            )
        }
        if (keyword.length > SearchHistoryLimits.MAX_KEYWORD_LENGTH) {
            return reject(
                previous,
                keyword,
                SearchHistoryRejectReason.KEYWORD_OVERFLOW,
                "原始串 ${keyword.length} 字符，超过上限 " +
                    "${SearchHistoryLimits.MAX_KEYWORD_LENGTH}，不做静默截断",
            )
        }
        if (folded.length < SearchHistoryLimits.MIN_KEYWORD_LENGTH) {
            return reject(
                previous,
                keyword,
                SearchHistoryRejectReason.KEYWORD_TOO_SHORT,
                "关键词短于最短长度 ${SearchHistoryLimits.MIN_KEYWORD_LENGTH}，" +
                    "当前 ${folded.length} 字",
            )
        }

        val existingKeys = history.map { foldKeyword(it) }
        val duplicateIndex = existingKeys.indexOf(folded)
        val rest = if (duplicateIndex >= 0) {
            history.filterIndexed { index, _ -> index != duplicateIndex }
        } else {
            history.toList()
        }
        val next = listOf(folded) + rest

        if (next.size > limit) {
            val survivors = next.take(limit)
            val evicted = next.drop(limit)
            return SearchHistoryState.Truncated(entries = survivors, evictedKeys = evicted)
        }
        return SearchHistoryState.Recorded(entries = next)
    }

    /** 既有快照构造：空表回 [SearchHistoryState.Empty]，否则回 [SearchHistoryState.Recorded]。 */
    private fun snapshotOf(history: List<String>): SearchHistoryState =
        if (history.isEmpty()) {
            SearchHistoryState.Empty
        } else {
            SearchHistoryState.Recorded(history.toList())
        }

    /** 拒绝态构造：拒绝前快照回读，不叠拒态。 */
    private fun reject(
        state: SearchHistoryState,
        raw: String,
        reason: SearchHistoryRejectReason,
        message: String,
    ): SearchHistoryState.Rejected = SearchHistoryState.Rejected(
        rejectedKeyword = raw,
        reason = reason,
        reasonMessage = message,
        previous = state,
    )

    /**
     * 表层归一：全角 ASCII / 全角空格折半角 → 裁首尾空白 → 内部连续空白压成单空格 → 小写折叠。
     * 归一结果为空串表示输入全空白；不做繁简 / 异体映射。
     */
    private fun foldKeyword(raw: String): String {
        val folded = buildString(raw.length) {
            for (ch in raw) append(foldChar(ch))
        }
        return folded.trim().replace(Regex("\\s+"), " ").lowercase()
    }

    /** 单字符折半角：全角 ASCII 段 `0xFF01..0xFF5E` 减 `0xFEE0`；全角空格折半角空格；其余原样。 */
    private fun foldChar(ch: Char): Char = when {
        ch.code in 0xFF01..0xFF5E -> Char(ch.code - 0xFEE0)
        ch == '　' -> ' '
        else -> ch
    }
}
