# core / sky/catalog 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `AsterismCatalogSky` class，`core/sky/catalog/AsterismCatalogSky.kt:30`，文件 154 行 —— 星空天象层 · 星官目录与成员归属天球视图（纯 JVM、确定性、零平台依赖）。 ## 职责 在既有 `coredataparseAsteri
- `Precession` object，`core/sky/catalog/Precession.kt:29`，文件 126 行 —— 黄道岁差简化换算（纯 JVM、确定性、零平台依赖；不引日期库、不取时钟）。 ## 公式（IAU 2000 简化口径，黄道坐标系过渡） 1. 
- `AstroTextSource` interface，`core/sky/catalog/StarCatalog.kt:28`，文件 337 行 —— 星空天象层 · 星表与专名内存目录（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。 ## 职责 读取 `astrostar
- `StarEntry` data class，`core/sky/catalog/StarCatalog.kt:34`，文件 337 行 —— 星点条目：坐标  星等  光谱  专名快照；字段只读，不携带平台类型。 *
- `StarName` data class，`core/sky/catalog/StarCatalog.kt:64`，文件 337 行 —— 专名快照：名  语种标记  是否主名；不重复查名字典。 *
- `StarCatalog` class，`core/sky/catalog/StarCatalog.kt:78`，文件 337 行 ⚠同名2处 —— 星表内存目录：索引在构造期一次建成，之后只读；不就地修改入参文本。 @param source 文本供给接缝；路径常量见伴生对象。
