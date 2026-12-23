# core / data/health 类清单（机检）

类 22 个，跨文件 10 个，其中简单类名在他处另有同名 3 个。

- `DataHealthProbe` class，`core/data/health/DataHealthProbe.kt:25`，文件 199 行 —— 数据体检探针：逐域走 resolver 核对清单与在场状态，流式统计并汇总降级原因。 流式口径：只取字节数与清单登记行数，绝不把 400 万
- `Issue` data class，`core/data/health/DataHealthReport.kt:22`，文件 94 行 ⚠同名3处 —— 单条问题：归属路径 + 分级 + 人话原因。 @param path 代表性路径（同因合并组的首条明细）；timeout 级落域名 wire
- `DomainHealth` data class，`core/data/health/DataHealthReport.kt:55`，文件 94 行 —— 单域体检结论。 @param files 本域实际核对过的件数；超时收口时不含未核条目。 @param healthy 清单登记且字节相符。
- `Summary` data class，`core/data/health/DataHealthReport.kt:69`，文件 94 行 —— 全库汇总：三类非健康件与总数对账。 [balanced] 守住一致性硬线：正常 + 降级 + 缺失必须等于总件数，单测据此断言。
- `DataHealthReport` data class，`core/data/health/DataHealthReport.kt:88`，文件 94 行 —— 一轮体检的封闭报告。 @param generatedAtUtc 生成时刻（UTC 文案）；幂等比对时唯一允许不同的字段。 @param d
- `HealthBootstrap` object，`core/data/health/HealthBootstrap.kt:10`，文件 35 行 —— 内核启动接线：进程内持有默认体检入口，启动路径登记一次并跑首轮体检。 为什么需要引导件：core 器官不互相 new 单例；本件是体检能力在
- `HealthDigest` object，`core/data/health/HealthDigest.kt:9`，文件 34 行 ⚠同名2处 —— 体检一句话摘要：供状态栏  日志直接落文案；只出件数，不出百分比。 为什么独立件：文案口径要在多处复用且不许漂移，收口一处；后续改话术只动本
- `HealthEntry` class，`core/data/health/HealthEntry.kt:12`，文件 44 行 —— 内核体检入口：持有探针与摘要器，对外提供手动触发体检与最近一次报告。 为什么需要入口件：探针是无状态动作，入口收口「最近报告」的进程内持有；
- `HealthAction` sealed interface，`core/data/health/wire/HealthAction.kt:12`，文件 71 行 —— 修复动作密封分型；新增动作必须同步补映射口径与单测。 *
- `HealthActionOps` object，`core/data/health/wire/HealthAction.kt:34`，文件 71 行 —— 报告翻建议内核（纯函数，不改入参）。
- `DomainCount` data class，`core/data/health/wire/HealthDigest.kt:21`，文件 78 行 —— 单域计数快照。 @param healthy 清单登记且字节相符。 @param unlisted 在场但清单未登记。 @param dri
- `HealthDigest` object，`core/data/health/wire/HealthDigest.kt:36`，文件 78 行 ⚠同名2处 —— 聚合与最差域判定内核（纯函数，不改入参）。
- `HealthScanBudget` class，`core/data/health/wire/HealthScanBudget.kt:10`，文件 30 行 —— 扫描耗时预算：只做「是否到点」的纯判定，不取系统时钟。 为什么独立成缝：超时护栏口径要在探针与单测之间复用，时钟差值由调用方传入——生产接 
- `ScanMode` enum class，`core/data/health/wire/HealthScanPlan.kt:17`，文件 145 行 —— 扫描覆盖面三档：全量逐件  按域分层抽样  只扫首启主路径域。 *
- `ScanContext` enum class，`core/data/health/wire/HealthScanPlan.kt:29`，文件 145 行 —— 扫描语境：启动首轮 vs 后台空闲；语境先于预算决定档位。 *
- `ScanPlan` data class，`core/data/health/wire/HealthScanPlan.kt:45`，文件 145 行 —— 一轮体检的入选方案。 @param mode 覆盖面档位；与 [selected] 入选口径一一对应。 @param domains 本轮要
- `HealthScanPlan` object，`core/data/health/wire/HealthScanPlan.kt:62`，文件 145 行 —— 范围决策内核：输入清单目录、设备预算快照与按域摊平的清单条目，出 [ScanPlan]。 档位次序：启动语境直接 [ScanMode.BOO
- `ScanCancel` class，`core/data/health/wire/HealthScanner.kt:15`，文件 206 行 —— 扫描取消令牌：接线层在后台触发「停止体检」时置位；探针在下一件开跑前收口。 为什么独立令牌：取消是跨线程信号，置位方与探针方不互相持有引用；
- `ProbeStatus` sealed interface，`core/data/health/wire/HealthScanner.kt:28`，文件 206 行 —— 单件探针分级结论：对齐 source 层四级降级，另加探针自身异常档。 *
- `ProbeResult` data class，`core/data/health/wire/HealthScanner.kt:58`，文件 206 行 —— 单件探针结果。 @param domain 归属域；路径归一化失败的条目不会进入本层（清单摊平时已过域归一）。 @param path 清单
- `HealthReport` data class，`core/data/health/wire/HealthScanner.kt:76`，文件 206 行 —— 一轮扫描的封闭报告：逐件结果 + 是否被护栏收口。 @param partial true 表示本轮被取消令牌或耗时预算截断，[result
- `HealthScanner` class，`core/data/health/wire/HealthScanner.kt:90`，文件 206 行 —— 逐件扫描内核：按 [ScanPlan] 入选清单走解析器探针，单件异常隔离，护栏收口出报告。 接缝定位：分级判定归 `AssetResolv
