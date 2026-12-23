# core / host/inkcrest 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcrestHost` class，`core/host/inkcrest/InkcrestHost.kt:22`，文件 169 行 —— 墨纹冠饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层级钳制与宽幅 判定收口在本类，接线侧只能发事件不能就地改状态；适用
- `CrestSpec` data class，`core/host/inkcrest/InkcrestModel.kt:14`，文件 70 行 —— 单道冠饰规格（不可变，外部只读）。 @property level 章节层级，钳到 [1, 4]，越界计 clamped（判据①）。 @pr
- `CrestState` data class，`core/host/inkcrest/InkcrestModel.kt:26`，文件 70 行 —— 冠饰状态快照（不可变，外部只读）。 @property spec 当前冠饰规格。 @property arcCount 曲线段数 = lev
- `InkcrestEvent` sealed interface，`core/host/inkcrest/InkcrestModel.kt:33`，文件 70 行 —— 事件封闭集合：章节侧发动作，层级钳制与宽幅判定规则收口在 [InkcrestHost]。 *
- `InkcrestMark` enum class，`core/host/inkcrest/InkcrestModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  宽幅  空态拒入  重复幂等。 *
- `InkcrestStage` enum class，`core/host/inkcrest/InkcrestModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  wide） Empty（未设标题） Failed。 *
- `InkcrestStats` data class，`core/host/inkcrest/InkcrestStats.kt:11`，文件 35 行 —— 墨纹冠饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
