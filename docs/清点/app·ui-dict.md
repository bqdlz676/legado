# app / ui/dict 类清单（机检）

类 9 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `DictDialog` class，`ui/dict/DictDialog.kt:56`，文件 222 行 —— 落文 · 阅读期取词弹窗（Compose 自绘壳）。 保留旧构造口径 [DictDialog] (word: String)，阅读页 `sh
- `DictRichBlock` sealed interface，`ui/dict/DictRichContent.kt:62`，文件 502 行 —— 落文 · 词典条目富文本块模型。 旧链（上游 Legado）走 Markwon + GlideImagesPlugin  `TextView
- `DictRichParser` object，`ui/dict/DictRichContent.kt:93`，文件 502 行 —— 词典条目富文本解析器（只读适配：不回写原文、不改取词规则）。 口径对齐旧链 `GlideImageGetter`： - 图片尾部可挂 `,{
- `DictDialogState` data class，`ui/dict/DictViewModel.kt:20`，文件 81 行 —— 落文 · 阅读期取词弹窗状态模型。 数据仍走 [appDb.dictRuleDao] 与 [DictRule.search]；渲染编排归 C
- `DictViewModel` class，`ui/dict/DictViewModel.kt:31`，文件 81 行
- `DictRuleActivity` class，`ui/dict/rule/DictRuleActivity.kt:30`，文件 143 行 —— 落文 · 词典规则管理宿主（Compose 自绘壳）。 类名保持旧 [DictRuleActivity] 不变，入口（我的页面  Inten
- `DictRuleListViewModel` class，`ui/dict/rule/DictRuleListViewModel.kt:27`，文件 231 行 —— 落文 · 词典规则列表主控。 数据读写只走 [appDb.dictRuleDao] 与 [DefaultData]；本类把 UI 事件翻译成
- `DictRuleUi` data class，`ui/dict/rule/DictRuleModels.kt:11`，文件 53 行 —— 落文 · 词典规则列表 UI 模型（纯数据，不碰 Room 实体之外的 View 类型）。 [DictRuleUi] 是实体的展示镜像；列表
- `DictRuleListState` data class，`ui/dict/rule/DictRuleModels.kt:36`，文件 53 行 —— 列表页整页状态：加载  内容  空  错误四态 + 选择态 + 弹窗路由。 *
