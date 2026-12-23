# core / astro/deity 类清单（机检）

类 8 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `Deity` data class，`core/astro/deity/Deity.kt:15`，文件 37 行 —— 神祇条目域模型：只承载可回源字段，纯 JVM 纯数据，不渲染、不算星历、不联网、不取时钟。 字段口径（对齐本包检索契约）： - [id] 稳
- `DeityAsterism` class，`core/astro/deity/DeityAsterism.kt:9`，文件 24 行 —— 神祇 ↔ 星官对应反查：在条目表上建两张只读索引。 口径：对应关系只取自条目自带的 [Deity.asterismId]；本表不读星官表、不
- `DeityGraph` class，`core/astro/deity/DeityGraph.kt:9`，文件 81 行 —— 神祇关系邻接查询：在索引期建好的边清单上做纯函数检索，不改边、不补关系。 边方向口径：`主从` 行记为 `从属者 → 其主`，即 [Deit
- `DeityIndex` class，`core/astro/deity/DeityIndex.kt:19`，文件 246 行 —— 神祇谱系索引：吃两张 TSV 的行序列（装载由装配层注入，core 不碰文件系统、不联网）， 建 `id → Deity` 只读表与关系边清
- `DeityRelation` data class，`core/astro/deity/DeityIndex.kt:232`，文件 246 行 —— 一条有向关系边：[fromId] 经 [relation] 指向 [toId]；[category] 为白名单归并结果。 *
- `RelationCategory` enum class，`core/astro/deity/DeityIndex.kt:240`，文件 246 行 —— 关系类别：父  主、配偶、亲族、其他；其他类含敌对、同坛及任何未列类型。 *
- `DeitySearch` class，`core/astro/deity/DeitySearch.kt:9`，文件 33 行 —— 神祇检索：在条目表上按正名  别名  司职三字段做子串匹配，纯函数、不补全、不联想。 命中口径：任一字段包含关键词即命中；关键词去首尾空白，
- `DeityStats` data class，`core/astro/deity/DeityStats.kt:11`，文件 27 行 —— 神祇域对账统计：供体检页与单测对账，只做计数、不派生业务结论。 @param total 神祇条目总数。 @param asterismBo
