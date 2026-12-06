# core / core/health 类清单（机检）

类 1 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `LibraryHealthScan` object，`core/health/LibraryHealthScan.kt:21`，文件 488 行 —— 书库数据体检：对书  章节  书签  进度快照做只读扫描，输出封闭问题清单。 为什么归 core：体检是零平台依赖的纯规则内核，只判断「数据
