package io.legado.app.ui.dict

/**
 * 查词链路状态迁移纯函数（[DictLookupState] 九态 × [DictLookupEvent] 六类）。
 *
 * 为什么存在：把「归一 → 取候选 → 命中 / 无结果 / 拒绝」的迁移规则从 ViewModel 抽成
 * 无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变
 * 状态，可在单测里逐分支推演。在途请求靠序号判旧，迟到回包显式丢弃，不覆盖新结果。
 *
 * 〔迁移口径〕
 * - 输入归一：全角 ASCII / 全角空格 → 半角；繁体高频字 → 简体；去首尾空白、内部连续空白压一；
 * - 归一后为空 → 回空闲，不发起请求；
 * - 归一后长度超 [DictLookupLimits.MAX_QUERY_LENGTH] → [DictLookupState.TooLong] 显式拒绝；
 * - 提交有效词 → [DictLookupState.Fetching]；候选回包按条数落单义 / 多义 / 无结果；
 * - 离线、失败各自落显式拒绝 / 失败态，不静默转空态；
 * - 回包序号与在途序号不符 → 旧结果迟到，保留当前态不变（竞态丢弃）。
 *
 * 〔归一分工〕本件只做查词面所需的表层折叠；未收录繁体原样保留。全量繁简 / 异体裁决在
 * 接线期可改委托 `core.lang.ScriptVariantMapper`，本件不引用其符号，避免 UI 状态机背内核契约。
 */
object DictLookupReducer {

    /** 繁体 → 简体高频映射子集：只收查词场景最常见字；未收录字原样保留，不靠残缺表猜字形。 */
    private val TRADITIONAL_TO_SIMPLIFIED: Map<Char, Char> = mapOf(
        '國' to '国', '書' to '书', '說' to '说', '話' to '话', '讀' to '读',
        '見' to '见', '視' to '视', '聞' to '闻', '風' to '风', '雲' to '云',
        '龍' to '龙', '門' to '门', '問' to '问', '時' to '时', '間' to '间',
        '為' to '为', '於' to '于', '從' to '从', '對' to '对', '個' to '个',
        '們' to '们', '來' to '来', '過' to '过', '還' to '还', '這' to '这',
        '著' to '着', '與' to '与', '萬' to '万', '後' to '后', '裡' to '里',
        '體' to '体', '軍' to '军', '將' to '将', '戰' to '战', '場' to '场',
        '畫' to '画', '筆' to '笔', '紙' to '纸', '網' to '网', '頁' to '页',
        '題' to '题', '點' to '点', '線' to '线', '電' to '电', '機' to '机',
        '構' to '构', '種' to '种', '類' to '类', '務' to '务', '製' to '制',
        '複' to '复', '雜' to '杂', '難' to '难', '觀' to '观', '論' to '论',
        '語' to '语', '認' to '认', '識' to '识', '變' to '变', '選' to '选',
        '舊' to '旧', '譯' to '译', '辭' to '辞', '藝' to '艺', '節' to '节',
        '範' to '范', '圍' to '围', '圖' to '图', '學' to '学', '詞' to '词',
        '義' to '义', '釋' to '释', '東' to '东', '長' to '长', '經' to '经',
    )

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；旧结果迟到时原样返回当前态
     */
    fun reduce(state: DictLookupState, event: DictLookupEvent): DictLookupState = when (event) {
        is DictLookupEvent.InputChanged -> onInputChanged(event.raw)
        is DictLookupEvent.SubmitQuery -> onSubmit(event.raw, event.requestSeq)
        is DictLookupEvent.CandidatesReady -> onCandidatesReady(state, event)
        is DictLookupEvent.FetchFailed -> onFetchFailed(state, event)
        is DictLookupEvent.Offline -> DictLookupState.Offline(
            query = state.query,
            reason = event.reason,
        )
        is DictLookupEvent.Reset -> DictLookupState.Idle
        // 翻页事件作用于会话分页态，不改动整页查词态；分页迁移见 [reducePaging]。
        is DictLookupEvent.LoadMoreStart,
        is DictLookupEvent.LoadMoreAppend,
        is DictLookupEvent.LoadMoreFailure,
        is DictLookupEvent.LoadMoreFinish -> state
    }

