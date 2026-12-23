# core / host/inksplash 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InksplashHost` class，`core/host/inksplash/InksplashHost.kt:23`，文件 211 行 —— 墨溅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，溅射半径  扩散角  墨点分布规则收口在本类，接线侧只能发事件不能就地改
- `Splotch` data class，`core/host/inksplash/InksplashModel.kt:14`，文件 65 行 —— 单个墨点（不可变，外部只读）。 @property radiusMm 墨点半径（毫米），= 0.3 + power × roughness 
- `InksplashState` data class，`core/host/inksplash/InksplashModel.kt:25`，文件 65 行 —— 墨溅状态快照（不可变，外部只读）。 @property splotches 当前溅射墨点清单；未落笔时为空（判据⑥ Empty）。 @pro
- `InksplashEvent` sealed interface，`core/host/inksplash/InksplashModel.kt:31`，文件 65 行 —— 事件封闭集合：落笔溅射  复位；钳制、幂等与墨点生成规则收口在 [InksplashHost]。 *
- `InksplashMark` enum class，`core/host/inksplash/InksplashModel.kt:41`，文件 65 行 —— 本包内收口标记：常规接受  输入钳制  连续相同幂等  空态或 Failed 拒入  非法输入。 *
- `InksplashStage` enum class，`core/host/inksplash/InksplashModel.kt:59`，文件 65 行 —— 宿主四态：Ready  Degraded（有 clamped） Empty（未落笔） Failed。 *
- `InksplashStats` data class，`core/host/inksplash/InksplashStats.kt:12`，文件 36 行 —— 墨溅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
