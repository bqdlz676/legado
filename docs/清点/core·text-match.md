# core / text/match 类清单（机检）

类 5 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `AhoCorasick` class，`core/text/match/AhoCorasick.kt:15`，文件 155 行 ⚠同名2处 —— 词条多模式匹配 AC 自动机（纯 Kotlin 标准库，零平台依赖，构建后不可变）。 为什么归 coretextmatch：词条命中（典故 
- `HitMerger` object，`core/text/match/HitMerger.kt:12`，文件 68 行 —— 命中区间合并与抑制（纯函数，不改入参）。 为什么单独成件：一趟原始扫描可能吐出互相重叠的多条命中（「中国人」压住「中国」）， 高亮与卡片不能
- `MatchBudget` data class，`core/text/match/MatchBudget.kt:10`，文件 64 行 —— 单次扫描预算：命中数上限 + 软时限双闸（参数化，不读配置  不抛异常  不卡死）。 为什么需要：正文里叠词、口语重复会让命中数在极端输入下
- `TermDictionary` object，`core/text/match/TermDictionary.kt:16`，文件 164 行 —— 词条装载与简繁折叠、去重（纯 JVM，只调 [ScriptVariantMapper] 公开 API，不改其源码）。 为什么需要这一层：TS
- `TermIndex` class，`core/text/match/TermIndex.kt:12`，文件 108 行 —— 词条索引对外门面：词典装载 → AC 自动机 → 原始命中  最长优先裁决  预算截断一条链。 为什么归 match 包：上层（正文高亮、人
