# core / host/shelfarchitrave 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfarchitraveHost` class，`core/host/shelfarchitrave/ShelfarchitraveHost.kt:23`，文件 249 行 —— 檐枋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，梁高  跨度钳制、 刚度折算与下垂判定收口在本类，接线侧只能发事件不能就
- `ArchitraveSpec` data class，`core/host/shelfarchitrave/ShelfarchitraveModel.kt:14`，文件 73 行 —— 檐枋规格（不可变，外部只读）。 @property beamHeightMm 梁高（mm），钳到 [80, 600]（判据①）。 @prop
- `ArchitraveState` data class，`core/host/shelfarchitrave/ShelfarchitraveModel.kt:26`，文件 73 行 —— 檐枋状态快照（不可变，外部只读）。 @property spec 当前檐枋规格；未设梁高时梁高恒 0、跨度恒 0（判据⑥ Empty 口径）
- `ShelfarchitraveEvent` sealed interface，`core/host/shelfarchitrave/ShelfarchitraveModel.kt:33`，文件 73 行 —— 事件封闭集合：檐枋发动作，承托规则收口在 [ShelfarchitraveHost]。 *
- `ShelfarchitraveMark` enum class，`core/host/shelfarchitrave/ShelfarchitraveModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  下垂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfarchitraveStage` enum class，`core/host/shelfarchitrave/ShelfarchitraveModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sagging） Empty（未设梁高） Failed。 *
- `ShelfarchitraveStats` data class，`core/host/shelfarchitrave/ShelfarchitraveStats.kt:12`，文件 36 行 —— 檐枋统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
