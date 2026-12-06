# core / core/dedupe 类清单（机检）

类 2 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `ContentFingerprint` object，`core/dedupe/ContentFingerprint.kt:23`，文件 329 行 —— 章节正文内容指纹去重（纯规则内核，零平台依赖）。 为什么归 core：新章入库前与已有章节库做「重复  近重复  新增」判定，是零平台依赖的
- `DuplicateBookMergeArbiter` object，`core/dedupe/DuplicateBookMergeArbiter.kt:26`，文件 414 行 —— 书库「重复书合并裁决与数据归并」纯 JVM 内核件（零平台依赖）。 为什么归 core：两本（或多本）已被判为重复的整书记录，保留哪一本、阅
