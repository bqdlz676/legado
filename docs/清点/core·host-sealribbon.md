# core / host/sealribbon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `SealribbonHost` class，`core/host/sealribbon/SealribbonHost.kt:24`，文件 202 行 —— 印绶状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① weightG 钳到 [5, 120] g，越界计 clamp
- `RibbonDrop` data class，`core/host/sealribbon/SealribbonModel.kt:19`，文件 76 行 —— 绶带垂坠快照（不可变，外部只读）。 @property weightG 印章重量（g），钳到 [5, 120]（判据①）。 @propert
- `SealribbonState` data class，`core/host/sealribbon/SealribbonModel.kt:31`，文件 76 行 —— 印绶状态快照（不可变，外部只读）。 @property drop 归一化之后的垂坠数据。 @property anchored 当前是否悬挂
- `SealribbonEvent` sealed interface，`core/host/sealribbon/SealribbonModel.kt:37`，文件 76 行 —— 事件封闭集合：挂印  计时长  解绶  复位；迁移规则收口在 [SealribbonHost]。 *
- `SealribbonMark` enum class，`core/host/sealribbon/SealribbonModel.kt:52`，文件 76 行 —— 处置标记：常规接受  重量钳制  拒入  未悬挂空转  已解绶。 *
- `SealribbonStage` enum class，`core/host/sealribbon/SealribbonModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded(有 clamped)  Empty(未悬挂)  Failed(携带 reason)。 *
- `SealribbonStats` data class，`core/host/sealribbon/SealribbonStats.kt:11`，文件 35 行 —— 印绶统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 =
