package io.legado.app.ui.main.search

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.core.host.searchblank.BlankScenario
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.help.SystemClockPort
import io.legado.app.help.config.AppConfig
import io.legado.app.model.webBook.SearchModel
import io.legado.app.ui.book.search.SearchScope
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * 落文 · 搜索页数据主控（Compose 状态提升到这里）
 *
 * 职责：把 Legado 既有远程书源检索栈 [SearchModel] 与本地书架 / 历史关键词仓储接到
 * 纯 UI 状态 [SearchUiState] 上；本类只做编排与字段搬运，排版 / 高亮 / 动效归 Compose 层。
 *
 * 测速与换源（X20 接线）：
 * - 每源实测耗时：以本轮检索发起为零点，记录各源首个结果到达的墙钟耗时（[speedboard]）；
 * - 结果排序：本地条目前置，远程条目按实测速度升序（[SearchSpeedOrder]）；
 * - 自动选源：换源半屏默认落「最快且章节最全」的推荐源（[SourcePicker]），用户可点选更换；
 * - 2 秒分级：独立软窗口定时器（[softWindow]），窗内先显、窗后到达的源继续跑并追加进同一列表。
 *
 * 边界兜底（不空白、不崩溃）：
 * - 离线：仍检索本地书架，回填离线态缓存，可重试；
 * - 检索失败 / 取消：保留上一次结果作缓存，给可重试入口；
 * - 仓储异常：记日志并回落空列表，不把异常抛到 UI；
 * - 超长查询：检索 / 入库前按 [SearchTokens.QUERY_MAX_LEN] 截断，不让退化输入进 LIKE 与高亮。
 *
 * @see SearchReducer 纯状态归约；本类只把外部事件翻译成 [SearchIntent] 并执行数据读写。
 */
class InkSearchViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private lateinit var searchScope: SearchScope
    private var searchModel: SearchModel? = null

    /**
     * 历史 / 热门双路流接线器；持有引用是为了浮层关闭时能单独取消两路收集协程
     * （[detachOverlay]），而不必取消整个 viewModelScope。重开浮层时若已置空则重建。
     */
    private var hotBinder: SearchHotBinder? = null
    private var searchKey: String = ""
    private var searchID = 0L
    private val commandGate = SearchCommandGate()

    /** 翻页编排：闸门 / 去抖账 / 调用决策的纯 JVM 协作者，与单测共用同一实现。 */
    private val pagingOrchestrator = SearchPagingOrchestrator(commandGate)

    /** 本轮书源实测测速榜：首结果耗时 + 快 / 迟达档位。 */
    private val speedboard = SourceSpeedboard()

    /** 2 秒分级软窗口：独立定时器收口，只分级不取消在途源。 */
    private val softWindow = SearchSoftWindow()

    /** 软窗口定时器句柄；新一轮检索 / 清理时取消旧定时器。 */
    private var softWindowJob: Job? = null

    /**
     * 远程书目累积（bookUrl → 实体）：模型层按书源多批回调，壳层累积全量副本，
     * 供速度排序与换源半屏归集；新一轮检索清空。本地书架条目不进此表。
     */
    private val accumulatedRemote = LinkedHashMap<String, SearchBook>()

    /**
     * 待回填换源半屏的书目键（书名::作者）与基线已藏书卷。
     *
     * 书架条目打开半屏时，本轮累积远程书目可能还没有该书副本：先以基线当前源撑起半屏，
     * 同时静默按书名回源检索；后续批次 [onSearchSuccess] 到达后按此键重建半屏补候选源。
     * 用户手动关闭半屏时一并清空，避免旧书的候选继续往已关闭的半屏里灌。
     */
    private var pendingCompareKey: String? = null
    private var pendingCompareBaseline: Book? = null

    /**
     * 搜索域 core 桥（并行规则观测，可见行为仍走归约器 / 匹配器既有口径）。
     * 桥为纯 JVM 薄封装；状态与统计经只读访问器回读，不回写归约态。
     */
    internal val inputBridge = SearchInputBridge(SystemClockPort)
    internal val resultBridge = SearchResultBridge()
    internal val suggestBridge = SearchSuggestBridge()
    internal val hintBridge = SearchHintBridge()
    internal val blankBridge = SearchBlankBridge(SystemClockPort)

    /** 当前换源半屏状态；null = 半屏关闭。供宿主组合层只读观测。 */
    val compareSheet: SourceCompareSheetState? get() = _uiState.value.compareSheet

    /**
     * 入口接线：Intent 透传的初始关键词 / 搜索范围在此落位；重复进入（onNewIntent 语义）
     * 只更新范围与初始词，不重建模型。
     */
    fun attach(initialKey: String?, initialScope: String?) {
        if (!this::searchScope.isInitialized) {
            searchScope = SearchScope(initialScope ?: AppConfig.searchScope)
            searchModel = SearchModel(viewModelScope, searchModelCallback)
            observeHistory()
        } else {
            // 重开浮层：上一次关闭走了 [detachOverlay]，双路收集已取消、检索模型已暂停；
            // 这里重建 binder 重新收集，并恢复模型，与既有 pause/resume 语义对齐。
            if (hotBinder == null) observeHistory()
            searchModel?.resume()
            if (!initialScope.isNullOrBlank()) {
                searchScope.update(initialScope, postValue = false, save = false)
            }
        }

        val key = capQuery(SearchMatcher.normalize(initialKey ?: ""))
        if (key.isNotEmpty()) {
            dispatch(SearchIntent.QueryChange(key))
            submit()
        }
    }

    /**
     * 浮层关闭释放收集（验收 D3 收口）：取消历史 / 热门双路 DAO 流收集协程，
     * 并暂停检索模型（与 [pause] 同一出口，不销毁模型本身）。VM 作用域仍存活，
     * 缓存的 [_uiState] 保留，重开时 [attach] 幂等重建收集并 resume 模型。
     *
     * 为什么只暂停而不 close 模型：模型内部持有书源分页状态，关闭浮层属临时离场，
     * 重开仍是同一次书架会话；彻底销毁归 [onCleared]。
     */
    fun detachOverlay() {
        hotBinder?.close()
        hotBinder = null
        searchModel?.pause()
    }

    // ─────────────────────────── 事件入口 ───────────────────────────

    fun dispatch(intent: SearchIntent) {
        wireCoreBridge(intent)
        _uiState.update { SearchReducer.reduce(it, intent) }
    }

    /**
     * core 桥并行观测：事件单向流进对应桥，不改写归约态 / 可见列表；
     * 桥内统计与四态经只读访问器回读。
     */
    private fun wireCoreBridge(intent: SearchIntent) {
        when (intent) {
            is SearchIntent.QueryChange -> {
                inputBridge.type(intent.text, false)
                hintBridge.input(intent.text)
                suggestBridge.input(intent.text)
            }
            is SearchIntent.PickHistory -> inputBridge.commit(intent.key)
            is SearchIntent.Submit -> inputBridge.submit()
            is SearchIntent.ClearQuery -> inputBridge.clear()
            is SearchIntent.ResultsReady -> resultBridge.dataReady(intent.results, emptyMap())
            is SearchIntent.Offline -> blankBridge.report(BlankScenario.Offline)
            is SearchIntent.Failure -> blankBridge.report(BlankScenario.NoResult)
            is SearchIntent.Retry -> blankBridge.retry()
            else -> Unit
        }
    }

    /** 提交检索（回车 / 点词条）；空词不检索、不写历史。 */
    fun submit() {
        dispatch(SearchIntent.Submit)
        val key = capQuery(SearchMatcher.normalize(_uiState.value.query))
        if (key.isNotEmpty()) runSearch(key)
    }

    /**
     * 输入停顿后的自动检索（切片-13「输入时下方渐显结果列表」）。
     *
     * 为什么与 [submit] 分开：自动检索每停顿一次就可能跑一遍，若照 [submit] 一并写历史，
     * 历史面板会被「史」「史记」这类打字中间态塞满，把真正的查询冲掉。自动检索不落历史，
     * 历史仍只记显式提交（回车 / 点词条 / 跨页改道带词）。
     */
    fun submitTyping() {
        dispatch(SearchIntent.Submit)
        val key = capQuery(SearchMatcher.normalize(_uiState.value.query))
        if (key.isNotEmpty()) runSearch(key, recordHistory = false)
    }

    /** 点选历史词条：回填关键词并直接检索。 */
    fun pickHistory(key: String) {
        dispatch(SearchIntent.PickHistory(key))
        val normalized = capQuery(SearchMatcher.normalize(key))
        if (normalized.isNotEmpty()) runSearch(normalized)
    }

    fun removeHistory(key: String) {
        dispatch(SearchIntent.RemoveHistory(key))
        execute {
            runCatching { appDb.searchKeywordDao.delete(SearchKeyword(key)) }
                .onFailure { AppLog.put("删除搜索历史失败\n${it.localizedMessage}", it) }
        }
    }

    fun clearHistory() {
        dispatch(SearchIntent.ClearHistory)
        execute {
            runCatching { appDb.searchKeywordDao.deleteAll() }
                .onFailure { AppLog.put("清空搜索历史失败\n${it.localizedMessage}", it) }
        }
    }

    /** 离线 / 失败态重试；空词回落空闲态。 */
    fun retry() {
        dispatch(SearchIntent.Retry)
        val key = capQuery(SearchMatcher.normalize(_uiState.value.query))
        if (key.isNotEmpty()) runSearch(key)
    }

    /**
     * 滚动到底触发下一页。守卫 / 去抖 / 归约二次闸门由 [SearchPagingOrchestrator] 统一收口：
     * 1. [SearchUiState.canLoadMore]：有内容、远端还有更多、无在途翻页（同页并发保护）；
     * 2. [SearchTokens.LOAD_MORE_DEBOUNCE_MS] 去抖窗口：连发只取首次；
     * 3. 协程体内再次复核命令序号 / 在途态 / 网络 / 关键词，离线与空词回落分页错态而不是卡死。
     */
    fun loadMore() {
        pagingOrchestrator.startAuto(
            snapshot = { _uiState.value },
            now = System.currentTimeMillis(),
            dispatch = ::dispatch,
            onSearch = ::launchPageSearch,
        )
    }

    /** 分页失败脚注重试；仅分页错态可调，绕开自动到底拦阻但仍过归约器闸门（D1-R3）。 */
    fun retryLoadMore() {
        pagingOrchestrator.startRetry(
            snapshot = { _uiState.value },
            now = System.currentTimeMillis(),
            dispatch = ::dispatch,
            onSearch = ::launchPageSearch,
        )
    }

    /**
     * 翻页协程体：编排器放行后在此复核命令序号与在途态（D1-R2），再做模型 / 关键词 /
     * 网络兜底；复核不通过直接退出，旧翻页体不得用新检索字段再调模型。
     */
    private fun launchPageSearch(command: Long) {
        execute {
            if (!pagingOrchestrator.bodyStillEligible(command, _uiState.value)) return@execute
            val model = searchModel
            if (model == null || searchKey.isBlank()) {
                dispatch(SearchIntent.LoadMoreFailure(SearchTokens.ERROR_MESSAGE))
                return@execute
            }
            if (!NetworkUtils.isAvailable()) {
                dispatch(SearchIntent.LoadMoreFailure(SearchTokens.OFFLINE_MESSAGE))
                return@execute
            }
            // 复核通过后再取字段快照，避免挂起期间被新检索覆盖。
            val id = searchID
            val key = searchKey
            // 同 id 复调：SearchModel 内部识别为同词续页；页码按已成功取页数推进，
            // 失败重试再取当前页，不推高页号（Q-179 N1）。
            model.search(id, key)
        }
    }

    fun pause() {
        searchModel?.pause()
    }

    fun resume() {
        searchModel?.resume()
    }

    override fun onCleared() {
        super.onCleared()
        softWindowJob?.cancel()
        commandGate.invalidate { searchModel?.close() }
    }

    // ─────────────────────────── 换源半屏入口 ───────────────────────────

    /**
     * 打开某本书的换源半屏：从本轮累积远程书目按「书名::作者」归集候选源，
     * 测速耗时取 [speedboard] 本轮实测；推荐源由 [SourcePicker] 按最快且章节最全落定。
     * 组内无副本且无基线书卷时直接返回，不造空壳半屏。
     */
    fun openCompare(bookKey: String) {
        presentCompare(bookKey, baseline = null)
    }

    /**
     * 书架条目打开换源半屏（X22 宿主接线）。
     *
     * - [baseline] 为书架已藏的当前书卷：其当前源作为基线条目兜底进半屏，半屏至少能看到
     *   书卷现在挂在哪个源上；远程检索回源后同源条目随归集结果覆盖基线。
     * - 本轮累积书目里还没有该书副本时，静默按书名回源检索（不打开搜索浮层、不抢输入焦点、
     *   不写搜索历史）；结果到达后 [onSearchSuccess] 按 [pendingCompareKey] 重建半屏补候选。
     *
     * @param name 书名（原文透传，归一化在归集器内做）
     * @param author 作者
     * @param baseline 书架已藏书卷；本地书 / 无基线时传 null
     */
    fun openCompareForShelfBook(name: String, author: String, baseline: Book?) {
        val key = SourceCompareBuilder.bookKey(name, author)
        pendingCompareKey = key
        pendingCompareBaseline = baseline
        presentCompare(key, baseline)
        val hasGroup = accumulatedRemote.values.any {
            SourceCompareBuilder.bookKey(it.name, it.author) == key
        }
        if (!hasGroup && NetworkUtils.isAvailable()) {
            ensureSearchRuntime()
            runSearch(name, recordHistory = false)
        }
    }

    /**
     * 按待回填键重建并打开半屏；远程副本 + 基线书卷归集后挂上逐源未响应清单。
     * 归集不出任何条目（无远程副本且无基线）时不落 CompareOpen，避免空挂半屏。
     */
    private fun presentCompare(targetKey: String, baseline: Book?) {
        val built = SourceCompareBuilder.build(
            accumulatedRemote.values.toList(),
            speedboard,
            targetKey,
            baseline,
        ) ?: return
        val state = built.copy(failedSources = collectFailureEntries())
        dispatch(SearchIntent.CompareOpen(state))
    }

    /**
     * 逐源未响应清单：本轮启用书源中测速榜无首结果记录的源。
     *
     * 作用域读取失败（DAO 异常 / 作用域未初始化）回落空清单，不把异常抛到 UI；
     * 空清单时半屏不渲染未响应分区。
     */
    private fun collectFailureEntries(): List<SourceFailureEntry> {
        val candidates = runCatching {
            searchScope.getBookSourceParts().map { it.bookSourceUrl to it.bookSourceName }
        }.getOrDefault(emptyList())
        return SourceFailureList.diff(speedboard.arrivedKeys(), candidates)
    }

    /**
     * 静默检索前确保检索运行时就位：作用域 / 检索模型未建时按 attach 同一口径初始化。
     * 不订阅历史热门双路流（半屏场景不需要），不重建已有模型。
     */
    private fun ensureSearchRuntime() {
        if (!this::searchScope.isInitialized) {
            searchScope = SearchScope(AppConfig.searchScope)
        }
        if (searchModel == null) {
            searchModel = SearchModel(viewModelScope, searchModelCallback)
        }
    }

    /** 半屏点选某源：选中键随动；真正回源打开由宿主按选中键接既有读书链路。 */
    fun pickCompareSource(entry: SourceCompareEntry) {
        dispatch(SearchIntent.ComparePick(entry.sourceKey))
    }

    /** 关闭换源半屏；同时清掉待回填键，后续检索批次不再往已关闭的半屏灌候选。 */
    fun dismissCompare() {
        pendingCompareKey = null
        pendingCompareBaseline = null
        dispatch(SearchIntent.CompareDismiss)
    }

    // ─────────────────────────── 检索编排 ───────────────────────────

    private fun runSearch(key: String, recordHistory: Boolean = true) {
        val command = commandGate.next()
        execute {
            // 闸门比对在协程体内完成：编排体含挂起的本地书架检索 [queryLocal]，
            // 不能塞进闸门那个非挂起的 `() -> Unit` lambda，否则编译期报
            // “Suspension functions can only be called within coroutine body”。
            if (!commandGate.isCurrent(command)) return@execute
            searchModel?.cancelSearch()
            searchID = command
            searchKey = key
            // 新检索作废在途翻页命令（commandGate.next 已递增序号），清翻页去抖账（D1-R2）。
            pagingOrchestrator.onNewSearch()

            // 新一轮检索：清旧测速榜 / 累积副本 / 旧半屏，起软窗口零点（定时器仅在线检索时启动）。
            resetRound()

            // 用户显式提交新检索（写历史路径）：旧书的半屏待回填一并作废，
            // 避免新结果批次到达后把已切走的旧半屏重新顶开；静默换源检索（recordHistory=false）保留待回填键。
            if (recordHistory) {
                pendingCompareKey = null
                pendingCompareBaseline = null
            }

            // 历史词落盘与联网状态解耦：离线检索同样写库，否则离线搜过的词重开浮层 / 重启后丢失
            // （验收口径：历史落盘重启不丢）。这里只写关键词表，不碰书源 / 本地书架；
            // 无可用书源、本地空库或入库异常时 saveSearchKey 内部按“已存在则累加用法、否则新插”兜底，不抛崩。
            // 自动检索（[submitTyping]）不写历史：打字中间态不进最近列表。
            if (recordHistory) saveSearchKey(key)

            if (!NetworkUtils.isAvailable()) {
                // 离线兜底：本地书架照搜，结果作离线缓存展示，不阻断入口。
                val local = queryLocal(key)
                _uiState.update { it.copy(lastResults = local) }
                dispatch(SearchIntent.Offline)
                return@execute
            }

            // 独立软窗口定时器：到点只收口分级标记，不取消在途源；旧定时器先作废。
            softWindowJob?.cancel()
            softWindowJob = viewModelScope.launch {
                delay(SearchTokens.SEARCH_SOFT_WINDOW_MS)
                softWindow.close()
            }
            searchModel?.search(searchID, key)
        }
    }

    /** 新一轮检索收口：测速榜 / 累积副本复位；软窗口定时器在在线检索分支单独挂。 */
    private fun resetRound() {
        val now = System.currentTimeMillis()
        speedboard.markStart(now)
        softWindow.markStart(now)
        accumulatedRemote.clear()
        softWindowJob?.cancel()
    }

    private val searchModelCallback = object : SearchModel.CallBack {
        override fun getSearchScope(): SearchScope = searchScope

        override fun onSearchStart() {
            // 翻页在途时整页保持现有列表，不切全屏 Loading；仅首屏检索才切整页加载态。
            if (_uiState.value.paging is SearchPagingState.LoadingMore) return
            dispatch(SearchIntent.Loading)
        }

        override fun onSearchProgress(searched: Int, total: Int) {
            // 新搜索页只用三点加载指示，不落进度条；进度回调保留接口兼容。
        }

        override fun onSearchSuccess(searchBooks: List<SearchBook>) {
            execute {
                val now = System.currentTimeMillis()
                // 首结果测速：按主源键 + 副本归并出的全部源键归集；首到耗时为准，迟达档标记。
                val late = softWindow.isClosed()
                searchBooks.forEach { book ->
                    val primary = book.origin.ifBlank { book.originName }
                    if (primary.isNotBlank()) {
                        speedboard.recordArrival(primary, book.originName, now, late)
                    }
                    book.origins.forEach { origin ->
                        speedboard.recordArrival(origin, book.originName, now, late)
                    }
                }
                // 累积远程副本（按 bookUrl 去重，后到覆盖）；供速度排序与换源半屏归集。
                searchBooks.forEach { accumulatedRemote[it.bookUrl] = it }

                if (_uiState.value.paging is SearchPagingState.LoadingMore) {
                    // 翻页回填：多批 onSearchSuccess 都落在在途态（归约器保留在途到 Finish），
                    // 按 id / 同名同作者轻量去重后追加；本地书架前置与排序合并归 D5。
                    val remote = accumulatedRemote.values.map { it.toSearchItem() }
                    dispatch(SearchIntent.LoadMoreAppend(remote, hasMore = _uiState.value.hasMore))
                    // 翻页分支不收口半屏；仍按待回填键刷新一次候选与未响应清单。
                    pendingCompareKey?.let { presentCompare(it, pendingCompareBaseline) }
                    return@execute
                }

                val local = queryLocal(searchKey)
                val remoteItems = accumulatedRemote.values.map { it.toSearchItem() }
                val merged = SearchMerger.merge(local, remoteItems)
                dispatch(SearchIntent.ResultsReady(orderForDisplay(merged)))
                // 书架条目打开半屏后的静默检索：结果意图会先收口旧半屏，这里在其后按待回填键
                // 重建半屏补候选源与未响应清单；半屏已被用户手动关闭时 pending 键已清，不再回灌。
                pendingCompareKey?.let { presentCompare(it, pendingCompareBaseline) }
            }
        }

        override fun onSearchFinish(isEmpty: Boolean, hasMore: Boolean) {
            if (_uiState.value.paging is SearchPagingState.LoadingMore) {
                // 翻页收口：按远端标记回到空闲可翻页，或终态不再请求。
                dispatch(SearchIntent.LoadMoreFinish(hasMore))
                return
            }
            // 首屏空态收口。
            if (isEmpty && _uiState.value.loadState is SearchLoadState.Loading) {
                dispatch(SearchIntent.ResultsReady(emptyList()))
                // 空结果同样在收口意图之后把基线半屏重新撑起，避免静默检索空回把面板关掉。
                pendingCompareKey?.let { presentCompare(it, pendingCompareBaseline) }
            }
        }

        override fun onSearchCancel(exception: Throwable?) {
            exception?.let { context.toastOnUi(it.localizedMessage) }
            if (_uiState.value.paging is SearchPagingState.LoadingMore) {
                // 翻页失败：保留现有列表，脚注给可重试入口，不切整页错态。
                dispatch(SearchIntent.LoadMoreFailure(exception?.localizedMessage ?: ""))
            } else {
                dispatch(SearchIntent.Failure(exception?.localizedMessage ?: ""))
                // 静默换源检索失败：失败意图会收口半屏，这里按基线书卷把半屏重新撑起，
                // 不让一次源超时把已打开的换源面板一并关掉（基线条目兜底，不留空白态）。
                pendingCompareKey?.let { presentCompare(it, pendingCompareBaseline) }
            }
        }
    }

    /**
     * 展示排序：本地书架条目前置；远程条目按实测速度升序，未回源沉底，同速保原顺位。
     * 本地条目 origin 为空，不参与远程速度排序。
     */
    private fun orderForDisplay(items: List<SearchResultItem>): List<SearchResultItem> {
        val local = items.filter { it.origin.isBlank() }
        val remote = items.filter { it.origin.isNotBlank() }
        return local + SearchSpeedOrder.sortRemote(remote, speedboard)
    }

    /** 本地书架按书名 / 作者模糊匹配；仓储异常回落空列表。 */
    private suspend fun queryLocal(key: String): List<SearchResultItem> =
        withContext(Dispatchers.IO) {
            runCatching { appDb.bookDao.flowSearch(key).first() }
                .getOrDefault(emptyList())
                .map { it.toSearchItem() }
        }

    /**
     * 热门词双路流接线：构造 [SearchHotBinder] 并启动两路收集；首次初始化分支、
     * 或 [detachOverlay] 后重开浮层的幂等分支调用，不重复订阅。
     *
     * 生命周期与持有说明（验收 N1 / D3 收口）：两路收集协程挂在 [viewModelScope] 上，
     * `onCleared()` 取消作用域时子协程随之取消；浮层关闭则走 [detachOverlay] 单独
     * 取消 binder 内两路协程。binder 引用保留在 [hotBinder] 字段，唯一用途是关闭时
     * 取得到句柄做定向取消；热门档仍由 binder 内部收集循环经 `publishHot` 原子回填
     * 到 [_uiState]，VM 不回读 binder 内部状态。
     */
    private fun observeHistory() {
        hotBinder = SearchHotBinder(
            uiState = _uiState,
            timeFlow = appDb.searchKeywordDao.flowByTime(),
            usageFlow = appDb.searchKeywordDao.flowByUsage(),
            scope = viewModelScope,
        ).also { it.start() }
    }

    private fun saveSearchKey(key: String) {
        execute {
            runCatching {
                appDb.searchKeywordDao.get(key)?.let {
                    it.usage += 1
                    it.lastUseTime = System.currentTimeMillis()
                    appDb.searchKeywordDao.update(it)
                } ?: appDb.searchKeywordDao.insert(SearchKeyword(key, 1))
                // 写过之后立刻按上限修剪：放在同一次 IO 里收口，避免「表已超限但要等下次启动才清」。
                trimHistory()
            }.onFailure { AppLog.put("保存搜索关键词失败\n${it.localizedMessage}", it) }
        }
    }

    /**
     * 搜索历史修剪到 [SearchHistoryLimit.MAX] 条（淘汰最久未用的词）。
     *
     * 为什么在 VM 层做而不是改 DAO：`data/dao/` 不归本线；这里用 DAO 已有 `all` + `delete(vararg)`，
     * 淘汰算法是纯函数 [SearchHistoryLimit.overflow] 可单测。失败只记日志：历史清理失败不阻断检索本身。
     */
    private fun trimHistory() {
        val all = appDb.searchKeywordDao.all
        val overflow = SearchHistoryLimit.overflow(all.map { SearchHistoryEntry(it.word, it.lastUseTime) })
        if (overflow.isEmpty()) return
        val doomed = all.filter { it.word in overflow }
        if (doomed.isNotEmpty()) appDb.searchKeywordDao.delete(*doomed.toTypedArray())
    }

    /** 查询截断：归一到 [SearchQueryCap] 单源（超长取前缀，空串原样回落），不在本类另写一份阈值。 */
    private fun capQuery(normalized: String): String = SearchQueryCap.cap(normalized)
}

/**
 * 检索命令闸门：旧命令被新命令 / 停止操作作废后不得再写结果。
 * 纯 JVM 可单测（见 SearchCommandGateTest）。
 */
internal class SearchCommandGate {
    private val sequence = AtomicLong()
    private val lock = Any()

    fun next(): Long = sequence.incrementAndGet()

    /**
     * 仅比对命令是否仍为当前有效命令、不执行体；供协程体内的挂起编排前做闸门判定。
     * 与 [runIfCurrent] 共用同一把锁与同一个序号，作废语义一致。
     */
    fun isCurrent(command: Long): Boolean = synchronized(lock) {
        command == sequence.get()
    }

    fun runIfCurrent(command: Long, block: () -> Unit): Boolean = synchronized(lock) {
        if (command != sequence.get()) return false
        block()
        true
    }

    fun invalidate(block: () -> Unit) {
        sequence.incrementAndGet()
        synchronized(lock) { block() }
    }
}
