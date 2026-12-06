# core / host/inkcicada 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcicadaHost` class，`core/host/inkcicada/InkcicadaHost.kt:24`，文件 237 行 —— 墨蝉状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，通透度折算与 糊翼判定、钳制回落规则收口在本类，接线侧只能发事件不能就地
- `CicadaSpec` data class，`core/host/inkcicada/InkcicadaModel.kt:15`，文件 75 行 —— 墨蝉规格（不可变，外部只读）。 @property brushPressure 笔压，钳到 [0,1]，越界计 clamped（判据①）。 
- `CicadaState` data class，`core/host/inkcicada/InkcicadaModel.kt:27`，文件 75 行 —— 墨蝉状态快照（不可变，外部只读）。 @property spec 当前笔压与墨湿；未设笔压时为 Empty（判据⑥）。 @property 
- `InkcicadaEvent` sealed interface，`core/host/inkcicada/InkcicadaModel.kt:34`，文件 75 行 —— 事件封闭集合：设笔压  设墨湿  复位；钳制、糊翼与幂等规则收口在 [InkcicadaHost]。 *
- `InkcicadaMark` enum class，`core/host/inkcicada/InkcicadaModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  笔压或墨湿钳制  糊翼触发  连续相同幂等  拒入  非法输入。 *
- `InkcicadaStage` enum class，`core/host/inkcicada/InkcicadaModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  smeared） Empty（未设笔压） Failed。 *
- `InkcicadaStats` data class，`core/host/inkcicada/InkcicadaStats.kt:13`，文件 39 行 —— 墨蝉统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
