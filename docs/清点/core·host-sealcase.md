# core / host/sealcase 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `SealcaseHost` class，`core/host/sealcase/SealcaseHost.kt:23`，文件 201 行 —— 印匣抽屉状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① sealName 空白兜底为「无名章」，计 filled。
- `SealSlot` data class，`core/host/sealcase/SealcaseModel.kt:15`，文件 75 行 ⚠同名2处 —— 匣内一枚印章（不可变，外部只读）。 @property index 匣内隔层序号；同序号重复只保留先到者（判据③）。 @property s
- `SealcaseState` data class，`core/host/sealcase/SealcaseModel.kt:27`，文件 75 行 —— 印匣状态快照（不可变，外部只读）。 @property slots 当前归一化后的印章清单。 @property opened 印匣抽屉是否
- `SealcaseEvent` sealed interface，`core/host/sealcase/SealcaseModel.kt:33`，文件 75 行 —— 事件封闭集合：印章清单就绪、开合匣盖、复位；迁移规则收口在 [SealcaseHost]。 *
- `SealcaseMark` enum class，`core/host/sealcase/SealcaseModel.kt:45`，文件 75 行 —— 处置标记：常规接受  空白名兜底  尺寸钳制  同序号去重  超量截断  拒入  非法输入。 *
- `SealcaseStage` enum class，`core/host/sealcase/SealcaseModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded(有 filledclampeddedupedtrimmed)  Empty(无印)  Failed
- `SealcaseStats` data class，`core/host/sealcase/SealcaseStats.kt:12`，文件 40 行 —— 印匣统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 =
