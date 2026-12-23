# 接线 ADPC：Compose 列表桥件补四条可选通道（拖拽重排 / 滑动多选 / 单选组 / header 分组行）

## 概览

- 开工锚定：`git rev-parse main` 实测 = `fc0321724fd10959029f3518323d40f9c5e2b0dc`（派单口径写 `7fe2e329a`，为其直接祖先提交；按实测头提交取父，口径同 ADPM / ADPM2 台账）。
- 交付引用：`refs/heads/integ/ADPC`，单树单父提交，父提交即上述 main 头；提交哈希以 `update-ref` 结果为准。
- 本批收口对象（ADPC 树内相对 main 的差异面）：
  - `app/src/main/java/io/legado/app/base/adapter/ComposeRowAdapter.kt`（补四条可选通道构造参数与上行回调）
  - `app/src/main/java/io/legado/app/base/adapter/RowKind.kt`（新增：行形态枚举 + 混排记录 + 拖拽换位纯顺序计划）
  - `app/src/main/java/io/legado/app/base/adapter/SelectionState.kt`（新增：多选集合纯状态）
  - `app/src/main/java/io/legado/app/base/adapter/SingleSelectState.kt`（新增：单选组纯状态）
  - `app/src/test/java/io/legado/app/base/adapter/ComposeRowChannelsTest.kt`（纯 JVM 单测：拖拽交换顺序 / 多选增减 / 单选互斥 / 混排顺序）
  - `docs/研究/接线/接线-ADPC.md`（本回执）
- 零改动面：旧 `RecyclerAdapter` / `DiffRecyclerAdapter` / `ItemViewHolder` / VB 通道一行未改；旧 `ItemTouchCallback` / `DragSelectTouchHelper` 未改；ADPM2 暂缓 12 站及其 item XML 零改动；本批不迁任何站点。

## 一、设计口径

四条通道全部为**可选注入**：构造参数缺省 `null`，不传时适配器行为与首批迁移（ReplaceAdapter / PlainTextRow 那一批）完全一致。选择态 / 单选态上行到宿主，桥件不落库、不跨行广播；页脚计数同步由宿主接回调完成。

### 1. 拖拽重排通道

旧交互对照：
- 旧 `ItemTouchCallback.onMove` 按 from→to 逐对相邻交换（from<to 走 `swap(i, i+1)`，from>to 走 `swap(i, i-1)`）。
- 旧 `TxtTocRuleAdapter.swap` 交换两项 `serialNumber`，变动项记入 `movedItems`；`onClearView` 时 `callBack.update(*movedItems)` 落库。
- 旧 `onDragStarted` / `onClearView` 承担拖拽起止回写。

新 API（`ComposeRowAdapter`）：
- `onMove: ((from: Int, to: Int) -> Unit)?` —— 换位区间上抛宿主；桥件不自己落库、不直接改内部列表，持久化由宿主接回调完成（等价旧 `movedItems` 落库回调口径）。
- `onDragStateChanged: ((dragging: Boolean) -> Unit)?` —— 拖拽起止回写（旧 `onDragStarted` / `onClearView` 口径）。
- `reportMove(from, to)` / `reportDragState(dragging)` —— 宿主侧触摸脚手架调用的入口。
- `DragPlan.adjacentSwaps(from, to): List<Pair<Int, Int>>` —— 相邻交换序列纯函数，与旧 `onMove` 循环方向一致；宿主换位与单测复用同一套顺序语义。

缺省行为：`onMove` / `onDragStateChanged` 均为 null 时，不挂任何拖拽回调，行内触摸路径与旧 Compose 通道一致。

### 2. 滑动多选通道

旧交互对照：
- 旧 `DragSelectTouchHelper.AdvanceCallback`（`Mode.ToggleAndReverse`）驱动滑动划选；旧适配器内部 `selected` 为 `linkedSetOf<TxtTocRule>()`，按对象身份判重。
- 旧 `selectAll()` / `clearSelection()` / `revertSelection()` 改集合后 `notifyItemRangeChanged` 刷新，并 `callBack.upCountView()` 同步页脚计数。
- 旧勾选框单项切换同样先改集合再 `upCountView()`。

