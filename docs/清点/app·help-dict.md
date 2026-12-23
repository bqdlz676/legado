# app / help/dict 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 2 个。

- `ChineseDict` object，`help/dict/ChineseDict.kt:19`，文件 221 行 ⚠同名2处 —— 模块 D1 · 字典数据 Provider（纯 Kotlin 离线数据层，不依赖 Android Context）。 对齐规格切片-02 §
- `CharEntry` data class，`help/dict/DictModels.kt:24`，文件 49 行 ⚠同名3处 —— 单字条目。 @property char 字头（简体通行字形，单字） @property pinyin 首读音（带声调）；一字多音的其余读音
- `WordHit` data class，`help/dict/DictModels.kt:42`，文件 49 行 —— 多字词命中（2~5 字，长词优先）。 @property word 命中词形 @property start 命中起点（含，原文下标） @p
- `DictSeedData` internal object，`help/dict/DictSeedData.kt:17`，文件 681 行 —— 模块 D1 · 离线种子数据（少量有出处，先跑通；不灌无来源的海量数据）。 行格式（Tab 分隔，缺项留空）： 字表 [CHAR_TSV] 
- `DictSource` internal object，`help/dict/DictSource.kt:12`，文件 34 行 —— 出处标注常量（规格 §升格做：数据可信 = 命）。 版权口径： - 《说文解字》取大徐本（南唐宋·徐铉校定本）公版影印系统的字头与释文， 不
