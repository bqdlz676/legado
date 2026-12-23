# core / host/readseal 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadsealHost` class，`core/host/readseal/ReadsealHost.kt:23`，文件 173 行 —— 读印状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 章数 ≤0 不落印，计 rejected。 - ② 每 3 章
- `SealDot` data class，`core/host/readseal/ReadsealModel.kt:17`，文件 70 行 —— 单枚印位（不可变，外部只读）。 @property index 印位序号，从 0 递增（判据②）。 @property annotated 
- `ReadsealState` data class，`core/host/readseal/ReadsealModel.kt:28`，文件 70 行 —— 读印状态快照（不可变，外部只读）。 @property dots 印位序列；超过 40 枚只保留最后 40 枚（判据⑤）。 @propert
- `ReadsealEvent` sealed interface，`core/host/readseal/ReadsealModel.kt:34`，文件 70 行 —— 事件封闭集合：章节数据就绪、调印距、复位；迁移规则收口在 [ReadsealHost]。 *
- `ReadsealMark` enum class，`core/host/readseal/ReadsealModel.kt:46`，文件 70 行 —— 处置标记：常规接受  印距越界钳制  批注印标  超量裁剪  拒入。 *
- `ReadsealStage` enum class，`core/host/readseal/ReadsealModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded(有 markedclampedtrimmed)  Empty(无章)  Failed(携带 rea
- `ReadsealStats` data class，`core/host/readseal/ReadsealStats.kt:10`，文件 34 行 —— 读印统计只读快照（累计计数，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 章数 ≤0  Failed 挡回；
