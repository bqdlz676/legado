# core / host/shelfgroup 类清单（机检）

类 12 个，跨文件 3 个，其中简单类名在他处另有同名 3 个。

- `GroupHostState` sealed interface，`core/host/shelfgroup/ShelfGroupHost.kt:16`，文件 259 行 —— 分组态显式四态：Ready  Degraded  Empty  Failed。 为什么不用 null 或空 map 代替状态：空书籍列表与「
- `GroupMark` enum class，`core/host/shelfgroup/ShelfGroupHost.kt:41`，文件 259 行 —— 事件回执标记：OK 正常通过；INVALID 引用了不存在的组  书，状态不动。 *
- `GroupResult` data class，`core/host/shelfgroup/ShelfGroupHost.kt:54`，文件 259 行 —— 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。 @param state 迁移后的分组态 @param mark 判定标记
- `Fallback` private data class，`core/host/shelfgroup/ShelfGroupHost.kt:61`，文件 259 行 ⚠同名2处 —— 兜底组描述：内置常量 id + 展示标题，避免与真实分组键撞名。 *
- `ShelfGroupHost` class，`core/host/shelfgroup/ShelfGroupHost.kt:75`，文件 259 行 —— 书架分组状态机（纯 JVM，无渲染）。 迁移口径： - 派生组（分类  作者）组序按标题字典序；自定义组按输入序，兜底组附末尾。 - 字段缺
- `GroupKind` enum class，`core/host/shelfgroup/ShelfGroupModel.kt:9`，文件 101 行 —— 书架分组键位：分类  作者  阅读状态  自定义分组。 为什么四键并列：视觉层切换分组方式时只发 [GroupEvent.SwitchKin
- `ShelfBook` data class，`core/host/shelfgroup/ShelfGroupModel.kt:26`，文件 101 行 ⚠同名4处 —— 书架单书记录（分组状态机输入）。 @param id 书唯一标识，稳定不变 @param name 书名，仅展示用，分组不依赖 @param
- `ShelfGroup` data class，`core/host/shelfgroup/ShelfGroupModel.kt:41`，文件 101 行 ⚠同名4处 —— 分组条目（快照内展示单元）。 @param id 组标识；派生组用分组键原文，兜底组用内置常量 id @param title 组标题，渲染
- `GroupSnapshot` data class，`core/host/shelfgroup/ShelfGroupModel.kt:53`，文件 101 行 —— 分组只读快照：组列表、组内书 id 列表、显式折叠的组 id 集合。 口径：空组不出现在 [groups] 与 [booksByGroup]
- `GroupEvent` sealed interface，`core/host/shelfgroup/ShelfGroupModel.kt:64`，文件 101 行 —— 分组状态机输入事件封闭集合。 视觉层只把用户操作翻译成这些事件；状态迁移规则全部收口在 [ShelfGroupHost]。
- `ShelfGroupStats` data class，`core/host/shelfgroup/ShelfGroupStats.kt:15`，文件 76 行 —— 分组状态机只读累计统计：事件总数、被拒数、非法数、钳制数、降级数。 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开， 避免
- `ShelfGroupStatsRecorder` class，`core/host/shelfgroup/ShelfGroupStats.kt:40`，文件 76 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 *
