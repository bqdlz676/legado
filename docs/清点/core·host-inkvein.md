# core / host/inkvein 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkveinHost` class，`core/host/inkvein/InkveinHost.kt:22`，文件 218 行 —— 墨脉状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，种子归一与脉线生成 规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `Vein` data class，`core/host/inkvein/InkveinModel.kt:15`，文件 70 行 —— 一条墨脉（不可变，外部只读）。 @property branch 枝序号，从 0 递增，恒小于 density（判据③）。 @propert
- `InkveinState` data class，`core/host/inkvein/InkveinModel.kt:27`，文件 70 行 —— 墨脉状态快照（不可变，外部只读）。 @property veins 当前脉序列；未设种子时为空（判据⑥ Empty）。 @property 
- `InkveinEvent` sealed interface，`core/host/inkvein/InkveinModel.kt:33`，文件 70 行 —— 事件封闭集合：墨脉侧发动作，种子归一  密度钳制  脉线生成规则收口在 [InkveinHost]。 *
- `InkveinMark` enum class，`core/host/inkvein/InkveinModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  负种子取绝对值  零种子回落  越界钳制  空态拒入。 *
- `InkveinStage` enum class，`core/host/inkvein/InkveinModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 wrapped  invalid  clamped） Empty（未设种子） Failed。 
- `InkveinStats` data class，`core/host/inkvein/InkveinStats.kt:12`，文件 36 行 —— 墨脉统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
