# core / host/mapparchment 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MapParchmentHost` class，`core/host/mapparchment/MapParchmentHost.kt:25`，文件 240 行 —— 羊皮纸地图状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 三种墨龄各有规范墨水色：FRESH 0xFF1B1B1B
- `InkAge` enum class，`core/host/mapparchment/MapParchmentModel.kt:13`，文件 90 行 —— 墨龄：FRESH 新墨浓黑  AGED 陈墨褐棕  FADED 褪墨灰褐。 *
- `ParchmentSpec` data class，`core/host/mapparchment/MapParchmentModel.kt:27`，文件 90 行 —— 羊皮纸规格（不可变，外部只读）。 @property paperArgb 纸色 ARGB（8 位整数）。 @property inkArgb
- `ParchmentState` data class，`core/host/mapparchment/MapParchmentModel.kt:41`，文件 90 行 —— 羊皮纸地图快照（不可变）。 @property spec 生效羊皮纸规格。 @property mapScale 当前地图缩放倍率，合法域 
- `ParchmentEvent` sealed interface，`core/host/mapparchment/MapParchmentModel.kt:48`，文件 90 行 —— 事件封闭集合：壳层发动作，迁移规则收口在 [MapParchmentHost]。 *
- `ParchmentMark` enum class，`core/host/mapparchment/MapParchmentModel.kt:63`，文件 90 行 —— 本包内收口标记：常规接受  被拒  非法输入  越界钳制  低缩放藏字  切换被忽略。 *
- `ParchmentStage` enum class，`core/host/mapparchment/MapParchmentModel.kt:84`，文件 90 行 —— 宿主四态：Ready  Degraded（有 invalid  clamped  autoHidden） Empty（未设规格） Faile
- `MapParchmentStats` data class，`core/host/mapparchment/MapParchmentStats.kt:13`，文件 39 行 —— 羊皮纸地图统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒
