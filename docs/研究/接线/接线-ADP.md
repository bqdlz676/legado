# 接线 ADP：放开适配器地基 · Compose 行进真实列表 + LazyColumn 迁移路线

## 概览

- 交付引用：`refs/heads/integ/ADP`；开工实测 `git rev-parse main` =
  `980907d1ed9b802fce972ee605d953b1de7dec8e`（含锚点 `980907d1e`）。组装期间 main 并发
  推进至 `63683644b16f2bb476201864fd5053d9ab14b24f`（RD / S1 / SR / D2 / D3 / AV / WD 并入），
  本提交父提交即该当前 main；`980907d1e` 为其祖先，树以当前 main 为底 read-tree 重建；
  WD 并入路径与本批 5 件无交集（已 diff 复核 base/adapter、components/list、ci/screenshot）。
- 任务域：`app/src/main/java/io/legado/app/base/adapter/`（DiffRecyclerAdapter 地基）+
  1 件 Compose 行承接件 + 1 件快照验证帧；12 个 `ui/components/list/` 组件本身一字未改。
- 结论先行：选 **C（混合）**——基类做最小 Compose 通道放宽，新写页面一律直接 LazyColumn，
  老适配器本批零改动；放宽通道是过渡桥件，随最后一个旧列表退役删除，不长期保留双轨。
- 背景口径：界面皮全部重写，Legado 只留排版引擎；本基类最终应由 LazyColumn 取代，
  不是永久保留两条 RecyclerView 路线。

## 一、现状盘点

### 1.1 基类与继承者计数（main 实测）

- `DiffRecyclerAdapter<ITEM, VB : ViewBinding>`：具名子类 **6 个**。

| # | 文件 | ITEM 模型 | ViewBinding 类型 |
|---|------|-----------|------------------|
| 1 | `ui/book/cache/CacheAdapter.kt` | `Book` | `ItemDownloadBinding` |
| 2 | `ui/book/changecover/CoverAdapter.kt` | `SearchBook` | `ItemCoverBinding` |
| 3 | `ui/book/changesource/ChangeBookSourceAdapter.kt` | `SearchBook` | `ItemChangeSourceBinding` |
| 4 | `ui/book/changesource/ChangeChapterSourceAdapter.kt` | `SearchBook` | `ItemChangeSourceBinding` |
| 5 | `ui/book/toc/ChapterListAdapter.kt` | `TocListItem` | `ItemChapterListBinding` |
| 6 | `ui/book/toc/PdfOutlineAdapter.kt` | `PdfOutlineRow` | `ItemChapterListBinding` |

- `RecyclerAdapter<ITEM, VB : ViewBinding>`（另一套旧地基，header/footer/多视图类型）：
  站点 **42 个**（具名子类约 16 个，其余为 Dialog / 偏好框架内联匿名实例）。
  具名代表：`BookmarkAdapter`（book / toc 两处）、`ChangeChapterTocAdapter`、`HighlightAdapter`、
  `FontAdapter`、`ExploreAdapter`、`RssAdapter`、`BgAdapter`、`ReviewIconSvgTemplateAdapter`、
  `RssFavoritesAdapter`、`RssSourceDebugAdapter`、`RssSourceAdapter`、`RuleSubAdapter`、
  `HighlightRuleAdapter`、`TxtTocRuleAdapter`、抽象泛型 `BaseRssArticlesAdapter<VB>`
  （其子类 `RssArticlesAdapter1~4` 经它间接继承）。
- 直接继承 `RecyclerView.Adapter` 的独立适配器 **6 个**：`MangaAdapter`、
  `ParagraphReadView.ItemAdapter`、`ExploreInkFragment` 内联 `CampaignAdapter`、
  `MyInkFragment` 内联适配器、`RssSourceEditAdapter`、video `ChapterAdapter`；
  不在本批地基改造范围。

### 1.2 ViewHolder 类型与混用现状

- 统一 ViewHolder：`ItemViewHolder(val binding: ViewBinding)`，所有老适配器经
  `ViewBinding.root` 持 View；泛型 `VB : ViewBinding` 在编译期把行载体绑死到 ViewBinding。
- **适配器内 ComposeView 混用：0 处。** 现有 `ComposeView` 只用于独立 Dialog / 半屏 /
  覆盖层（`HighlightNoteDialog`、`ShadowEditDialog`、`UnderlineEditDialog`、
  `ReadBookActivity` sheetHost、`ReaderSheetHost`、`TtsReaderHost`、`SourceCompareSheetDialog` 等），
  没有任何一行 Compose 内容进入过 RecyclerView 列表。
- 11 族 Compose 组件（`components/list/`）目前是未被列表承载的组件层，直插旧适配器会被
  `ViewBinding` 泛型挡在编译期——这就是本批要扩的地基口。

