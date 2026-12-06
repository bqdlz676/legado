# core / core/sort 类清单（机检）

类 6 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `SortDirection` enum class，`core/sort/ShelfSortPlanner.kt:9`，文件 302 行 —— 排序方向：升序  降序。 为什么独立成枚举：六键各自都要能正反排，方向与键解耦后，调用方只需换方向枚举即可复用 同一套比较规则；禁散落字符串
- `ShelfSortKey` enum class，`core/sort/ShelfSortPlanner.kt:25`，文件 302 行 —— 书架六种排序键（最近阅读  加入时间  书名  作者  阅读进度  自定义手序）。 为什么归 core：排序键是零平台依赖的纯规则口径，可在
- `ShelfSortEntry` data class，`core/sort/ShelfSortPlanner.kt:67`，文件 302 行 —— 书架书籍纯数据快照（core 侧不持有 Room 实体）。 接入层（Fragment  DAO 映射）负责把 `Book` 实体换算成本模型
- `ShelfSortRequest` data class，`core/sort/ShelfSortPlanner.kt:89`，文件 302 行 —— 排序请求（主键 + 方向 + 可选次键 + 次键方向）。 为什么把请求封成值对象：规划入口要同时校验键名、方向、主次键重复；散参调用容易漏传
- `ShelfSortResult` sealed interface，`core/sort/ShelfSortPlanner.kt:100`，文件 302 行 —— 书架多键排序的封闭结论：成功出序与各类边界态互斥，全部可空判断在类型层显式表达，禁 `null`、 禁静默降级、禁空白态。
- `ShelfSortPlanner` object，`core/sort/ShelfSortPlanner.kt:162`，文件 302 行 —— 书架多键排序纯函数规划器（功能内核，零 android  零 ui import）。 排序层级（自上而下，上层并列才交下层）： 1. 置顶：
