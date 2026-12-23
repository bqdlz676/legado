# core / host/inklacquer 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InklacquerHost` class，`core/host/inklacquer/InklacquerHost.kt:23`，文件 233 行 —— 墨漆面状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，面光  再磨 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改
- `LacquerSpec` data class，`core/host/inklacquer/InklacquerModel.kt:15`，文件 75 行 —— 漆面规格（不可变，外部只读）。 @property coatCount 涂层数，钳到 [0,9]，越界计 clamped（判据①）。 @pr
- `LacquerState` data class，`core/host/inklacquer/InklacquerModel.kt:27`，文件 75 行 —— 漆面状态快照（不可变，外部只读）。 @property spec 当前涂层数与水磨次数；未设涂层时为 Empty（判据⑥）。 @proper
- `InklacquerEvent` sealed interface，`core/host/inklacquer/InklacquerModel.kt:34`，文件 75 行 —— 事件封闭集合：设涂层  设水磨  复位；钳制、再磨与幂等规则收口在 [InklacquerHost]。 *
- `InklacquerMark` enum class，`core/host/inklacquer/InklacquerModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  涂层或水磨钳制  再磨触发  连续相同幂等  拒入  非法输入。 *
- `InklacquerStage` enum class，`core/host/inklacquer/InklacquerModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  polishAgain） Empty（未设涂层） Failed。 *
- `InklacquerStats` data class，`core/host/inklacquer/InklacquerStats.kt:13`，文件 39 行 —— 墨漆面统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
