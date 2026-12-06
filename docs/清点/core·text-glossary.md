# core / text/glossary 类清单（机检）

类 12 个，跨文件 11 个，其中简单类名在他处另有同名 0 个。

- `GlossaryCache` class，`core/text/glossary/GlossaryCache.kt:13`，文件 75 行 —— 按类别签名缓存已装配的 [GlossaryCatalog.GlossaryBundle]，固定容量 LRU。 为什么需要：装配要流式过台账并
- `GlossaryCatalog` object，`core/text/glossary/GlossaryCatalog.kt:16`，文件 242 行 —— 五源词条目录：内置台账清单，按注入的 [LineReader] 流式装载并装配成引擎索引。 为什么归装配层：match 引擎只认折叠词形与类
- `GlossaryEntry` data class，`core/text/glossary/GlossaryEntryLoader.kt:12`，文件 100 行 —— 一条已落装配层的词条；入引擎前再做繁简折叠。 *
- `GlossaryEntryLoader` class，`core/text/glossary/GlossaryEntryLoader.kt:26`，文件 100 行 —— 按 [GlossarySource] 流式装载词条：跳表头、按列取词条与 id，坏行计入统计不抛。 〔边界口径〕列数不足、词条短于最短长度记
- `GlossaryKind` enum class，`core/text/glossary/GlossaryKind.kt:13`，文件 51 行 —— 五源词条类别：典故  人物  地名  名物  度量。 为什么单列一层：match 引擎的 [TermDictionary.TermKind]
- `GlossaryPrewarm` object，`core/text/glossary/GlossaryPrewarm.kt:11`，文件 47 行 —— 启动预热编排：只提前装配典故与人物两类，大表地名不预热（17.8 万城市流式过表成本高， 留到首屏真正扫描时按需装配）。 为什么分层兜：预热
- `GlossaryScanner` class，`core/text/glossary/GlossaryScanner.kt:13`，文件 48 行 —— 对外扫描口：在已装配的 [GlossaryCatalog.GlossaryBundle] 上跑最长优先裁决，输出互不重叠的 词条命中。 为什
- `GlossarySource` data class，`core/text/glossary/GlossarySource.kt:11`，文件 40 行 —— 一个词条数据源的纯描述（不含任何 IO）。 为什么纯数据：列位、配额、最短词长都是台账契约的一部分，随源清单一并登记；装载动作 归 [Glo
- `AssetLineReader` class，`core/text/glossary/wire/AssetLineReader.kt:20`，文件 56 行 —— 真实资产行流：把注入的 [AssetSource] 字节流适配成装配层 [LineReader]。 为什么单列一件：Catalog  Loa
- `GlossaryPrewarmPlan` object，`core/text/glossary/wire/GlossaryPrewarmPlan.kt:15`，文件 73 行 —— 首启预热方案：顺序、预算与超限降级口径。 为什么单列编排：预热发生在启动链路，装哪几类、装到多大规模不能散落在调用方；本件只做 纯决策（不碰
- `GlossaryWiring` object，`core/text/glossary/wire/GlossaryWiring.kt:17`，文件 115 行 —— 词条索引装配接线：把真实 [AssetSource] 接到 [GlossaryCatalog] 装载层，出 [GlossaryScanner
- `GlossaryWiringCheck` class，`core/text/glossary/wire/GlossaryWiringCheck.kt:19`，文件 158 行 —— 装配前体检：逐源三查——文件在场  表头列数达标  前三行可解析。 为什么独立成件：表头漂移、缺件、半截坏行若留到 Catalog 装载期才
