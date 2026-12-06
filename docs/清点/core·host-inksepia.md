# core / host/inksepia 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InksepiaHost` class，`core/host/inksepia/InksepiaHost.kt:24`，文件 265 行 —— 墨褐状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨量  温度钳制、 褐调稳度折算与褪色判定收口在本类，接线侧只能发事件不
- `SepiaSpec` data class，`core/host/inksepia/InksepiaModel.kt:14`，文件 73 行 ⚠同名2处 —— 墨褐规格（不可变，外部只读）。 @property sepiaMl 乌贼墨量（毫升），钳到 [0, 50]（判据①）。 @property 
- `SepiaState` data class，`core/host/inksepia/InksepiaModel.kt:26`，文件 73 行 ⚠同名2处 —— 墨褐状态快照（不可变，外部只读）。 @property spec 当前墨褐规格；未设墨量时墨量恒下限 0、温度恒下限 -10（判据⑥ Emp
- `InksepiaEvent` sealed interface，`core/host/inksepia/InksepiaModel.kt:33`，文件 73 行 —— 事件封闭集合：墨褐发动作，墨量  温度规则收口在 [InksepiaHost]。 *
- `InksepiaMark` enum class，`core/host/inksepia/InksepiaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  褪色  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InksepiaStage` enum class，`core/host/inksepia/InksepiaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  faded） Empty（未设墨量） Failed。 *
- `InksepiaStats` data class，`core/host/inksepia/InksepiaStats.kt:12`，文件 36 行 —— 墨褐统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
