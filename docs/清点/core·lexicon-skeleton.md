# core / lexicon/skeleton 类清单（机检）

类 9 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `GapRow` data class，`core/lexicon/skeleton/GapIndex.kt:11`，文件 88 行 —— 一条缺口记录：原表 `book expect_volume reason evidence_line`。 @property book 书名
- `GapIndex` class，`core/lexicon/skeleton/GapIndex.kt:24`，文件 88 行 —— 缺口卷索引：吃 `book_gaps.tsv` 文本，按书分组；供 [SkeletonLookup] 把缺口卷挡在命中之外。 为什么缺口要独
- `SkeletonIndex` class，`core/lexicon/skeleton/SkeletonIndex.kt:15`，文件 72 行 —— 卷篇骨架区间表：吃 `book_skeleton.tsv` 文本，按书分组的只读区间索引。 为什么纯文本入参：core 零平台依赖、不读 a
- `SkeletonLookup` class，`core/lexicon/skeleton/SkeletonLookup.kt:15`，文件 66 行 —— 卷篇骨架检索门面：正向区间表 [SkeletonIndex] + 负向缺口表 [GapIndex] 合并裁决。 命中口径（二分 + 区间含端
- `SkeletonStats` data class，`core/lexicon/skeleton/SkeletonStats.kt:14`，文件 50 行 —— 骨架  缺口统计快照：总卷数、入账书数、缺口条数、按缺口类别计数。 为什么统计独立成件：目录树与检索门面不承担对账口径；上层（书架概览  数
- `VolumeNode` data class，`core/lexicon/skeleton/SkeletonTree.kt:12`，文件 91 行 —— 目录树卷节点：卷次号 + 卷篇名 + 行号区间 + 字符数，供上层目录渲染。 @property volumeNo 卷次号。 @proper
- `BookTreeNode` data class，`core/lexicon/skeleton/SkeletonTree.kt:26`，文件 91 行 —— 目录树书节点：入账书带卷列表；未入账书 [entered] = false，[volumes] 为空表。 为什么未入账也出节点而不是整书省略
- `SkeletonTree` class，`core/lexicon/skeleton/SkeletonTree.kt:51`，文件 91 行 —— 目录树装配：骨架表 ∪ 缺口表的书名并集；骨架在册的书出卷列表，其余出未入账节点。 为什么吃两张表而不是只吃骨架：缺口在册但骨架未入账的书（
- `VolumeRow` data class，`core/lexicon/skeleton/VolumeRow.kt:17`，文件 26 行 —— 一卷  一篇  一回骨架记录：书内一行号区间 + 卷次号 + 卷篇名 + 字符数 + 注记。 为什么按行号区间而不是页码：落文正文以物理行入
