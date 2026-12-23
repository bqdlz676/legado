# core / host/inkripple 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `InkRippleHost` class，`core/host/inkripple/InkRippleHost.kt:23`，文件 218 行 —— 墨滴涟漪状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 同时存活不超过 maxActive（默认 4）；超限时最早
- `Ripple` data class，`core/host/inkripple/InkRippleModel.kt:19`，文件 85 行 ⚠同名2处 —— 单圈涟漪快照（不可变，外部只读）。 @property id 涟漪序号，由 Host 自增派发，便于同帧比对与回源。 @property x
- `RippleState` data class，`core/host/inkripple/InkRippleModel.kt:33`，文件 85 行 —— 涟漪墙状态快照（不可变，外部只读）。 @property active 当前存活涟漪，按出生先后排列。 @property maxActiv
- `RippleEvent` sealed interface，`core/host/inkripple/InkRippleModel.kt:40`，文件 85 行 —— 事件封闭集合：触点落点、时钟推进、容量调整、复位；迁移规则收口在 [InkRippleHost]。 *
- `RippleMark` enum class，`core/host/inkripple/InkRippleModel.kt:55`，文件 85 行 —— 处置标记：常规接受  越界钳制  最早下岗让位  到寿回收  同毫秒防抖  非法时间  拒入。 *
- `RippleStage` enum class，`core/host/inkripple/InkRippleModel.kt:79`，文件 85 行 —— 宿主四态：Ready  Degraded(有 displacedexpiredclamped)  Empty(无活跃涟漪)  Failed(
- `InkRippleStats` data class，`core/host/inkripple/InkRippleStats.kt:12`，文件 40 行 —— 墨滴涟漪统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
