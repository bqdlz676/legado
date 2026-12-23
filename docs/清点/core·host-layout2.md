# core / host/layout2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Cache2` class，`core/host/layout2/Cache.kt:11`，文件 46 行 —— 通用 LRU 缓存：访问序队首最久未用，超容量先踢队首；淘汰键按发生顺序留痕可回放。 口径与兜底： - 容量 ≤0 判 invalid：整机
- `LayoutStats` data class，`core/host/layout2/LayoutStats.kt:12`，文件 52 行 —— 排版测量层只读快照：测量总量、命中、淘汰、脏输入支路与命中率。 @param measureCount 测量调用总次数 @param hit
- `LayoutStatsRecorder` class，`core/host/layout2/LayoutStats.kt:27`，文件 52 行 —— 可变累加器：测量与淘汰决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做决策。 *
- `Measure2Result` data class，`core/host/layout2/Measure.kt:10`，文件 66 行 —— 单次测量回执：缓存命中与否、测得高度、是否脏输入。 @param height 测得高度；负宽判 invalid 时为 0，不回填缓存 @p
- `Measure` class，`core/host/layout2/Measure.kt:24`，文件 66 行 —— 宽→高测量缓存：同宽重复测量直接返缓存高并标 hit；负宽判 invalid 不入缓存。 口径与兜底： - 缓存上限 ≤0 退化为不缓存：每
