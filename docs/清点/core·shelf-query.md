# core / shelf/query 类清单（机检）

类 3 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfQueryEngine` class，`core/shelf/query/ShelfQueryEngine.kt:16`，文件 46 行 —— 查询引擎：在内存索引上完成「过滤 → 排序 → 分页」三段流水线；纯同步、纯函数口径。 〔边界〕引擎不持有索引以外的状态，不记忆上一次分页位
- `ShelfService` class，`core/shelf/query/ShelfService.kt:18`，文件 57 行 —— 书架领域门面：对上暴露刷新  查询  新增更新  移除四个方法，对内委托 store 端口与内存索引。 〔纯函数与注入边界〕 - 持久化依赖
- `ShelfStats` data class，`core/shelf/query/ShelfStats.kt:12`，文件 46 行 —— 书架统计快照：总数、四态分桶计数、总体积；纯函数聚合，不持有历史趋势。 〔边界〕本件只做当前批次的一次性合计；时间趋势、目标达成率属于外层统
