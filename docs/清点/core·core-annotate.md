# core / core/annotate 类清单（机检）

类 7 个，跨文件 7 个，其中简单类名在他处另有同名 0 个。

- `AnchorRelocator` object，`core/annotate/AnchorRelocator.kt:24`，文件 486 行 —— 书文本变更后批注锚点的重定位纯规则内核（纯 JVM，零平台依赖，可在纯 JVM 下单测）。 为什么归 core：正文被改字、章内增删、换源校
- `AnnotationAnchor` object，`core/annotate/AnnotationAnchor.kt:30`，文件 403 行 —— 读者批注锚点：批注记录原文片段 + 前后文指纹，在文本修订  换版本之后把批注重新钉回 新正文的纯规则内核（零平台依赖，可在纯 JVM 下单
- `AnnotationExport` object，`core/annotate/AnnotationExport.kt:24`，文件 407 行 —— 批注摘录导出与整理内核：把多本书的批注  摘录按三种组织方式排成可导出的纯数据 + Markdown 片段。 〔与 W63 锚点、W74 线
- `AnnotationThread` object，`core/annotate/AnnotationThread.kt:22`，文件 303 行 —— 批注讨论线程：一条批注之下挂多条回复，回复引用上一层父标识，按时间排成线程树； 提供折叠合并、按作者过滤、未读定位与线程摘要的纯规则内核（零
- `AnnotationValidity` object，`core/annotate/AnnotationValidity.kt:32`，文件 402 行 —— 批注随正文修订后的有效性判定纯规则内核（纯 JVM，零平台依赖，可在纯 JVM 下单测）。 为什么归 core：正文换版  校订  段内增删
- `BookmarkCluster` object，`core/annotate/BookmarkCluster.kt:30`，文件 438 行 —— 书签语义分组与聚类（纯规则内核，零平台依赖，纯 JVM 可测）。 〔与 W49 书签重定位的分工〕 - [io.legado.app.cor
- `HighlightLayerGrouping` object，`core/annotate/HighlightLayerGrouping.kt:30`，文件 461 行 —— 书签夹层归组（纯规则内核，零平台依赖，纯 JVM 可测）。 〔本件管什么〕「层」＝可以同时显隐的一批标记：同一章内跨页、跨段的批注  摘录 
