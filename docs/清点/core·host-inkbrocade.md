# core / host/inkbrocade 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkbrocadeHost` class，`core/host/inkbrocade/InkbrocadeHost.kt:23`，文件 175 行 —— 墨锦状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 锦种只允许 云锦  宋锦  蜀锦  素织，其他回落素织，计 i
- `BrocadeSpec` data class，`core/host/inkbrocade/InkbrocadeModel.kt:17`，文件 70 行 —— 织锦规格（不可变，外部只读）。 @property weave 锦种：云锦  宋锦  蜀锦  素织，未知锦种回落素织（判据①）。 @prop
- `InkbrocadeState` data class，`core/host/inkbrocade/InkbrocadeModel.kt:28`，文件 70 行 —— 墨锦状态快照（不可变，外部只读）。 @property spec 归一化之后的规格。 @property repeatDensity 纹样重
- `InkbrocadeEvent` sealed interface，`core/host/inkbrocade/InkbrocadeModel.kt:34`，文件 70 行 —— 事件封闭集合：换锦种、按书名长度排单元、复位；迁移规则收口在 [InkbrocadeHost]。 *
- `InkbrocadeMark` enum class，`core/host/inkbrocade/InkbrocadeModel.kt:46`，文件 70 行 —— 处置标记：常规接受  锦种非法  单元越界钳制  换锦保留单元  拒入。 *
- `InkbrocadeStage` enum class，`core/host/inkbrocade/InkbrocadeModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded(有 invalidclamped)  Empty(未设锦种)  Failed(携带 reason)
- `InkbrocadeStats` data class，`core/host/inkbrocade/InkbrocadeStats.kt:10`，文件 34 行 —— 墨锦统计只读快照（累计计数，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 书名长度 ≤0；非法数 = 锦种不
