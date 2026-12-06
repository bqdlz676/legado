# core / shelf 类清单（机检）

类 16 个，跨文件 4 个，其中简单类名在他处另有同名 2 个。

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
