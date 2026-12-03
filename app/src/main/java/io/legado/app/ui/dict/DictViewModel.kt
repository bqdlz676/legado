package io.legado.app.ui.dict

import android.app.Application
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.DictRule
import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update

/**
 * 落文 · 阅读期取词弹窗状态模型。
 *
 * 数据仍走 [appDb.dictRuleDao] 与 [DictRule.search]；渲染编排归 Compose 层。
 * 兜底：无启用词典 → 空态文案；查询失败 → 错误文案 + 重试；任务切换时取消上一次请求。
 */
data class DictDialogState(
    val word: String = "",
    val rules: List<DictRule> = emptyList(),
    val activeIndex: Int = 0,
    val loading: Boolean = false,
    val content: String = "",
    val error: String? = null,
) {
    val activeRule: DictRule? get() = rules.getOrNull(activeIndex)
}

class DictViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(DictDialogState())
    val uiState: StateFlow<DictDialogState> = _uiState.asStateFlow()

    /** 查词会话快照：整页查词态 + 翻页态 + 热门词条（归约产出，Compose 只读）。 */
    private val _session = MutableStateFlow(DictLookupSession())
    val session: StateFlow<DictLookupSession> = _session.asStateFlow()

    private var dictJob: Coroutine<String>? = null

    /** 在途取词请求序号；回包序号不符即判旧结果丢弃，不覆盖新结果。 */
    private var lookupSeq = 0L

    /** 上一次翻页触发时间戳（ms）；0 = 从未触发。归编排层持有，拒收时不落账。 */
    private var lastLoadMoreAt = 0L

    /** 输入防抖机当前快照；窗口内连发合并，到期 / 提交才发起取词。 */
    private var debounceState: DictDebounceState = DictDebounceMachine.initial()

    /** 双路本地日志缓存：时间序历史、频次序高频；任一刷新都重算热门行。 */
    private var historyKeys: List<String> = emptyList()
    private var usageKeys: List<String> = emptyList()

    init {
        observeHot()
    }

    fun attach(word: String) {
        if (word.isBlank()) return
        _uiState.update { it.copy(word = word) }
        execute { appDb.dictRuleDao.enabled }
            .onSuccess { rules ->
                _uiState.update { it.copy(rules = rules, activeIndex = 0) }
                if (rules.isNotEmpty()) selectRule(0)
            }
            .onError { error ->
                _uiState.update { it.copy(error = error.localizedMessage) }
            }
    }

    // ─────────────────────────── 输入防抖 ───────────────────────────

    /** 输入框键入：喂入防抖机；窗口内连发合并，到期 / 提交落定才发起取词。 */
    fun onQueryInput(raw: String) {
        debounceState = DictDebounceMachine.reduce(
            debounceState,
            DictDebounceEvent.Type(raw),
        )
        maybeFireDebounce()
    }

    /** 帧心跳推进防抖窗口；已过毫秒由调用方按注入时钟给出，本层不读系统时钟。 */
    fun onDebounceTick(elapsedMs: Long) {
        debounceState = DictDebounceMachine.reduce(
            debounceState,
            DictDebounceEvent.Tick,
            elapsedMs,
        )
        maybeFireDebounce()
    }

    /** 显式提交（IME 搜索键 / 点热门词）：不等窗口，立即触发并取消等待。 */
    fun submitQuery(raw: String) {
        debounceState = DictDebounceMachine.reduce(
            debounceState,
            DictDebounceEvent.Submit,
        )
        when (val fired = debounceState) {
            is DictDebounceState.Submitted -> dispatchLookup(fired.text)
            else -> Unit
        }
    }

    /** 防抖收口：到期自然触发或提交触发，落定后发起一轮取词。 */
    private fun maybeFireDebounce() {
        when (val fired = debounceState) {
            is DictDebounceState.Fired -> dispatchLookup(fired.text)
            is DictDebounceState.Submitted -> dispatchLookup(fired.text)
            else -> Unit
        }
    }

    /** 发起一轮取词：序号自增，归约器落 Fetching；首屏路径清掉上一轮分页态。 */
    private fun dispatchLookup(text: String) {
        lookupSeq += 1
        val seq = lookupSeq
        val resetSession = DictLookupReducer.reducePaging(
            _session.value,
            DictLookupEvent.SubmitQuery(text, seq),
        )
        val nextLookup = DictLookupReducer.reduce(
            resetSession.lookup,
            DictLookupEvent.SubmitQuery(text, seq),
        )
        _session.value = resetSession.copy(lookup = nextLookup)
    }

    // ─────────────────────────── 翻页（加载更多） ───────────────────────────

    /**
     * 列表到底自动触发下一页：状态守卫（有内容 / 还有更多 / 无在途）+ 去抖窗口双重拦截；
     * 在途重复到底不重复请求。失败态只走 [retryLoadMore] 显式入口，不被滚动到底隐式重发。
     */
    fun loadMore() {
        val state = _session.value
        if (!state.canLoadMore) return
        val now = System.currentTimeMillis()
        if (DictPagingPolicy.withinDebounce(
                lastLoadMoreAt,
                now,
                DictLookupLimits.LOAD_MORE_DEBOUNCE_MS,
            )
        ) {
            return
        }
        dispatchPaging(DictLookupEvent.LoadMoreStart)
        // 归约器二次闸门拒收时不落去抖账，避免拒收后窗口内的合法触发被压住。
        if (_session.value.paging !is DictLookupPagingState.LoadingMore) return
        lastLoadMoreAt = now
        continueLookupNextPage()
    }

    /** 脚注显式重试上一页：仅分页错态可入；清翻页去抖时间戳后复用同一闸门。 */
    fun retryLoadMore() {
        if (!_session.value.canRetryLoadMore) return
        lastLoadMoreAt = 0L
        loadMore()
    }

    /**
     * 续页检索出口：交由既有词典源链路承接（规则检索 / 候选回包）；
     * 回填 / 失败 / 收口经 [onLoadMoreSuccess] / [onLoadMoreFailure] / [onLoadMoreFinish] 分流。
     */
    private fun continueLookupNextPage() {
        // 本槽只把守触发闸门与分页收口；实际源检索由既有规则链路在接线期接入，
        // 未接入前不发空转圈请求：在途态由失败 / 完成回调显式收口。
    }

    /** 翻页回填回调：下一页候选到达，按词面去重追加；远端标记决定回空闲或终态收口。 */
    fun onLoadMoreSuccess(candidates: List<LookupCandidate>, hasMore: Boolean) {
        dispatchPaging(DictLookupEvent.LoadMoreAppend(candidates, hasMore))
    }

    /** 翻页失败回调：保留现有列表，进入可重试分页错态。 */
    fun onLoadMoreFailure(message: String) {
        dispatchPaging(DictLookupEvent.LoadMoreFailure(message))
    }

    /** 翻页收口回调：按远端标记回空闲可翻页，或终态不再请求。 */
    fun onLoadMoreFinish(hasMore: Boolean) {
        dispatchPaging(DictLookupEvent.LoadMoreFinish(hasMore))
    }

    private fun dispatchPaging(event: DictLookupEvent) {
        _session.value = DictLookupReducer.reducePaging(_session.value, event)
    }

    // ─────────────────────────── 热门词条 ───────────────────────────

    /** 订阅本地搜索日志双路流：时间序历史 + 频次序高频；一路异常只记日志，另一路仍可出词。 */
    private fun observeHot() {
        execute {
            appDb.searchKeywordDao.flowByTime()
                .catch { AppLog.put("词典热门·历史流订阅异常", it) }
                .collect { keywords ->
                    historyKeys = keywords.map { it.word }
                    publishHot()
                }
        }
        execute {
            appDb.searchKeywordDao.flowByUsage()
                .catch { AppLog.put("词典热门·频次流订阅异常", it) }
                .collect { keywords ->
                    usageKeys = keywords.map { it.word }
                    publishHot()
                }
        }
    }

    /** 双路快照交解析器三档回落，回填热门行与来源档位；不冒充远程热搜。 */
    private fun publishHot() {
        val hot = DictHotResolver.resolve(usageKeys, historyKeys)
        _session.update { it.copy(hot = hot.keys, hotSource = hot.source) }
    }

    fun selectRule(index: Int) {
        val state = _uiState.value
        val rule = state.rules.getOrNull(index) ?: return
        _uiState.update { it.copy(activeIndex = index, loading = true, error = null, content = "") }
        dictJob?.cancel()
        dictJob = execute { rule.search(state.word) }
            .onSuccess { result ->
                _uiState.update {
                    it.copy(loading = false, content = result.trimStart(), error = null)
                }
            }
            .onError { error ->
                _uiState.update {
                    it.copy(loading = false, error = error.localizedMessage ?: "ERROR")
                }
            }
    }

    fun retry() {
        val index = _uiState.value.activeIndex
        if (_uiState.value.rules.isNotEmpty()) selectRule(index)
    }

    fun onButtonClick(name: String, click: String) {
        if (click.isBlank()) return
        val rule = _uiState.value.activeRule ?: return
        execute { rule.buttonClick(name, click) }
            .onError { AppLog.put("$name click error\n${it.localizedMessage}", it) }
    }
}
