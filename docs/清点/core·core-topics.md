# core / core/topics 类清单（机检）

类 19 个，跨文件 7 个，其中简单类名在他处另有同名 4 个。

- `MingwuItem` data class，`core/topics/MingwuCatalog.kt:22`，文件 82 行 —— 名物条目：器物  草木  鸟兽  乐曲  官职等可索引物件的一条记录。 *
- `Catalog` data class，`core/topics/MingwuCatalog.kt:43`，文件 82 行 —— 名物目录：条目清单 + 名称 → 条目 id 索引快照。 〔不可变〕[byName] 为构建期一次性算定的 Map 副本，外部拿不到写入句柄
- `MingwuCatalog` object，`core/topics/MingwuCatalog.kt:55`，文件 82 行 —— 名物目录构建器：纯函数，无全局可变状态。 *
- `TopicSource` interface，`core/topics/catalog/TopicCatalog.kt:9`，文件 96 行 ⚠同名2处 —— 专题数据源抽象：读文本与列举专题目录都由上层注入，内核不碰 AssetManager  磁盘  网络。 为什么两个口子分开：读件按相对路径取
- `TopicCatalogEntry` data class，`core/topics/catalog/TopicCatalog.kt:19`，文件 96 行 —— 目录里的一个专题条目：清单解析成功带 [manifest]；坏件只在本条标 [degraded]。 *
- `TopicCatalog` class，`core/topics/catalog/TopicCatalog.kt:39`，文件 96 行 —— 专题目录：扫 `topics` 下各专题 manifest 汇总成表。 降级口径：单个专题清单缺件  畸形  缺标识，只把该条目标 [Top
- `JsonOutcome` sealed interface，`core/topics/catalog/TopicJson.kt:16`，文件 217 行 —— 专题小件的极小 JSON 读取工具（纯 JDK，不引第三方库）。 为什么单独立件：专题包内 JSON 是数据脚本离线生成的封闭口径，但搬运 
- `TopicJson` object，`core/topics/catalog/TopicJson.kt:25`，文件 217 行
- `TopicManifest` data class，`core/topics/catalog/TopicManifest.kt:10`，文件 79 行 —— 专题清单登记件：manifest.json 归一快照。 为什么只存清单口径、不回读业务件：目录层第一职责是「有哪些专题、各自登记了哪些件、 
- `ManifestFile` data class，`core/topics/catalog/TopicManifest.kt:28`，文件 79 行 —— 清单 files 段一条登记。 *
- `TopicManifestResolver` object，`core/topics/catalog/TopicManifest.kt:35`，文件 79 行
- `RouteStation` data class，`core/topics/catalog/TopicRoute.kt:9`，文件 115 行 —— 路线站点归一快照：`long_march.json` 的 `nodes` 与 `routes.json` 的 `routes` 同口径。 缺
- `RouteResult` sealed interface，`core/topics/catalog/TopicRoute.kt:21`，文件 115 行 ⚠同名2处 —— 路线装载结论：有序站点表；JSON 本体畸形带偏移与原因。 *
- `TopicRoute` object，`core/topics/catalog/TopicRoute.kt:26`，文件 115 行
- `TopicStats` data class，`core/topics/catalog/TopicStats.kt:9`，文件 41 行 —— 单专题对账统计：节点规模  有时间节点  有坐标点  未解条数。 为什么统计独立成件：目录层、时间线层、路线层各自只出归一快照，对账口径收口
- `TopicStatsResolver` object，`core/topics/catalog/TopicStats.kt:20`，文件 41 行
- `TimelineNode` data class，`core/topics/catalog/TopicTimeline.kt:10`，文件 90 行 ⚠同名2处 —— 时间线节点归一快照：`timeline.json` 的 `entries` 与 `events.json` 的 `events` 同口径。 
- `TimelineResult` sealed interface，`core/topics/catalog/TopicTimeline.kt:25`，文件 90 行 ⚠同名2处 —— 时间线装载结论：有序节点表；JSON 本体畸形带偏移与原因。 *
- `TopicTimeline` object，`core/topics/catalog/TopicTimeline.kt:30`，文件 90 行