### 1.3 老适配器覆写面核对（6 个 Diff 子类）

逐文件核对覆写方法，仅命中：`diffItemCallback`、`getViewBinding`、`convert`、
`registerListener`；`ChapterListAdapter` 另覆写 `onCurrentListChanged()`；
`ChangeBookSourceAdapter` 另覆写 `onDetachedFromRecyclerView()`。
**没有**任何子类覆写 `onCreateViewHolder` / `onBindViewHolder` / `getItemViewType` /
`onViewAttachedToWindow`。因此把适配器 holder 泛型由 `ItemViewHolder` 放宽到
`RecyclerView.ViewHolder`，不冲击旧子类签名（详见 §6.4 反例复核）。

## 二、三方案对比与选定理由

| 维度 | A 放宽基类 | B 新建 Compose 列表基类 | C 混合（选定） |
|------|-----------|------------------------|----------------|
| 老 Adapter 改动 | 零改动 | 零改动（新代码走新基类） | 零改动 |
| 基类复杂度 | 上升：Binding / Compose 双载体同处一类 | 旧基类不动；新基类独立 | 最小放宽：一个 ViewHolder + 两个可覆写钩子 |
| 长期形态 | 放宽基类长期留存，是技术债 | 两套 RecyclerView 适配器长期并存 | 过桥件标注退役口径，最终并入 LazyColumn |
| 老页面迁移 | 仍需逐个改 | 仍需逐个改 | 仍需逐个改；新页面直接 LazyColumn |
| 与「界面全重写」口径 | 部分契合 | 冲突：双轨固化 | 契合：旧地基只做过渡，终局 LazyColumn |

判断依据：

- 旧适配器规模 6 + 42，界面皮全量重写口径下它们最终都要迁走，基类只是过渡地基。
- **B 否决点**：新造一套 Compose 专用 RecyclerView 适配器，等于把「RecyclerView 旧轨 +
  Compose 新轨」长期固化；而终局是 LazyColumn，第二套 RecyclerView 适配器迁完即废，
  中间态还要维护两份 Diff / 动画 / 回收语义。
- **A 否决点**：放宽基类若长期留存，双载体抽象会沉淀成长期技术债；且 A 没有约束
  「新代码优先 LazyColumn」，容易在旧基类里继续堆新形态。
- **选定 C**：基类只开一条最窄的 Compose 过桥通道（`ComposeViewHolder` +
  `getItemKind` / `composeContent` 钩子），明确标注过渡退役；新写页面一律 LazyColumn，
  不再往旧基类追加形态；旧适配器按 §五 分批迁移，迁完后桥件整体删除。

## 三、实现说明

### 3.1 改动文件（共 5 件）

1. `base/adapter/DiffRecyclerAdapter.kt`（放宽，旧抽象原样保留）
   - 适配器 holder 泛型：`RecyclerView.Adapter<ItemViewHolder>` →
     `RecyclerView.Adapter<RecyclerView.ViewHolder>`。
   - 新增 `enum class ItemKind { BINDING, COMPOSE }`。
   - 新增可覆写钩子：
     - `protected open fun getItemKind(item, position): ItemKind = BINDING`
     - `protected open fun composeContent(holder: ComposeViewHolder, item)`（默认空实现）
   - `getItemViewType` 按 kind 分流：BINDING=0 / COMPOSE=1（旧适配器恒为 0）。
   - `onCreateViewHolder`：COMPOSE → `ComposeViewHolder(parent)`；其余走原
     `ItemViewHolder(getViewBinding(parent))`。
   - `onBindViewHolder(holder, position, payloads)`：按 holder 类型分流——
     `ComposeViewHolder` → `composeContent`；`ItemViewHolder` → 原
     `registerListener` + `registerItemListener` + `convert` 路径不变。
   - 新增 `onViewRecycled`：COMPOSE 载体回收时 `release()` 释放组合；旧通道不受影响。
   - 旧抽象签名**原样保留**：`diffItemCallback`、`getViewBinding(parent): VB`、
     `convert(holder: ItemViewHolder, binding: VB, ...)`、`registerListener(holder: ItemViewHolder, binding: VB)`、
     `onCurrentListChanged()`。
2. `base/adapter/ComposeViewHolder.kt`（新）：内部持 `ComposeView`，
   `setContent { 组合 }` 注入行内容；`release()` 回收释放组合。
3. `base/adapter/ComposeRowAdapter.kt`（新）：纯 Compose 行的 RecyclerView 承接件；
   行内容由宿主经 `content: @Composable (item, position) -> Unit` 注入；
   Diff 相等性仍走基类 `diffItemCallback`，不另立比较规则。
4. `screenshot/.../AdapterComposeRowSnapshot.kt`（新）：最小验证帧（见 §四）。
5. 本回执 `docs/研究/接线/接线-ADP.md`。

