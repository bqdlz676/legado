# core / dict/char 类清单（机检）

类 9 个，跨文件 6 个，其中简单类名在他处另有同名 1 个。

- `CharDictIndex` class，`core/dict/char/CharDictIndex.kt:19`，文件 174 行 —— 字 → 字书条目索引：吃 `dictchar_dict_cn.tsv`（音 + 义）与 `char_pinyin.txt`（补读音与来源），
- `CharDictStats` data class，`core/dict/char/CharDictStats.kt:9`，文件 33 行 —— 字书索引对账统计：总字数、多音字数、有异体字数、有说文条目数。 口径：多音字 = 读音列表 ≥ 2；异体字 = 异体列表非空；说文条目数取 
- `CharDictStatsResolver` object，`core/dict/char/CharDictStats.kt:16`，文件 33 行
- `CharEntry` data class，`core/dict/char/CharEntry.kt:15`，文件 24 行 ⚠同名3处 —— 单字字书条目：音  义  形  异体  出处的只读快照（core 零平台依赖，不持平台类型）。 可空字段口径（缺什么标什么，禁止用邻字段凑数
- `CharLookup` class，`core/dict/char/CharLookup.kt:14`，文件 50 行 —— 字书查询门面：在 [CharDictIndex] 之上暴露音  形  异体的只读查询。 契约：未收录字一律返 null  空表，不编造；每次
- `ShuowenEntry` data class，`core/dict/char/ShuowenIndex.kt:11`，文件 93 行 —— 说文  段注查询条目：字头对应一条《说文》释义快照。 [fanqie] 反切音、[radical] 所属部首、[confidence] 置信
- `ShuowenIndex` class，`core/dict/char/ShuowenIndex.kt:26`，文件 93 行 —— `char_shuowen.txt` 说文索引：字 → [ShuowenEntry]（规格称 .tsv，现盘扩展名 .txt，TSV 格式）
- `UsageEntry` data class，`core/dict/char/UsageIndex.kt:11`，文件 94 行 —— 字级用例条目：某字在某书里的一条书证  用例快照。 [book] 出处书名原样；[quote] 回源行逐字子串；[sources] 行内来源
- `UsageIndex` class，`core/dict/char/UsageIndex.kt:25`，文件 94 行 —— `char_usage.txt` 用法  用例索引：字 → 用例列表（规格称 .tsv，现盘扩展名 .txt，TSV 格式）。 装载函数注入
