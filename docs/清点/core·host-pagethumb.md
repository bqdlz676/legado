# core / host/pagethumb 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `PagethumbHost` class，`core/host/pagethumb/PagethumbHost.kt:23`，文件 225 行 —— 页脊缩略状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，标记归一与页码校验规则收口在本类，接线侧只能发事件不能就地改状态
- `ThumbMark` data class，`core/host/pagethumb/PagethumbModel.kt:15`，文件 76 行 —— 页脊标记（不可变）。 @property page 书页序号，域 [1, total]；越界条目在 Host 侧丢弃。 @property 
- `ThumbState` data class，`core/host/pagethumb/PagethumbModel.kt:27`，文件 76 行 —— 页脊缩略状态快照。 @property total 总页数；<1 视为无书（Empty）。 @property current 当前页，钳到
- `PagethumbEvent` sealed interface，`core/host/pagethumb/PagethumbModel.kt:34`，文件 76 行 —— 事件封闭集合：缩略条侧发动作，迁移规则收口在 [PagethumbHost]。 *
- `ThumbRole` enum class，`core/host/pagethumb/PagethumbModel.kt:49`，文件 76 行 —— 本包内收口标记：常规  越界丢弃  种类非法回落  同页去重  页码钳制  输入被拒。 *
- `ThumbStage` enum class，`core/host/pagethumb/PagethumbModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 dropped  invalid  deduped  clamped） Empty（未设 to
- `PagethumbStats` data class，`core/host/pagethumb/PagethumbStats.kt:12`，文件 38 行 —— 页脊缩略统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
