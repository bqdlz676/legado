# core / data/source 类清单（机检）

类 15 个，跨文件 5 个，其中简单类名在他处另有同名 2 个。

- `ResolveStatus` sealed interface，`core/data/source/AssetResolver.kt:14`，文件 157 行 ⚠同名2处 —— 解析结论分级：正常  清单未登记（降级可读） 字节漂移（降级记 issue） 文件缺失。 分级次序与 [AssetResolver.reso
- `AssetHandle` class，`core/data/source/AssetResolver.kt:34`，文件 157 行 —— 一件已定位资产的读取句柄：包源 + 路径；流按需打开，不缓存全表。 大表调用方应走 [open] 流式读，不调 [text] 把整表拉进内存
- `ResolvedAsset` data class，`core/data/source/AssetResolver.kt:60`，文件 157 行 —— 解析结果：句柄可空（Missing），降级原因与清单条目  契约一并带出，供「数据体检」页读。 @param status 分级结论；[he
- `AssetResolver` class，`core/data/source/AssetResolver.kt:81`，文件 157 行 —— 资产解析入口：按域 + 资产名定位文件，过契约登记与清单核对，失败分级降级。 判定次序：路径空 → 返 null；文件不在场 → [Reso
- `AssetSource` interface，`core/data/source/AssetSource.kt:15`，文件 76 行 ⚠同名2处 —— 资产源接缝：按 assets 相对路径取字节流  在场判定  字节数。 为什么单独成缝：core 内核不绑定 Android 包；asset
- `FileAssetSource` class，`core/data/source/AssetSource.kt:32`，文件 76 行 —— 桌面  测试实现：根目录下解析相对路径。 适用条件：纯 JVM 测试与桌面装配；路径做 `..` 目录穿越拦截，禁止穿出根目录。
- `MapAssetSource` class，`core/data/source/AssetSource.kt:65`，文件 76 行 —— Android 侧注入实现：外部 lambda 按路径给字节数组，内核不持有任何平台类型。 适用条件：生产装配把 AssetManager 
- `DegradationRecord` data class，`core/data/source/DegradationLog.kt:4`，文件 46 行 —— 一条降级记录：路径 + 分级原因 + 时间戳（时钟由注入 lambda 给，内核不取系统时钟随机）。 *
- `DegradationLog` class，`core/data/source/DegradationLog.kt:16`，文件 46 行 —— 进程内环形降级缓冲：固定容量，记最近 N 次降级；不写磁盘、不依赖日志框架。 为什么环形：「数据体检」页只需最近一批问题，全量留内存会随长会
- `ManifestEntry` data class，`core/data/source/ManifestCatalog.kt:6`，文件 267 行 —— 清单一条登记：路径 → 行数  字节数  摘要  生成器  快照。 *
- `DomainStat` data class，`core/data/source/ManifestCatalog.kt:17`，文件 267 行 —— 域汇总：清单 domains 段按域聚合的文件数  行数  字节数。 *
- `SizeCheck` sealed interface，`core/data/source/ManifestCatalog.kt:26`，文件 267 行 —— 字节数核对结论：相符  不符（带期望与实测） 清单无登记。 *
- `ManifestCatalog` class，`core/data/source/ManifestCatalog.kt:46`，文件 267 行 —— 清单目录：读 data_manifest.json，建 path → 条目索引。 为什么需要它：解析器  Provider 只认契约（必填列
- `ManifestJson` internal object，`core/data/source/ManifestCatalog.kt:122`，文件 267 行 —— 最小 JSON 只读解析（纯 JDK）：只覆盖清单用到的对象  数组  字符串  数字  布尔  null； 任何畸形输入返 null，不抛
- `ManifestIndex` object，`core/data/source/ManifestIndex.kt:15`，文件 51 行 —— 只读适配器：把清单条目按域枚举摊平，供数据体检层逐件核对。 为什么同包加适配器：[ManifestCatalog] 只暴露路径反查、字节核对
