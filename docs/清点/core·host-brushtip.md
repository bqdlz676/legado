# core / host/brushtip 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BrushtipHost` class，`core/host/brushtip/BrushtipHost.kt:24`，文件 174 行 —— 笔锋状态机迁移器（纯 JVM，可单测）。 职责：接收 [BrushtipEvent]，依据本包冻结的迁移规则产出下一个 [BrushtipS
- `StrokeSample` data class，`core/host/brushtip/BrushtipModel.kt:13`，文件 68 行 —— 单次落笔采样：speed 为相对行笔速度（归一化前原始量），pressure 为压感（原始量）。
- `BrushtipState` data class，`core/host/brushtip/BrushtipModel.kt:22`，文件 68 行 —— 笔锋快照：samples 为当前笔道保留的采样序列（超容量裁最旧），width 为最近一帧笔迹 宽度，taper 为收笔回锋值（仅 End 
- `BrushtipEvent` sealed interface，`core/host/brushtip/BrushtipModel.kt:31`，文件 68 行 —— 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
- `BrushtipMark` enum class，`core/host/brushtip/BrushtipModel.kt:50`，文件 68 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 非有限样本丢弃；[CLAMPED] 速度  压感越界被
- `BrushtipStage` enum class，`core/host/brushtip/BrushtipModel.kt:62`，文件 68 行 —— 宿主四态：[Ready] 常规；[Degraded] 曾有 rejected  clamped  trimmed； [Empty] 未落笔；
- `BrushtipStats` data class，`core/host/brushtip/BrushtipStats.kt:10`，文件 32 行 —— 笔锋统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非有限
