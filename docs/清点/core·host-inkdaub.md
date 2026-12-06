# core / host/inkdaub 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkdaubHost` class，`core/host/inkdaub/InkdaubHost.kt:23`，文件 254 行 —— 墨皴状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数  墨积钳制、 质感折算与板滞判定收口在本类，接线侧只能发事件不能就
- `DaubSpec` data class，`core/host/inkdaub/InkdaubModel.kt:14`，文件 73 行 —— 墨皴规格（不可变，外部只读）。 @property strokeLayers 皴笔层数，钳到 [1, 12]（判据①）。 @property
- `DaubState` data class，`core/host/inkdaub/InkdaubModel.kt:26`，文件 73 行 —— 墨皴状态快照（不可变，外部只读）。 @property spec 当前墨皴规格；未设层数时层数恒 0、墨积恒 0（判据⑥ Empty 口径）
- `InkdaubEvent` sealed interface，`core/host/inkdaub/InkdaubModel.kt:33`，文件 73 行 —— 事件封闭集合：墨皴发动作，层数  墨积规则收口在 [InkdaubHost]。 *
- `InkdaubMark` enum class，`core/host/inkdaub/InkdaubModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  板滞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkdaubStage` enum class，`core/host/inkdaub/InkdaubModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  rigid） Empty（未设层数） Failed。 *
- `InkdaubStats` data class，`core/host/inkdaub/InkdaubStats.kt:12`，文件 36 行 —— 墨皴统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
