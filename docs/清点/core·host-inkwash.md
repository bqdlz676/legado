# core / host/inkwash 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkwashHost` class，`core/host/inkwash/InkwashHost.kt:23`，文件 238 行 —— 墨洗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数钳制、 氤氲折算与漫漶判定收口在本类，接线侧只能发事件不能就地改状态
- `WashSpec` data class，`core/host/inkwash/InkwashModel.kt:14`，文件 73 行 ⚠同名2处 —— 墨洗规格（不可变，外部只读）。 @property washLayers 水洗层数；钳到 [1, 8]（判据①）。 @property in
- `WashState` data class，`core/host/inkwash/InkwashModel.kt:26`，文件 73 行 ⚠同名2处 —— 墨洗状态快照（不可变，外部只读）。 @property spec 当前墨洗规格；未设层数时常数取下限、渗度 0（判据⑥ Empty 口径）。
- `InkwashEvent` sealed interface，`core/host/inkwash/InkwashModel.kt:33`，文件 73 行 —— 事件封闭集合：墨洗侧发动作，氤氲折算与漫漶判定收口在 [InkwashHost]。 *
- `InkwashMark` enum class，`core/host/inkwash/InkwashModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  漫漶  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkwashStage` enum class，`core/host/inkwash/InkwashModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bled） Empty（未设层数） Failed。 *
- `InkwashStats` data class，`core/host/inkwash/InkwashStats.kt:12`，文件 36 行 —— 墨洗统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
