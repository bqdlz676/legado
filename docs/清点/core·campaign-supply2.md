# core / campaign/supply2 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `LoadOutcome` data class，`core/campaign/supply2/Load.kt:10`，文件 54 行 —— 载重分配结果快照。 @param allocations 各节点分到的载重；与需求表等长 @param capped 各节点是否超载（按需求
- `Load` object，`core/campaign/supply2/Load.kt:25`，文件 54 行 —— 载重分配器：按需求比加权重分总载重。 口径与兜底： - 总需求 >0：各节点份额 = 总载重 × 需求  总需求；份额超过自身需求时压到需求
- `RouteTrace` data class，`core/campaign/supply2/Route.kt:11`，文件 41 行 —— 粮道路线里程结果快照。 @param length 折线累计里程（欧氏距离逐段求和）；invalid 时为 0 @param invalid
- `Route` object，`core/campaign/supply2/Route.kt:23`，文件 41 行 —— 粮道折线里程器：逐段累加相邻营站点的欧氏距离。 口径与兜底： - 空点列判 invalid；只有一个站点时折线无段可走，同样判 invali
- `SupplyStats` data class，`core/campaign/supply2/SupplyStats.kt:11`，文件 56 行 —— 粮道载重画像只读快照。 @param routeCount 上报的路线条数 @param invalidCount 非法路线（空点列  单点
- `SupplyStatsRecorder` class，`core/campaign/supply2/SupplyStats.kt:29`，文件 56 行 —— 粮道载重计数累加器：逐次上报路线与分配结果，快照冻结一帧。 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载， 互不引用
