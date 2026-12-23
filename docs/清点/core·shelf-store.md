# core / shelf/store 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `InMemoryShelfStore` class，`core/shelf/store/InMemoryShelfStore.kt:11`，文件 26 行 —— 内存书架替身：按 id 去重存储，后写覆盖先写；loadAll 返回不可变副本，供单测与上层预览使用。 〔边界〕这是端口的测试替身，不是生产
- `ShelfDiff` data class，`core/shelf/store/ShelfDiff.kt:12`，文件 35 行 —— 两批书架条目的差量：新增 id  移除 id  字段变化 id；id 列表分别按新批、旧批出现次序排列，确定可测。 @param added
- `ShelfIndex` class，`core/shelf/store/ShelfIndex.kt:13`，文件 38 行 —— 书架内存索引：按 id  状态桶  关键词查询当前批次条目；rebuild 可整体换批而不新建对象。 〔纯函数边界〕索引只对构造时传入的批次
- `ShelfStore` interface，`core/shelf/store/ShelfStore.kt:15`，文件 23 行 —— 书架持久化端口：上层（本地库  缓存  测试替身）实现，领域层只依赖此接口。 〔纯函数与注入边界〕 - 本接口只有「全量读取」「全量写回」两
