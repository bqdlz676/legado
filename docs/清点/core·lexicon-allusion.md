# core / lexicon/allusion 类清单（机检）

类 6 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `Allusion` data class，`core/lexicon/allusion/Allusion.kt:18`，文件 33 行 —— 典故条目：典面回查后的出典锚载体。 可空字段显式 null 语义：本单只解析典面 ↔ 典故两张关系表，表里没有释义  出典书  出典行号  
- `AllusionCoverage` object，`core/lexicon/allusion/AllusionCoverage.kt:7`，文件 44 行 —— 命中覆盖对账：给定一串命中，分出「已识别  未识别典面」；未识别返原串， 供上层累计未解（对应 `_unresolved.tsv` 一类的长
- `AllusionIndex` class，`core/lexicon/allusion/AllusionIndex.kt:21`，文件 204 行 —— 典故双向索引：吃两张关系表文本（装载由装配层注入，core 不碰文件系统）， 建「典面 → List<Allusion>」与「Allusio
- `AllusionLookup` class，`core/lexicon/allusion/AllusionLookup.kt:12`，文件 92 行 —— 检索门面：[AllusionIndex] 之上做命中归并与排序。 归并口径：命中按区间升序；互相重叠（半开区间相交）的典面并成一个 [All
- `AllusionRank` object，`core/lexicon/allusion/AllusionRank.kt:14`，文件 37 行 —— 同句多典故排序：只定先后，不做取舍。 排序口径（逐级，平手才落下一级）： 1. 出典锚齐全者优先：sourceBook  sourceLin
- `LemmaHit` data class，`core/lexicon/allusion/LemmaHit.kt:14`，文件 22 行 —— 一条典面命中：区间由调用方（AC 匹配引擎  句读层）给定，本层不做扫描。 为什么命中区间外置：匹配引擎归 `coretextmatch`、
