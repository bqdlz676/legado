# 接线 ADPM：列表站点首批迁移 Compose 通道（5 站点）

## 概览

- 开工锚定：`git rev-parse main` 实测 = `94b5e75cf059d6cf3354d08952e616c56c7317c3`（派单口径写 `173be4947`，为其祖先提交；开工后 main 先后并入 S1G、RDS、MPS、EF、G1、SRG、WD、DXR 批次，按实测头提交取父）。
- 交付引用：`refs/heads/integ/ADPM`，单树单父提交，父提交即上述 main 头；提交哈希以 `update-ref` 结果为准。
- 桥件口径：ADP 单交付的 `ComposeRowAdapter` / `ComposeViewHolder` / `DiffRecyclerAdapter` 已在 main 树内；本批在 `ComposeRowAdapter` 上补一个可选长按通道（`onLongClick`，缺省 null，行为同旧），未改动旧 VB 通道与旧地基类。
- 本批收口对象（ADPM 树内相对 main 的差异面）：
  - `app/src/main/java/io/legado/app/base/adapter/ComposeRowAdapter.kt`（补可选长按桥接，纯增量）
  - `app/src/main/java/io/legado/app/ui/book/toc/BookmarkAdapter.kt`（书签列表 → Compose）
  - `app/src/main/java/io/legado/app/ui/book/toc/HighlightAdapter.kt`（高亮列表 → Compose）
  - `app/src/main/java/io/legado/app/ui/book/cache/CacheAdapter.kt`（缓存下载列表 → Compose）
  - `app/src/main/java/io/legado/app/ui/book/changecover/CoverAdapter.kt`（换封面候选格 → Compose）
  - `app/src/main/java/io/legado/app/ui/book/toc/PdfOutlineAdapter.kt`（PDF 大纲目录 → Compose）
  - 删除 `app/src/main/res/layout/item_download.xml`、`app/src/main/res/layout/item_cover.xml`（四条件复扫零命中，见 §2.3 / §2.4）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ListMigrationSnapshotPartA.kt`（五站点各一帧）
  - `docs/研究/接线/接线-ADPM.md`（本回执）

## 一、选站理由（为什么是这 5 个）

判定三准则：① 用户最常看到的列表优先；② 迁完能立刻减 XML；③ 单站点复杂度可控。

- **书签 / 高亮（目录页两大次级列表）**：阅读器目录弹窗的两个常驻页签，读者回看批注、高亮的高频入口；行结构为纯文本卡，无图片、无拖拽、无分页。
- **缓存下载（书架·下载管理主列表）**：下载 / 暂停 / 导出的主操作面，行内动作槽 + 进度条，与 F4 `InfoRow` 的动作槽 / `progress` 形参一一对应。
- **换封面候选格**：书籍详情页高频弹窗，网格封面格，F8 `CoverCell` 横幅变体直接承接。
- **PDF 大纲目录**：阅读器目录变体，树形折叠行 + 页码副行，F7 `ChapterRow` LIST 变体承接，是 Batch D 核心目录迁移前的同款桥接试手。

**有意暂缓的高价值站点**：

- `toc/ChapterListAdapter`（阅读器核心章节目录）：折叠 / 展开、VIP 锁定、云端 / 已缓存双态、当前章高亮、标题异步替换、音频缓存、双栏桥同步、PDF / EPUB 兜底，状态面最重；留作 Batch D 专项，等本批桥接模式在五个低风险站点跑稳后再迁。
- RSS 文章流 / RSS 源 / 封面源图等带图片站点：当前组件画笔为 null 时画占位底衬，真实封面解码随图片承载阶段整批接回，本批不单独迁半图站点。
- 多选 / 拖拽类站点（`RssSourceAdapter`、`HighlightRuleAdapter`、`RuleSubAdapter` 等）：旧拖拽脚手架挂在旧 `RecyclerAdapter` 内部，新基类尚未补拖拽通道，先在桥件层补齐再迁。

## 二、五站点逐条核对

### 2.1 `ui/book/toc/BookmarkAdapter.kt`（书签列表）

- 迁移前：`RecyclerAdapter<Bookmark, ItemBookmarkBinding>`，行绑 `item_bookmark.xml`；宿主 `ui/book/toc/BookmarkFragment.kt`。
- 迁后：`ComposeRowAdapter<Bookmark>`，挂 F5 `TextCard`；标题 = `chapterName`，副行 = `bookText`、`content`（空串不挂行）。
- 交互核对表：
  - 整行点击 → `Callback.onClick(bookmark)`（旧 `binding.root.setOnClickListener`）：保留。
  - 整行长按 → `Callback.onLongClick(bookmark, pos)`（旧 `binding.root.onLongClick`，携带位置）：保留，走桥件 `onLongClick` 通道，回传行位置。
  - 无多选 / 拖拽 / 长按菜单 / 分页加载。
- 状态承接：空列表由 Fragment 数据流兜底；适配器不持有滚动位置 / 分页状态；滚动位置由 RecyclerView 自身保留（与旧通道一致）。
- 删件确认：**`item_bookmark.xml` 本批保留**。另一同名适配器 `ui/book/bookmark/BookmarkAdapter.kt` 仍引用 `ItemBookmarkBinding`（死壳，待 Batch F 清退）；四条件未全零，不删。
- 帧名：`bookmarkAdapterRow`（`ListMigrationSnapshotPartA.kt`）。

### 2.2 `ui/book/toc/HighlightAdapter.kt`（高亮标注列表）

- 迁移前：`RecyclerAdapter<BookHighlight, ItemHighlightBinding>`，行绑 `item_highlight.xml`；宿主 `ui/book/toc/HighlightFragment.kt`。
- 迁后：`ComposeRowAdapter<BookHighlight>`，挂 F5 `TextCard`；标题 = `chapterName`，副行 = `bookText`、`note`；左侧色条 `accentBar` 取旧 `viewColor` 同款解析口径（填充 → 文字 → 下划线 → 删除线 → 底色 → 强调，全零回落 null）。
- 交互核对表：
  - 整行点击 → `Callback.onClick(highlight)`：保留。
  - 整行长按 → `Callback.onLongClick(highlight)`：保留，走桥件 `onLongClick` 通道。
  - 无多选 / 拖拽 / 分页加载。
- 状态承接：空列表由 Fragment 数据流兜底；滚动位置 RecyclerView 自管。
- 删件确认：**`item_highlight.xml` 本批保留**。`app/src/test/java/io/legado/app/ui/book/toc/HighlightTocIntegrationTest.kt:215` 静态解析 `item_highlight.xml`（测试源文本引用，四条件之一未零命中）；待该测试改为组件契约断言后随后续批次删除。
- 帧名：`highlightAdapterRow`（`ListMigrationSnapshotPartA.kt`）。

### 2.3 `ui/book/cache/CacheAdapter.kt`（缓存下载列表）

- 迁移前：`DiffRecyclerAdapter<Book, ItemDownloadBinding>`，行绑 `item_download.xml`；宿主 `ui/book/cache/CacheActivity.kt`。
- 迁后：`ComposeRowAdapter<Book>`，挂 F4 `InfoRow`；标题 = `name`，副行 = `author_show`（`getRealAuthor()`），副行文案 = 缓存计数 / 本地书 / 加载中 + 导出消息；动作槽 = `PLAY`（起停）、`EXPORT`（导出，`actionLabel` = 「导出」）；`progress` = 导出进度 / 总章数。
- 交互核对表：
  - 下载 / 暂停按钮（旧 `ivDownload` 点击）→ `InfoAction.PLAY`：保留，起停口径与旧逻辑一致（`CacheBook.cacheBookMap` 存在则运行中移除、停止则续跑；无记录则 `CacheBook.start` 从 0 到 `lastChapterIndex`）。
  - 导出按钮（旧 `tvExport` 点击）→ `InfoAction.EXPORT`，回传行位置：保留，`CallBack.export(position)`。
  - 行点击：旧行无点击行为，`onRow` 空回调，不新增行为。
  - 无多选 / 拖拽 / 分页加载更多；错误态在刷新布局层，适配器不持有。
- 状态承接：空列表由 `CacheActivity` 数据流兜底；`exportMsg` / `exportProgress` 仍走宿主回调实时取；滚动位置 RecyclerView 自管。
- 删件确认：**`item_download.xml` 已删除**。四条件复扫：`R.layout.item_download` 零命中；XML `<include>` 零引用；Manifest 零引用；测试 / 截图源文本零引用（`ItemDownloadBinding` 仅旧适配器引用，迁移后清零）。
- 帧名：`cacheAdapterRow`（`ListMigrationSnapshotPartA.kt`）。

### 2.4 `ui/book/changecover/CoverAdapter.kt`（换封面候选格）

- 迁移前：`DiffRecyclerAdapter<SearchBook, ItemCoverBinding>`，行绑 `item_cover.xml`；宿主 `ui/book/changecover/ChangeCoverDialog.kt`。
- 迁后：`ComposeRowAdapter<SearchBook>`，挂 F8 `CoverCell`（`COVER_BANNER` 变体）；标题 = `originName`。
- 交互核对表：
  - 整格点击 → `CallBack.changeTo(coverUrl)`（旧 `binding.root.setOnClickListener`，空 URL 兜底空串）：保留。
  - 无长按 / 多选 / 拖拽 / 分页。
- 状态承接：空列表由 Dialog 数据流兜底；网格布局在宿主 RecyclerView LayoutManager，适配器不持有。
- **图片口径登记**：旧 Glide 封面图本批暂以组件占位底衬承接（画笔 null）；行结构、名称、点击行为不退化，真实封面解码随图片承载阶段接回。
- 删件确认：**`item_cover.xml` 已删除**。四条件复扫：`R.layout.item_cover` 零命中；`<include>` 零引用；Manifest 零引用；测试 / 截图源文本零引用（`ItemCoverBinding` 仅旧适配器引用，迁移后清零）。
- 帧名：`coverAdapterRow`（`ListMigrationSnapshotPartA.kt`）。

### 2.5 `ui/book/toc/PdfOutlineAdapter.kt`（PDF 大纲目录）

- 迁移前：`DiffRecyclerAdapter<PdfOutlineRow, ItemChapterListBinding>`，行绑 `item_chapter_list.xml`；宿主 `ChapterListFragment`。
- 迁后：`ComposeRowAdapter<PdfOutlineRow>`，挂 F7 `ChapterRow`（LIST 变体）；标题 = 大纲节点标题（空标题回落 `pdf_outline_untitled`），副行 tag = 页码（`pdf_outline_page`，页码 +1）。
- 交互核对表：
  - 行点击：有页码 → `open(node)`；无页码且可折叠 → `toggle(node.id)`（旧 `holder.itemView` 点击口径）：保留。
  - 尾部箭头点击 → `toggle(node.id)`（旧 `endActions` 点击）：保留，走 `onExpand` 回调。
  - 长按 → 标题 Toast（旧 `setOnLongClickListener`）：保留，走桥件 `onLongClick` 通道。
  - 无多选 / 拖拽 / 分页。
- 状态承接：折叠 / 展开状态仍由 `PdfOutlineListState` 持有，适配器只投影行；空列表由 Fragment 兜底。
- 删件确认：**`item_chapter_list.xml` 本批保留**。`ChapterListAdapter`、`ChangeChapterTocAdapter` 兄弟站点仍引用 `ItemChapterListBinding`，四条件未全零。
- 帧名：`pdfOutlineAdapterRow`（`ListMigrationSnapshotPartA.kt`）。

## 三、剩余站点迁移顺序建议

按「桥接模式已验证 → 状态面由轻到重 → 图片 / 拖拽待缝打通」排序。

### Batch B · 规则与对话框纯文本族（下一批）

- `toc/rule/TxtTocRuleAdapter`、`highlight/HighlightRuleAdapter`、`rss/subscription/RuleSubAdapter`（规则行 → InfoRow / ChoiceRow；拖拽态待桥件补拖拽通道后再接）。
- 匿名对话框适配器：`association/ImportBookSourceDialog`、`ImportHighlightRuleDialog`、`ImportReplaceRuleDialog`、`ImportRssSourceDialog`、`book/group/GroupManageDialog`、`GroupSelectDialog`、`book/manage/SourcePickerDialog`、`toc/rule/TxtTocRuleDialog`、`highlight/HighlightGroupManageDialog`、`rss/source/manage/GroupManageDialog`（PlainTextRow / ChoiceRow / InfoRow）。

### Batch C · 阅读配置与菜单族

- `read/config/BgAdapter`、`ReviewIconSvgTemplateAdapter`、`ReadStyleDialog`、`ReaderMenuConfigDialog`、`TextSelectMenuConfigDialog`、`SpeakEngineDialog`、`read/EffectiveReplacesDialog`、`ManualReplaceRulesDialog`、`ReviewDetailDialog`、`TextActionMenu`、`font/FontAdapter`（字体预览形参待组件补 Typeface 画笔槽）。

### Batch D · 阅读核心目录与换源（高价值，专项）

- `toc/ChapterListAdapter`（核心章节目录树，状态面最重，见 §一 暂缓说明）。
- `changesource/ChangeChapterTocAdapter`、`ChangeChapterSourceAdapter`、`ChangeBookSourceAdapter`（换章 / 换源结果列表；评分好坏双图标、当前章勾选态待 InfoRow 动作槽扩形参）。

### Batch E · 主界面与订阅族（待图片缝）

- `main/explore/ExploreAdapter`、`main/rss/RssAdapter`、`rss/article/BaseRssArticlesAdapter` 及其四个变体、`rss/article/ReadRecordDialog`、`book/import/local/ImportBookAdapter`、`remote/RemoteBookAdapter`。

### Batch F · 死壳清退（不挂组件，直接删件）

- `ui/book/bookmark/BookmarkAdapter`、`rss/favorites/RssFavoritesAdapter`、`rss/source/debug/RssSourceDebugAdapter`、`rss/source/manage/RssSourceAdapter`、`rss/subscription/RuleSubAdapter`（宿主已为 Compose 屏或零引用，先核零引用再连同旧 XML 一并删除）。

### 不在本批口径（6 个直接继承 `RecyclerView.Adapter`）

`MangaAdapter`、`ParagraphReadView.ItemAdapter`、`ExploreInkFragment.CampaignAdapter`、`MyInkFragment`、`RssSourceEditAdapter`、`video/ChapterAdapter`：待新列表地基（含拖拽 / 多选 / 网格）成型后另批评估。

## 四、二阶影响登记

- **桥件增量**：`ComposeRowAdapter` 构造补 `onLongClick: ((ITEM, Int) -> Boolean)? = null`；未传长按的现有子类行为零变化。`composeContent` 在挂内容前把长按绑到 `ComposeViewHolder.itemView`，返回 true 表示消费；与旧 `setOnItemLongClickListener` 口径一致。
- **旧通道保留**：未迁站点的 `RecyclerAdapter` / `DiffRecyclerAdapter` VB 通道、旧 item XML 一律零改动；不存在双轨兼容层残留，迁一件删一件（共享 XML 随最后一个引用站点退役再删）。
- **图片占位**：封面 / 文章图当前以组件占位底衬承接；书架 / 搜索屏同口径，观感阶段一致化；真实图片解码是独立缝，不阻塞列表桥接。
- **Diff 口径**：五个新适配器均按各自实体主键补 `diffItemCallback`（旧 `RecyclerAdapter` 站点此前走全量刷新，迁入后走 DiffUtil，滚动更稳；相等性判定不放宽）。
- **测试面**：新增 `ListMigrationSnapshotPartA` 五帧；既有 `HighlightTocIntegrationTest` 因静态解析旧 XML 未随本批改写，`item_highlight.xml` 保留以保其绿。
- **未触碰**：排版引擎（`core` 排版内核、阅读页分页 / 渲染算法）、Room 实体、路由、配置存储。

## 五、纪律自证

- 未本地编译：全程未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；编译只走云端 CI。
- 未做 `checkout` / `worktree` / `merge` / `reset` / 工作树 `rm`；未 push；未改 `main`；交付分支为 `refs/heads/integ/ADPM`，单父。
- 未改排版引擎；未迁站点及其旧 XML 零改动。
- 增量迁移：本批 5 站点，其余 42 站点口径内零改动；6 个直接 `RecyclerView.Adapter` 站点不在范围。
- 删件四条件（`R.layout.` 零命中 / XML include 零引用 / Manifest 零引用 / 测试源文本零引用）逐件复扫；未全零的 XML 已在 §2 标注保留原因，未强删。
