# core / core/lexicon 类清单（机检）

类 36 个，跨文件 26 个，其中简单类名在他处另有同名 0 个。

- `Allusion` data class，`core/lexicon/allusion/Allusion.kt:18`，文件 33 行 —— 典故条目：典面回查后的出典锚载体。 可空字段显式 null 语义：本单只解析典面 ↔ 典故两张关系表，表里没有释义  出典书  出典行号  
- `AllusionCoverage` object，`core/lexicon/allusion/AllusionCoverage.kt:7`，文件 44 行 —— 命中覆盖对账：给定一串命中，分出「已识别  未识别典面」；未识别返原串， 供上层累计未解（对应 `_unresolved.tsv` 一类的长
- `AllusionIndex` class，`core/lexicon/allusion/AllusionIndex.kt:21`，文件 204 行 —— 典故双向索引：吃两张关系表文本（装载由装配层注入，core 不碰文件系统）， 建「典面 → List<Allusion>」与「Allusio
- `AllusionLookup` class，`core/lexicon/allusion/AllusionLookup.kt:12`，文件 92 行 —— 检索门面：[AllusionIndex] 之上做命中归并与排序。 归并口径：命中按区间升序；互相重叠（半开区间相交）的典面并成一个 [All
- `AllusionRank` object，`core/lexicon/allusion/AllusionRank.kt:14`，文件 37 行 —— 同句多典故排序：只定先后，不做取舍。 排序口径（逐级，平手才落下一级）： 1. 出典锚齐全者优先：sourceBook  sourceLin
- `LemmaHit` data class，`core/lexicon/allusion/LemmaHit.kt:14`，文件 22 行 —— 一条典面命中：区间由调用方（AC 匹配引擎  句读层）给定，本层不做扫描。 为什么命中区间外置：匹配引擎归 `coretextmatch`、
- `GlossStats2` data class，`core/lexicon/gloss2/GlossStats.kt:11`，文件 34 行 —— 义项层统计只读快照。 @property senseCount 入库义项总数（不含被去重的 dup） @property dupCount 
- `RankEntry` data class，`core/lexicon/gloss2/Rank.kt:10`，文件 30 行 —— 待排序义项条目：义项文本、使用频次、首见序号（同频破合用，序号小者在前）。 @property sense 义项文本 @property f
- `Rank2` object，`core/lexicon/gloss2/Rank.kt:20`，文件 30 行 —— 义项排序器：频次降序；同频按首见序；频次为 0 一律沉末位。 口径： - 非零频条目先排，freq 大者在前；freq 相等按 firstS
- `DupResult` enum class，`core/lexicon/gloss2/Sense.kt:4`，文件 47 行 —— 义项入账回执：ADDED 新义项；DUP 同词同义项重复；REJECTED 脏输入。 *
- `SenseRegistry` class，`core/lexicon/gloss2/Sense.kt:14`，文件 47 行 —— 义项登记表：词 → 义项列表；同词同义项去重并标 dup。 口径： - 义项按首见序保留；重复加入完全相同的义项不二次入库，dupCount
- `RefCoverage` object，`core/lexicon/ref/RefCoverage.kt:11`，文件 70 行 —— 已入账  未解对账：把条目索引的入账条数与 `_unresolved` 台账的未解条数按域并排， 供数据体检页看两域长尾余量。台账是只读汇总
- `RefDomain` enum class，`core/lexicon/ref/RefEntry.kt:7`，文件 36 行 —— 检索域：典章（六部政书：通典  文献通考  会要  会典  开元礼  辑稿）与 类书（事类汇编：太平御览  艺文类聚  北堂书钞  初学记）
- `RefEntry` data class，`core/lexicon/ref/RefEntry.kt:26`，文件 36 行 —— 典章  类书条目：分类浏览、按书翻页与锚定位的最小载体。 锚口径只认 `book + line`：[book] 为底本书名、[line] 为
- `RefIndex` class，`core/lexicon/ref/RefIndex.kt:20`，文件 186 行 —— 典章  类书条目索引：吃两张 `entries.tsv` 的行序列（装载由装配层注入，core 不碰文件系统）， 建两条只读倒排表：`域 →
- `RefQuery` class，`core/lexicon/ref/RefQuery.kt:10`，文件 49 行 —— 检索门面：[RefIndex] 之上做分类浏览、按书翻页、锚定位与关键词包含匹配。 口径纪律：只做只读查询，不改索引、不合并条目；命中按索引
- `RefStats` object，`core/lexicon/ref/RefStats.kt:9`，文件 50 行 —— 典章  类书统计快照：两域条目数、有分类条数、有引文条数、按书分布 Top N。 为什么统计独立成件：索引与检索门面不承担对账口径；上层（概
- `RhymeEntry` data class，`core/lexicon/rhyme2/Pingshui.kt:11`，文件 75 行 —— 平水韵 106 韵条目快照：韵目代表字 → 韵部编号。 @property title 韵目代表字（如「东」） @property sect
- `Pingshui` object，`core/lexicon/rhyme2/Pingshui.kt:26`，文件 75 行 —— 平水韵韵目表（106 韵口径：上平 15、下平 15、上声 29、去声 30、入声 17）。 判定口径： - 只收韵目代表字；韵内其余归属字
- `RhymeStats2` data class，`core/lexicon/rhyme2/RhymeStats.kt:11`，文件 59 行 —— 查韵统计只读快照。 @property lookups 累计查韵次数（命中 + miss + invalid 合计） @property m
- `RhymeStatsRecorder` class，`core/lexicon/rhyme2/RhymeStats.kt:31`，文件 59 行 —— 可变累加器：每次查韵回执就地递增；[snapshot] 冻结一帧，后续改动不回写快照。 为什么统计独立成件：韵目表与声调判定门面不承担对账口
- `Tone2` enum class，`core/lexicon/rhyme2/Tone.kt:9`，文件 35 行 —— 中古四声归类；[INVALID] 表示调类无法判定。 对照口径：中古平、上、去、入四声。现代普通话无入声（旧入声字派入阴平、阳平、 上、去）
- `GapRow` data class，`core/lexicon/skeleton/GapIndex.kt:11`，文件 88 行 —— 一条缺口记录：原表 `book expect_volume reason evidence_line`。 @property book 书名
- `GapIndex` class，`core/lexicon/skeleton/GapIndex.kt:24`，文件 88 行 —— 缺口卷索引：吃 `book_gaps.tsv` 文本，按书分组；供 [SkeletonLookup] 把缺口卷挡在命中之外。 为什么缺口要独
- `SkeletonIndex` class，`core/lexicon/skeleton/SkeletonIndex.kt:15`，文件 72 行 —— 卷篇骨架区间表：吃 `book_skeleton.tsv` 文本，按书分组的只读区间索引。 为什么纯文本入参：core 零平台依赖、不读 a
- `SkeletonLookup` class，`core/lexicon/skeleton/SkeletonLookup.kt:15`，文件 66 行 —— 卷篇骨架检索门面：正向区间表 [SkeletonIndex] + 负向缺口表 [GapIndex] 合并裁决。 命中口径（二分 + 区间含端
- `SkeletonStats` data class，`core/lexicon/skeleton/SkeletonStats.kt:14`，文件 50 行 —— 骨架  缺口统计快照：总卷数、入账书数、缺口条数、按缺口类别计数。 为什么统计独立成件：目录树与检索门面不承担对账口径；上层（书架概览  数
- `VolumeNode` data class，`core/lexicon/skeleton/SkeletonTree.kt:12`，文件 91 行 —— 目录树卷节点：卷次号 + 卷篇名 + 行号区间 + 字符数，供上层目录渲染。 @property volumeNo 卷次号。 @proper
- `BookTreeNode` data class，`core/lexicon/skeleton/SkeletonTree.kt:26`，文件 91 行 —— 目录树书节点：入账书带卷列表；未入账书 [entered] = false，[volumes] 为空表。 为什么未入账也出节点而不是整书省略
- `SkeletonTree` class，`core/lexicon/skeleton/SkeletonTree.kt:51`，文件 91 行 —— 目录树装配：骨架表 ∪ 缺口表的书名并集；骨架在册的书出卷列表，其余出未入账节点。 为什么吃两张表而不是只吃骨架：缺口在册但骨架未入账的书（
- `VolumeRow` data class，`core/lexicon/skeleton/VolumeRow.kt:17`，文件 26 行 —— 一卷  一篇  一回骨架记录：书内一行号区间 + 卷次号 + 卷篇名 + 字符数 + 注记。 为什么按行号区间而不是页码：落文正文以物理行入
- `LinkResult` enum class，`core/lexicon/variant2/Group.kt:4`，文件 80 行 —— 归并回执：MERGED 跨簇合并；CYCLE 两端已同簇（新边闭合为环）；REJECTED 脏输入。 *
- `VariantGroup2` class，`core/lexicon/variant2/Group.kt:14`，文件 80 行 —— 异体簇并查集：沿传递关系归并同一簇；路径压缩，不递归深扫，遇环只计数不爆栈。 口径： - link(a,b)：两端不在同一簇则合并；已同簇说
- `PairResult` enum class，`core/lexicon/variant2/VariantPair.kt:4`，文件 56 行 —— 登记回执：OK 入账；CONFLICT 异体已挂别的正体，保留先登；REJECTED 脏输入不记账。 *
- `VariantPair` class，`core/lexicon/variant2/VariantPair.kt:16`，文件 56 行 —— 异体字对登记表：正体 ⇄ 异体双向索引。 判定口径： - 一条异体只能挂一个正体；重复挂第二个正体标 CONFLICT，先登关系保留不覆写。
- `VariantStats` data class，`core/lexicon/variant2/VariantStats.kt:12`，文件 38 行 —— 异体层统计只读快照。 @property pairCount 已登记异体对条数（不含 conflict 拒登） @property conf
