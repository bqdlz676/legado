# core / search/suggest 类清单（机检）

类 11 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `Suggestion` data class，`core/search/suggest/Suggestion.kt:17`，文件 52 行 —— 跨域建议条目：字  词  人物  地名  典故  专题六类候选的统一载体。 为什么需要：各路检索域（字典字、词典词、人物消歧、地名、典故、专
- `SuggestKind` enum class，`core/search/suggest/Suggestion.kt:33`，文件 52 行 —— 候选类别封闭枚举。 为什么顺序即优先级：同分情况下用户最常先落到一个字的释义，再到词，依次向外铺；枚举 声明顺序被 [SuggestionM
- `SuggestionBudget` object，`core/search/suggest/SuggestionBudget.kt:10`，文件 70 行 —— 单 provider 预算裁决：超时阈值与调用次数配额，纯逻辑，不碰线程时钟。 为什么不读时钟：合并层是纯 JVM 内核，elapsedMs
- `SuppressedEntry` data class，`core/search/suggest/SuggestionExplain.kt:10`，文件 52 行 —— 被同 `(kind, id)` 去重压制的一条候选：来源域、原始分、展示词，供 explain 留痕。 @param source 被压制候
- `SuggestionTrace` data class，`core/search/suggest/SuggestionExplain.kt:23`，文件 52 行 —— 一条保留结果的溯源轨迹：胜出来源、原始分、被压制清单。 @param source 胜出候选的来源域名 @param score 胜出候选的
- `SuggestionExplain` object，`core/search/suggest/SuggestionExplain.kt:35`，文件 52 行 —— 结果一句话来源说明：把溯源轨迹拼成可直接展示的短句。 为什么单独成件：文案口径集中一处，排序  去重规则改动时说明文案不漏改；与 `core
- `SuggestionMerger` object，`core/search/suggest/SuggestionMerger.kt:20`，文件 213 行 —— 跨域候选合并器：把各路 provider 的建议条目统一去重、排序、保底裁剪，出一屏候选。 〔去重口径〕同一 `(kind, id)` 视为
- `SuggestionMergeResult` data class，`core/search/suggest/SuggestionMerger.kt:189`，文件 213 行 —— 合并结论：上屏条目 + 逐条溯源轨迹 + 失败  跳过留痕。 @param entries 已去重、排序、裁剪的候选；顺序即上屏顺序 @pa
- `ProviderOutcome` sealed interface，`core/search/suggest/SuggestionMerger.kt:197`，文件 213 行 —— provider 级结果留痕封闭接口：失败（抛异常）与跳过（超预算）分列，便于分别统计。 *
- `SuggestionProvider` interface，`core/search/suggest/SuggestionProvider.kt:9`，文件 35 行 —— 单域候选供给函数式接口：给定查询串与本屏条数上限，回该域候选列表。 为什么是 SAM：合并层只依赖这个签名，各域实现可直接用 lambda 
- `SuggestionProviderRef` data class，`core/search/suggest/SuggestionProvider.kt:31`，文件 35 行 —— 供给引用：把可读域名与函数式接口绑成一条注入单元。 为什么单独绑名：SAM 接口不能再带一个抽象 name 字段；合并编排、失败留痕、来源 
