# core / host/shelfmoulding 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfmouldingHost` class，`core/host/shelfmoulding/ShelfmouldingHost.kt:20`，文件 255 行 —— 线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度  道数钳制、 起伏折算与成线脚判定收口在本类，接线侧只能发事件不能
- `MouldingSpec` data class，`core/host/shelfmoulding/ShelfmouldingModel.kt:23`，文件 88 行 —— 线脚规格（不可变，外部只读）。 @property profileDepth 起线深度，取值 [0, 1]：0 为平边不起线，1 为最深线脚
- `MouldingState` data class，`core/host/shelfmoulding/ShelfmouldingModel.kt:35`，文件 88 行 —— 线脚状态快照（不可变，外部只读）。 @property spec 当前规格（钳后取值）；未发事件时为构造基线。 @property reli
- `MouldingEvent` sealed interface，`core/host/shelfmoulding/ShelfmouldingModel.kt:42`，文件 88 行 —— 事件封闭集合：排版侧发动作，线脚规则收口在 [ShelfmouldingHost]。 *
- `MouldingMark` enum class，`core/host/shelfmoulding/ShelfmouldingModel.kt:58`，文件 88 行 —— 本包内收口标记：常规接受  越界钳制  成线脚  刨平  同参幂等  空态拒入  非法输入。 *
- `MouldingStage` enum class，`core/host/shelfmoulding/ShelfmouldingModel.kt:82`，文件 88 行 —— 宿主四态：Rough（初坯） Planed（刨平未成线） Profiled（成线脚） Reset（已复位）。 *
- `ShelfmouldingStats` data class，`core/host/shelfmoulding/ShelfmouldingStats.kt:14`，文件 68 行 —— 线脚统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离， Host 迁移不读统计；适用条件：后续壳层接线观测打点只消费
