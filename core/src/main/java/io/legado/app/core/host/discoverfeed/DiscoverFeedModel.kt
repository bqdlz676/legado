package io.legado.app.core.host.discoverfeed

/**
 * 发现页卡流状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的枚举、快照与事件封闭集合，不引用其他 host 包（siblingFree）。
 *
 * 设计边界：本文件只描述「卡是什么、事件是什么」，去重、同类限流换位、分页与
 * 高度预算收口在 [DiscoverFeedHost]；渲染层只消费快照。
 */

/** 卡流六类：史话 / 文物 / 人物 / 舆图 / 名句 / 合集。 */
enum class CardKind {

    HISTORY,
    RELIC,
    PERSON,
    MAP,
    QUOTE,
    COLLECTION,
}

/**
 * 一张发现页卡片（状态机输入记录）。
 *
 * @property id 卡唯一标识；同 id 只保留首次出现。
 * @property kind 卡类别；连续同类不超过 2 张，超限换位。
 * @property heightPx 卡片高度（px）；每页合计受高度预算约束。
 */
data class FeedCard(
    val id: String,
    val kind: CardKind,
    val heightPx: Int,
)

/**
 * 卡流只读快照（不可变，外部只读）。
 *
 * @property cards 当前可见卡片；加载失败时保留已有卡，不清空。
 * @property page 已加载页数；PageLoaded 后 +1。
 * @property hasMore 是否还有下一页；空页后置 false。
 * @property loading 是否正在加载；DataMissing 后置 false。
 */
data class FeedState(
    val cards: List<FeedCard>,
    val page: Int,
    val hasMore: Boolean,
    val loading: Boolean,
)

/** 事件封闭集合：上层把数据源与翻页操作翻译成这些事件，迁移规则收口在 [DiscoverFeedHost]。 */
sealed interface FeedEvent {

    /** 首屏数据就绪；替换内部全量卡流。 */
    data class DataReady(
        val cards: List<FeedCard>,
    ) : FeedEvent

    /** 加载失败：保留已有卡，loading=false，进 Failed，携带原因。 */
    data class DataMissing(
        val reason: String,
    ) : FeedEvent

    /** 翻页加载更多；仅 hasMore && !loading 时生效。 */
    data object LoadMore : FeedEvent

    /** 下一页回流卡片；空页则 hasMore=false。 */
    data class PageLoaded(
        val cards: List<FeedCard>,
    ) : FeedEvent

    /** 复位：page 0、hasMore true、cards 空。 */
    data object Reset : FeedEvent
}
