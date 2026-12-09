package io.legado.app.ui.autoTask.ink

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.AutoTaskRule
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.CacheManager
import io.legado.app.model.AutoTask
import io.legado.app.model.AutoTaskBookShelf
import io.legado.app.service.AutoTaskScheduler
import io.legado.app.model.webBook.SearchModel
import io.legado.app.ui.book.search.SearchScope
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * 落文 · 零操作自动找书壳主控。
 *
 * 映射到既有能力（不改 service / constant / data / core）：
 *  - 总开关：读写既有 [PreferKey.autoTaskService]，开 → 生成 / 复用内置任务并
 *    [AutoTaskScheduler.refresh]；关 → [AutoTaskScheduler.cancelAll]。
 *  - 一轮找书：复用既有在线搜书内核 [SearchModel]（书源范围走 [SearchScope]），
 *    结果由模型写入 searchBooks 表；本壳只做去重快照、可选入架与缓存回落。
 *  - 结果去向：书卷列表读内存快照 + [CacheManager] 缓存；自动入架走共享规则
 *    [AutoTaskBookShelf.shelf]（去未入架标记、同名同作者去重、每轮封顶），与后台协议同源。
 *
 * 兜底：离线 / 仅 Wi-Fi 被拦 / 空关键词 / 书源为空 / 仓储异常 都给可读文案并保留缓存，
 * 不空白、不崩；在途状态只控文案与按钮，不堆进度百分比。
 */
class InkFindViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(InkFindState())
    val uiState: StateFlow<InkFindState> = _uiState.asStateFlow()

    private var searchModel: SearchModel? = null
    private val searchId = AtomicLong(0L)

    init {
        loadPrefs()
        observeSourceGroups()
    }

    // ─────────────────────────── 偏好 / 快照 ───────────────────────────

    private fun loadPrefs() {
        val snapshot = runCatching { loadSnapshot() }.getOrDefault(emptyList())
        _uiState.update {
            it.copy(
                masterOn = context.getPrefBoolean(PreferKey.autoTaskService, false),
                frequencyCron = context.getPrefString(InkFindPrefs.PREF_FREQUENCY)
                    ?: frequencyPresets.first().cron,
                sourceGroup = context.getPrefString(InkFindPrefs.PREF_SOURCE_GROUP).orEmpty(),
                wifiOnly = context.getPrefBoolean(InkFindPrefs.PREF_WIFI_ONLY, false),
                autoShelf = context.getPrefBoolean(InkFindPrefs.PREF_AUTO_SHELF, true),
                shelfLimit = context.getPrefInt(
                    InkFindPrefs.PREF_SHELF_LIMIT, DEFAULT_SHELF_LIMIT
                ),
                keyword = context.getPrefString(InkFindPrefs.PREF_KEYWORD).orEmpty(),
                found = snapshot,
                lastFoundCount = snapshot.size,
                lastRunAt = snapshot.firstOrNull()?.time ?: 0L,
            )
        }
    }

    private fun observeSourceGroups() {
        viewModelScope.launch {
            appDb.bookSourceDao.flowEnabledGroupsUnProcessed()
                .flowOn(Dispatchers.IO)
                .conflate()
                .catch { error ->
                    AppLog.put("读取书源分组失败\n${error.localizedMessage}", error)
                }
                .collect { groups ->
                    _uiState.update { it.copy(sourceGroups = groups) }
                }
        }
    }

    private fun loadSnapshot(): List<FoundBook> {
        val json = CacheManager.get(InkFindPrefs.CACHE_BOOKS) ?: return emptyList()
        return GSON.fromJsonArray<FoundBook>(json).getOrNull().orEmpty()
    }

    private fun persistSnapshot(books: List<FoundBook>) {
        runCatching {
            CacheManager.put(InkFindPrefs.CACHE_BOOKS, GSON.toJson(books))
        }.onFailure { AppLog.put("找书快照落缓存失败\n${it.localizedMessage}", it) }
    }

    // ─────────────────────────── 总开关 / 内置任务 ───────────────────────────

    /**
     * 切换总开关。唯一应用级任务开关状态 = [PreferKey.autoTaskService]；
     * 开：先把当前设置固化成内置任务，再交调度器排期；关：取消全部待执行任务。
     */
    fun toggleMaster(next: Boolean) {
        context.putPrefBoolean(PreferKey.autoTaskService, next)
        execute {
            if (next) {
                upsertBuiltinRule(enable = true)
                AutoTaskScheduler.refresh(context)
            } else {
                AutoTaskScheduler.cancelAll(context)
            }
        }
        _uiState.update { it.copy(masterOn = next) }
    }

    /** 用当前壳设置构造 / 复用固定 id 的内置任务；老用户手动建的任务保持原样不动。 */
    private fun buildBuiltinRule(enable: Boolean): AutoTaskRule {
        val state = _uiState.value
        // 脚本内只固化找书配置快照，供调试 / 回溯；后台协议动作扩展为遗留点（见交付报告）。
        val config = mapOf(
            "type" to "findBook",
            "keyword" to state.keyword,
            "sourceGroup" to state.sourceGroup,
            "wifiOnly" to state.wifiOnly,
            "autoShelf" to state.autoShelf,
            "shelfLimit" to state.shelfLimit,
        )
        return AutoTaskRule(
            id = BUILTIN_TASK_ID,
            name = "自动找书",
            enable = enable,
            cron = state.frequencyCron,
            comment = "落文零操作壳内置任务，由本页自动生成 / 复用",
            script = "(${GSON.toJson(config)})",
        )
    }

    private fun upsertBuiltinRule(enable: Boolean) {
        runCatching { AutoTask.upsert(buildBuiltinRule(enable), context) }
            .onFailure { AppLog.put("内置找书任务落库失败\n${it.localizedMessage}", it) }
    }

    /** 设置变更后，若总开关已开，同步刷新内置任务与排期；未开只改本地偏好。 */
    private fun syncBuiltinIfMasterOn() {
        if (!_uiState.value.masterOn) return
        execute {
            upsertBuiltinRule(enable = true)
            AutoTaskScheduler.refresh(context)
        }
    }

    // ─────────────────────────── 设置项写入 ───────────────────────────

    fun setFrequency(cron: String) {
        context.putPrefString(InkFindPrefs.PREF_FREQUENCY, cron)
        _uiState.update { it.copy(frequencyCron = cron) }
        syncBuiltinIfMasterOn()
    }

    fun setSourceGroup(group: String) {
        context.putPrefString(InkFindPrefs.PREF_SOURCE_GROUP, group)
        _uiState.update { it.copy(sourceGroup = group) }
        syncBuiltinIfMasterOn()
    }

    fun setWifiOnly(enabled: Boolean) {
        context.putPrefBoolean(InkFindPrefs.PREF_WIFI_ONLY, enabled)
        _uiState.update { it.copy(wifiOnly = enabled) }
        syncBuiltinIfMasterOn()
    }

    fun setAutoShelf(enabled: Boolean) {
        context.putPrefBoolean(InkFindPrefs.PREF_AUTO_SHELF, enabled)
        _uiState.update { it.copy(autoShelf = enabled) }
        syncBuiltinIfMasterOn()
    }

    /** 设置每轮入架上限（条数；0=不限制）；写偏好后同步固化进内置任务快照。 */
    fun setShelfLimit(value: Int) {
        context.putPrefInt(InkFindPrefs.PREF_SHELF_LIMIT, value)
        _uiState.update { it.copy(shelfLimit = value) }
        syncBuiltinIfMasterOn()
    }

    fun setKeyword(text: String) {
        val trimmed = text.trim()
        context.putPrefString(InkFindPrefs.PREF_KEYWORD, trimmed)
        _uiState.update { it.copy(keyword = trimmed) }
        syncBuiltinIfMasterOn()
    }

    // ─────────────────────────── 一轮找书 ───────────────────────────

    /** 手动触发一轮找书（空态引导按钮与顶栏动作都走这里）。 */
    fun runNow() {
        if (_uiState.value.running) return
        execute {
            when {
                !NetworkUtils.isAvailable() -> _uiState.update {
                    it.copy(offline = true, message = "当前离线，已保留上次找到的书")
                }

                itWifiOnlyAndNotWired() -> _uiState.update {
                    it.copy(offline = true, message = "已设仅 Wi-Fi，当前是移动数据，保留缓存待联网")
                }

                _uiState.value.keyword.isBlank() -> _uiState.update {
                    it.copy(message = "还没填关键词，先在设置里选一个想找的书类")
                }

                else -> startSearch()
            }
        }
    }

    private fun itWifiOnlyAndNotWired(): Boolean =
        _uiState.value.wifiOnly && !isWifiOrEthernet()

    private fun startSearch() {
        ensureSearchModel()
        val model = searchModel ?: return
        _uiState.update { it.copy(running = true, offline = false, message = null) }
        model.search(searchId.incrementAndGet(), _uiState.value.keyword)
    }

    private fun ensureSearchModel() {
        if (searchModel == null) {
            searchModel = SearchModel(viewModelScope, searchCallback)
        }
    }

    private val searchCallback = object : SearchModel.CallBack {
        override fun getSearchScope(): SearchScope =
            SearchScope(_uiState.value.sourceGroup.split(",").filter { it.isNotBlank() })

        override fun onSearchStart() = Unit

        override fun onSearchProgress(searched: Int, total: Int) = Unit

        override fun onSearchSuccess(searchBooks: List<SearchBook>) {
            if (searchBooks.isEmpty()) return
            execute {
                val merged = mergeSnapshot(searchBooks.map(FoundBook::from))
                if (_uiState.value.autoShelf) addToShelf(searchBooks)
                _uiState.update {
                    it.copy(found = merged, lastFoundCount = merged.size, lastRunAt = System.currentTimeMillis())
                }
                persistSnapshot(merged)
            }
        }

        override fun onSearchFinish(isEmpty: Boolean, hasMore: Boolean) {
            _uiState.update { it.copy(running = false) }
            if (isEmpty && _uiState.value.found.isEmpty()) {
                _uiState.update { it.copy(message = "这一轮没找到匹配的书，换个关键词试试") }
            }
        }

        override fun onSearchCancel(exception: Throwable?) {
            exception?.let { context.toastOnUi(it.localizedMessage) }
            _uiState.update {
                it.copy(running = false, message = exception?.localizedMessage ?: "找书已取消")
            }
        }
    }

    /** 按 bookUrl 去重新增，最新在前，超过 [FOUND_SNAPSHOT_LIMIT] 先裁旧条目。 */
    private fun mergeSnapshot(incoming: List<FoundBook>): List<FoundBook> {
        val byUrl = LinkedHashMap<String, FoundBook>()
        incoming.forEach { byUrl[it.bookUrl] = it }
        _uiState.value.found.forEach { existing ->
            byUrl.putIfAbsent(existing.bookUrl, existing)
        }
        return byUrl.values.sortedByDescending { it.time }.take(FOUND_SNAPSHOT_LIMIT)
    }

    /**
     * 自动入架：委托共享落架规则 [AutoTaskBookShelf.shelf]——同名同作者已在架跳过，
     * 每轮封顶条数取当前偏好（≤0 不限制）。后台协议与本壳页共用这一份口径。
     */
    private suspend fun addToShelf(books: List<SearchBook>) {
        AutoTaskBookShelf.shelf(books, _uiState.value.shelfLimit)
    }

    /** Wi-Fi / 以太网判定；系统能力取不到时保守按非 Wi-Fi 处理，交给仅 Wi-Fi 拦截兜底。 */
    private fun isWifiOrEthernet(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    override fun onCleared() {
        super.onCleared()
        searchModel?.close()
        searchModel = null
    }
}
