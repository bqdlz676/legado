# core / host/inkcinder 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcinderHost` class，`core/host/inkcinder/InkcinderHost.kt:23`，文件 263 行 —— 墨烬状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，烬粒数  墨灰比钳制、 余温折算与散尽判定收口在本类，接线侧只能发事件不
- `CinderSpec` data class，`core/host/inkcinder/InkcinderModel.kt:14`，文件 73 行 —— 墨烬规格（不可变，外部只读）。 @property emberCount 烬粒数，钳到 [0, 40]（判据①）。 @property in
- `CinderState` data class，`core/host/inkcinder/InkcinderModel.kt:26`，文件 73 行 —— 墨烬状态快照（不可变，外部只读）。 @property spec 当前墨烬规格；未设烬粒时烬粒数恒 0、墨灰比恒 0（判据⑥ Empty 口
- `InkcinderEvent` sealed interface，`core/host/inkcinder/InkcinderModel.kt:33`，文件 73 行 —— 事件封闭集合：墨烬发动作，烬粒数  墨灰比规则收口在 [InkcinderHost]。 *
- `InkcinderMark` enum class，`core/host/inkcinder/InkcinderModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  散尽  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkcinderStage` enum class，`core/host/inkcinder/InkcinderModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  exhausted） Empty（未设烬粒） Failed。 *
- `InkcinderStats` data class，`core/host/inkcinder/InkcinderStats.kt:12`，文件 36 行 —— 墨烬统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
