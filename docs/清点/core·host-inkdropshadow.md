# core / host/inkdropshadow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkdropshadowHost` class，`core/host/inkdropshadow/InkdropshadowHost.kt:23`，文件 199 行 —— 墨滴投影状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① cxcy 钳到 [0, 1]，rx 钳到 [0, 0.5]
- `DropShadow` data class，`core/host/inkdropshadow/InkdropshadowModel.kt:15`，文件 72 行 —— 单个墨滴投影（不可变，外部只读）。 @property cx 落点横向归一坐标，钳到 [0, 1]（判据①）。 @property cy 落
- `DropshadowState` data class，`core/host/inkdropshadow/InkdropshadowModel.kt:27`，文件 72 行 —— 墨滴投影状态快照（不可变，外部只读）。 @property shadows 当前存活投影清单，按 [DropShadow.cx] 稳定排序（
- `DropshadowEvent` sealed interface，`core/host/inkdropshadow/InkdropshadowModel.kt:33`，文件 72 行 —— 事件封闭集合：落点滴墨、浓度衰减、复位；迁移规则收口在 [InkdropshadowHost]。 *
- `DropshadowMark` enum class，`core/host/inkdropshadow/InkdropshadowModel.kt:45`，文件 72 行 —— 处置标记：常规接受  越界钳制  最早投影消散  拒入  浓度归清空场  非法输入。 *
- `DropshadowStage` enum class，`core/host/inkdropshadow/InkdropshadowModel.kt:66`，文件 72 行 —— 宿主四态：Ready  Degraded(有 clampeddisplaced)  Empty(无投影)  Failed。 *
- `InkdropshadowStats` data class，`core/host/inkdropshadow/InkdropshadowStats.kt:12`，文件 38 行 —— 墨滴投影统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
