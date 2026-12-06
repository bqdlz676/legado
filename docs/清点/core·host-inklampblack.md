# core / host/inklampblack 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InklampblackHost` class，`core/host/inklampblack/InklampblackHost.kt:23`，文件 258 行 —— 灯黑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，烟炱  灯芯钳制、 黑度折算与泛蓝判定收口在本类，接线侧只能发事件不能就
- `LampblackSpec` data class，`core/host/inklampblack/InklampblackModel.kt:14`，文件 73 行 —— 灯黑规格（不可变，外部只读）。 @property sootGrams 烟炱收集量（克），钳到 [0, 50]（判据①）。 @propert
- `LampblackState` data class，`core/host/inklampblack/InklampblackModel.kt:26`，文件 73 行 —— 灯黑状态快照（不可变，外部只读）。 @property spec 当前灯黑规格；未设烟炱时烟炱恒 0、灯芯恒 1（判据⑥ Empty 口径）
- `InklampblackEvent` sealed interface，`core/host/inklampblack/InklampblackModel.kt:33`，文件 73 行 —— 事件封闭集合：灯黑发动作，黑度与泛蓝规则收口在 [InklampblackHost]。 *
- `InklampblackMark` enum class，`core/host/inklampblack/InklampblackModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  泛蓝  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InklampblackStage` enum class，`core/host/inklampblack/InklampblackModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blueCast） Empty（未设烟炱） Failed。 *
- `InklampblackStats` data class，`core/host/inklampblack/InklampblackStats.kt:12`，文件 36 行 —— 灯黑统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
