# core / host/discoverfeed 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `FeedHostState` sealed interface，`core/host/discoverfeed/DiscoverFeedHost.kt:15`，文件 252 行 —— 发现页卡流宿主四态：Ready  Degraded（有截断或换位） Empty（零卡且已加载完） Failed。 为什么失败态不清空已有卡：
- `FeedMark` enum class，`core/host/discoverfeed/DiscoverFeedHost.kt:42`，文件 252 行 —— 事件处置标记：PLAIN 常规；CONSUMED 被消费；REJECTED 翻页条件不满足；ILLEGAL 预留。 *
- `FeedResult` data class，`core/host/discoverfeed/DiscoverFeedHost.kt:55`，文件 252 行 —— 状态机回执：下一态 + 标记 + 是否被消费 + 可读原因；被拒时卡流保持原样。 @property consumed true = 事件被
- `DiscoverFeedHost` class，`core/host/discoverfeed/DiscoverFeedHost.kt:71`，文件 252 行 —— 发现页卡流状态机（纯 JVM，无渲染、无持久化）。 迁移口径（对应派单 §4 判据）： - 同 id 只保留首次出现；同类连续不超过 2 张
- `CardKind` enum class，`core/host/discoverfeed/DiscoverFeedModel.kt:12`，文件 74 行 —— 卡流六类：史话  文物  人物  舆图  名句  合集。 *
- `FeedCard` data class，`core/host/discoverfeed/DiscoverFeedModel.kt:29`，文件 74 行 —— 一张发现页卡片（状态机输入记录）。 @property id 卡唯一标识；同 id 只保留首次出现。 @property kind 卡类别；
- `FeedState` data class，`core/host/discoverfeed/DiscoverFeedModel.kt:43`，文件 74 行 —— 卡流只读快照（不可变，外部只读）。 @property cards 当前可见卡片；加载失败时保留已有卡，不清空。 @property pag
- `FeedEvent` sealed interface，`core/host/discoverfeed/DiscoverFeedModel.kt:51`，文件 74 行 —— 事件封闭集合：上层把数据源与翻页操作翻译成这些事件，迁移规则收口在 [DiscoverFeedHost]。 *
- `DiscoverFeedStats` data class，`core/host/discoverfeed/DiscoverFeedStats.kt:11`，文件 73 行 —— 发现页卡流统计只读快照（累计计数，不参与状态判定）。 口径（对齐派单 §5 统计契约，按本包取子集）： 事件总数 = Host 收到的每一条
- `DiscoverFeedStatsRecorder` class，`core/host/discoverfeed/DiscoverFeedStats.kt:36`，文件 73 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
