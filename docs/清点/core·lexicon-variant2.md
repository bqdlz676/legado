# core / lexicon/variant2 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `LinkResult` enum class，`core/lexicon/variant2/Group.kt:4`，文件 80 行 —— 归并回执：MERGED 跨簇合并；CYCLE 两端已同簇（新边闭合为环）；REJECTED 脏输入。 *
- `VariantGroup2` class，`core/lexicon/variant2/Group.kt:14`，文件 80 行 —— 异体簇并查集：沿传递关系归并同一簇；路径压缩，不递归深扫，遇环只计数不爆栈。 口径： - link(a,b)：两端不在同一簇则合并；已同簇说
- `PairResult` enum class，`core/lexicon/variant2/VariantPair.kt:4`，文件 56 行 —— 登记回执：OK 入账；CONFLICT 异体已挂别的正体，保留先登；REJECTED 脏输入不记账。 *
- `VariantPair` class，`core/lexicon/variant2/VariantPair.kt:16`，文件 56 行 —— 异体字对登记表：正体 ⇄ 异体双向索引。 判定口径： - 一条异体只能挂一个正体；重复挂第二个正体标 CONFLICT，先登关系保留不覆写。
- `VariantStats` data class，`core/lexicon/variant2/VariantStats.kt:12`，文件 38 行 —— 异体层统计只读快照。 @property pairCount 已登记异体对条数（不含 conflict 拒登） @property conf
