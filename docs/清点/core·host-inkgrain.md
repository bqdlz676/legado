# core / host/inkgrain 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkgrainHost` class，`core/host/inkgrain/InkgrainHost.kt:23`，文件 242 行 —— 墨纹粒状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颗粒粗细  晕散公式与钳制回落规则收口在本类，接线侧只能发事件不能就地
- `GrainSpec` data class，`core/host/inkgrain/InkgrainModel.kt:15`，文件 75 行 ⚠同名2处 —— 墨纹粒规格（不可变，外部只读）。 @property inkLoad 墨量，钳到 [0,1]，越界计 clamped（判据①）。 @prop
- `GrainState` data class，`core/host/inkgrain/InkgrainModel.kt:27`，文件 75 行 ⚠同名2处 —— 墨纹粒状态快照（不可变，外部只读）。 @property spec 当前墨量与纸纹密度；未设墨量时为 Empty（判据⑥）。 @proper
- `InkgrainEvent` sealed interface，`core/host/inkgrain/InkgrainModel.kt:34`，文件 75 行 —— 事件封闭集合：设墨量  设纸纹  复位；钳制、晕散与幂等规则收口在 [InkgrainHost]。 *
- `InkgrainMark` enum class，`core/host/inkgrain/InkgrainModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  墨量或纸纹钳制  晕散触发  连续相同幂等  拒入  非法输入。 *
- `InkgrainStage` enum class，`core/host/inkgrain/InkgrainModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  blooming） Empty（未设墨量） Failed。 *
- `InkgrainStats` data class，`core/host/inkgrain/InkgrainStats.kt:13`，文件 39 行 —— 墨纹粒统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
