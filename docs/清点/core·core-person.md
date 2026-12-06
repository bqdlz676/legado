# core / core/person 类清单（机检）

类 20 个，跨文件 11 个，其中简单类名在他处另有同名 1 个。

- `AmbiguityPolicy` enum class，`core/person/disambiguate/AmbiguityPolicy.kt:9`，文件 84 行 —— 歧义处置三档策略：问用户  带提示取头名  放弃自动归并。 为什么分三档：线索充分时直接归并，省掉一次人工打断；头名占优但不绝对时取头名并把
- `PolicyDecision` data class，`core/person/disambiguate/AmbiguityPolicy.kt:24`，文件 84 行 ⚠同名2处 —— 策略裁决结论：档位 + 选档理由 + [AmbiguityPolicy.GIVE_UP] 时缺什么线索。 [missingHints] 稳定
- `AmbiguityPolicyResolver` object，`core/person/disambiguate/AmbiguityPolicy.kt:31`，文件 84 行 —— 由分数分布自动选档；纯函数，不回改打分结果。 *
- `Disambiguator` object，`core/person/disambiguate/Disambiguator.kt:10`，文件 161 行 —— 同名／别名消歧打分器（纯 JVM 内核：不读大表、不联网、不读时钟、不取随机）。 口径：每个候选按六条判据逐项打分，明细可回读；排序后交 [
- `PersonCandidate` data class，`core/person/disambiguate/PersonCandidate.kt:18`，文件 36 行 —— 待消歧人物候选（纯 DTO，全字段可空；null = 该线索未提供，不按空字符串硬比）。 为什么全可空：候选来自多源交叉（person.tx
- `QueryContext` data class，`core/person/disambiguate/QueryContext.kt:13`，文件 29 行 —— 正文出现人名时的上下文线索（纯 DTO；缺线索为 null，打分层对应判据留 0 分痕）。 @param surface 正文出现的字面（名
- `ScoreItem` data class，`core/person/disambiguate/ScoreBreakdown.kt:9`，文件 35 行 —— 单条打分依据：判据键 + 分值（负为减分）+ 一句理由。 为什么不许只给总分：同名误判会顺着关系图污染连线与出场统计，排查时必须能回读 「这
- `ScoreBreakdown` data class，`core/person/disambiguate/ScoreBreakdown.kt:18`，文件 35 行 —— 逐项分明细与总分。[total] 恒等于各项 [ScoreItem.delta] 的代数和（单测锁死该不变量）。
- `EventsIndex` class，`core/person/events/EventsIndex.kt:10`，文件 218 行 —— 人物出场分片索引：`_index.json` 解析结论。 为什么常驻索引只存元数据：上层按人  按书查出场，先问索引定位分片，再按需加载单片
- `EventsJson` internal object，`core/person/events/EventsIndex.kt:73`，文件 218 行 —— 最小 JSON 只读解析（纯 JDK，零外部库）。 为什么自建：core main 禁平台依赖，仓内既有解析器（JsonMini  Mani
- `EventsPath` object，`core/person/events/EventsPath.kt:10`，文件 57 行 —— 人物出场分片路径口径：目录  索引  旧单文件常量，分片与旧单文件两种模式判定。 为什么独立成件：索引器、加载器、查询层都要拼相对路径；路径
- `PersonHits` data class，`core/person/events/EventsQuery.kt:6`，文件 88 行 —— 按人查询命中：personId 命中的事件列表 + 命中来源分片数。 *
- `EventsQuery` class，`core/person/events/EventsQuery.kt:18`，文件 88 行 —— 出场事件查询：按人  按书  热门榜单三条缝，索引定位 + 单片按需加载。 为什么查询层不碰全量：byBook 直取单片；byPerson 
- `EventRecord` data class，`core/person/events/EventsShardLoader.kt:14`，文件 153 行 —— 单片事件记录：契约字段口径；正文字段缺记为 null  0，不猜默认值。 @property book 命中所属书。@property ch
- `EventsShard` class，`core/person/events/EventsShardLoader.kt:27`，文件 153 行 —— 一片解析后的分片：元数据（旧单文件路径不带索引条目时可空）+ 正文事件列表。 *
- `ShardLoadResult` sealed interface，`core/person/events/EventsShardLoader.kt:38`，文件 153 行 —— 单片加载结论：成功  缺件  摘要不符  正文解析失败。 摘要不符与解析失败一律不进 LRU 缓存，坏片不污染复用；缺件同样不落缓存，下次查
- `EventsShardLoader` class，`core/person/events/EventsShardLoader.kt:64`，文件 153 行 —— 分片按需加载器：注入 `(relPath) -> String?` 读取缝，LRU 缓存固定 4 片。 为什么 LRU 只留 4 片：单片最
- `BookEventStat` data class，`core/person/events/EventsStats.kt:4`，文件 44 行 —— 单书事件统计：书名 + 事件条数 + 出场人物数。 *
- `EventsStats` class，`core/person/events/EventsStats.kt:16`，文件 44 行 —— 索引口径统计：只算元数据，不加载任何片正文。 为什么单列：榜单  概览页要的总数、按书排序、均值都能从索引元数据得出；若为这些统计 去扫 7
- `ShardMeta` data class，`core/person/events/ShardMeta.kt:9`，文件 23 行 —— 一片分片的索引元数据：文件名  书名  事件数  人物数  字节数  摘要指纹。 为什么只装元数据：索引层常驻内存，事件正文留在片文件里按需
