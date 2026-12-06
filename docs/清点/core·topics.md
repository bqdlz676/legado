# core / topics 类清单（机检）

类 3 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `MingwuItem` data class，`core/topics/MingwuCatalog.kt:22`，文件 82 行 —— 名物条目：器物  草木  鸟兽  乐曲  官职等可索引物件的一条记录。 *
- `Catalog` data class，`core/topics/MingwuCatalog.kt:43`，文件 82 行 —— 名物目录：条目清单 + 名称 → 条目 id 索引快照。 〔不可变〕[byName] 为构建期一次性算定的 Map 副本，外部拿不到写入句柄
- `MingwuCatalog` object，`core/topics/MingwuCatalog.kt:55`，文件 82 行 —— 名物目录构建器：纯函数，无全局可变状态。 *