新 API（`ComposeRowAdapter`）：
- `selectedItems: Set<ITEM>` —— 当前选中条目快照（外部不可变副本）。
- `isSelected(item: ITEM): Boolean`
- `toggleSelection(item: ITEM)` —— 单项切换；随后依次上抛 `onToggle(item)` 与 `onSelectionChanged(selected)`。
- `selectAll()` / `clearSelection()` / `invertSelection()` —— 全选 / 清空 / 反选入口，作用于 `getItems()` 当前全量条目；结束统一上抛 `onSelectionChanged`。
- `onToggle: ((item: ITEM) -> Unit)?` —— 单项切换上行。
- `onSelectionChanged: ((selected: Set<ITEM>) -> Unit)?` —— 选择集合变化上行，宿主据此同步页脚计数。
- `SelectionState<ITEM>` —— 纯 Kotlin 集合状态（toggle / select / deselect / selectAll / clear / invert），不触 Android View。

缺省行为：未接多选通道时 `selectedItems` 恒为空集，不触发任何回调；已迁 6 站的纯文本 / 卡片行不感知该通道。

### 3. 单选组通道

旧交互对照：
- 旧 `TocRegexAdapter` 以宿主 `selectedName: String?` 持选中态；行内 `rbRegexName.isChecked = item.name == selectedName` 只读态。
- 旧单选切换：`selectedName = 新项.name`，再 `updateItems(0, itemCount - 1, "upSelect")` 跨行互斥刷新。
- 旧 `SpeakEngineDialog` 以 `ttsEngine` 跨头部视图 / 列表联动单选态。

新 API（`ComposeRowAdapter`）：
- `currentSingle: ITEM?` —— 当前单选选中项，null 表示未选中。
- `isSingleSelected(item: ITEM): Boolean`
- `selectSingle(item: ITEM)` —— 选中单项；互斥由 `SingleSelectState` 保证（后选覆盖先选），随后上抛 `onSelect(item)`。
- `onSelect: ((item: ITEM) -> Unit)?` —— 选中项变化上行；跨行刷新由宿主重喂列表或局部刷新完成，桥件不发广播。
- `SingleSelectState<ITEM>` —— 纯 Kotlin 单选状态（select / clear / isSelected）。

缺省行为：未接单选通道时 `currentSingle` 恒为 null；行组件只读 `isSingleSelected`，不在行内自存选中项。

### 4. header 分组行通道

旧交互对照：
- 旧 `ReaderMenuConfigDialog` 以 `tvSection` 可见性承担分组标题行；旧 `SpeakEngineDialog` 经 `addHeaderView` 挂头部系统引擎行；旧 `TextSelectMenuConfigDialog` 用分隔标题行混排在条目之间。
- 旧地基把 header / item 分成不同 ViewType；桥件在同一 Compose 列表内按行形态路由不同组合槽。

新 API（`ComposeRowAdapter`）：
- `rowKind: ((item: ITEM) -> RowKind)?` —— 条目分类器，返回 `RowKind.HEADER` 或 `RowKind.ITEM`；缺省 null 时全部按 `ITEM` 处理。
- `headerContent: (@Composable (item: ITEM, position: Int) -> Unit)?` —— 头行组合槽；未提供时头行回退到 `content`，不出现空白态。
- `RowKind` 枚举：`HEADER` / `ITEM`。
- `RowEntry<out ITEM>(kind, item)` —— 混排不可变记录，便于纯 JVM 校验 header / item 混排顺序。
- `composeContent` 路由：`HEADER -> headerContent ?: content`；`ITEM -> content`。

缺省行为：未接分组通道时列表为同质条目行，与现有 `PlainTextRow` 等行组件用法一致。

## 二、解锁站点对照

ADPM2 §2.2 登记的 12 站，按本批补齐的通道核对（**通道已通 ≠ 已迁移**；站点接线仍归后续批次）：

- ① `ui/book/toc/rule/TxtTocRuleAdapter.kt`（目录规则管理列表）：拖拽重排 + 滑动多选通道已可接；`movedItems` 落库与页脚计数由宿主接 `onMove` / `onSelectionChanged`。
- ② `ui/book/toc/rule/TxtTocRuleDialog.kt`（内部 `TocRegexAdapter`）：拖拽重排 + 单选组通道已可接；`selectedName` 跨行互斥改由宿主持 `currentSingle`。
- ③ `ui/highlight/HighlightRuleAdapter.kt`（高亮规则管理列表）：拖拽重排 + 滑动多选通道已可接，口径同 ①。
- ⑤ `ui/book/read/ManualReplaceRulesDialog.kt`（内部 `RulesAdapter`）：滑动多选通道已可接；选择集合与页脚计数跨组件同步由宿主接 `onSelectionChanged`。
- ⑨ `ui/book/read/config/ReaderMenuConfigDialog.kt`（内部 `MenuAdapter`）：拖拽重排 + 滑动多选 + header 分组标题行通道已可接。
- ⑩ `ui/book/read/config/SpeakEngineDialog.kt`（内部 `Adapter`）：header 行 + 单选组通道已可接；头部 / 列表 `ttsEngine` 联动由宿主持单选态。
- ⑪ `ui/book/read/config/TextSelectMenuConfigDialog.kt`（内部 `MenuAdapter`）：拖拽重排 + 多类型行（分隔标题 / 条目）通道已可接。

