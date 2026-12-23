# core / host/readinggallery 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinggalleryHost` class，`core/host/readinggallery/ReadinggalleryHost.kt:24`，文件 265 行 —— 阅读画廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间距  视距钳制、 舒适度折算与局促判定收口在本类，接线侧只能发事件
- `GallerySpec` data class，`core/host/readinggallery/ReadinggalleryModel.kt:14`，文件 73 行 —— 画廊规格（不可变，外部只读）。 @property paintingGapDp 挂画间距（dp），钳到 [100, 800]（判据①）。 @
- `GalleryState` data class，`core/host/readinggallery/ReadinggalleryModel.kt:26`，文件 73 行 —— 画廊状态快照（不可变，外部只读）。 @property spec 当前画廊规格；未设间距时间距恒 0、视距恒 0（判据⑥ Empty 口径）
- `ReadinggalleryEvent` sealed interface，`core/host/readinggallery/ReadinggalleryModel.kt:33`，文件 73 行 —— 事件封闭集合：画廊侧发动作，间距  视距规则收口在 [ReadinggalleryHost]。 *
- `ReadinggalleryMark` enum class，`core/host/readinggallery/ReadinggalleryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  局促  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinggalleryStage` enum class，`core/host/readinggallery/ReadinggalleryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cramped） Empty（未设间距） Failed。 *
- `ReadinggalleryStats` data class，`core/host/readinggallery/ReadinggalleryStats.kt:12`，文件 36 行 —— 阅读画廊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
