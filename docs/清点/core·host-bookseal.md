# core / host/bookseal 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BooksealHost` class，`core/host/bookseal/BooksealHost.kt:23`，文件 211 行 —— 藏书印状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，印面归一与落印规则收口在本类，接线侧只能发事件不能就地改状态； 适
- `SealImpression` data class，`core/host/bookseal/BooksealModel.kt:16`，文件 76 行 —— 落印印面（不可变快照，外部只读）。 @property sizeMm 印面边长（mm），已钳到 [8, 40]。 @property ink
- `BooksealState` data class，`core/host/bookseal/BooksealModel.kt:28`，文件 76 行 —— 藏书印状态快照。 @property impression 当前印面；null 表示尚未落印。 @property anchor 落印位置：
- `BooksealEvent` sealed interface，`core/host/bookseal/BooksealModel.kt:34`，文件 76 行 —— 事件封闭集合：印面侧发动作，迁移规则收口在 [BooksealHost]。 *
- `BooksealRole` enum class，`core/host/bookseal/BooksealModel.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  非法泥色  小印残缺  输入被拒  完成落印。 *
- `BooksealStage` enum class，`core/host/bookseal/BooksealModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  invalid  chipped） Empty（未落印） Failed（携带
- `BooksealStats` data class，`core/host/bookseal/BooksealStats.kt:12`，文件 38 行 —— 藏书印统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 