本批**未解锁**、仍阻塞的站点与原因：
- ④ `ui/highlight/HighlightGroupManageDialog.kt`：阻塞点是钉住测试 `HighlightGroupUiTest` 以旧视图 ID（`tv_group` / `tv_edit` / `tv_del`）配合 sibling 文案定位，Espresso 直访不到 Compose 文本；需整体换 Compose UI 测试，非桥件通道缺口。
- ⑥ `ui/book/read/ReviewDetailDialog.kt`：图片 / 音频 / 徽标承载与复合评论行状态面，超出现有 F1–F11 骨架，待图片音频承载阶段另立专项。
- ⑦ `ui/book/read/config/BgAdapter.kt`：行视觉即缩略图，图片解码缝未通。
- ⑧ `ui/book/read/config/ReadStyleDialog.kt`：预览画笔槽（背景 drawable / 文字色预览）组件未备；尾部「新增」页脚 Cell 的 footer 通道本批**未补**，仍阻塞。
- ⑫ `ui/book/read/config/ReviewIconSvgTemplateAdapter.kt`：SVG 位图预览格画笔槽未备，同 ⑧ 预览类缺口。

## 三、二阶影响登记

- **Diff 口径未动**：桥件仍走 `DiffRecyclerAdapter.diffItemCallback` 同一套 DiffUtil；新增的 `SelectionState` / `SingleSelectState` 为纯 Kotlin 状态类，不引入新的相等性规则。
- **状态归属**：多选集合、单选选中项均上行宿主持有；桥件内部状态仅作通道缓冲，不替代宿主数据流。行组件对选择态只读，避免行内自存选中项导致跨行不一致（旧 `selectedName` 口径同此）。
- **header 参与交互的边界**：头行是否纳入拖拽 / 多选范围由宿主 `rowKind` 分类与回调判定，桥件不强制拦截；头行缺 `headerContent` 时回退条目槽，杜绝空白态。
- **footer 通道留口**：本批只补 header / item 混排，未补 `addFooterView` 类尾部新增格通道；`ReadStyleDialog` 尾部「新增」Cell 仍待后续批次视需要补。
- **已迁站点回归面**：现有 6 站（Cache / Cover / Bookmark / Highlight / PdfOutline / EffectiveReplaces）构造调用全为具名参数，新参数均为尾位缺省，签名追加不破坏既有调用；长按通道 `onLongClick` 保留未动。
- **未触碰**：排版引擎（core 排版内核、阅读页分页 / 渲染算法）、Room 实体、路由、配置存储、旧 item XML。

## 四、单测口径

- 纯 JVM 单测落 `app/src/test/java/io/legado/app/base/adapter/ComposeRowChannelsTest.kt`，不触 Android View / RecyclerView / Compose 组合，不起设备或模拟器。
- 覆盖四条通道：
  - 拖拽：`DragPlan.adjacentSwaps` 向下 / 向上交换序列与原位空序列；序列施加到纯列表后，元素落点与旧相邻交换语义一致。
  - 多选：toggle 增减、全选、清空、反选前后成员翻转。
  - 单选：后选覆盖先选的互斥性，清除后回到 null。
  - 混排：`RowEntry` 的 HEADER / ITEM 序列与原条目顺序一致。
- 本批未补快照帧；通道为基建层，可视下一接听站需要再出演示帧。

## 五、纪律自证

- 未本地编译：全程未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译只走云端 CI。
- 未做 `checkout` / `worktree` / `merge` / `reset` / 工作树 `rm`；未 push；未改 `main`；交付分支 `refs/heads/integ/ADPC`，单父提交。
- 未改排版引擎；未迁站点及其旧 XML 零改动；旧 `RecyclerAdapter` / `DiffRecyclerAdapter` / VB 通道零改动。
- 增量边界：本批只补桥件通道 + 必要纯状态槽位与单测；不存在双轨兼容层残留，旧通道保留至最后一个引用站点退役。
