# app / ui2/shelfpage 类清单（机检）

类 6 个，跨文件 4 个，其中简单类名在他处另有同名 3 个。

- `ShelfBook` data class，`ui2/shelfpage/state/ShelfBook.kt:19`，文件 46 行 ⚠同名4处 —— 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。 边界归一在类属性初始化时完成，不抛异常： - [progress] 
- `ShelfEvent` sealed interface，`ui2/shelfpage/state/ShelfEvent.kt:8`，文件 25 行 —— 书架页上行事件：视图只发事件，不直接改状态；状态归接线层  ViewModel 归约。
- `ShelfGroup` object，`ui2/shelfpage/state/ShelfGrouping.kt:6`，文件 80 行 ⚠同名4处 —— 书架分组键与排序纯函数。零 Compose 依赖，列表处理全程稳定排序。
- `SortKey` enum class，`ui2/shelfpage/state/ShelfGrouping.kt:25`，文件 80 行 ⚠同名2处 —— 书架排序口径。 *
- `ShelfUiState` sealed interface，`ui2/shelfpage/state/ShelfUiState.kt:7`，文件 57 行 —— 书架页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派， 不允许出现第五个隐式分支；每态都有可
- `ShelfEmptyReason` enum class，`ui2/shelfpage/state/ShelfUiState.kt:52`，文件 57 行 —— 空态成因三分类：书架无书  筛选无命中  从未导入过源书。 *
