# core / core/shelf 类清单（机检）

类 28 个，跨文件 15 个，其中简单类名在他处另有同名 4 个。

- `ShelfGroupBasis` enum class，`core/shelf/ShelfGroupPolicy.kt:10`，文件 490 行 —— 书架分组维度（用户分组偏好的内核口径，零平台依赖）。 为什么独立于 [ShelfGroupMode]：既有 [ShelfGroupMode]
- `ShelfGroupLabel` sealed interface，`core/shelf/ShelfGroupPolicy.kt:31`，文件 490 行 —— 分组标签封闭集合：状态组  作者组  标签组  未分组。 为什么用 sealed 而不是裸字符串：组名是分组契约的一部分，裸字符串拼在调用侧
- `ShelfGroup` data class，`core/shelf/ShelfGroupPolicy.kt:68`，文件 490 行 ⚠同名4处 —— 一个分组：标签 + 成员原样列表 + 调用方传入的折叠态。 为什么折叠态放在组上而不是策略内部：策略是纯函数、不持有状态；折叠布尔由调用方每
- `ShelfGroupTrace` sealed interface，`core/shelf/ShelfGroupPolicy.kt:80`，文件 490 行 —— 分组留痕封闭集合：回落、歧义、截断、脏数据等边界全部留一条可回查记录，不许静默发生。 为什么留痕而不是抛异常：A 段内核不依赖平台错误通道；
- `ShelfGroupResult` sealed interface，`core/shelf/ShelfGroupPolicy.kt:110`，文件 490 行 —— 分组结果四态封闭集合：成功分组  空书目  硬越界拒收  歧义未决。 为什么四态而不是单一 data class + nullable 字段
- `ShelfGroupPolicy` object，`core/shelf/ShelfGroupPolicy.kt:171`，文件 490 行 —— 书架分组与折叠纯函数策略（功能内核，零 android  零 ui import，纯 JVM 可测）。 〔职责边界〕 - 本件只做：条目 →
- `ShelfOrderKey` enum class，`core/shelf/ShelfOrderPolicy.kt:15`，文件 149 行 —— 书架排序键（四类，对齐老书架既有口径）。 口径回源： - [LAST_READ] 最近阅读：按阅读时间降序，回源 `appsrcmainja
- `ShelfGroupMode` enum class，`core/shelf/ShelfOrderPolicy.kt:28`，文件 149 行 —— 书架分组模式。 口径回源：[NONE] 无分组平铺，回源 `InkShelfFragment.kt:131` 注释「新书架是单组平铺， 没有
- `ShelfBookEntry` data class，`core/shelf/ShelfOrderPolicy.kt:48`，文件 149 行 —— 书架书籍纯数据快照（core 侧不持有 Room 实体）。 接入层（Fragment  DAO 映射）负责把 `Book` 实体换算成本模型
- `ShelfOrderPolicy` object，`core/shelf/ShelfOrderPolicy.kt:67`，文件 149 行 —— 排序与分组纯函数规则（功能内核，零 android  零 ui import）。 稳定排序保证：Kotlin `sortedWith` 本身
- `ShelfAction` sealed interface，`core/shelf/ShelfReducer.kt:9`，文件 170 行 —— 书架动作封闭集合：视觉侧  接入层把手势与系统事件翻译成这些动作，迁移器只认本集合。 对齐 `ReadingHost.HostAction`
- `ShelfReducer` object，`core/shelf/ShelfReducer.kt:51`，文件 170 行 —— 书架状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照。 为什么归 core：迁移规则是零 android  零 ui im
- `ShelfLifecycle` enum class，`core/shelf/ShelfState.kt:12`，文件 120 行 —— 书架生命周期态（七态，对齐老书架 `ShelfState` 枚举）。 回源 `appsrcmainjavaiolegadoappuimain
- `ShelfAnchor` data class，`core/shelf/ShelfState.kt:42`，文件 120 行 —— 滚动锚点：首项索引 + 该项内偏移。 偏移量是抽象数值（视觉层负责 dp  px 换算）；内核只做索引越界裁剪与按 id 重映射， 不持有任
- `ShelfGuidance` enum class，`core/shelf/ShelfState.kt:53`，文件 120 行 —— 空态  降级引导入口键：空书架不许空白屏，必须挂一条可回动作的引导。 回源 `BookshelfScreen.kt:685-732`（空书架
- `ShelfState` data class，`core/shelf/ShelfState.kt:78`，文件 120 行 ⚠同名2处 —— 书架状态快照（不可变）：当前分组、排序键、滚动锚点、选中集合、有效书籍列表。 口径（对齐 `coresrcmainjavaiolegadoa
- `ShelfBook` data class，`core/shelf/model/ShelfBook.kt:24`，文件 59 行 ⚠同名4处 —— 书架领域条目：书架领域层唯一对外的数据形态，纯 JVM Kotlin，不引用 android  androidx  协程  IO  日志  
- `ShelfGroup` enum class，`core/shelf/model/ShelfGroup.kt:9`，文件 37 行 ⚠同名4处 —— 阅读状态四态：在读  未读  已读完  搁置。 与既有 root 包 ShelfGroupPolicy 的分组口径互不引用：本枚举只服务书架
- `ShelfPage` data class，`core/shelf/model/ShelfPage.kt:9`，文件 14 行 —— 一页查询结果：当前页条目 + 全量命中数 + 是否还有下一页。 〔边界〕total 是过滤后的全量命中数，不是本页条数；hasMore 由引
- `ShelfQuery` data class，`core/shelf/model/ShelfQuery.kt:9`，文件 19 行 —— 书架查询条件：关键词  状态桶  排序键  分页偏移与条数；全部带默认值，纯数据。 〔边界〕本件不做过滤、排序、分页本身，只携带条件；执行口
- `ShelfSort` enum class，`core/shelf/model/ShelfQuery.kt:18`，文件 19 行 —— 排序键封闭集合；同值次序由 ShelfSorter 以 id 升序兜底，保证结果确定可测。 *
- `ShelfQueryEngine` class，`core/shelf/query/ShelfQueryEngine.kt:16`，文件 46 行 —— 查询引擎：在内存索引上完成「过滤 → 排序 → 分页」三段流水线；纯同步、纯函数口径。 〔边界〕引擎不持有索引以外的状态，不记忆上一次分页位
- `ShelfService` class，`core/shelf/query/ShelfService.kt:18`，文件 57 行 —— 书架领域门面：对上暴露刷新  查询  新增更新  移除四个方法，对内委托 store 端口与内存索引。 〔纯函数与注入边界〕 - 持久化依赖
- `ShelfStats` data class，`core/shelf/query/ShelfStats.kt:12`，文件 46 行 —— 书架统计快照：总数、四态分桶计数、总体积；纯函数聚合，不持有历史趋势。 〔边界〕本件只做当前批次的一次性合计；时间趋势、目标达成率属于外层统
- `InMemoryShelfStore` class，`core/shelf/store/InMemoryShelfStore.kt:11`，文件 26 行 —— 内存书架替身：按 id 去重存储，后写覆盖先写；loadAll 返回不可变副本，供单测与上层预览使用。 〔边界〕这是端口的测试替身，不是生产
- `ShelfDiff` data class，`core/shelf/store/ShelfDiff.kt:12`，文件 35 行 —— 两批书架条目的差量：新增 id  移除 id  字段变化 id；id 列表分别按新批、旧批出现次序排列，确定可测。 @param added
- `ShelfIndex` class，`core/shelf/store/ShelfIndex.kt:13`，文件 38 行 —— 书架内存索引：按 id  状态桶  关键词查询当前批次条目；rebuild 可整体换批而不新建对象。 〔纯函数边界〕索引只对构造时传入的批次
- `ShelfStore` interface，`core/shelf/store/ShelfStore.kt:15`，文件 23 行 —— 书架持久化端口：上层（本地库  缓存  测试替身）实现，领域层只依赖此接口。 〔纯函数与注入边界〕 - 本接口只有「全量读取」「全量写回」两
