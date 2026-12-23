# core / host/inkcloud 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcloudHost` class，`core/host/inkcloud/InkcloudHost.kt:22`，文件 212 行 —— 翻页墨云状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一去重与 扩散规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `CloudLayer` data class，`core/host/inkcloud/InkcloudModel.kt:14`，文件 71 行 —— 单层墨云（不可变，外部只读）。 @property radius 扩散半径，钳到 [0, 1]（判据①）。 @property densit
- `CloudState` data class，`core/host/inkcloud/InkcloudModel.kt:25`，文件 71 行 —— 墨云状态快照（不可变，外部只读）。 @property layers 归一、去重、排序、裁剪之后的墨云层；无层时为空（判据⑥）。 @prop
- `InkcloudEvent` sealed interface，`core/host/inkcloud/InkcloudModel.kt:31`，文件 71 行 —— 事件封闭集合：翻页侧发动作，归一与扩散规则收口在 [InkcloudHost]。 *
- `InkcloudMark` enum class，`core/host/inkcloud/InkcloudModel.kt:44`，文件 71 行 —— 本包内收口标记：常规接受  越界钳制  同半径去重  超层裁剪  空态拒入  非有限输入进 Failed。 *
- `InkcloudStage` enum class，`core/host/inkcloud/InkcloudModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  deduped  trimmed） Empty（无层） Failed。 *
- `InkcloudStats` data class，`core/host/inkcloud/InkcloudStats.kt:12`，文件 36 行 —— 墨云统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
