# core / host/inkcinnabar 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkcinnabarHost` class，`core/host/inkcinnabar/InkcinnabarHost.kt:17`，文件 243 行 —— 辰砂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度与时长 钳制、朱光明艳折算与发暗判定收口在本类，接线侧只能发事件不
- `CinnabarSpec` data class，`core/host/inkcinnabar/InkcinnabarModel.kt:14`，文件 73 行 ⚠同名2处 —— 辰砂墨规格（不可变，外部只读）。 @property purityRatio 辰砂纯度，钳到 [0, 1]（判据①）。 @property 
- `CinnabarState` data class，`core/host/inkcinnabar/InkcinnabarModel.kt:26`，文件 73 行 ⚠同名2处 —— 辰砂墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设纯度时纯度取下限、时长取下限（判据⑥ Empty）。 @p
- `InkcinnabarEvent` sealed interface，`core/host/inkcinnabar/InkcinnabarModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，辰砂规则收口在 [InkcinnabarHost]。 *
- `InkcinnabarMark` enum class，`core/host/inkcinnabar/InkcinnabarModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发暗  同参幂等  拒入  非法输入进 Failed。 *
- `InkcinnabarStage` enum class，`core/host/inkcinnabar/InkcinnabarModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  darkened） Empty（未设纯度） Failed。 *
- `InkcinnabarStats` data class，`core/host/inkcinnabar/InkcinnabarStats.kt:12`，文件 36 行 —— 辰砂墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
