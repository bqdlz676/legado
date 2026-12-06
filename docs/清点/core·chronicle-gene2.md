# core / chronicle/gene2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GeneProfile` data class，`core/chronicle/gene2/Disambig.kt:12`，文件 88 行 —— 同名人物候选档案：四维皆可空，空维不参与打分。 @param id 候选唯一标识 @param birthYear 生年；未知为 null 
- `DisambigResult` data class，`core/chronicle/gene2/Disambig.kt:27`，文件 88 行 —— 消歧结果：入选者 + 可解释分项分。 @param chosen 入选候选 id @param scores 各候选总分（四维命中权重之和）
- `Disambig` object，`core/chronicle/gene2/Disambig.kt:40`，文件 88 行 —— 同名消歧：按生年  籍贯  官职  著作四维加权打分。 权重：生年 40、籍贯 25、官职 20、著作 15（生年排他性最强故权重最高）。 
- `GeneStats` data class，`core/chronicle/gene2/GeneStats.kt:11`，文件 58 行 —— 谱系批次只读统计快照。 @param traceCount 回溯次数（每次 [Lineage.trace] 记一次） @param cycl
- `GeneStatsRecorder` class，`core/chronicle/gene2/GeneStats.kt:28`，文件 58 行 —— 谱系统计累加器：回溯结果与消歧结论就地上报，[snapshot] 冻结一帧只读快照。 链长均值按回溯次数摊：链长反映「一次回溯摸出几代」，按
- `LineageResult` data class，`core/chronicle/gene2/Lineage.kt:9`，文件 41 行 —— 父系链回溯结果。 @param chain 自下而上祖先序列（含起点本人）；成环时截断到首次重复节点之前 @param cycle 回溯中回
- `Lineage` object，`core/chronicle/gene2/Lineage.kt:17`，文件 41 行 —— 父系谱回溯：给定 子→父 映射，从 [child] 向上列出祖先序列。 边界口径：映射缺父即止；遇环标 [LineageResult.cyc
