# core / host/readingcrypt 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcryptHost` class，`core/host/readingcrypt/ReadingcryptHost.kt:23`，文件 257 行 —— 地窖书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窖深  密度钳制、 阴凉度折算与回潮判定收口在本类，接线侧只能发事件
- `CryptSpec` data class，`core/host/readingcrypt/ReadingcryptModel.kt:14`，文件 73 行 —— 地窖书库规格（不可变，外部只读）。 @property cellarDepthM 窖深（米），钳到 [1, 12]（判据①）。 @prope
- `CryptState` data class，`core/host/readingcrypt/ReadingcryptModel.kt:26`，文件 73 行 —— 地窖书库状态快照（不可变，外部只读）。 @property spec 当前书库规格；未设窖深时窖深恒下限 1、密度恒下限 0（判据⑥ Emp
- `ReadingcryptEvent` sealed interface，`core/host/readingcrypt/ReadingcryptModel.kt:33`，文件 73 行 —— 事件封闭集合：地窖书库发动作，窖深  密度规则收口在 [ReadingcryptHost]。 *
- `ReadingcryptMark` enum class，`core/host/readingcrypt/ReadingcryptModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  回潮  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcryptStage` enum class，`core/host/readingcrypt/ReadingcryptModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  damp） Empty（未设窖深） Failed。 *
- `ReadingcryptStats` data class，`core/host/readingcrypt/ReadingcryptStats.kt:12`，文件 36 行 —— 地窖书库统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
