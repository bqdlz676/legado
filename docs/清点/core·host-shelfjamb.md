# core / host/shelfjamb 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfjambHost` class，`core/host/shelfjamb/ShelfjambHost.kt:23`，文件 256 行 —— 书架侧柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱宽  嵌入深钳制、 冗余度折算与偏薄判定收口在本类，接线侧只能发事
- `JambSpec` data class，`core/host/shelfjamb/ShelfjambModel.kt:14`，文件 73 行 —— 侧柱规格（不可变，外部只读）。 @property jambWidthMm 柱宽（mm），钳到 [40, 160]（判据①）。 @prope
- `JambState` data class，`core/host/shelfjamb/ShelfjambModel.kt:26`，文件 73 行 —— 侧柱状态快照（不可变，外部只读）。 @property spec 当前侧柱规格；未设柱宽时柱宽恒 0、嵌入深恒 0（判据⑥ Empty 口径
- `ShelfjambEvent` sealed interface，`core/host/shelfjamb/ShelfjambModel.kt:33`，文件 73 行 —— 事件封闭集合：侧柱发动作，柱宽  嵌入深规则收口在 [ShelfjambHost]。 *
- `ShelfjambMark` enum class，`core/host/shelfjamb/ShelfjambModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  偏薄  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfjambStage` enum class，`core/host/shelfjamb/ShelfjambModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  brittle） Empty（未设柱宽） Failed。 *
- `ShelfjambStats` data class，`core/host/shelfjamb/ShelfjambStats.kt:12`，文件 36 行 —— 书架侧柱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
