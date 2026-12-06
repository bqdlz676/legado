# core / lexicon/ref 类清单（机检）

类 6 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `RefCoverage` object，`core/lexicon/ref/RefCoverage.kt:11`，文件 70 行 —— 已入账  未解对账：把条目索引的入账条数与 `_unresolved` 台账的未解条数按域并排， 供数据体检页看两域长尾余量。台账是只读汇总
- `RefDomain` enum class，`core/lexicon/ref/RefEntry.kt:7`，文件 36 行 —— 检索域：典章（六部政书：通典  文献通考  会要  会典  开元礼  辑稿）与 类书（事类汇编：太平御览  艺文类聚  北堂书钞  初学记）
- `RefEntry` data class，`core/lexicon/ref/RefEntry.kt:26`，文件 36 行 —— 典章  类书条目：分类浏览、按书翻页与锚定位的最小载体。 锚口径只认 `book + line`：[book] 为底本书名、[line] 为
- `RefIndex` class，`core/lexicon/ref/RefIndex.kt:20`，文件 186 行 —— 典章  类书条目索引：吃两张 `entries.tsv` 的行序列（装载由装配层注入，core 不碰文件系统）， 建两条只读倒排表：`域 →
- `RefQuery` class，`core/lexicon/ref/RefQuery.kt:10`，文件 49 行 —— 检索门面：[RefIndex] 之上做分类浏览、按书翻页、锚定位与关键词包含匹配。 口径纪律：只做只读查询，不改索引、不合并条目；命中按索引
- `RefStats` object，`core/lexicon/ref/RefStats.kt:9`，文件 50 行 —— 典章  类书统计快照：两域条目数、有分类条数、有引文条数、按书分布 Top N。 为什么统计独立成件：索引与检索门面不承担对账口径；上层（概
