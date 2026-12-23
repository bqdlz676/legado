# core / book/catalog 类清单（机检）

类 5 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `BookCatalog` class，`core/book/catalog/BookCatalog.kt:17`，文件 282 行 —— 书目元数据索引：吃 `_catalog.tsv` 与 `_language.tsv`（装载函数注入，core 不碰文件系统）， 建 `id 
- `BookCatalogStats` class，`core/book/catalog/BookCatalogStats.kt:10`，文件 28 行 —— 目录盘点统计：总书目、有作者条数、朝代种数、类别种数。 口径按条数计，不写百分比：作者是否入账只看 [BookMeta.author] 是否
- `BookGroups` class，`core/book/catalog/BookGroups.kt:10`，文件 38 行 —— 目录页分组：按朝代  类别把书目分桶，出组内条目清单与组计数。 未题朝代  未题类别（字段缺省）统一落 [UNLABELED] 桶，不丢条目
- `BookMeta` data class，`core/book/catalog/BookMeta.kt:21`，文件 40 行 ⚠同名2处 —— 书目元数据条目：一行（或同 id 合并后的多行）底本在目录层的只读快照。 字段口径以 `appsrcmainassetsbooks_cata
- `BookQuery` class，`core/book/catalog/BookQuery.kt:10`，文件 81 行 —— 书目查询门面：在 [BookCatalog] 只读表上做直取、朝代  类别  作者筛选与关键词包含检索。 归一在此层做一次：全角 ASCII
