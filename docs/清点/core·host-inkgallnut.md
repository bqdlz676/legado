# core / host/inkgallnut 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkgallnutHost` class，`core/host/inkgallnut/InkgallnutHost.kt:23`，文件 261 行 —— 五倍子墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倍子量  铁盐比钳制、 沉着度折算与泛红判定收口在本类，接线侧只能发
- `GallnutSpec` data class，`core/host/inkgallnut/InkgallnutModel.kt:14`，文件 73 行 ⚠同名2处 —— 五倍子墨规格（不可变，外部只读）。 @property gallNutG 倍子量（克），钳到 [0, 60]（判据①）。 @property
- `GallnutState` data class，`core/host/inkgallnut/InkgallnutModel.kt:26`，文件 73 行 ⚠同名2处 —— 五倍子墨状态快照（不可变，外部只读）。 @property spec 当前五倍子墨规格；未设倍子时倍子量恒 0、铁盐比恒 0（判据⑥ Emp
- `InkgallnutEvent` sealed interface，`core/host/inkgallnut/InkgallnutModel.kt:33`，文件 73 行 —— 事件封闭集合：五倍子墨发动作，倍子量  铁盐比规则收口在 [InkgallnutHost]。 *
- `InkgallnutMark` enum class，`core/host/inkgallnut/InkgallnutModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  泛红  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkgallnutStage` enum class，`core/host/inkgallnut/InkgallnutModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  reddish） Empty（未设倍子） Failed。 *
- `InkgallnutStats` data class，`core/host/inkgallnut/InkgallnutStats.kt:12`，文件 36 行 —— 五倍子墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
