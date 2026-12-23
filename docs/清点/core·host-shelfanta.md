# core / host/shelfanta 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfantaHost` class，`core/host/shelfanta/ShelfantaHost.kt:23`，文件 264 行 —— 壁柱端头状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，端宽  收分率钳制、 立面收口折算与碰撞判定收口在本类，接线侧只能发
- `AntaSpec` data class，`core/host/shelfanta/ShelfantaModel.kt:14`，文件 73 行 —— 壁柱端头规格（不可变，外部只读）。 @property endWidthMm 端头宽（毫米），钳到 [20, 260]（判据①）。 @pro
- `AntaState` data class，`core/host/shelfanta/ShelfantaModel.kt:26`，文件 73 行 —— 壁柱端头状态快照（不可变，外部只读）。 @property spec 当前规格；未设端宽时端宽恒下限 20、收分率恒下限 0（判据⑥ Emp
- `ShelfantaEvent` sealed interface，`core/host/shelfanta/ShelfantaModel.kt:33`，文件 73 行 —— 事件封闭集合：壁柱端头发动作，端宽  收分率规则收口在 [ShelfantaHost]。 *
- `ShelfantaMark` enum class，`core/host/shelfanta/ShelfantaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  碰撞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfantaStage` enum class，`core/host/shelfanta/ShelfantaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  collided） Empty（未设端宽） Failed。 *
- `ShelfantaStats` data class，`core/host/shelfanta/ShelfantaStats.kt:12`，文件 36 行 —— 壁柱端头统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
