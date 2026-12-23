# core / host/inkvandyke 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkvandykeHost` class，`core/host/inkvandyke/InkvandykeHost.kt:23`，文件 258 行 —— 凡戴克棕墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浸提时长  铁盐比例钳制、 沉着度折算与泛绿判定收口在本类，接线侧
- `VandykeSpec` data class，`core/host/inkvandyke/InkvandykeModel.kt:14`，文件 73 行 —— 凡戴克棕墨规格（不可变，外部只读）。 @property peatHours 泥炭浸提时长（小时），钳到 [0, 72]（判据①）。 @pr
- `VandykeState` data class，`core/host/inkvandyke/InkvandykeModel.kt:26`，文件 73 行 —— 凡戴克棕墨状态快照（不可变，外部只读）。 @property spec 当前棕墨规格；未设浸提时长时时长恒 0、铁盐恒 0（判据⑥ Empt
- `InkvandykeEvent` sealed interface，`core/host/inkvandyke/InkvandykeModel.kt:33`，文件 73 行 —— 事件封闭集合：棕墨发动作，浸提时长  铁盐比例规则收口在 [InkvandykeHost]。 *
- `InkvandykeMark` enum class，`core/host/inkvandyke/InkvandykeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  泛绿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkvandykeStage` enum class，`core/host/inkvandyke/InkvandykeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  greened） Empty（未设浸提） Failed。 *
- `InkvandykeStats` data class，`core/host/inkvandyke/InkvandykeStats.kt:12`，文件 36 行 —— 凡戴克棕墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
