# core / host/inkverdigris 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 7 个。

- `InkverdigrisHost` class，`core/host/inkverdigris/InkverdigrisHost.kt:23`，文件 258 行 ⚠同名2处 —— 墨铜绿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铜尘  碱湿钳制、 绿锈厚折算与穿孔判定收口在本类，接线侧只能发事件不
- `VerdigrisSpec` data class，`core/host/inkverdigris/InkverdigrisModel.kt:14`，文件 73 行 ⚠同名2处 —— 铜绿规格（不可变，外部只读）。 @property copperDustG 铜尘量（g），钳到 [0, 40]（判据①）。 @propert
- `VerdigrisState` data class，`core/host/inkverdigris/InkverdigrisModel.kt:26`，文件 73 行 ⚠同名2处 —— 铜绿状态快照（不可变，外部只读）。 @property spec 当前铜绿规格；未设铜尘时铜尘恒 0、湿度恒 0（判据⑥ Empty 口径）
- `InkverdigrisEvent` sealed interface，`core/host/inkverdigris/InkverdigrisModel.kt:33`，文件 73 行 ⚠同名2处 —— 事件封闭集合：铜绿发动作，铜尘  碱湿规则收口在 [InkverdigrisHost]。 *
- `InkverdigrisMark` enum class，`core/host/inkverdigris/InkverdigrisModel.kt:46`，文件 73 行 ⚠同名2处 —— 本包内收口标记：常规接受  越界钳制  穿孔  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkverdigrisStage` enum class，`core/host/inkverdigris/InkverdigrisModel.kt:67`，文件 73 行 ⚠同名2处 —— 宿主四态：Ready  Degraded（有 clamped  pitted） Empty（未设铜尘） Failed。 *
- `InkverdigrisStats` data class，`core/host/inkverdigris/InkverdigrisStats.kt:12`，文件 36 行 ⚠同名2处 —— 墨铜绿统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
