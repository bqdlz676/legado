package io.legado.app.core.host.discoverfeed

import io.legado.app.core.host.discoverfeed.FeedCard
import io.legado.app.core.host.discoverfeed.FeedEvent
import io.legado.app.core.host.discoverfeed.FeedState
import io.legado.app.core.host.discoverfeed.DiscoverFeedStats
import io.legado.app.core.host.discoverfeed.DiscoverFeedStatsRecorder

/**
 * 发现页卡流宿主四态：Ready / Degraded（有截断或换位）/ Empty（零卡且已加载完）/ Failed。
 *
 * 为什么失败态不清空已有卡：加载失败只是这一页没回来，首屏已展示的卡必须保留；
 * 清空即制造空白态，判 FAIL。
 */
sealed interface FeedHostState {

    /** 卡流齐备，无换位 / 截断支路。 */
    data class Ready(
        val snapshot: FeedState,
    ) : FeedHostState

    /** 发生过同类换位或高度截断；[reordered] / [clipped] 为累计计数。 */
    data class Degraded(
        val snapshot: FeedState,
        val reordered: Int,
        val clipped: Int,
    ) : FeedHostState

    /** 零卡且已加载完：数据链路正常，只是没有可展示卡。 */
    data class Empty(
        val snapshot: FeedState,
    ) : FeedHostState

    /** 加载失败：保留已有卡快照，携带可读原因，等待下一次 DataReady / PageLoaded。 */
    data class Failed(
        val reason: String,
        val snapshot: FeedState,
    ) : FeedHostState
}

/** 事件处置标记：PLAIN 常规；CONSUMED 被消费；REJECTED 翻页条件不满足；ILLEGAL 预留。 */
enum class FeedMark {

    PLAIN,
    CONSUMED,
    REJECTED,
    ILLEGAL,
}

/**
 * 状态机回执：下一态 + 标记 + 是否被消费 + 可读原因；被拒时卡流保持原样。
 *
 * @property consumed true = 事件被卡流合法消费；false = 未消费（拦截）。
 */
data class FeedResult(
    val state: FeedHostState,
    val mark: FeedMark,
    val consumed: Boolean,
    val reason: String?,
)

/**
 * 发现页卡流状态机（纯 JVM，无渲染、无持久化）。
 *
 * 迁移口径（对应派单 §4 判据）：
 * - 同 id 只保留首次出现；同类连续不超过 2 张，超限与后续第一张异类卡换位。
 * - 每页 8 张；LoadMore 仅 hasMore && !loading 生效；空页 hasMore=false。
 * - 每页高度合计上限 4000；超预算从尾部截断，被截卡留到下一页不丢弃。
 * - DataMissing 保留已有卡、loading=false，进 Failed。
 */
class DiscoverFeedHost {

    private val known = LinkedHashMap<String, FeedCard>()
    private val order = mutableListOf<String>()
    private var visibleCount = 0
    private var page = 0
    private var hasMore = true
    private var loading = false
    private var degraded = false
    private var reason: String? = null
    private val recorder = DiscoverFeedStatsRecorder()

    /** 上一轮填充被高度预算截断、留待下一页补回的卡 id（页容量积压卡不计入本表）。 */
    private val budgetClipped = mutableListOf<String>()