    /**
     * 翻页归约入口：纯函数，返回迁移后的新会话快照；不修改入参会话。
     *
     * 收口判据（D1-R1/R6）：远端 `hasMore=false`、空页（`LoadMoreFinish(false)`）、
     * 翻页失败三任一命中即收口——`Ended` 终态不再请求，失败态保留列表走显式重试，
     * 不存在「在途转圈无结束」的分支。
     *
     * @param session 当前会话快照
     * @param event 待处理翻页 / 复位事件
     * @return 迁移后的会话快照；守卫不满足时原样返回
     */
    fun reducePaging(session: DictLookupSession, event: DictLookupEvent): DictLookupSession = when (event) {
        is DictLookupEvent.LoadMoreStart -> onLoadMoreStart(session)
        is DictLookupEvent.LoadMoreAppend -> onLoadMoreAppend(session, event)
        is DictLookupEvent.LoadMoreFailure -> onLoadMoreFailure(session, event)
        is DictLookupEvent.LoadMoreFinish -> onLoadMoreFinish(session, event)
        // 首屏路径统一清掉上一轮分页态，避免陈旧在途 / 收口标记串到新检索。
        is DictLookupEvent.SubmitQuery,
        is DictLookupEvent.InputChanged,
        is DictLookupEvent.CandidatesReady,
        is DictLookupEvent.FetchFailed,
        is DictLookupEvent.Offline,
        is DictLookupEvent.Reset -> resetPaging(session)
    }

    /** 翻页发起：会话守卫不满足（无内容 / 已收口 / 在途 / 失败态自动触发）原样返回。 */
    private fun onLoadMoreStart(session: DictLookupSession): DictLookupSession {
        if (!session.canLoadMore) return session
        return session.copy(paging = DictLookupPagingState.LoadingMore)
    }

    /**
     * 翻页回填：仅内容态接收；按词面首现去重后追加。`hasMore=true` 回空闲可翻页，
     * `false` 落 [DictLookupPagingState.Ended] 终态收口。
     */
    private fun onLoadMoreAppend(
        session: DictLookupSession,
        event: DictLookupEvent.LoadMoreAppend,
    ): DictLookupSession {
        val current = session.lookup
        val existing = when (current) {
            is DictLookupState.Ambiguous -> current.candidates
            is DictLookupState.SingleHit -> listOf(current.candidate)
            else -> return session
        }
        val merged = (existing + event.candidates).distinctBy { it.headword }
        val nextLookup = when (current) {
            is DictLookupState.Ambiguous -> current.copy(
                candidates = merged.take(DictLookupLimits.MAX_CANDIDATES),
                totalCount = merged.size,
                capped = merged.size > DictLookupLimits.MAX_CANDIDATES,
            )
            else -> current
        }
        val paging = if (event.hasMore) {
            DictLookupPagingState.Idle
        } else {
            DictLookupPagingState.Ended
        }
        return session.copy(lookup = nextLookup, hasMore = event.hasMore, paging = paging)
    }

    /** 翻页失败：仅在途态接收；列表原样保留，进入可重试分页错态，空消息回落默认文案。 */
    private fun onLoadMoreFailure(
        session: DictLookupSession,
        event: DictLookupEvent.LoadMoreFailure,
    ): DictLookupSession {
        if (session.paging !is DictLookupPagingState.LoadingMore) return session
        val message = event.message.ifBlank { DictLookupDefaults.LOAD_MORE_ERROR_MESSAGE }
        return session.copy(paging = DictLookupPagingState.LoadMoreError(message))
    }

    /** 翻页收口：仅在途态接收；按远端标记回空闲或终态收口。 */
    private fun onLoadMoreFinish(
        session: DictLookupSession,
        event: DictLookupEvent.LoadMoreFinish,
    ): DictLookupSession {
        if (session.paging !is DictLookupPagingState.LoadingMore) return session
        val paging = if (event.hasMore) {
            DictLookupPagingState.Idle
        } else {
            DictLookupPagingState.Ended
        }
        return session.copy(hasMore = event.hasMore, paging = paging)
    }

