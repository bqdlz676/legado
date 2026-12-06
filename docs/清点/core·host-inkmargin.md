# core / host/inkmargin 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkMarginHost` class，`core/host/inkmargin/InkMarginHost.kt:23`，文件 204 行 —— 墨边状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，留白伸缩与校验规则收口在本类，接线侧只能发事件不能就地改状态； 适用
- `MarginSpec` data class，`core/host/inkmargin/InkMarginModel.kt:16`，文件 70 行 —— 版心留白规格（不可变快照，外部只读）。 @property base 基础墨边（dp），已钳到 [8, 48]。 @property top
- `InkMarginState` data class，`core/host/inkmargin/InkMarginModel.kt:28`，文件 70 行 —— 墨边状态快照。 @property spec 当前留白规格。 @property annotated 是否存在批注；决定 top  bott
- `InkMarginEvent` sealed interface，`core/host/inkmargin/InkMarginModel.kt:34`，文件 70 行 —— 事件封闭集合：墨边侧发动作，迁移规则收口在 [InkMarginHost]。 *
- `MarginRole` enum class，`core/host/inkmargin/InkMarginModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  越界钳制  批注态切换  输入被拒  幂等无新状态。 *
- `MarginStage` enum class，`core/host/inkmargin/InkMarginModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  toggled） Empty（未设 base） Failed（携带 reas
- `InkMarginStats` data class，`core/host/inkmargin/InkMarginStats.kt:12`，文件 36 行 —— 墨边统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 =
