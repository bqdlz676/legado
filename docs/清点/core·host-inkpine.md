# core / host/inkpine 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpineHost` class，`core/host/inkpine/InkpineHost.kt:24`，文件 237 行 —— 墨松状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，苍劲度折算与 僵硬判定、钳制回落规则收口在本类，接线侧只能发事件不能就地
- `PineSpec` data class，`core/host/inkpine/InkpineModel.kt:15`，文件 75 行 —— 墨松规格（不可变，外部只读）。 @property branchLayers 枝层数，钳到 [2,9]，越界计 clamped（判据①）。 
- `PineState` data class，`core/host/inkpine/InkpineModel.kt:27`，文件 75 行 —— 墨松状态快照（不可变，外部只读）。 @property spec 当前枝层数与墨枯度；未设枝层时为 Empty（判据⑥）。 @propert
- `InkpineEvent` sealed interface，`core/host/inkpine/InkpineModel.kt:34`，文件 75 行 —— 事件封闭集合：设枝层数  设墨枯度  复位；钳制、僵硬与幂等规则收口在 [InkpineHost]。 *
- `InkpineMark` enum class，`core/host/inkpine/InkpineModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  枝层或枯度钳制  僵硬触发  连续相同幂等  拒入  非法输入。 *
- `InkpineStage` enum class，`core/host/inkpine/InkpineModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  rigid） Empty（未设枝层） Failed。 *
- `InkpineStats` data class，`core/host/inkpine/InkpineStats.kt:13`，文件 39 行 —— 墨松统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
