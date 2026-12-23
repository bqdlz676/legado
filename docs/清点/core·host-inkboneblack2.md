# core / host/inkboneblack2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Inkboneblack2Host` class，`core/host/inkboneblack2/Inkboneblack2Host.kt:16`，文件 210 行 —— 骨黑墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，炭料  胶料钳制、 墨色深度折算与深墨达成判定收口在本类，接线侧只能发
- `BoneblackSpec` data class，`core/host/inkboneblack2/Inkboneblack2Model.kt:14`，文件 76 行 ⚠同名2处 —— 骨黑墨规格（不可变，外部只读）。 @property charRatio 炭料比归一值，钳到 [0, 1]（判据①）。 @property 
- `BoneblackState` data class，`core/host/inkboneblack2/Inkboneblack2Model.kt:26`，文件 76 行 ⚠同名2处 —— 骨黑墨状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Inkboneblack2Event` sealed interface，`core/host/inkboneblack2/Inkboneblack2Model.kt:33`，文件 76 行 —— 事件封闭集合：骨黑墨发动作，炭料  胶料  退火规则收口在 [Inkboneblack2Host]。 *
- `BoneblackMark` enum class，`core/host/inkboneblack2/Inkboneblack2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  深墨达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `BoneblackStage` enum class，`core/host/inkboneblack2/Inkboneblack2Model.kt:70`，文件 76 行 —— 宿主四态：Raw（未煅生料） Burnt（已调参未达深墨） Deep（深墨达成） Reset（已复位）。 *
- `Inkboneblack2Stats` data class，`core/host/inkboneblack2/Inkboneblack2Stats.kt:13`，文件 69 行 —— 骨黑墨统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
