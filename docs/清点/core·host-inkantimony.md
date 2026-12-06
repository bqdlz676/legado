# core / host/inkantimony 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkantimonyHost` class，`core/host/inkantimony/InkantimonyHost.kt:24`，文件 228 行 —— 锑黄墨状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，覆盖度  析出公式与钳制回落规则收口在本类， 接线侧只能发事件不能
- `AntimonySpec` data class，`core/host/inkantimony/InkantimonyModel.kt:16`，文件 76 行 —— 锑墨规格（不可变，外部只读）。 @property powderMicron 矿粉细度（微米），钳到 [1, 80]，越界计 clamped
- `AntimonyState` data class，`core/host/inkantimony/InkantimonyModel.kt:28`，文件 76 行 —— 锑墨状态快照（不可变，外部只读）。 @property spec 当前细度与温度；未设矿粉时为 Empty（判据⑥）。 @property 
- `InkantimonyEvent` sealed interface，`core/host/inkantimony/InkantimonyModel.kt:35`，文件 76 行 —— 事件封闭集合：设矿粉细度  设烧成温度  复位；钳制、析出与幂等规则收口在 [InkantimonyHost]。 *
- `InkantimonyMark` enum class，`core/host/inkantimony/InkantimonyModel.kt:48`，文件 76 行 —— 本包内收口标记：常规接受  细度或温度钳制  析出触发  连续相同幂等  拒入  非法输入。 *
- `InkantimonyStage` enum class，`core/host/inkantimony/InkantimonyModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  exuded） Empty（未设矿粉） Failed。 *
- `InkantimonyStats` data class，`core/host/inkantimony/InkantimonyStats.kt:14`，文件 40 行 —— 锑黄墨统计只读快照。 为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；适用条件：后续壳层 接线观测打点只消费 [snapsho
