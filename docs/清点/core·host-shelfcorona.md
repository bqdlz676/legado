# core / host/shelfcorona 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcoronaHost` class，`core/host/shelfcorona/ShelfcoronaHost.kt:15`，文件 207 行 —— 檐冠线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，冠高  齿饰钳制、 轮廓度折算与冠峰判定收口在本类，接线侧只能发事件
- `CoronaSpec` data class，`core/host/shelfcorona/ShelfcoronaModel.kt:14`，文件 76 行 —— 檐冠线脚规格（不可变，外部只读）。 @property crownHeight 冠高归一值，钳到 [0, 1]（判据①）。 @propert
- `CoronaState` data class，`core/host/shelfcorona/ShelfcoronaModel.kt:26`，文件 76 行 —— 檐冠线脚状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property
- `ShelfcoronaEvent` sealed interface，`core/host/shelfcorona/ShelfcoronaModel.kt:33`，文件 76 行 —— 事件封闭集合：檐冠线脚发动作，冠高  齿饰  起线规则收口在 [ShelfcoronaHost]。 *
- `CoronaMark` enum class，`core/host/shelfcorona/ShelfcoronaModel.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  冠峰达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `CoronaStage` enum class，`core/host/shelfcorona/ShelfcoronaModel.kt:70`，文件 76 行 —— 宿主四态：Flat（初始） Rising（已调参未达冠峰） Crowned（起线成峰） Reset（已复位）。 *
- `ShelfcoronaStats` data class，`core/host/shelfcorona/ShelfcoronaStats.kt:13`，文件 69 行 —— 檐冠线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
