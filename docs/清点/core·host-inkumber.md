# core / host/inkumber 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkumberHost` class，`core/host/inkumber/InkumberHost.kt:23`，文件 255 行 —— 赭土状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铁比  温度钳制、 沉稳折算与发灰判定收口在本类，接线侧只能发事件不能就
- `UmberSpec` data class，`core/host/inkumber/InkumberModel.kt:14`，文件 73 行 —— 赭土规格（不可变，外部只读）。 @property ironRatio 铁锰比例，钳到 [0, 1]（判据①）。 @property cal
- `UmberState` data class，`core/host/inkumber/InkumberModel.kt:26`，文件 73 行 —— 赭土状态快照（不可变，外部只读）。 @property spec 当前赭土规格；未设铁比时铁比恒 0、温度恒 100（判据⑥ Empty 口
- `InkumberEvent` sealed interface，`core/host/inkumber/InkumberModel.kt:33`，文件 73 行 —— 事件封闭集合：赭土发动作，沉稳规则收口在 [InkumberHost]。 *
- `InkumberMark` enum class，`core/host/inkumber/InkumberModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkumberStage` enum class，`core/host/inkumber/InkumberModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  ashen） Empty（未设铁比） Failed。 *
- `InkumberStats` data class，`core/host/inkumber/InkumberStats.kt:12`，文件 36 行 —— 赭土统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
