# core / host/inkblossom 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkblossomHost` class，`core/host/inkblossom/InkblossomHost.kt:24`，文件 244 行 —— 墨花状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花瓣数与墨晕钳制、 绽势折算与漶漫判定收口在本类，接线侧只能发事件不能就
- `BlossomSpec` data class，`core/host/inkblossom/InkblossomModel.kt:14`，文件 73 行 —— 墨花规格（不可变，外部只读）。 @property petalCount 花瓣数，钳到 [3, 20]（判据①）。 @property in
- `BlossomState` data class，`core/host/inkblossom/InkblossomModel.kt:26`，文件 73 行 —— 墨花状态快照（不可变，外部只读）。 @property spec 当前墨花规格；未设花瓣时花瓣数 3、墨晕 0（判据⑥ Empty 口径）。
- `InkblossomEvent` sealed interface，`core/host/inkblossom/InkblossomModel.kt:33`，文件 73 行 —— 事件封闭集合：墨花侧发动作，绽势规则收口在 [InkblossomHost]。 *
- `InkblossomMark` enum class，`core/host/inkblossom/InkblossomModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  漶漫  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkblossomStage` enum class，`core/host/inkblossom/InkblossomModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  smeared） Empty（未设花瓣） Failed。 *
- `InkblossomStats` data class，`core/host/inkblossom/InkblossomStats.kt:12`，文件 36 行 —— 墨花统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
