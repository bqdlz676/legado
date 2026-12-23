# core / host/shelfsima 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfsimaHost` class，`core/host/shelfsima/ShelfsimaHost.kt:24`，文件 238 行 —— 反曲线脚状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，冠部收束  崩边公式与钳制回落规则收口在本类， 接线侧只能发事件
- `SimaSpec` data class，`core/host/shelfsima/ShelfsimaModel.kt:16`，文件 76 行 —— 角线规格（不可变，外部只读）。 @property concaveDepthMm 上凹弧深（mm），钳到 [3, 45]，越界计 clamp
- `SimaState` data class，`core/host/shelfsima/ShelfsimaModel.kt:28`，文件 76 行 —— 角线状态快照（不可变，外部只读）。 @property spec 当前弧深与过渡厚度；未设弧深时为 Empty（判据⑥）。 @propert
- `ShelfsimaEvent` sealed interface，`core/host/shelfsima/ShelfsimaModel.kt:35`，文件 76 行 —— 事件封闭集合：设弧深  设过渡厚度  复位；钳制、崩边与幂等规则收口在 [ShelfsimaHost]。 *
- `ShelfsimaMark` enum class，`core/host/shelfsima/ShelfsimaModel.kt:48`，文件 76 行 —— 本包内收口标记：常规接受  弧深或厚度钳制  崩边触发  连续相同幂等  拒入  非法输入。 *
- `ShelfsimaStage` enum class，`core/host/shelfsima/ShelfsimaModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  chipped） Empty（未设弧深） Failed。 *
- `ShelfsimaStats` data class，`core/host/shelfsima/ShelfsimaStats.kt:14`，文件 40 行 —— 反曲线脚统计只读快照。 为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；适用条件：后续壳层 接线观测打点只消费 [snapsh
