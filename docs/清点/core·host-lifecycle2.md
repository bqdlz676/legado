# core / host/lifecycle2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Guard2Result` data class，`core/host/lifecycle2/Guard.kt:10`，文件 46 行 —— 迁移守卫回执：结果阶、是否被拒、被拒原因。 @param next 迁移后的阶；被拒时保持原阶 @param rejected 是否被判非法
- `Guard2` class，`core/host/lifecycle2/Guard.kt:24`，文件 46 行 —— 迁移守卫：非法迁移保持原阶并标 rejected，不抛异常；DESTROYED 为终态不可离开。 口径与兜底： - 任何非法事件都不冒泡异常
- `LifeStats` data class，`core/host/lifecycle2/LifeStats.kt:10`，文件 49 行 —— 生命周期层只读快照：迁移总量、被拒次数、各阶停留计数。 @param transitions 迁移尝试总次数（含合法与被拒） @param 
- `LifeStatsRecorder` class，`core/host/lifecycle2/LifeStats.kt:23`，文件 49 行 —— 可变累加器：迁移判定点就地递增，取 [snapshot] 冻结一帧上报；本层不做状态推进。 *
- `Stage2` enum class，`core/host/lifecycle2/Stage.kt:9`，文件 31 行 —— 宿主生命周期五阶：创建 → 启动 → 恢复 → 暂停 → 销毁。 阶序约定：CREATED 已建未上屏；STARTED 已上屏未获焦；RES
