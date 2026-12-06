# core / core/meta 类清单（机检）

类 3 个，跨文件 2 个，其中简单类名在他处另有同名 2 个。

- `BookMetadataMerger` object，`core/meta/BookMetadataMerger.kt:18`，文件 441 行 —— 书籍元数据「多源合并与冲突裁决」纯 JVM 内核件（零平台依赖）。 为什么归 core：多源元数据字段级（而非整源级）裁决，是不绑 Andr
- `Provenance` data class，`core/meta/Provenance.kt:23`，文件 88 行 ⚠同名2处 —— 出处与许可标注：一条数据记录的来源合规凭证；五字段均为字符串，空白即判缺。 *
- `ProvenanceIssue` enum class，`core/meta/Provenance.kt:37`，文件 88 行 ⚠同名2处 —— 不合规原因：三类口径，code 为对外稳定编号，供审计  测试逐码断言。 *
