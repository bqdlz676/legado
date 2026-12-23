# core / dict 类清单（机检）

类 17 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `DictSenseRanker` object，`core/dict/DictSenseRanker.kt:40`，文件 328 行 —— 字典义项排序与裁剪纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。 为什么存在：一条词条常带多个义项——现代常用义、古籍旧义、生僻冷
- `RawSense` data class，`core/dict/DictSenseRanker.kt:202`，文件 328 行 —— 原始义项输入（上游字典件把一条词条的每个意思落成一条本记录）。 @param originalIndex 在原始词条义项序列中的下标；全链路
- `SenseTier` enum class，`core/dict/DictSenseRanker.kt:211`，文件 328 行 —— 义项档位三档；`rank` 即排序优先级，数字小者排前。枚举集中一处，档位增减只改本件。
- `SenseRankResult` sealed interface，`core/dict/DictSenseRanker.kt:237`，文件 328 行 —— 排序裁剪结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
- `RankedSense` data class，`core/dict/DictSenseRanker.kt:271`，文件 328 行 —— 排序后的单条义项；文本已归一  截断，原始下标保留供回源。 *
- `RankTrace` data class，`core/dict/DictSenseRanker.kt:289`，文件 328 行 —— 裁剪留痕汇总：四类剔除  截断逐条可回源；成功态必带本对象，字段为空列表表示该类未发生。
- `BlankDropped` data class，`core/dict/DictSenseRanker.kt:305`，文件 328 行 —— 空白剔除留痕：记录原始下标与原文（可能为 `null`），供上游核对是否脏数据。 *
- `TierOffense` data class，`core/dict/DictSenseRanker.kt:311`，文件 328 行 —— 档位非法留痕：记录出问题的原始下标与非法档位码（含 `null`）。 *
- `DedupDropped` data class，`core/dict/DictSenseRanker.kt:317`，文件 328 行 —— 重复去重留痕：被去掉的重复条目下标 + 保留条目下标 + 归一文本，可回源比对。 *
- `OverflowDropped` data class，`core/dict/DictSenseRanker.kt:324`，文件 328 行 —— 超条数裁剪留痕：被裁条目的原始下标与档位，供上游按需展开查看。 *
- `VocabReviewScheduler` object，`core/dict/VocabReviewScheduler.kt:35`，文件 324 行 —— 生词本「间隔重复复习调度」纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。 为什么存在：生字本里的字  词需要按遗忘节奏安排下一次复
- `VocabEntry` data class，`core/dict/VocabReviewScheduler.kt:224`，文件 324 行 —— 生词条目快照（上游字典  生词本件落成后喂入调度器）。 @param id 稳定条目 id；空串落 [ReviewPlan.InvalidE
- `ReviewPlan` sealed interface，`core/dict/VocabReviewScheduler.kt:237`，文件 324 行 —— 单条复习结算结论（sealed 四态；调用方按态分支，不允许把任一态读成 `null` 兜底）。
- `ReviewStatus` enum class，`core/dict/VocabReviewScheduler.kt:272`，文件 324 行 —— 学习阶段：新词学习中  保持复习  已毕业  降级重学。 *
- `ReviewQueue` sealed interface，`core/dict/VocabReviewScheduler.kt:290`，文件 324 行 —— 复习队列结论（sealed 三态）。
- `QueuedEntry` data class，`core/dict/VocabReviewScheduler.kt:311`，文件 324 行 —— 队列中的单条条目：附权重、距今天数、逾期标记与锚点时刻，供排序与展示。 *
- `QueueTrace` data class，`core/dict/VocabReviewScheduler.kt:320`，文件 324 行 —— 队列留痕汇总：超出单日上限的条目不静默丢，凭 id 回源到次日队列。 *