### 3.2 兼容保证

- **旧通道**：`getItemKind` 默认 BINDING，视图类型恒 0；只有 `ItemViewHolder` 走
  `binding as VB` 强转；`registerListener` / `convert` 只在旧通道调用。
- **新通道**：COMPOSE 载体只走 `composeContent`，全程不碰 ViewBinding，不注册旧
  点击 / 长按监听（行内交互由组件自身 `onClick` 等回调自管）。
- 事件回调签名随 holder 泛型一并放宽为 `RecyclerView.ViewHolder`；宿主以 lambda
  取 `holder` 的调用点源码兼容（参数更宽，不要求调用方改动）。

## 四、最小验证用例

- 验证帧：`AdapterComposeRowSnapshot.composeRowsInRealList()`。
  - 构造真实 `RecyclerView`（`LinearLayoutManager`），挂匿名
    `ComposeRowAdapter<DemoRow>`；离线夹具 4 行，混排两种族：
    - `PlainTextRow`（PLAIN，单行文本族）；
    - `InfoRow`（INFO，图文行族，尾部 `MORE` 动作槽）。
  - 不起 ViewModel / 网络 / 路由 / 数据库；封面 / 图标画笔留空走占位底衬。
- 两条验收口径（须同时成立）：
  1. **老 Adapter 一个都没改就能继续跑**：本批未改任何老适配器文件；6 个 Diff 子类与
     42 个 RecyclerAdapter 站点相对 main 零差异，旧抽象签名未变。
  2. **新 Compose 组件能被同一个列表承载**：`ComposeRowAdapter` 经 `ComposeViewHolder`
     把 `PlainTextRow` / `InfoRow` 注入真实 RecyclerView，同一列表可混排旧 Binding 行与
     新 Compose 行（按 `ItemKind` 分流）。
- 验证边界：遵守纪律未本地编译；编译 / 单测 / 出帧以云端 CI 为准。RecyclerView 内
  ComposeView 的测量沿用仓库既有 View 快照范式（对照 `SkyEightStatesSnapshotTest` 以
  `paparazzi.context` 构造 View、`paparazzi.snapshot(view, name)` 出帧）。

## 五、迁移分批清单（终局 → LazyColumn）

### 批 1 · 先迁：纯展示、模型简单、无强交互

- 站点：`RssSourceDebugAdapter`（RSS 调试日志）、`RuleSubAdapter`（规则订阅）、
  `FontAdapter`（字体）、`BookmarkAdapter`×2（书签）、`HighlightAdapter` /
  `HighlightRuleAdapter`（高亮）、`ExploreAdapter`（发现页源列表）、`RssAdapter` /
  `RssSourceAdapter` / `RssFavoritesAdapter` / `BaseRssArticlesAdapter(1~4)`（RSS 源 / 收藏 / 文章列表）。
- 理由：行模型直、Diff 相等性直接、无拖排 / 多选强状态。迁法：`LazyColumn` + 稳定
  `key`（书源 / 章节 / 文章主键），行组件直接复用 11 族 Compose 件，不新铺行骨架。

### 批 2 · 中迁：带多选 / 动作槽 / 进度 / 开关状态

- 站点：换源 `ChangeBookSourceAdapter` / `ChangeChapterSourceAdapter`；目录
  `ChapterListAdapter` / `PdfOutlineAdapter` / `ChangeChapterTocAdapter`；缓存
  `CacheAdapter`；封面 `CoverAdapter`；导入 `ImportBookAdapter` / `RemoteBookAdapter` /
  `ServersDialog`；分组 `GroupManageDialog` / `GroupSelectDialog`；书源选择
  `SourcePickerDialog`；替换规则弹窗系列；阅读配置行系列（`BgAdapter` /
  `ReadStyleDialog` / `ReaderMenuConfigDialog` / `SpeakEngineDialog` /
  `ReviewIconSvgTemplateAdapter` / `TextSelectMenuConfigDialog` / `TextActionMenu` /
  `KeyboardAssistsConfig` / `KeyboardToolPop` / `PopupAction`）。
- 理由：选中态、下载 / 导出进度、尾部动作、开关等状态多，需先在 Compose 侧定状态模型
  （状态提升 + 不可变快照），再整屏迁移；不逐行修补旧 XML。

### 批 3 · 后迁：强交互 / 网格 / 内联排版，风险最高

- 站点：书架网格 InkShelf 宿主、漫画分页 `MangaAdapter`、阅读段落
  `ParagraphReadView.ItemAdapter`、键盘弹层 `KeyboardToolPop` / `KeyboardAssistsConfig`、
  文本动作菜单 `TextActionMenu`。
