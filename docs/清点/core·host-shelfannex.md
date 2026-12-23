# core / host/shelfannex 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfannexHost` class，`core/host/shelfannex/ShelfannexHost.kt:23`，文件 235 行 —— 副册侧栏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，宽度钳制  自动折叠  折叠归零规则收口在本类，接线侧只能发事件不能
- `AnnexSpec` data class，`core/host/shelfannex/ShelfannexModel.kt:14`，文件 64 行 —— 副册规格（不可变，外部只读）。 @property annexCount 副册（待读  想读）数量；≤ 0 视为无副册落 Empty（判据①
- `AnnexState` data class，`core/host/shelfannex/ShelfannexModel.kt:26`，文件 64 行 —— 副册侧栏状态快照（不可变，外部只读）。 @property spec 当前副册规格；未收到副册数量时为 Empty（判据⑥）。 @prope
- `ShelfannexEvent` sealed interface，`core/host/shelfannex/ShelfannexModel.kt:33`，文件 64 行 —— 事件封闭集合：副册侧栏发动作，不可用拒入  宽度钳制  自动折叠规则收口在 [ShelfannexHost]。 *
- `ShelfannexMark` enum class，`core/host/shelfannex/ShelfannexModel.kt:49`，文件 64 行 —— 本包内收口标记：常规接受  宽度钳制  不可用拒入  自动折叠  折叠归零。 *
- `ShelfannexStage` enum class，`core/host/shelfannex/ShelfannexModel.kt:58`，文件 64 行 —— 宿主四态：Ready  Degraded（有 clamped  autoCollapsed） Empty（无副册） Failed。 *
- `ShelfannexStats` data class，`core/host/shelfannex/ShelfannexStats.kt:12`，文件 36 行 —— 副册侧栏统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
