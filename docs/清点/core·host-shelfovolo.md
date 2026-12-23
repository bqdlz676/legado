# core / host/shelfovolo 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfovoloHost` class，`core/host/shelfovolo/ShelfovoloHost.kt:17`，文件 251 行 —— 书架凸圆线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，凸圆高与间距 钳制、圆凸张力折算与压扁判定收口在本类，接线侧只能发
- `OvoloSpec` data class，`core/host/shelfovolo/ShelfovoloModel.kt:14`，文件 73 行 —— 凸圆线规格（不可变，外部只读）。 @property ovoloHeightMm 凸圆高，钳到 [2, 30]（判据①）。 @propert
- `OvoloState` data class，`core/host/shelfovolo/ShelfovoloModel.kt:26`，文件 73 行 —— 凸圆线状态快照（不可变，外部只读）。 @property spec 当前规格；未设凸高时凸高取下限、间距取下限（判据⑥ Empty）。 @p
- `ShelfovoloEvent` sealed interface，`core/host/shelfovolo/ShelfovoloModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，凸圆规则收口在 [ShelfovoloHost]。 *
- `ShelfovoloMark` enum class，`core/host/shelfovolo/ShelfovoloModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  压扁  同参幂等  拒入  非法输入进 Failed。 *
- `ShelfovoloStage` enum class，`core/host/shelfovolo/ShelfovoloModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  flattened） Empty（未设凸高） Failed。 *
- `ShelfovoloStats` data class，`core/host/shelfovolo/ShelfovoloStats.kt:12`，文件 36 行 —— 凸圆线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
