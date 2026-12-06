# core / core/cache 类清单（机检）

类 2 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `ChapterCacheEvictor` object，`core/cache/ChapterCacheEvictor.kt:19`，文件 273 行 —— 章节缓存淘汰决策纯函数内核（零平台依赖，可纯 JVM 单测）。 为什么归 core：缓存该留哪几章、该先丢哪几章，是由「字节预算、当前章位置
- `PrefetchWindowPlanner` object，`core/cache/PrefetchWindowPlanner.kt:32`，文件 430 行 —— 预取窗口规划与水位自适应纯函数内核（零平台依赖，可纯 JVM 单测）。 为什么归 core：「读完当前章后接下来按什么顺序预取几章、水位高时
