# core / host/notifybadge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `NotifyBadgeHost` class，`core/host/notifybadge/NotifyBadgeHost.kt:23`，文件 157 行 —— 通知角标状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 计数钳到 [0, cap]，超 cap 存 cap、文案出「c
- `BadgeKind` enum class，`core/host/notifybadge/NotifyBadgeModel.kt:20`，文件 119 行 —— 角标形态：无  红点  计数  更新提示。 *
- `BadgeState` data class，`core/host/notifybadge/NotifyBadgeModel.kt:42`，文件 119 行 —— 角标快照（不可变，外部只读）。 @property kind 当前角标形态。 @property count 当前计数（已钳到 [0, ca
- `NotifyBadgeEvent` sealed interface，`core/host/notifybadge/NotifyBadgeModel.kt:73`，文件 119 行 —— 通知角标事件封闭集合：迁移规则收口在 [NotifyBadgeHost]。 *
- `NotifyBadgeMark` enum class，`core/host/notifybadge/NotifyBadgeModel.kt:92`，文件 119 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `NotifyBadgeStage` enum class，`core/host/notifybadge/NotifyBadgeModel.kt:113`，文件 119 行 —— 宿主显式状态。 [Ready] 正常；[Degraded] 出现过 capped  autoNone  invalid；[Empty] 尚未
- `NotifyBadgeStats` data class，`core/host/notifybadge/NotifyBadgeStats.kt:14`，文件 38 行 —— 通知角标统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
