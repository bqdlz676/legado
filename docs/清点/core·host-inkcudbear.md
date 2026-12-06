# core / host/inkcudbear 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcudbearHost` class，`core/host/inkcudbear/InkcudbearHost.kt:25`，文件 254 行 —— 紫胶墨状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，饱和度  发灰公式与钳制回落规则收口在本类， 接线侧只能发事件不能
- `CudbearSpec` data class，`core/host/inkcudbear/InkcudbearModel.kt:16`，文件 76 行 —— 紫胶墨规格（不可变，外部只读）。 @property extractRatio 地衣浸取浓度比，钳到 [0, 1]，越界计 clamped（
- `CudbearState` data class，`core/host/inkcudbear/InkcudbearModel.kt:28`，文件 76 行 —— 紫胶墨状态快照（不可变，外部只读）。 @property spec 当前浸取浓度与碱液比例；未设浸取时为 Empty（判据⑥）。 @prop
- `InkcudbearEvent` sealed interface，`core/host/inkcudbear/InkcudbearModel.kt:35`，文件 76 行 —— 事件封闭集合：设浸取浓度  设碱液比例  复位；钳制、发灰与幂等规则收口在 [InkcudbearHost]。 *
- `InkcudbearMark` enum class，`core/host/inkcudbear/InkcudbearModel.kt:48`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  发灰触发  同参幂等  空态拒入  非法输入进 Failed。 *
- `InkcudbearStage` enum class，`core/host/inkcudbear/InkcudbearModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  greyed） Empty（未设浸取） Failed。 *
- `InkcudbearStats` data class，`core/host/inkcudbear/InkcudbearStats.kt:14`，文件 40 行 —— 紫胶墨统计只读快照。 为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；适用条件：后续壳层 接线观测打点只消费 [snapsho
