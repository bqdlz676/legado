# core / host/inksmoke 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InksmokeHost` class，`core/host/inksmoke/InksmokeHost.kt:23`，文件 254 行 —— 墨烟状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，缕数  散度钳制、 袅绕折算与浊塞判定收口在本类，接线侧只能发事件不能就
- `SmokeSpec` data class，`core/host/inksmoke/InksmokeModel.kt:14`，文件 73 行 —— 墨烟规格（不可变，外部只读）。 @property wispCount 烟缕数，钳到 [1, 12]（判据①）。 @property ink
- `SmokeState` data class，`core/host/inksmoke/InksmokeModel.kt:26`，文件 73 行 —— 墨烟状态快照（不可变，外部只读）。 @property spec 当前墨烟规格；未设烟缕时缕数恒 0、散度恒 0（判据⑥ Empty 口径）
- `InksmokeEvent` sealed interface，`core/host/inksmoke/InksmokeModel.kt:33`，文件 73 行 —— 事件封闭集合：墨烟发动作，烟缕  散度规则收口在 [InksmokeHost]。 *
- `InksmokeMark` enum class，`core/host/inksmoke/InksmokeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  浊塞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InksmokeStage` enum class，`core/host/inksmoke/InksmokeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  turbid） Empty（未设烟缕） Failed。 *
- `InksmokeStats` data class，`core/host/inksmoke/InksmokeStats.kt:12`，文件 36 行 —— 墨烟统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
