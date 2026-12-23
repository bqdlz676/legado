# core / host/inkgridpaper 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 4 个。

- `InkgridpaperHost` class，`core/host/inkgridpaper/InkgridpaperHost.kt:22`，文件 199 行 —— 稿纸格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钳制与压制规则 收口在本类，接线侧只能发事件不能就地改状态；适用条件：
- `GridSpec` data class，`core/host/inkgridpaper/InkgridpaperModel.kt:15`，文件 70 行 ⚠同名2处 —— 稿纸格规格快照（不可变，外部只读）。 @property rows 行数，钳到 [1, 60]（判据①）。 @property cols 列
- `GridState` data class，`core/host/inkgridpaper/InkgridpaperModel.kt:27`，文件 70 行 ⚠同名2处 —— 稿纸格状态快照（不可变，外部只读）。 @property spec 当前规格；未设尺寸时行列与线宽均为 0。 @property visib
- `InkgridpaperEvent` sealed interface，`core/host/inkgridpaper/InkgridpaperModel.kt:33`，文件 70 行 —— 事件封闭集合：写作页侧发动作，钳制与压制规则收口在 [InkgridpaperHost]。 *
- `GridMark` enum class，`core/host/inkgridpaper/InkgridpaperModel.kt:49`，文件 70 行 ⚠同名2处 —— 本包内收口标记：常规接受  越界钳制  过密压制  无尺寸拒入。 *
- `GridStage` enum class，`core/host/inkgridpaper/InkgridpaperModel.kt:64`，文件 70 行 ⚠同名2处 —— 宿主四态：Ready  Degraded（有 clamped  suppressed） Empty（未设尺寸） Failed。 *
- `InkgridpaperStats` data class，`core/host/inkgridpaper/InkgridpaperStats.kt:12`，文件 34 行 —— 稿纸格统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
