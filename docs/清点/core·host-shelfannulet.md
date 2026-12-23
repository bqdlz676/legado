# core / host/shelfannulet 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfannuletHost` class，`core/host/shelfannulet/ShelfannuletHost.kt:17`，文件 249 行 —— 书架小圆环饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，环数钳制、 匀净折算与缺环判定收口在本类，接线侧只能发事件不能就
- `AnnuletSpec` data class，`core/host/shelfannulet/ShelfannuletModel.kt:14`，文件 73 行 —— 环饰规格（不可变，外部只读）。 @property ringCount 环数，钳到 [2, 40]（判据①）。 @property spac
- `AnnuletState` data class，`core/host/shelfannulet/ShelfannuletModel.kt:26`，文件 73 行 —— 环饰状态快照（不可变，外部只读）。 @property spec 当前环饰规格；未设环数时环数恒 0、间距恒 0f（判据⑥ Empty 口径
- `ShelfannuletEvent` sealed interface，`core/host/shelfannulet/ShelfannuletModel.kt:33`，文件 73 行 —— 事件封闭集合：书架小圆环饰发动作，匀净折算与缺环判定收口在 [ShelfannuletHost]。 *
- `ShelfannuletMark` enum class，`core/host/shelfannulet/ShelfannuletModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  缺环  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfannuletStage` enum class，`core/host/shelfannulet/ShelfannuletModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  missing） Empty（未设环数） Failed。 *
- `ShelfannuletStats` data class，`core/host/shelfannulet/ShelfannuletStats.kt:12`，文件 36 行 —— 书架小圆环饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
