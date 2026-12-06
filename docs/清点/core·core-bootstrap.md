# core / core/bootstrap 类清单（机检）

类 8 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `DomainStatus` sealed interface，`core/bootstrap/BootReport.kt:9`，文件 56 行 —— 单域装配三态。 为什么三态互斥：接上  主动跳过  装配失败是三类不同结论，体检页与重试策略各走各的出口； 用 sealed 收口，禁止用一
- `DomainReport` data class，`core/bootstrap/BootReport.kt:28`，文件 56 行 ⚠同名2处 —— 单域装配结论。 @param domain 域标识，与 [CoreWiringTable] 常量一致 @param status 三态之一，
- `BootReport` data class，`core/bootstrap/BootReport.kt:39`，文件 56 行 —— 整轮装配报告：逐域结论 + 总耗时。 不写百分比口径：预算  覆盖率归体检页另算，本件只留原始毫秒与三态事实。
- `CoreBootstrap` object，`core/bootstrap/CoreBootstrap.kt:42`，文件 262 行 —— core 侧统一装配门面启动器：按 [CoreWiringTable.ORDER] 逐域接线，出 [CoreServices] 只读门面。 
- `BootResult` data class，`core/bootstrap/CoreBootstrap.kt:257`，文件 262 行 —— 装配产物：门面 + 逐域报告 + 最低保障自检结论。
- `CoreBootstrapCheck` object，`core/bootstrap/CoreBootstrapCheck.kt:9`，文件 39 行 —— 装配静态自检：同一资产源下最低保障域是否全部接上。 为什么独立成件：启动链只负责接线，「接没接齐」是另一条判定口径；自检件可被 UI 体检页
- `CoreServices` class，`core/bootstrap/CoreServices.kt:30`，文件 91 行 —— core 侧统一只读门面：UI 层拿到本对象即可按域取能力，不直接 new 任何内核器官。 接线口径：每个字段可空；某域没接上就是 null
- `CoreWiringTable` object，`core/bootstrap/CoreWiringTable.kt:12`，文件 117 行 —— 装配顺序与依赖常量表。 为什么顺序收口在本件：启动链按表序逐域接线，先后次序一旦散落进各 builder，后续插域  调序无人能一眼看清前置
