# core / host/moonphase 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MoonphaseHost` class，`core/host/moonphase/MoonphaseHost.kt:23`，文件 174 行 —— 月相状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，月龄推算与盈亏判定收口在本类，接线侧只能发事件不能就地改状态； 适用
- `MoonSpec` data class，`core/host/moonphase/MoonphaseModel.kt:14`，文件 65 行 —— 日期索引规格（不可变快照，外部只读）。 @property dayIndex 相对朔望月周期的日索引（≥0）；由事件携带，Host 不取系统
- `MoonState` data class，`core/host/moonphase/MoonphaseModel.kt:24`，文件 65 行 —— 月相状态快照。 @property spec 当前日期索引规格。 @property ageDays 月龄（天），归一到 [0, 29]。 
- `MoonphaseEvent` sealed interface，`core/host/moonphase/MoonphaseModel.kt:32`，文件 65 行 —— 事件封闭集合：日期侧发动作，迁移规则收口在 [MoonphaseHost]。 *
- `MoonphaseRole` enum class，`core/host/moonphase/MoonphaseModel.kt:41`，文件 65 行 —— 本包内收口标记：常规接受  输入被拒  新月  满月  幂等无新状态。 *
- `MoonphaseStage` enum class，`core/host/moonphase/MoonphaseModel.kt:59`，文件 65 行 —— 宿主四态：Ready  Degraded（有 newMoon  fullMoon） Empty（未设日） Failed（携带 reason）
- `MoonphaseStats` data class，`core/host/moonphase/MoonphaseStats.kt:11`，文件 35 行 —— 月相统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 =
