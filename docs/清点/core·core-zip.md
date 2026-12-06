# core / core/zip 类清单（机检）

类 1 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `ArchiveImportSelector` object，`core/zip/ArchiveImportSelector.kt:26`，文件 439 行 —— 压缩包导入选择内核（纯规则，零平台依赖、不解压）。 为什么归 core：把一个压缩包交给导入流程之前，先要在纯 JVM 侧回答两件事—— 「
