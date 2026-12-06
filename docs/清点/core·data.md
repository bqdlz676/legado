# core / data 类清单（机检）

类 10 个，跨文件 1 个，其中简单类名在他处另有同名 2 个。

- `DataDomain` enum class，`core/data/DataAssetRegistry.kt:23`，文件 607 行 —— 数据域：与 assets 盘点域一一对应；[wire] 为对外稳定文案，[consumer] 标注接线去向。 顺序即接线参考顺序（基础域先接
- `DataAssetRegistry` object，`core/data/DataAssetRegistry.kt:70`，文件 607 行
- `AssetProbe` data class，`core/data/DataAssetRegistry.kt:519`，文件 607 行 —— 一件待准入资产的探测快照（接线层读盘后构造；core 内核不直接构造读盘逻辑）。 *
- `AssetSource` interface，`core/data/DataAssetRegistry.kt:533`，文件 607 行 ⚠同名2处 —— 资产内容供给方：按域 + 资产名取 UTF-8 解码后文本；无内容返回 null，不抛异常穿透。 *
- `EmptyAssetSource` private object，`core/data/DataAssetRegistry.kt:538`，文件 607 行 —— 未注入供给时的空实现：句柄可开出，文本落 null，交解析器走降级态。 *
- `AssetReader` class，`core/data/DataAssetRegistry.kt:547`，文件 607 行 —— 一件已过契约登记的资产读取句柄：契约回源注册表，文本由 [AssetSource] 注入。 解析器只认本句柄，不直接碰文件路径；句柄不缓存文
- `AssetFormat` enum class，`core/data/DataAssetRegistry.kt:556`，文件 607 行 —— 资产格式登记：决定接线层用哪种解析口径；本件不做解析。 *
- `AssetContract` data class，`core/data/DataAssetRegistry.kt:559`，文件 607 行 —— 一件资产的契约声明：必填  可选字段、缺失降级态、最低契约版本、数据行下限。 *
- `DomainReport` data class，`core/data/DataAssetRegistry.kt:572`，文件 607 行 ⚠同名2处 —— 整域准入报告：域 + 逐件判定；消费方据此决定是否接线。 *
- `AdmissionVerdict` sealed interface，`core/data/DataAssetRegistry.kt:584`，文件 607 行 —— 准入结论密封分型：未知域  域缺失  资产缺失  字段缺列  版本不符  未知资产  通过。 失败一律返回值分型，不抛运行时异常、不返 nu
