# core / core/share 类清单（机检）

类 1 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `ShareCodec` object，`core/share/ShareCodec.kt:27`，文件 440 行 —— 分享参数编解码（纯 JVM 内核，零平台依赖）。 为什么归 core：把「书标识 + 章定位 + 阅读位置 + 版本」压成一条 URL 安全
