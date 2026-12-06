# core / host/inklotus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InklotusHost` class，`core/host/inklotus/InklotusHost.kt:24`，文件 237 行 —— 墨荷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层次感折算与 糊片判定、钳制回落规则收口在本类，接线侧只能发事件不能就地
- `LotusSpec` data class，`core/host/inklotus/InklotusModel.kt:15`，文件 75 行 —— 墨荷规格（不可变，外部只读）。 @property petalLayers 花瓣层数，钳到 [1,9]，越界计 clamped（判据①）。 
- `LotusState` data class，`core/host/inklotus/InklotusModel.kt:27`，文件 75 行 —— 墨荷状态快照（不可变，外部只读）。 @property spec 当前花瓣层数与墨淡；未设花瓣层数时为 Empty（判据⑥）。 @prope
- `InklotusEvent` sealed interface，`core/host/inklotus/InklotusModel.kt:34`，文件 75 行 —— 事件封闭集合：设花瓣层数  设墨淡  复位；钳制、糊片与幂等规则收口在 [InklotusHost]。 *
- `InklotusMark` enum class，`core/host/inklotus/InklotusModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  层数或墨淡钳制  糊片触发  连续相同幂等  拒入  非法输入。 *
- `InklotusStage` enum class，`core/host/inklotus/InklotusModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  mushy） Empty（未设花瓣层数） Failed。 *
- `InklotusStats` data class，`core/host/inklotus/InklotusStats.kt:13`，文件 39 行 —— 墨荷统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
