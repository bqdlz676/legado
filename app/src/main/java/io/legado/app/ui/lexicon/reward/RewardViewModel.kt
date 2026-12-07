package io.legado.app.ui.lexicon.reward

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.lexicon.unresolved.UnresolvedLedgerReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 悬赏列表 UI 状态。 */
data class RewardListState(
    val loading: Boolean = true,
    val error: String? = null,
    val query: String = "",
    val domain: String? = null,
    val claimedIds: Set<String> = emptySet(),
    /** 最近一次提交是否已入出站箱（表单收起 / 提示用，消费后置回 false）。 */
    val justSubmitted: Boolean = false,
)

/**
 * 开放考据列表主控。
 *
 * reader 按既有 `MapAssetSource` 接缝从 assets 只读装配（缺件 / 解析失败回落空链，不抛穿透）；
 * 认领 / 提交经 [RewardOutboxStore] 落应用私有出站箱，不回写台账 / 主表 / manifest。
 */
class RewardViewModel(application: Application) : BaseViewModel(application) {

    private val _uiState = MutableStateFlow(RewardListState())
    val uiState: StateFlow<RewardListState> = _uiState.asStateFlow()

    private val reader: UnresolvedLedgerReader? by lazy {
        runCatching {
            val source = MapAssetSource { path ->
                runCatching { context.assets.open(path).use { it.readBytes() } }.getOrNull()
            }
            UnresolvedLedgerReader.from(source)
        }.getOrNull()
    }

    private val query by lazy { RewardListingQuery(reader) }
    private val outbox by lazy { RewardOutboxStore(context) }

    init {
        viewModelScope.launch {
            val claimed = runCatching { outbox.claimedLedgerIds() }.getOrElse { emptySet() }
            _uiState.update { it.copy(loading = false, claimedIds = claimed, error = null) }
        }
    }

    /** 当前筛选 / 关键词下的可悬赏条目；查询异常按空序列处理。 */
    fun visibleItems(): List<RewardItem> {
        val state = _uiState.value
        return runCatching { query.list(state.domain, state.query) }.getOrElse { emptyList() }
    }

    /** 可选域清单（筛选 chips）。 */
    fun availableDomains(): List<String> =
        runCatching { query.domains() }.getOrElse { emptyList() }

    fun setQuery(value: String) = _uiState.update { it.copy(query = value) }

    fun setDomain(domain: String?) = _uiState.update { it.copy(domain = domain) }

    /** 重试：重读出站箱认领集合；reader 为只读装配，缺件态由列表空态兜底。 */
    fun retry() {
        _uiState.update { it.copy(loading = true, error = null) }
        val claimed = runCatching { outbox.claimedLedgerIds() }.getOrElse { emptySet() }
        _uiState.update { it.copy(loading = false, claimedIds = claimed) }
    }

    /**
     * 提交一条考据解答进入出站箱。出处缺失由 store 校验拦阻，返 false；
     * 入库成功回刷已认领集合并置 [RewardListState.justSubmitted]。
     */
    fun submit(
        item: RewardItem,
        claimant: String,
        sourceLocation: String,
        excerpt: String,
    ): Boolean {
        val ok = runCatching {
            outbox.add(
                ledgerId = item.ledgerId,
                subject = item.subject,
                domain = item.domain,
                claimant = claimant,
                sourceLocation = sourceLocation,
                excerpt = excerpt,
            )
        }.getOrElse { false }
        if (ok) {
            val claimed = runCatching { outbox.claimedLedgerIds() }.getOrElse { emptySet() }
            _uiState.update { it.copy(claimedIds = claimed, justSubmitted = true) }
        }
        return ok
    }

    fun markSubmittedConsumed() = _uiState.update { it.copy(justSubmitted = false) }
}