    /** 投递一个卡流事件，返回迁移回执。 */
    fun accept(event: FeedEvent): FeedResult {
        recorder.recordEvent()
        return when (event) {
            is FeedEvent.DataReady -> onDataReady(event.cards)
            is FeedEvent.DataMissing -> onDataMissing(event.reason)
            FeedEvent.LoadMore -> onLoadMore()
            is FeedEvent.PageLoaded -> onPageLoaded(event.cards)
            FeedEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DiscoverFeedStats = recorder.snapshot()

    private fun onDataReady(cards: List<FeedCard>): FeedResult {
        known.clear()
        order.clear()
        visibleCount = 0
        page = 0
        hasMore = true
        loading = false
        degraded = false
        reason = null
        ingest(cards)
        page = 1
        budgetClipped.clear()
        fillPage()
        resolve()
        return FeedResult(state(), FeedMark.PLAIN, true, null)
    }

    private fun onDataMissing(missingReason: String): FeedResult {
        reason = missingReason
        loading = false
        resolve()
        return FeedResult(state(), FeedMark.PLAIN, true, missingReason)
    }

    private fun onLoadMore(): FeedResult {
        if (!hasMore || loading) {
            recorder.recordRejected()
            resolve()
            return FeedResult(state(), FeedMark.REJECTED, false, "翻页条件不满足")
        }
        loading = true
        resolve()
        return FeedResult(state(), FeedMark.CONSUMED, true, null)
    }

    private fun onPageLoaded(cards: List<FeedCard>): FeedResult {
        loading = false
        if (cards.isEmpty()) {
            // 空页：只补回上一轮被高度预算截断的卡；页容量积压卡留下一页，不重复倒回可见切片。
            refillClipped()
            resolve()
            return FeedResult(state(), FeedMark.PLAIN, true, null)
        }
        reason = null
        ingest(cards)
        page += 1
        fillPage()
        resolve()
        return FeedResult(state(), FeedMark.CONSUMED, true, null)
    }

    private fun onReset(): FeedResult {
        known.clear()
        order.clear()
        visibleCount = 0
        page = 0
        hasMore = true
        loading = false
        degraded = false
        reason = null
        budgetClipped.clear()
        resolve()
        return FeedResult(state(), FeedMark.PLAIN, true, null)
    }

    /** 摄入一批卡：先去重，再做确定性同类换位。 */
    private fun ingest(cards: List<FeedCard>) {
        for (card in cards) {
            if (known.containsKey(card.id)) {
                recorder.recordDeduped()
                continue
            }
            known[card.id] = card
            order.add(card.id)
        }
        val swaps = reorderPass()
        repeat(swaps) { recorder.recordReordered() }
        if (swaps > 0) degraded = true
    }

    /** 同类三连：第三张与后续第一张异类卡换位；无异类可换则原样保留。确定性单遍扫描。 */
    private fun reorderPass(): Int {
        var swaps = 0
        var i = 2
        while (i < order.size) {
            val kind = known[order[i]]!!.kind
            if (known[order[i - 1]]!!.kind == kind && known[order[i - 2]]!!.kind == kind) {
                var j = i + 1
                while (j < order.size && known[order[j]]!!.kind == kind) j++
                if (j < order.size) {
                    val tmp = order[i]
                    order[i] = order[j]
                    order[j] = tmp
                    swaps++
                }
            }
            i++
        }
        return swaps
    }

    /** 按页容量与高度预算填充可见切片；超预算的卡留在待下一页，不丢弃。 */
    private fun fillPage() {
        var added = 0
        var windowHeight = 0
        var i = visibleCount
        budgetClipped.clear()
        while (i < order.size && added < PAGE_SIZE) {
            val card = known[order[i]]!!
            if (windowHeight > 0 && windowHeight + card.heightPx > HEIGHT_BUDGET) {
                recorder.recordClipped()
                degraded = true
                // 预算截断点之后的尾部卡均为被截卡，空页回流时补回；页容量积压卡不在此列。
                budgetClipped.addAll(order.subList(i, order.size))
                break
            }
            windowHeight += card.heightPx
            added++
            i++
        }
        visibleCount = i
        hasMore = visibleCount < order.size
    }

    /**
     * 空页回流：仅把上一轮被高度预算截断的卡补回可见切片（判据④，不丢弃）；
     * 页容量积压卡属于下一页，不随空页倒回当前切片（判据③ 每页 8 张）。
     */
    private fun refillClipped() {
        if (budgetClipped.isEmpty()) return
        var added = visibleCount
        var windowHeight = 0
        var i = visibleCount
        for (clippedId in budgetClipped) {
            if (added >= PAGE_SIZE) break
            val card = known[clippedId]!!
            if (windowHeight > 0 && windowHeight + card.heightPx > HEIGHT_BUDGET) break
            windowHeight += card.heightPx
            added++
            i++
        }
        visibleCount = i
        budgetClipped.clear()
        hasMore = visibleCount < order.size
    }

    private fun visibleCards(): List<FeedCard> =
        order.take(visibleCount).map { known[it]!! }

    private fun snapshot(): FeedState = FeedState(visibleCards(), page, hasMore, loading)

    private var resolved: FeedHostState = FeedHostState.Empty(
        FeedState(emptyList(), 0, true, false),
    )

    private fun resolve() {
        val snap = snapshot()
        resolved = when {
            reason != null -> FeedHostState.Failed(reason!!, snap)
            visibleCount == 0 && !hasMore -> FeedHostState.Empty(snap)
            degraded -> FeedHostState.Degraded(
                snap,
                recorder.snapshot().reordered,
                recorder.snapshot().clipped,
            )
            else -> FeedHostState.Ready(snap)
        }
    }

    private fun state(): FeedHostState = resolved

    private companion object {

        /** 每页卡片上限。 */
        const val PAGE_SIZE = 8

        /** 每页高度预算（px）。 */
        const val HEIGHT_BUDGET = 4000
    }
}
