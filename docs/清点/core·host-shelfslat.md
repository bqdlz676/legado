# core / host/shelfslat 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfslatHost` class，`core/host/shelfslat/ShelfslatHost.kt:23`，文件 213 行 —— 书架条栅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，密度折减与裁剪 规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `SlatSpec` data class，`core/host/shelfslat/ShelfslatModel.kt:14`，文件 68 行 —— 单根条栅规格（不可变，外部只读）。 @property index 条栅序号，从 0 起。 @property spacingDp 相邻木条
- `ShelfslatState` data class，`core/host/shelfslat/ShelfslatModel.kt:25`，文件 68 行 —— 条栅状态快照（不可变，外部只读）。 @property specs 归一与裁剪之后的条栅序列；无书时为空（判据①⑥）。 @property 
- `ShelfslatEvent` sealed interface，`core/host/shelfslat/ShelfslatModel.kt:31`，文件 68 行 —— 事件封闭集合：书架侧发动作，密度折减与裁剪规则收口在 [ShelfslatHost]。 *
- `ShelfslatMark` enum class，`core/host/shelfslat/ShelfslatModel.kt:44`，文件 68 行 —— 本包内收口标记：常规接受  越界钳制  超上限裁剪  空态拒入  非有限输入进 Failed。 *
- `ShelfslatStage` enum class，`core/host/shelfslat/ShelfslatModel.kt:62`，文件 68 行 —— 宿主四态：Ready  Degraded（有 clamped  trimmed） Empty（无书） Failed。 *
- `ShelfslatStats` data class，`core/host/shelfslat/ShelfslatStats.kt:12`，文件 34 行 —— 书架条栅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
