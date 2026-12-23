# core / host/shelfplaque 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfplaqueHost` class，`core/host/shelfplaque/ShelfplaqueHost.kt:23`，文件 195 行 —— 书架铭牌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一  去重  截断 规则收口在本类，接线侧只能发事件不能就地改状态
- `PlaqueSpec` data class，`core/host/shelfplaque/ShelfplaqueModel.kt:14`，文件 70 行 —— 单块铭牌规格（不可变，外部只读）。 @property group 分组名；空白项载入时跳过计 dropped（判据①）。 @propert
- `PlaqueState` data class，`core/host/shelfplaque/ShelfplaqueModel.kt:26`，文件 70 行 —— 铭牌状态快照（不可变，外部只读）。 @property spec 当前铭牌规格；牌面显示名只取前 8 字（判据④）。 @property p
- `ShelfplaqueEvent` sealed interface，`core/host/shelfplaque/ShelfplaqueModel.kt:33`，文件 70 行 —— 事件封闭集合：书架侧发动作，归一  去重  截断规则收口在 [ShelfplaqueHost]。 *
- `ShelfplaqueMark` enum class，`core/host/shelfplaque/ShelfplaqueModel.kt:43`，文件 70 行 —— 本包内收口标记：常规接受  空白跳过  书数钳制  超长截断  同名折叠  空态或 Failed 拒入。 *
- `ShelfplaqueStage` enum class，`core/host/shelfplaque/ShelfplaqueModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 dropped  clamped  truncated  deduped） Empty（无分组
- `ShelfplaqueStats` data class，`core/host/shelfplaque/ShelfplaqueStats.kt:11`，文件 37 行 —— 书架铭牌统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
