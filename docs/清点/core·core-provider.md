# core / core/provider 类清单（机检）

类 17 个，跨文件 8 个，其中简单类名在他处另有同名 3 个。

- `EntityProvider` interface，`core/provider/EntityProvider.kt:10`，文件 22 行 ⚠同名2处 —— Provider 类接口（输入→输出，可多实现、可留空）。 归属理由：名物人物查询在开源场景下可能被整体替换，也可能整体留空—— 接口返回可
- `EntityContent` data class，`core/provider/EntityProvider.kt:16`，文件 22 行 —— 名物条目 DTO：纯数据，不携带任何平台类型。 *
- `NoopEntityProvider` class，`core/provider/EntityProvider.kt:19`，文件 22 行 —— Noop 实现：永远返回 null，供装配缺失时占位（规范 §4.2 缺失降级）。 *
- `ProviderRegistry` class，`core/provider/ProviderRegistry.kt:24`，文件 208 行 —— 能力注册表：按接口类型登记实现、按类型取用、缺省兜底，未知能力返回明确失败。 为什么需要它：core 各器官之间不直接 new 彼此的实现，
- `EntityCategory` enum class，`core/provider/entity/EntityCategory.kt:17`，文件 107 行 —— 名物类别枚举（纯 JVM、确定性、零平台依赖）。 归属理由：本枚举只收口「名物」切卡所需的类别元数据（资产路径  展示名  懒加载标记）； 
- `EntityIndex` class，`core/provider/entity/EntityIndex.kt:19`，文件 139 行 —— 名物入库扫描索引：Aho-Corasick 自动机（自实现，不引外部库）。 为什么用 AC 而不是朴素子串匹配：入库正文逐章扫描时，名物关键
- `EntityTextSource` interface，`core/provider/entity/EntityTableReader.kt:13`，文件 94 行 —— 名物文本供给接缝：按类别取 UTF-8 解码后文本；缺件返回 `null`，不抛异常穿透。 为什么单独成缝：core 读取层不直接读盘  不
- `EntityEntry` data class，`core/provider/entity/EntityTableReader.kt:21`，文件 94 行 —— 名物条目 DTO：纯数据，不携带平台类型；[alias] 缺考为 null，[gloss] 缺考为 null。
- `EntityTableReader` class，`core/provider/entity/EntityTableReader.kt:45`，文件 94 行 —— 名物表按类别懒加载读取器（纯 JVM、确定性、零平台依赖）。 职责边界： - 只解析 `name  alias  gloss(note)` 
- `CurrencyProvider` interface，`core/provider/measure/CurrencyProvider.kt:14`，文件 83 行 —— 历代钱币查询接缝（纯 JVM、确定性、零平台依赖）。 归属边界：条目检索与朝代过滤复用既有 [MeasureCurrencyTables]；
- `DefaultCurrencyProvider` class，`core/provider/measure/CurrencyProvider.kt:40`，文件 83 行 —— 默认装配实现：内部持有一张解析表；进位常量委托解析层 companion，避免两处各写一份。
- `MeasureProvider` interface，`core/provider/measure/MeasureProvider.kt:15`，文件 63 行 —— 度量衡查询接缝（纯 JVM、确定性、零平台依赖）。 归属边界：解析与线性换算口径复用既有 [MeasureCurrencyTables]，本
- `DefaultMeasureProvider` class，`core/provider/measure/MeasureProvider.kt:32`，文件 63 行 —— 默认装配实现：内部持有一张解析表；查询口径全部委托给解析表，保证两层不漂移。
- `RelationKind` enum class，`core/provider/relation/PersonRelationProvider.kt:12`，文件 138 行 ⚠同名2处 —— 人物关系十类枚举（纯 JVM、确定性、零平台依赖）。 口径回源：`peopleperson_relation.tsv` 的 `relatio
- `Relation` data class，`core/provider/relation/PersonRelationProvider.kt:58`，文件 138 行 ⚠同名2处 —— 一条人物关系记录：两端人名 + 关系类 + 有向标记 + 出处上下文。 @param directed `true` 表示关系有方向（sou
- `PersonRelationProvider` interface，`core/provider/relation/PersonRelationProvider.kt:72`，文件 138 行 —— 人物关系查询接缝：可多实现、可留空；查不到返回空集合，不崩。 归属边界：本层只查人物之间的关系边；人物生卒  著作归 D2 人物层，本件不重
- `InMemoryPersonRelationProvider` class，`core/provider/relation/PersonRelationProvider.kt:84`，文件 138 行 —— 内存装配实现：条目经构造注入；生产经供给层注文本，测试经 [fromText] 注内联样本， 两条路径共用同一套解析与查询口径。
