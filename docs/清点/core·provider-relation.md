# core / provider/relation 类清单（机检）

类 4 个，跨文件 1 个，其中简单类名在他处另有同名 2 个。

- `RelationKind` enum class，`core/provider/relation/PersonRelationProvider.kt:12`，文件 138 行 ⚠同名2处 —— 人物关系十类枚举（纯 JVM、确定性、零平台依赖）。 口径回源：`peopleperson_relation.tsv` 的 `relatio
- `Relation` data class，`core/provider/relation/PersonRelationProvider.kt:58`，文件 138 行 ⚠同名2处 —— 一条人物关系记录：两端人名 + 关系类 + 有向标记 + 出处上下文。 @param directed `true` 表示关系有方向（sou
- `PersonRelationProvider` interface，`core/provider/relation/PersonRelationProvider.kt:72`，文件 138 行 —— 人物关系查询接缝：可多实现、可留空；查不到返回空集合，不崩。 归属边界：本层只查人物之间的关系边；人物生卒  著作归 D2 人物层，本件不重
- `InMemoryPersonRelationProvider` class，`core/provider/relation/PersonRelationProvider.kt:84`，文件 138 行 —— 内存装配实现：条目经构造注入；生产经供给层注文本，测试经 [fromText] 注内联样本， 两条路径共用同一套解析与查询口径。
