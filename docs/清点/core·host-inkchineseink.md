# core / host/inkchineseink 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkchineseinkHost` class，`core/host/inkchineseink/InkchineseinkHost.kt:23`，文件 256 行 —— 中国墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，松烟  胶浓钳制、 沉静折算与滞笔判定收口在本类，接线侧只能发事件不能
- `ChineseinkSpec` data class，`core/host/inkchineseink/InkchineseinkModel.kt:14`，文件 73 行 —— 中国墨规格（不可变，外部只读）。 @property sootRatio 松烟比例，钳到 [0, 1]（判据①）。 @property gl
- `ChineseinkState` data class，`core/host/inkchineseink/InkchineseinkModel.kt:26`，文件 73 行 —— 中国墨状态快照（不可变，外部只读）。 @property spec 当前墨规格；未设松烟时比例恒 0、胶浓恒 0（判据⑥ Empty 口径）
- `InkchineseinkEvent` sealed interface，`core/host/inkchineseink/InkchineseinkModel.kt:33`，文件 73 行 —— 事件封闭集合：中国墨发动作，研墨规则收口在 [InkchineseinkHost]。 *
- `InkchineseinkMark` enum class，`core/host/inkchineseink/InkchineseinkModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  滞笔  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkchineseinkStage` enum class，`core/host/inkchineseink/InkchineseinkModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sluggish） Empty（未设松烟） Failed。 *
- `InkchineseinkStats` data class，`core/host/inkchineseink/InkchineseinkStats.kt:12`，文件 36 行 —— 中国墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
