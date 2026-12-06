# core / text/normalize 类清单（机检）

类 7 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `NormalizeCache` class，`core/text/normalize/NormalizeCache.kt:14`，文件 81 行 —— 归一结果 LRU 缓存：按原文串缓存 [NormalizedText]，命中  未命中分别计数。 为什么需要缓存：同一章节文本会被匹配层、检
- `NormalizeProfile` enum class，`core/text/normalize/NormalizeProfile.kt:13`，文件 61 行 —— 归一档位三档：严格  通行  宽松；默认通行，档位常量集中在 companion 区。 为什么分档：归一是「召回 vs 误合并」的权衡——档
- `NormalizeRule` sealed class，`core/text/normalize/NormalizeRule.kt:12`，文件 59 行 —— 字面归一规则封闭类：映射  剔零宽  统一标点三类互斥；规则 id 进 hits 供回源排查。 为什么做成 sealed 而不是布尔开关：归
- `NormalizeTable` class，`core/text/normalize/NormalizeTable.kt:15`，文件 67 行 —— 注入式正字映射表：源字形 → 目标正字，附反向查询；表为空时退化为恒等，不抛异常。 为什么由调用方注入：字表来自 `dictchar_dic
- `TextNormalizer` class，`core/text/normalize/TextNormalizer.kt:16`，文件 152 行 ⚠同名3处 —— 字面归一器：注入映射表 + 档位，输出归一后文本、改动标记与命中留痕。 为什么归 core：匹配层拿字面直配会被繁简  异体  避讳缺笔漏命
- `NormalizedText` data class，`core/text/normalize/TextNormalizer.kt:130`，文件 152 行 —— 归一结果（不可变纯数据）：归一后文本 + 是否改动 + 命中留痕。 @param text 归一后文本；未改动时与原文同值。 @param 
- `NormalizeHit` data class，`core/text/normalize/TextNormalizer.kt:145`，文件 152 行 —— 单条命中留痕（不可变）：定位是哪条规则在原文哪个位置改了哪个字。 @param ruleId 规则 id：繁简  异体  避讳分组名，或剔零
