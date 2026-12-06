# core / core/index 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `BodyIndexPlanner` object，`core/index/BodyIndexPlanner.kt:41`，文件 425 行 —— 正文全文索引分片构建与增量更新裁决纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。 为什么归 core：一本书首次打开、或正文发生增
- `TocDriftRepairer` object，`core/index/TocDriftRepairer.kt:19`，文件 420 行 —— 目录与正文错位检测与自愈裁决纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。 为什么归 coreindex：目录条目快照、正文实际切
- `TocFlattener` object，`core/index/TocFlattener.kt:16`，文件 294 行 —— 目录树扁平化纯规则内核：把任意深度的卷  章  节树按展开状态压成一维行列表，供目录面板惰性列表消费。 为什么归 coreindex：折叠态
- `TocPositionTracker` object，`core/index/TocPositionTracker.kt:30`，文件 402 行 —— 目录「当前位置定位与展开路径裁决」纯规则内核：吃已压平的目录条目表 + 阅读游标，裁决当前落在哪一条、 该把哪条祖先链展开、每行处于展开  
