# core / host/shelfdivider 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfdividerHost` class，`core/host/shelfdivider/ShelfdividerHost.kt:23`，文件 207 行 —— 书架隔板状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，隔板归一与折叠减薄规则收口在本类，接线侧只能发事件不能就地改状态
- `DividerSpec` data class，`core/host/shelfdivider/ShelfdividerModel.kt:15`，文件 71 行 —— 隔板规格（不可变快照，外部只读）。 @property afterIndex 隔板所在分组的 0 基索引；合法区间 [0, 组数-1]。 @
- `DividerState` data class，`core/host/shelfdivider/ShelfdividerModel.kt:26`，文件 71 行 —— 隔板状态快照。 @property specs 当前隔板列表；折叠态厚度已按 0.5 折算。 @property collapsed 是否折
- `ShelfdividerEvent` sealed interface，`core/host/shelfdivider/ShelfdividerModel.kt:32`，文件 71 行 —— 事件封闭集合：书架侧发动作，迁移规则收口在 [ShelfdividerHost]。 *
- `ShelfdividerRole` enum class，`core/host/shelfdivider/ShelfdividerModel.kt:44`，文件 71 行 —— 本包内收口标记：常规接受  越界丢弃  越界钳制  折叠减薄  重复去重  输入被拒。 *
- `ShelfdividerStage` enum class，`core/host/shelfdivider/ShelfdividerModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 dropped  clamped  thinned  deduped） Empty（无分组） 
- `ShelfdividerStats` data class，`core/host/shelfdivider/ShelfdividerStats.kt:12`，文件 38 行 —— 书架隔板统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
