# core / core/dict 类清单（机检）

类 34 个，跨文件 14 个，其中简单类名在他处另有同名 1 个。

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
- `CharDictIndex` class，`core/dict/char/CharDictIndex.kt:19`，文件 174 行 —— 字 → 字书条目索引：吃 `dictchar_dict_cn.tsv`（音 + 义）与 `char_pinyin.txt`（补读音与来源），
- `CharDictStats` data class，`core/dict/char/CharDictStats.kt:9`，文件 33 行 —— 字书索引对账统计：总字数、多音字数、有异体字数、有说文条目数。 口径：多音字 = 读音列表 ≥ 2；异体字 = 异体列表非空；说文条目数取 
- `CharDictStatsResolver` object，`core/dict/char/CharDictStats.kt:16`，文件 33 行
- `CharEntry` data class，`core/dict/char/CharEntry.kt:15`，文件 24 行 ⚠同名3处 —— 单字字书条目：音  义  形  异体  出处的只读快照（core 零平台依赖，不持平台类型）。 可空字段口径（缺什么标什么，禁止用邻字段凑数
- `CharLookup` class，`core/dict/char/CharLookup.kt:14`，文件 50 行 —— 字书查询门面：在 [CharDictIndex] 之上暴露音  形  异体的只读查询。 契约：未收录字一律返 null  空表，不编造；每次
- `ShuowenEntry` data class，`core/dict/char/ShuowenIndex.kt:11`，文件 93 行 —— 说文  段注查询条目：字头对应一条《说文》释义快照。 [fanqie] 反切音、[radical] 所属部首、[confidence] 置信
- `ShuowenIndex` class，`core/dict/char/ShuowenIndex.kt:26`，文件 93 行 —— `char_shuowen.txt` 说文索引：字 → [ShuowenEntry]（规格称 .tsv，现盘扩展名 .txt，TSV 格式）
- `UsageEntry` data class，`core/dict/char/UsageIndex.kt:11`，文件 94 行 —— 字级用例条目：某字在某书里的一条书证  用例快照。 [book] 出处书名原样；[quote] 回源行逐字子串；[sources] 行内来源
- `UsageIndex` class，`core/dict/char/UsageIndex.kt:25`，文件 94 行 —— `char_usage.txt` 用法  用例索引：字 → 用例列表（规格称 .tsv，现盘扩展名 .txt，TSV 格式）。 装载函数注入
- `CiEntry` data class，`core/dict/ci/CiEntry.kt:13`，文件 20 行 —— 词条（词  成语）只读快照。 可空口径（缺什么标什么，禁止用邻字段凑数）： - [pinyin] 词级拼音；缺词级读音为 null，本层不逐
- `CiFormat` object，`core/dict/ci/CiFormat.kt:31`，文件 105 行 —— LDIC 二进制格式常量与头校验。 格式来源（以构建脚本为准，禁止凭猜改解析器）： - 写入：`data_scriptsbuild_dict
- `PrefixHits` data class，`core/dict/ci/CiLookup.kt:9`，文件 57 行 —— 前缀查询结果：[words] 命中词快照；[degraded] 为 true 表示本次未走前缀表、 退化为全表有序扫描（前缀表缺失，或表在场
- `CiLookup` class，`core/dict/ci/CiLookup.kt:17`，文件 57 行 —— 词条查询门面：在 [CiStore] 之上暴露精确查与前缀查的只读入口。 契约：未收录词一律返 null  空表，不编造；查询返回快照副本，
- `CiPinyinIndex` class，`core/dict/ci/CiPinyinIndex.kt:10`，文件 46 行 —— 词级拼音反查索引：按读音找词条。 多音字同词多拼：词条拼音单元格可能并列多个读音（逗号  顿号  分号  空格分隔）， 列首位即主音。反查时
- `CiStats` data class，`core/dict/ci/CiStats.kt:9`，文件 34 行 —— 词库对账统计：词条数、有拼音数、有释义数、前缀表首字桶数。 口径：有拼音 = 词级拼音非空；有释义 = 释义非空（空串与空白不计）； 前缀表
- `CiStatsOps` object，`core/dict/ci/CiStats.kt:16`，文件 34 行
- `CiStore` class，`core/dict/ci/CiStore.kt:22`，文件 216 行 —— 词条查询内核的存储层：注入 `(relPath) -> ByteArray?` 供数，core 不碰文件系统、不绑平台类型。 装载三件源表：
