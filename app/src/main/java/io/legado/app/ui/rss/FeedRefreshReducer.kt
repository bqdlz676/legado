package io.legado.app.ui.rss

/**
 * 订阅流刷新链路状态迁移纯函数（[FeedRefreshState] 九态 × [FeedRefreshEvent] 七类）。
 *
 * 为什么存在：把「首屏加载 → 下拉刷新 → 成功 / 无新增 / 离线 / 鉴权失败 / 失败」的迁移规则从
 * ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态，可在单测里逐分支推演。在途请求靠序号判旧，迟到回包显式丢弃，不覆盖新结果。
 *
 * 〔迁移口径〕
 * - 首屏与下拉分路：`StartFirstScreen` 落首屏加载态，`StartPullRefresh` 落刷新中态并保留已载列表；
 * - 重复触发幂等：已有在途请求时再来同类启动事件，原样保留当前态，不打断在途、不改写序号；
 * - 空订阅源：订阅源条数为 0 落 [FeedRefreshState.NoSources] 显式拒绝，不发请求；
 * - 成功回包：序号匹配后按新增条数落 [FeedRefreshState.Success] / [FeedRefreshState.NoNew]，
 *   超 [FeedRefreshLimits.MAX_FEED_ITEMS] 截断前段并置 `capped=true`，不静默丢条目；
 * - 离线不清空：`Offline` 只置离线态，已载列表与上次成功时刻原样保留；
 * - 鉴权与网络分流：`AuthFailed` 落鉴权失败态，`FetchFailed` 落失败态并带细分失败码；
 * - 旧回包丢弃：回包序号与在途序号不符（或当前不在在途态）时保留当前态不变（竞态丢弃）。
 */
object FeedRefreshReducer {

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；旧结果迟到或在途重复触发时原样返回当前态
     */
    fun reduce(state: FeedRefreshState, event: FeedRefreshEvent): FeedRefreshState = when (event) {
        is FeedRefreshEvent.StartFirstScreen -> onStartFirstScreen(state, event)
        is FeedRefreshEvent.StartPullRefresh -> onStartPullRefresh(state, event)
        is FeedRefreshEvent.EntriesReady -> onEntriesReady(state, event)
        is FeedRefreshEvent.FetchFailed -> onFetchFailed(state, event)
        is FeedRefreshEvent.AuthFailed -> onAuthFailed(state, event)
        is FeedRefreshEvent.Offline -> FeedRefreshState.Offline(
            entries = state.entries,
            lastSuccessAt = state.lastSuccessAt,
            reason = event.reason,
        )
        is FeedRefreshEvent.Reset -> FeedRefreshState.Idle
    }

    /** 首屏加载：空源显式拒绝；在途幂等；其余进入首屏加载态并带上本轮序号。 */
    private fun onStartFirstScreen(
        state: FeedRefreshState,
        event: FeedRefreshEvent.StartFirstScreen,
    ): FeedRefreshState {
        if (event.sourceCount <= 0) {
            return FeedRefreshState.NoSources(reason = "订阅源条数为 0，未发起拉取")
        }
        if (isInFlight(state)) return state
        return FeedRefreshState.FirstScreenLoading(event.requestSeq)
    }

    /** 下拉刷新：在途幂等；其余进入刷新中态，保留已载列表与上次成功时刻。 */
    private fun onStartPullRefresh(
        state: FeedRefreshState,
        event: FeedRefreshEvent.StartPullRefresh,
    ): FeedRefreshState {
        if (isInFlight(state)) return state
        return FeedRefreshState.Refreshing(
            requestSeq = event.requestSeq,
            entries = state.entries,
            lastSuccessAt = state.lastSuccessAt,
        )
    }

    /**
     * 成功回包：序号不匹配（或当前不在在途态）即旧结果迟到，原样保留当前态；
     * 匹配后按新增条数落成功 / 无新增，超量截断前段并显式标记。
     */
    private fun onEntriesReady(
        state: FeedRefreshState,
        event: FeedRefreshEvent.EntriesReady,
    ): FeedRefreshState {
        if (!matchesInFlight(state, event.requestSeq)) return state
        val capped = event.entries.size > FeedRefreshLimits.MAX_FEED_ITEMS
        val entries = if (capped) {
            event.entries.take(FeedRefreshLimits.MAX_FEED_ITEMS)
        } else {
            event.entries
        }
        return if (event.newCount > 0) {
            FeedRefreshState.Success(
                entries = entries,
                newCount = event.newCount,
                capped = capped,
                lastSuccessAt = event.succeededAt,
            )
        } else {
            FeedRefreshState.NoNew(
                entries = entries,
                lastSuccessAt = state.lastSuccessAt,
            )
        }
    }

    /** 失败回包：序号不匹配即旧结果迟到丢弃；匹配后落失败态，保留已载列表与上次成功时刻。 */
    private fun onFetchFailed(
        state: FeedRefreshState,
        event: FeedRefreshEvent.FetchFailed,
    ): FeedRefreshState {
        if (!matchesInFlight(state, event.requestSeq)) return state
        return FeedRefreshState.Failed(
            failureCode = event.failureCode,
            reason = event.reason,
            entries = state.entries,
            lastSuccessAt = state.lastSuccessAt,
        )
    }

    /** 鉴权失败回包：序号不匹配即旧结果迟到丢弃；匹配后落鉴权失败态，与网络失败分流。 */
    private fun onAuthFailed(
        state: FeedRefreshState,
        event: FeedRefreshEvent.AuthFailed,
    ): FeedRefreshState {
        if (!matchesInFlight(state, event.requestSeq)) return state
        return FeedRefreshState.AuthFailed(
            entries = state.entries,
            lastSuccessAt = state.lastSuccessAt,
            reason = event.reason,
        )
    }

    /** 是否处于在途态（首屏加载 / 刷新中）；在途期间重复启动事件按幂等处理。 */
    private fun isInFlight(state: FeedRefreshState): Boolean =
        state is FeedRefreshState.FirstScreenLoading || state is FeedRefreshState.Refreshing

    /** 在途序号比对：当前须为在途态且序号与回包一致；不符即旧结果迟到。 */
    private fun matchesInFlight(state: FeedRefreshState, requestSeq: Long): Boolean = when (state) {
        is FeedRefreshState.FirstScreenLoading -> state.requestSeq == requestSeq
        is FeedRefreshState.Refreshing -> state.requestSeq == requestSeq
        else -> false
    }
}