- 理由：拖拽 / 网格布局 / 内联排版与排版引擎耦合最深；排版引擎是本项目保留面，最后动，
  避免在引擎接口定型前反复改视图层。

### 不迁（本身要删，或保留至接口定型）

- **零功能引用孤儿弹窗及其内联适配器**：AV 批已识别为孤儿的旧壳，随宿主删除，不补迁、
  不包 Compose 壳。
- **被新 Compose 屏取代的旧壳适配器**：宿主切到新屏后删旧，不单独走 RecyclerView 迁移。
- **`ParagraphReadView` 内联段落视图**：属排版引擎渲染面，保留至新阅读页接口定型，
  最终由新阅读页整体取代；不进 RecyclerView → LazyColumn 迁移清单。
- **`IconListPreference`**：随偏好框架整体重写一并退役；若偏好框架保留，则降入批 2 内迁。

## 六、二阶影响

### 6.1 DiffUtil 相等性判定

- Compose 通道复用同一 `AsyncListDiffer` 与 `diffItemCallback`；行载体形态
  （BINDING / COMPOSE）**不参与**相等性比较；同一列表混排两种载体不影响 diff 结果
  （Differ 只比 item 模型）。
- 边界：Compose 行 item 模型若漏带视觉态（选中 / 进度 / 开关），`areContentsTheSame`
  误判会跳过重绘；沿用旧 callback 口径，不新造比较规则，迁移时把视觉态纳入模型快照。

### 6.2 列表动画

- `itemAnimation` 作用于 `holder.itemView`（Compose 通道即 ComposeView 根）；旧
  animator（alpha / translation / scale / slide）同样施加到根视图，不崩。
- 回收路径新增 `release()`，只作用于 COMPOSE 载体；旧行 attach / detach 动画链路不变。
- 注意：Compose 内容随根视图做旧 animator 动画，旧动画不驱动 Compose 内部子元素；
  与旧 Binding 行观感口径一致，迁移到 LazyColumn 后由 Compose 动画取代。

### 6.3 混排、回收与测量

- 视图类型按 kind 分流；旧适配器不覆写 `getItemKind`，恒 BINDING=0，RecyclerView 复用
  缓存池行为与改造前一致。
- ComposeView 行宽 `fillMaxWidth`（11 族组件已具备）；行高由组合内容测量；`WRAP_CONTENT`
  宿主下不出现撑满全屏或零高行。
- 回收释放：`onViewRecycled` → `ComposeViewHolder.release()` 打断 Composition 对
  item 闭包的引用，避免滚动列表里的组合泄漏。

### 6.4 风险反例复核（先假设本方案错误，再找反证）

- **反例 1**：放宽 holder 泛型会不会破坏旧子类 `convert` / `registerListener` 签名？
  不会。旧子类持有的仍是 `ItemViewHolder` 实例，基类抽象签名未变；已逐文件核对 6 个
  Diff 子类覆写面（§1.3），未触碰 `onCreate` / `onBind` / `getItemViewType`。
- **反例 2**：`ComposeRowAdapter` 把泛型 VB 填成 `ViewBinding`，是不是残留兼容层？
  是过渡占位，不是双格式兼容层：基类 `VB` 泛型待老子类全部清退后一并摘除；本批不留
  旧格式读路径。
- **反例 3**：混排会不会串 ViewBinding 强转？不会。`onBindViewHolder` 按 holder 实际
  类型分流，仅 `ItemViewHolder` 走 `holder.binding as VB`；`ComposeViewHolder` 不进入
  `registerListener` / `convert` 分支。
- **反例 4**：新通道绕过旧点击 / 长按监听会不会丢交互？COMPOSE 行的交互由组件自身回调
  自管；旧基类 `itemClickListener` 面向 Binding 行，新行不挂靠属预期行为，不是漏接。

### 6.5 三阶走向

- 旧适配器逐个翻成 LazyColumn DSL；DiffUtil 由 LazyList 的稳定 `key` / 内容相等性取代。
- 桥件整体删除：`ComposeViewHolder`、`ComposeRowAdapter`、`ItemKind`、`getItemKind`、
  `composeContent` 随旧地基一并移除；届时基类 VB 泛型同步摘除，仓库不再保留双载体抽象。

## 七、纪律自证

- 未本地编译：无 `gradlew` / `gradle` / `javac` / `kotlinc` 调用；编译与单测只走云端 CI。
- 未改写仓库：无 `checkout` / `worktree` / `merge` / `reset` / `rm`；未动
  `refs/heads/main`；未 push。
- 批次边界：未改 12 个 `ui/components/list/` 组件（dialog / item 组件文件本身）；
  未改资源 values；未碰 dialog / screen / sheet / view 批次文件。
- 提交口径：单树单父，`commit-tree -p <main>`；差异面仅本批 5 件（3 主源 + 1 测试 + 1 回执）。
