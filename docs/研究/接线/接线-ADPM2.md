# 接线 ADPM2：列表站点第二批迁移 Compose 通道（B 规则对话框族 + C 阅读配置族）

## 概览

- 开工锚定：`git rev-parse main` 实测 = `c0660f5324289c25255ec5fc290737435c80e12c`（派单口径写 `30a089e15`，为其祖先提交；开工时 main 已并入 ACP 批次，按实测头提交取父，口径同首批 ADPM 台账）。
- 交付引用：`refs/heads/integ/ADPM2`，单树单父提交，父提交即上述 main 头；提交哈希以 `update-ref` 结果为准。
- 桥件口径：本批未改 `ComposeRowAdapter` / `DiffRecyclerAdapter` / `ComposeViewHolder`；首批补的 `onLongClick` 通道本批站点未使用，旧 VB 通道与旧地基类零改动。
- 本批收口对象（ADPM2 树内相对 main 的差异面）：
  - `app/src/main/java/io/legado/app/ui/book/read/EffectiveReplacesDialog.kt`（起效替换规则列表 → Compose）
  - `app/src/androidTest/java/io/legado/app/ui/association/SourceManualReplacementUiTest.kt`（适配器基类指针分流，强度不降）
  - 删除 `app/src/main/res/layout/item_1line_text_and_close.xml`（四条件复扫零命中，见 §2.1）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ListMigrationSnapshotPartB.kt`（已迁站点一帧）
  - `docs/研究/接线/接线-ADPM2.md`（本回执）

## 一、选站与收口判定

判定准则沿用首批：**桥件 + 现有 IT 组件（F1–F11）能逐交互忠实承接才迁**；拖拽重排、滑动多选、单选组、图片 / 音频 / 徽标、预览画笔等缝未通的站点暂缓，不降级砍交互、不留半残行。

- 本批 13 个候选中，仅 `EffectiveReplacesDialog` 一行族满足条件：纯文本行 + 尾部关闭槽，无拖拽 / 多选 / 单选组 / 媒体承载。
- 其余 12 站逐条登记阻塞点与解锁条件（§2.2），旧通道与其 item XML 一律零改动。

## 二、逐站核对

### 2.1 已迁：`ui/book/read/EffectiveReplacesDialog.kt`（起效替换规则列表）

- 迁移前：内部 `ReplaceAdapter : RecyclerAdapter<ReplaceRule, Item1lineTextAndCloseBinding>`，行绑 `item_1line_text_and_close.xml`；宿主即 `EffectiveReplacesDialog`（来源预览 / 阅读页两处入口：`ImportBookSourceDialog`、`ImportRssSourceDialog` 仅打开对话框，不触达适配器类型）。
- 迁移后：内部 `ReplaceAdapter : ComposeRowAdapter<ReplaceRule>`，挂 F1 `PlainTextRow`（`PlainTrailing.CLOSE`，关闭槽画笔 `ic_baseline_close`）；标题 = `item.name`。
- 交互核对表：
  - 整行点击：繁简转换伪规则 → `showChineseConvertAlert()`；其余 → `editActivity.launch(ReplaceEditActivity.startIntent(...))`（旧 `binding.root.setOnClickListener`）：保留。
  - 尾部关闭槽：置 `isEdit = true` → 移出当前起效列表；繁简转换项复位 `AppConfig.chineseConverterType = 0`；其余项 `isEnabled = false` 并落库 `replaceRuleDao.enable(id, false)`（旧 `binding.icClose.setOnClickListener`）：保留。
  - 无长按 / 多选 / 拖拽 / 展开折叠 / 分页加载。
- 状态承接：空列表由 Dialog 数据流兜底；`isEdit` 与 `onDismiss` 的回调口径（来源预览回 `onEffectiveSourceRulesChanged`，否则 `viewModel.replaceRuleChanged()`）不变；滚动位置 RecyclerView 自管。
- 删件确认：**`item_1line_text_and_close.xml` 已删除**。四条件复扫：`R.layout.item_1line_text_and_close` 在 Kotlin 源零命中；XML `<include>` 零引用；Manifest 零引用；测试 / 截图源文本零引用（`Item1lineTextAndCloseBinding` 仅旧适配器引用，迁移后清零；`data_scripts` 下孤儿扫描 JSON 为历史扫描产物，不计入源引用）。
- 测试指针：`SourceManualReplacementUiTest.ruleIds` 原把适配器强转 `RecyclerAdapter<*, *>` 读 `getItems()`；已改为按实例类型分流（`RecyclerAdapter` / `DiffRecyclerAdapter` 两基类都暴露 `getItems()`），旧 ManualReplaceRulesDialog 路径与新 Compose 路径同口径，断言强度不降。
- 帧名：`effectiveReplaceRow`（`ListMigrationSnapshotPartB.kt`）。

### 2.2 暂缓站点（12 站，旧通道零改动）

#### B 规则对话框族

**① `ui/book/toc/rule/TxtTocRuleAdapter.kt`（目录规则管理列表）**
- 迁前：`RecyclerAdapter<TxtTocRule, ItemTxtTocRuleBinding>`，宿主 `TxtTocRuleDialog` 管理态。
- 既有交互：复选框多选（`selected` 集合）、尾部开关 `enable`、编辑动作、更多菜单（置顶 / 置底 / 删除）、`ItemTouchCallback` 拖拽重排（`swap` 交换 `serialNumber` 并落库）、`DragSelectTouchHelper` 滑动多选、全选 / 反选 / 清空。
- 阻塞：桥件无拖拽重排通道、无滑动多选通道；`InfoRow` / `ChoiceRow` 虽能承接复选 / 开关 / 动作槽，但拖拽脚手架（`movedItems` 落库更新、`onClearView` 回写）无处挂载。
- 解锁：桥件补拖拽回调 + 滑动多选 Callback 通道后，或页面整体 LazyColumn 化时再迁。

**② `ui/book/toc/rule/TxtTocRuleDialog.kt`（内部 `TocRegexAdapter`，目录规则选择弹窗）**
- 迁前：内部 `RecyclerAdapter<TxtTocRule, ItemTocRegexBinding>`；单选 radio 选中态（`selectedName` 跨行广播刷新）、开关 `enable`、编辑、删除确认弹窗、`ItemTouchCallback` 拖拽重排、搜索关键字过滤。
- 阻塞：拖拽重排通道缺失；单选组跨行刷新态需桥件 / 组件协同。
- 解锁：同 ①。

**③ `ui/highlight/HighlightRuleAdapter.kt`（高亮规则管理列表）**
- 迁前：`RecyclerAdapter<HighlightRule, ItemHighlightRuleBinding>`；复选多选、尾部开关、编辑、更多菜单（置顶 / 置底 / 删除）、拖拽重排、滑动多选。
- 阻塞：同 ①（拖拽 + 滑动多选通道缺失）。
- 解锁：同 ①。

**④ `ui/highlight/HighlightGroupManageDialog.kt`（内部 `GroupAdapter`，高亮分组管理）**
- 迁前：内部 `RecyclerAdapter<String, ItemGroupManageBinding>`；组名 + 编辑 / 删除文本动作；无行点击 / 拖拽 / 多选。
- 组件映射：F9 `GroupHeaderRow(EDIT_DELETE)` 骨架已就绪。
- 阻塞：钉住测试 `HighlightGroupUiTest` 以旧视图 ID（`tv_group` / `tv_edit` / `tv_del`）配合 sibling 文案定位行动作，并在 `awaitGroup` 中直读 `tv_group` 文本；Compose 语义不经 Android View 层级暴露，Espresso 无法直访 Compose 文本，改断言指针需把该流程整体换 Compose UI 测试，超出本批范围。
- XML：`item_group_manage.xml` **保留**；另一消费者 `ui/rss/source/manage/GroupManageDialog.kt` 仍走旧 VB 通道，共享布局随最后一个引用站点退役再删。
- 解锁：该 Espresso 流程改 Compose UI 测试后，随下一批迁 F9 `GroupHeaderRow`。

**⑤ `ui/book/read/ManualReplaceRulesDialog.kt`（内部 `RulesAdapter`，手动替换规则勾选）**
- 迁前：内部 `RecyclerAdapter<ReplaceRule, ItemCheckBoxBinding>`；复选多选（`selectedIds`）、`DragSelectTouchHelper` 滑动多选、全选 / 清空页脚计数同步。
- 阻塞：滑动多选通道缺失；选择集合与页脚计数跨组件同步。
- 解锁：桥件补滑动多选通道后迁 F2 `ChoiceRow`（CHECKBOX）。

**⑥ `ui/book/read/ReviewDetailDialog.kt`（内部 `ReviewAdapter`，段评详情）**
- 迁前：内部 `RecyclerAdapter<ReviewUiItem, ItemReviewCommentBinding>`；头像 / 媒体图 / 语音条目、徽标 Flexbox、回复展开折叠、上拉分页加载、点图 `PhotoDialog`、语音播放态刷新、弹窗高度拖拽手柄。
- 阻塞：图片 / 音频 / 徽标组件缝未通；复合行（主评 + 回复 + 更多页）状态面重，远超现有 F1–F11 骨架。
- 解锁：图片 / 音频承载阶段 + 复合评论行组件另立专项批次。

#### C 阅读配置族

**⑦ `ui/book/read/config/BgAdapter.kt`（阅读背景缩略图网格）**
- 迁前：`RecyclerAdapter<String, ItemBgImageBinding>`；资产目录背景缩略图 + 点击置当前背景并发 `UP_CONFIG` 事件。
- 阻塞：行视觉即缩略图，图片解码缝未通（首批 `CoverCell` 同口径仅占位底衬，本批不迁半图网格）。
- 解锁：图片承载阶段整批接回。

**⑧ `ui/book/read/config/ReadStyleDialog.kt`（内部 `StyleAdapter`，阅读样式预设卡）**
- 迁前：内部 `RecyclerAdapter<Config, ItemReadStyleBinding>`；样式预览卡（背景 drawable + 文字色 + 选中边框）、点击选中、长按编辑、尾部「新增」页脚 Cell。
- 阻塞：预览画笔槽（背景 drawable / 文字色预览）组件未备；`addFooterView` 新增格机制桥件未承接。
- 解锁：预览组件槽 + 页脚通道补齐后迁。

**⑨ `ui/book/read/config/ReaderMenuConfigDialog.kt`（内部 `MenuAdapter`，阅读菜单配置）**
- 迁前：内部 `RecyclerAdapter<Entry, ItemReaderMenuConfigBinding>`；复选 primary 切换、分组标题行、`ItemTouchHelper` 组内拖拽、`DragSelectTouchHelper` 滑动多选、全选 / 清空 / 重置。
- 阻塞：拖拽 + 滑动多选通道缺失；分组标题行可由 F9 `GroupHeaderRow` 承接，但随拖拽一并待缝。
- 解锁：同 ①。

**⑩ `ui/book/read/config/SpeakEngineDialog.kt`（内部 `Adapter`，朗读引擎选择）**
- 迁前：内部 `RecyclerAdapter<HttpTTS, ItemHttpTtsBinding>`；单选 radio、长按进登录页、编辑、删除确认；头部视图挂系统 TTS 引擎行。
- 阻塞：桥件无 header 行通道；单选组跨头部 / 列表联动 `ttsEngine` 状态。
- 解锁：header 行通道 + 单选组通道补齐后迁。

**⑪ `ui/book/read/config/TextSelectMenuConfigDialog.kt`（内部 `MenuAdapter`，划词菜单配置）**
- 迁前：内部 `RecyclerAdapter<Row, ItemTextSelectMenuConfigBinding>`；分隔标题行、拖拽重排、跨区分移动作（上移 / 下移箭头）。
- 阻塞：拖拽重排通道缺失；多类型行（分隔 / 条目）当前桥件为同质 `ITEM`，需多类型行通道。
- 解锁：拖拽通道 + 多类型行通道补齐后迁。

**⑫ `ui/book/read/config/ReviewIconSvgTemplateAdapter.kt`（段评图标 SVG 模板预览格）**
- 迁前：`RecyclerAdapter<ReviewIconSvgTemplate, ItemBgImageBinding>`；SVG 位图预览格，无点击动作。
- 阻塞：预览位图画笔槽组件未备（同 ⑧ 预览类缺口）。
- 解锁：预览组件槽补齐后迁。

## 三、剩余站点迁移顺序建议

沿用首批排序（桥接模式已验证 → 状态面由轻到重 → 图片 / 拖拽待缝打通）：

- **Batch D · 阅读核心目录与换源（高价值专项）**：`toc/ChapterListAdapter`（核心章节目录树）、`changesource/ChangeChapterTocAdapter`、`ChangeChapterSourceAdapter`、`ChangeBookSourceAdapter`。
- **桥件前置增量（建议 D 之前落地）**：拖拽重排回调通道、滑动多选 `Callback` 通道、header / footer 行通道、多类型行（分隔 / 条目）通道。
- **图片 / 音频 / 徽标承载阶段**：整批接回 E 族订阅 / 文章流站点与 `ReviewDetailDialog`；缩略图网格（`BgAdapter`、`ReviewIconSvgTemplateAdapter`）随该阶段迁。
- **Batch F · 死壳清退**：宿主已为 Compose 屏或零引用的旧适配器连同旧 XML 先核零引用再删。

## 四、二阶影响登记

- **Diff 口径**：`EffectiveReplacesDialog` 适配器由旧 `RecyclerAdapter` 全量刷新迁入 DiffUtil `DiffRecyclerAdapter`；`areItemsTheSame` 按 `id` 判同项，`areContentsTheSame` 按结构相等判定，相等性不放宽。
- **测试指针**：`SourceManualReplacementUiTest.ruleIds` 由单基类强转改为双基类实例分流；旧 ManualReplaceRulesDialog 适配器（`RecyclerAdapter`）与新 Compose 适配器（`DiffRecyclerAdapter`）同口径读取，未降低断言强度。
- **桥件零改动**：本批未新增 / 修改 `ComposeRowAdapter`、`DiffRecyclerAdapter`、`ComposeViewHolder`；首批 `onLongClick` 通道保留未用。
- **旧通道保留**：暂缓 12 站及其 item XML 一律零改动；不存在双轨兼容层残留，迁一件删一件（共享 XML 随最后一个引用站点退役再删）。
- **图片占位**：本批未引入图片行；封面 / 文章图占位口径与首批一致，真实解码为独立缝。
- **未触碰**：排版引擎（core 排版内核、阅读页分页 / 渲染算法）、Room 实体、路由、配置存储。

## 五、纪律自证

- 未本地编译：全程未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译只走云端 CI。
- 未做 `checkout` / `worktree` / `merge` / `reset` / 工作树 `rm`；未 push；未改 `main`；交付分支 `refs/heads/integ/ADPM2`，单父提交。
- 未改排版引擎；未迁站点及其旧 XML 零改动。
- 增量迁移：本批 13 候选中 1 站迁移，12 站暂缓并逐条登记阻塞；不在本批口径的 6 个直接 `RecyclerView.Adapter` 站点零改动。
- 删件四条件（`R.layout.` 零命中 / XML include 零引用 / Manifest 零引用 / 测试源文本零引用）逐件复扫；`item_group_manage.xml` 因共享消费者仍在旧通道而保留，未强删。
