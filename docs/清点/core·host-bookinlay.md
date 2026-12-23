# core / host/bookinlay 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookinlayHost` class，`core/host/bookinlay/BookinlayHost.kt:22`，文件 194 行 —— 镶嵌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，种类白名单  宽度钳制与 嵌位留边判定收口在本类，接线侧只能发事件不能就
- `InlaySpec` data class，`core/host/bookinlay/BookinlayModel.kt:14`，文件 73 行 —— 嵌片规格（不可变，外部只读）。 @property kind 嵌片种类，只允许 "玉""贝""漆""木"，其他回落 "漆"，计 invali
- `InlayState` data class，`core/host/bookinlay/BookinlayModel.kt:26`，文件 73 行 —— 镶嵌状态快照（不可变，外部只读）。 @property spec 当前嵌片规格。 @property insetMm 嵌位留边 = max(
- `BookinlayEvent` sealed interface，`core/host/bookinlay/BookinlayModel.kt:33`，文件 73 行 —— 事件封闭集合：装帧侧发动作，种类白名单、宽度钳制与嵌位判定规则收口在 [BookinlayHost]。 *
- `BookinlayMark` enum class，`core/host/bookinlay/BookinlayModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  非法种类  宽度钳制  超封面宽  重复幂等  空态拒入。 *
- `BookinlayStage` enum class，`core/host/bookinlay/BookinlayModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 invalid  clamped  oversize） Empty（未设种类） Failed。
- `BookinlayStats` data class，`core/host/bookinlay/BookinlayStats.kt:11`，文件 37 行 —— 镶嵌统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