    /** 首屏新检索 / 输入 / 回填 / 失败 / 离线 / 复位：清分页态与远端更多标记。 */
    private fun resetPaging(session: DictLookupSession): DictLookupSession =
        if (session.paging is DictLookupPagingState.Idle && session.hasMore) {
            session
        } else {
            session.copy(paging = DictLookupPagingState.Idle, hasMore = true)
        }

    /** 键入归一：空词面回空闲；超长显式拒绝；其余进入输入中态。 */
    private fun onInputChanged(raw: String): DictLookupState {
        val normalized = normalizeQuery(raw)
        if (normalized.isEmpty()) return DictLookupState.Idle
        if (normalized.length > DictLookupLimits.MAX_QUERY_LENGTH) {
            return tooLong(normalized, raw.length)
        }
        return DictLookupState.Typing(normalized)
    }

    /** 提交取候选：空词面回空闲；超长显式拒绝；其余进入取候选态并带上本轮序号。 */
    private fun onSubmit(raw: String, requestSeq: Long): DictLookupState {
        val normalized = normalizeQuery(raw)
        if (normalized.isEmpty()) return DictLookupState.Idle
        if (normalized.length > DictLookupLimits.MAX_QUERY_LENGTH) {
            return tooLong(normalized, raw.length)
        }
        return DictLookupState.Fetching(normalized, requestSeq)
    }

    /**
     * 候选回包：序号不匹配（或当前不在取候选态）即旧结果迟到，原样保留当前态；
     * 匹配后按候选条数落单义 / 多义 / 无结果三态。
     */
    private fun onCandidatesReady(
        state: DictLookupState,
        event: DictLookupEvent.CandidatesReady,
    ): DictLookupState {
        if (state !is DictLookupState.Fetching || state.requestSeq != event.requestSeq) {
            return state
        }
        val candidates = event.candidates
        if (candidates.isEmpty()) {
            return DictLookupState.Empty(
                query = state.query,
                reason = "词典源返回零候选：${state.query}",
            )
        }
        if (candidates.size == 1) {
            return DictLookupState.SingleHit(state.query, candidates.first())
        }
        val capped = candidates.size > DictLookupLimits.MAX_CANDIDATES
        val display = if (capped) {
            candidates.take(DictLookupLimits.MAX_CANDIDATES)
        } else {
            candidates
        }
        return DictLookupState.Ambiguous(
            query = state.query,
            candidates = display,
            totalCount = candidates.size,
            capped = capped,
        )
    }

    /** 失败回包：序号不匹配即旧结果迟到丢弃；匹配后落失败态，保留词面与细分失败码。 */
    private fun onFetchFailed(
        state: DictLookupState,
        event: DictLookupEvent.FetchFailed,
    ): DictLookupState {
        if (state !is DictLookupState.Fetching || state.requestSeq != event.requestSeq) {
            return state
        }
        return DictLookupState.Failed(
            query = state.query,
            failureCode = event.failureCode,
            reason = event.reason,
        )
    }

    /** 超长拒绝态构造：归一后长度与原始长度都留痕，原因带上限数值。 */
    private fun tooLong(normalized: String, rawLength: Int): DictLookupState.TooLong =
        DictLookupState.TooLong(
            query = normalized,
            rawLength = rawLength,
            reason = "输入 ${normalized.length} 字符，超上限 ${DictLookupLimits.MAX_QUERY_LENGTH}",
        )

    /**
     * 词面归一：全角折叠 → 繁简高频映射 → 裁首尾、内部连续空白压成单个空格。
     * 未收录繁体与未知字符原样保留；归一结果为空串表示输入全空白。
     */
    fun normalizeQuery(raw: String): String {
        val folded = buildString(raw.length) {
            for (ch in raw) append(foldChar(ch))
        }
        return folded.trim().replace(Regex("\\s+"), " ")
    }

    /** 单字符折叠：全角 ASCII（U+FF01–U+FF5E）退半角，全角空格退普通空格，其余先走繁简表。 */
    private fun foldChar(ch: Char): Char {
        val half = when {
            ch.code in 0xFF01..0xFF5E -> Char(ch.code - 0xFEE0)
            ch == '　' -> ' '
            else -> ch
        }
        return TRADITIONAL_TO_SIMPLIFIED[half] ?: half
    }
}
