# core / host/bookridge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookridgeHost` class，`core/host/bookridge/BookridgeHost.kt:23`，文件 226 行 —— 书脊棱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，棱深  高光宽度 公式与钳制回落规则收口在本类，接线侧只能发事件不能就
- `BookridgeSpec` data class，`core/host/bookridge/BookridgeModel.kt:14`，文件 73 行 —— 书脊棱规格（不可变，外部只读）。 @property thicknessMm 书厚（毫米），钳到 [8, 80]，越界计 clamped（判
- `BookridgeState` data class，`core/host/bookridge/BookridgeModel.kt:26`，文件 73 行 —— 书脊棱状态快照（不可变，外部只读）。 @property spec 当前书厚与卷册序号；未设厚度时为 Empty（判据⑥）。 @proper
- `BookridgeEvent` sealed interface，`core/host/bookridge/BookridgeModel.kt:33`，文件 73 行 —— 事件封闭集合：设厚度  设卷册  复位；钳制、回落与幂等规则收口在 [BookridgeHost]。 *
- `BookridgeMark` enum class，`core/host/bookridge/BookridgeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  厚度钳制  卷册非法回落  连续相同幂等  拒入  非法输入。 *
- `BookridgeStage` enum class，`core/host/bookridge/BookridgeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  invalid） Empty（未设厚度） Failed。 *
- `BookridgeStats` data class，`core/host/bookridge/BookridgeStats.kt:12`，文件 36 行 —— 书脊棱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
