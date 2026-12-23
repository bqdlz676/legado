# core / provider/entity 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `EntityCategory` enum class，`core/provider/entity/EntityCategory.kt:17`，文件 107 行 —— 名物类别枚举（纯 JVM、确定性、零平台依赖）。 归属理由：本枚举只收口「名物」切卡所需的类别元数据（资产路径  展示名  懒加载标记）； 
- `EntityIndex` class，`core/provider/entity/EntityIndex.kt:19`，文件 139 行 —— 名物入库扫描索引：Aho-Corasick 自动机（自实现，不引外部库）。 为什么用 AC 而不是朴素子串匹配：入库正文逐章扫描时，名物关键
- `EntityTextSource` interface，`core/provider/entity/EntityTableReader.kt:13`，文件 94 行 —— 名物文本供给接缝：按类别取 UTF-8 解码后文本；缺件返回 `null`，不抛异常穿透。 为什么单独成缝：core 读取层不直接读盘  不
- `EntityEntry` data class，`core/provider/entity/EntityTableReader.kt:21`，文件 94 行 —— 名物条目 DTO：纯数据，不携带平台类型；[alias] 缺考为 null，[gloss] 缺考为 null。
- `EntityTableReader` class，`core/provider/entity/EntityTableReader.kt:45`，文件 94 行 —— 名物表按类别懒加载读取器（纯 JVM、确定性、零平台依赖）。 职责边界： - 只解析 `name  alias  gloss(note)` 
