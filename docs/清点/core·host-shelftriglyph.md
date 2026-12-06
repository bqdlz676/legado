# core / host/shelftriglyph 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 7 个。

- `ShelftriglyphHost` class，`core/host/shelftriglyph/ShelftriglyphHost.kt:17`，文件 246 行 ⚠同名2处 —— 书架三陇板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，陇槽数与槽深钳制、 节奏分隔折算与开裂判定收口在本类，接线侧只能发
- `TriglyphSpec` data class，`core/host/shelftriglyph/ShelftriglyphModel.kt:14`，文件 73 行 ⚠同名2处 —— 三陇板规格（不可变，外部只读）。 @property grooveCount 陇槽数，钳到 [1, 9]（判据①）。 @property g
- `TriglyphState` data class，`core/host/shelftriglyph/ShelftriglyphModel.kt:26`，文件 73 行 ⚠同名2处 —— 三陇板状态快照（不可变，外部只读）。 @property spec 当前三陇板规格；未设陇槽时槽数取下限、槽深取下限（判据⑥ Empty）。
- `ShelftriglyphEvent` sealed interface，`core/host/shelftriglyph/ShelftriglyphModel.kt:33`，文件 73 行 ⚠同名2处 —— 事件封闭集合：排版侧发动作，陇槽数  槽深钳制与开裂判定收口在 [ShelftriglyphHost]。 *
- `ShelftriglyphMark` enum class，`core/host/shelftriglyph/ShelftriglyphModel.kt:46`，文件 73 行 ⚠同名2处 —— 本包内收口标记：常规接受  越界钳制  开裂  同参幂等  拒入  非法输入进 Failed。 *
- `ShelftriglyphStage` enum class，`core/host/shelftriglyph/ShelftriglyphModel.kt:67`，文件 73 行 ⚠同名2处 —— 宿主四态：Ready  Degraded（有 clamped  cracked） Empty（未设陇槽） Failed。 *
- `ShelftriglyphStats` data class，`core/host/shelftriglyph/ShelftriglyphStats.kt:12`，文件 36 行 ⚠同名2处 —— 三陇板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
