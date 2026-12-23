# core / host/inkchar 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcharHost` class，`core/host/inkchar/InkcharHost.kt:23`，文件 242 行 —— 墨焦状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，面积  墨焦度钳制与 脏污判定收口在本类，接线侧只能发事件不能就地改状态
- `CharSpec` data class，`core/host/inkchar/InkcharModel.kt:14`，文件 70 行 —— 墨焦规格（不可变，外部只读）。 @property scorchAreaRatio 焦痕面积占比，钳到 [0, 1]，越界计 clamped
- `CharState` data class，`core/host/inkchar/InkcharModel.kt:26`，文件 70 行 —— 墨焦状态快照（不可变，外部只读）。 @property spec 当前墨焦规格。 @property remnant 残意 = min(1,
- `InkcharEvent` sealed interface，`core/host/inkchar/InkcharModel.kt:33`，文件 70 行 —— 事件封闭集合：纸面侧发动作，面积  墨焦度钳制与脏污判定规则收口在 [InkcharHost]。 *
- `InkcharMark` enum class，`core/host/inkchar/InkcharModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  脏污  空态或 Failed 拒入  重复幂等。 *
- `InkcharStage` enum class，`core/host/inkchar/InkcharModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  smudged） Empty（未设面积） Failed。 *
- `InkcharStats` data class，`core/host/inkchar/InkcharStats.kt:11`，文件 35 行 —— 墨焦统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
