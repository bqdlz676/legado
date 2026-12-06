# core / host/inkwalnut 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkwalnutHost` class，`core/host/inkwalnut/InkwalnutHost.kt:17`，文件 255 行 —— 胡桃墨皮状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，果壳量  压榨力钳制、 醇厚度折算与焦糊判定收口在本类，接线侧只能发
- `WalnutSpec` data class，`core/host/inkwalnut/InkwalnutModel.kt:14`，文件 73 行 —— 胡桃墨皮规格（不可变，外部只读）。 @property hullWeightG 果壳量（克），钳到 [0, 200]（判据①）。 @prop
- `WalnutState` data class，`core/host/inkwalnut/InkwalnutModel.kt:26`，文件 73 行 —— 胡桃墨皮状态快照（不可变，外部只读）。 @property spec 当前胡桃墨皮规格；未设果壳时果壳量恒 0、压榨力恒 0（判据⑥ Emp
- `InkwalnutEvent` sealed interface，`core/host/inkwalnut/InkwalnutModel.kt:33`，文件 73 行 —— 事件封闭集合：胡桃墨皮发动作，果壳量  压榨力规则收口在 [InkwalnutHost]。 *
- `InkwalnutMark` enum class，`core/host/inkwalnut/InkwalnutModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  焦糊  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkwalnutStage` enum class，`core/host/inkwalnut/InkwalnutModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  scorched） Empty（未设果壳） Failed。 *
- `InkwalnutStats` data class，`core/host/inkwalnut/InkwalnutStats.kt:12`，文件 36 行 —— 胡桃墨皮统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
