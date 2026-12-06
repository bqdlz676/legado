# app / a/state 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `TransitionResult` data class，`a/state/Machine.kt:9`，文件 41 行 ⚠同名2处 —— 一次迁移的裁决结果。 @param state 裁决后的阶段：合法迁移为新态，非法迁移保持原态 @param accepted 是否放行；非
- `Machine` object，`a/state/Machine.kt:25`，文件 41 行 —— 五态迁移裁决器（纯函数，无副作用、无平台依赖）。 裁决口径： - 目标在源态邻接表内即放行； - Error → Ready 是特例：必须带
- `LoadStage` sealed class，`a/state/Phase.kt:12`，文件 45 行 —— 五态加载阶段：Loading  Ready  Empty  Error  Stale。 为什么类名不用 `Phase`：开工前 grep 命
- `PhaseStats` data class，`a/state/PhaseStats.kt:10`，文件 53 行 —— 阶段画像只读快照。 @param migrations 已裁决迁移总数（含放行与驳回） @param rejected 被驳回的非法迁移数 
- `PhaseStatsRecorder` class，`a/state/PhaseStats.kt:27`，文件 53 行 —— 迁移计数累加器：逐次上报裁决结果，快照冻结一帧。 为什么 dwell 同时记源态：驳回时状态未变，停留仍在源态； 放行时源态与目标态各记一次
