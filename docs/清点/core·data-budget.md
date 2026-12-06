# core / data/budget 类清单（机检）

类 8 个，跨文件 5 个，其中简单类名在他处另有同名 2 个。

- `ResidentTier` enum class，`core/data/budget/BudgetPlanner.kt:9`，文件 181 行 —— 内存档位裁决结果：常驻内存  仅留索引  点击按需加载。 三档互斥，与打包下载的 [io.legado.app.core.pack.Pack
- `PlanEntry` data class，`core/data/budget/BudgetPlanner.kt:31`，文件 181 行 —— 单个数据域的裁决条目：档位 + 实际占用字节 + 未够档时的缺口与挤占来源。 @param domainId 对应 [BudgetReque
- `Plan` data class，`core/data/budget/BudgetPlanner.kt:48`，文件 181 行 ⚠同名2处 —— 一次预算裁决的完整结果：设备快照 + 各域条目 + 剩余字节。 @param device 裁决所用设备预算（钳制后的快照） @param 
- `BudgetPlanner` object，`core/data/budget/BudgetPlanner.kt:73`，文件 181 行 —— 数据面内存预算贪心裁决内核（纯函数、零平台依赖，可纯 JVM 单测）。 为什么贪心够用：数据域数量是个位数到几十（注疏  典故  人物出场 
- `BudgetReport` object，`core/data/budget/BudgetReport.kt:9`，文件 22 行 —— 一行文本摘要：各域档位 + 占用字节 + 剩余字节；可直接进日志与体检页，可单测钉住格式。 为什么只出一行：降级日志环形缓冲（`coreda
- `BudgetRequest` data class，`core/data/budget/BudgetRequest.kt:16`，文件 31 行 —— 一个数据域在内存三档（常驻  仅索引  按需加载）下的诉求快照。 为什么只读：裁决是纯函数，入参集合在 Planner 内复制后排序，调用方
- `BudgetVerdict` object，`core/data/budget/BudgetVerdict.kt:11`，文件 47 行 ⚠同名3处 —— 给上层的一句话裁决结论：某域能否常驻；不能常驻时缺多少字节、被谁挤掉。 为什么单独成缝：[BudgetPlanner] 出的是结构化档位表，
- `DeviceBudget` data class，`core/data/budget/DeviceBudget.kt:18`，文件 45 行 —— 设备内存预算快照：总内存  堆上限  数据面之外需保留的字节。 为什么单独成缝：可用字节必须由平台侧（系统内存读数、进程堆上限）归一后注入，
