# core / host/shelfdrop 类清单（机检）

类 9 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `DropHostState` sealed interface，`core/host/shelfdrop/ShelfDropHost.kt:16`，文件 185 行 —— 浮层态显式三态：Ready  Empty  Failed。 Empty 由零条目 Open 触发（expanded 必为 false）；Fa
- `DropMark` enum class，`core/host/shelfdrop/ShelfDropHost.kt:35`，文件 185 行 —— 回执标记：OK 通过；REJECTED 触达多选上限；INVALID 命中禁用  不存在条目。 *
- `DropResult` data class，`core/host/shelfdrop/ShelfDropHost.kt:49`，文件 185 行 —— 浮层状态机回执。 @param state 迁移后的浮层态 @param mark 判定标记 @param reason 拦截原因；正常通过
- `ShelfDropHost` class，`core/host/shelfdrop/ShelfDropHost.kt:64`，文件 185 行 —— 书架下拉浮层状态机（纯 JVM，无渲染）。 迁移口径： - Close 只清展开态，勾选保留；再次 Open 恢复上次勾选与新锚点。 - 多
- `DropItem` data class，`core/host/shelfdrop/ShelfDropModel.kt:10`，文件 66 行 —— 下拉浮层条目。 @param id 条目唯一标识 @param label 展示文案 @param enabled 是否可选；禁选项不进多选
- `DropState` data class，`core/host/shelfdrop/ShelfDropModel.kt:24`，文件 66 行 —— 下拉浮层只读快照。 @param expanded 是否展开；Close 只翻此标志，[selected] 保留 @param items 
- `DropEvent` sealed interface，`core/host/shelfdrop/ShelfDropModel.kt:34`，文件 66 行 —— 下拉浮层状态机输入事件封闭集合。
- `ShelfDropStats` data class，`core/host/shelfdrop/ShelfDropStats.kt:12`，文件 73 行 —— 下拉浮层状态机只读累计统计：事件总数、被拒数、非法数、钳制数、降级数。 @param events 进入状态机的事件总数 @param re
- `ShelfDropStatsRecorder` class，`core/host/shelfdrop/ShelfDropStats.kt:37`，文件 73 行 —— 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 *
