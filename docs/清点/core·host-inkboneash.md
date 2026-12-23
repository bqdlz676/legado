# core / host/inkboneash 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkboneashHost` class，`core/host/inkboneash/InkboneashHost.kt:17`，文件 247 行 —— 骨白状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制、 暖白柔光折算与发黄判定收口在本类，接线侧只能发事件不能就地改
- `BoneashSpec` data class，`core/host/inkboneash/InkboneashModel.kt:14`，文件 73 行 —— 骨白规格（不可变，外部只读）。 @property ashRatio 骨灰比例，钳到 [0, 1]（判据①）。 @property bind
- `BoneashState` data class，`core/host/inkboneash/InkboneashModel.kt:26`，文件 73 行 —— 骨白状态快照（不可变，外部只读）。 @property spec 当前骨白规格；未设骨灰时两比例恒 0f（判据⑥ Empty 口径）。 @p
- `InkboneashEvent` sealed interface，`core/host/inkboneash/InkboneashModel.kt:33`，文件 73 行 —— 事件封闭集合：骨白发动作，柔光规则收口在 [InkboneashHost]。 *
- `InkboneashMark` enum class，`core/host/inkboneash/InkboneashModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发黄  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkboneashStage` enum class，`core/host/inkboneash/InkboneashModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  yellowed） Empty（未设骨灰） Failed。 *
- `InkboneashStats` data class，`core/host/inkboneash/InkboneashStats.kt:12`，文件 36 行 —— 骨白统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
