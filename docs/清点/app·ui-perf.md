# app / ui/perf 类清单（机检）

类 2 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `PerfTier` enum class，`ui/perf/contract/PerfTierParams.kt:14`，文件 102 行 —— S-08 性能红线 · 运行档位阶梯参数单源（平台无关层，纯数值）。 〔档位阶梯口径〕 依据 `docs立项-补条款-第二批.md` 第一节
- `PerfTierParams` object，`ui/perf/contract/PerfTierParams.kt:31`，文件 102 行 —— S-08 性能分档参数单源。所有阈值  比例集中在此一处，便于 grep 回源与单测兜底。
