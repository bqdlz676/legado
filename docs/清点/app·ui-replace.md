# app / ui/replace 类清单（机检）

类 11 个，跨文件 7 个，其中简单类名在他处另有同名 0 个。

- `ReplaceRuleActivity` class，`ui/replace/ReplaceRuleActivity.kt:35`，文件 172 行 —— 落文 · 替换规则管理宿主（Compose 自绘壳）。 类名与 Manifest 入口保持不变；列表编排归 [ReplaceRuleScre
- `ReplaceRuleListViewModel` class，`ui/replace/ReplaceRuleListViewModel.kt:28`，文件 294 行 —— 落文 · 替换规则列表主控。 订阅 Room Flow 按筛选口径分流；写操作复制实体后落库（旧口径：直接改实体界面不刷新）。 兜底：读取异
- `ReplaceRuleUi` data class，`ui/replace/ReplaceRuleModels.kt:8`，文件 86 行 —— 落文 · 替换规则列表 UI 模型（实体展示镜像，纯数据）。
- `ReplaceFilter` sealed class，`ui/replace/ReplaceRuleModels.kt:60`，文件 86 行 —— 列表筛选口径（与旧 SearchView 查询分支一一对应）。 *
- `ReplaceRuleListState` data class，`ui/replace/ReplaceRuleModels.kt:69`，文件 86 行
- `BatchGroup` private enum class，`ui/replace/ReplaceRuleScreen.kt:237`，文件 625 行
- `ReplaceEditActivity` class，`ui/replace/edit/ReplaceEditActivity.kt:21`，文件 115 行 —— 落文 · 替换规则编辑宿主（Compose 自绘壳）。 保留旧 [startIntent] 入口口径（列表页  阅读页净化弹窗  阅读页长按
- `ReplaceEditState` data class，`ui/replace/edit/ReplaceEditViewModel.kt:30`，文件 179 行 —— 落文 · 替换规则编辑页状态模型。 草稿 [ReplaceRule] 在 VM 内持有，字段修改即标记 dirty；预览走纯逻辑 [Repl
- `ReplaceEditViewModel` class，`ui/replace/edit/ReplaceEditViewModel.kt:41`，文件 179 行
- `ReplacePreview` object，`ui/replace/edit/ReplacePreview.kt:21`，文件 245 行
- `ReplacePreviewException` internal class，`ui/replace/edit/ReplacePreview.kt:238`，文件 245 行
