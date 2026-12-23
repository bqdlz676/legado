# 接线 IT：59 个 item_*.xml 列表项归族重写 Compose（组件层）

## 概览

- 交付引用：`refs/heads/integ/IT`（unborn 起树）；开工实测 `git rev-parse main` 初读
  `088b43e37ce695609366d95b7484a8bd652d895b`；交付时 main 演进至
  `bc106f10780f8742091efa4113cc385be03c0394`（088b43e37 为其祖先），IT 双亲 =
  `bc106f107`（main）+ `190ac44c0`（theirs），`commit-tree -p bc106f107 -p 190ac44c0`。
- 任务域：`app/src/main/res/layout/item_*.xml`（列表项层）。Legado 界面皮全弃，只留排版引擎；
  本批把重复模板按「结构骨架 + 交互形态」归族，一族一个 Compose 组件，不铺 59 个平铺文件。
- 新组件目录：`app/src/main/java/io/legado/app/ui/components/list/`（11 件）。
- 快照：`screenshot/src/test/java/io/legado/app/ci/screenshot/ListItemsSnapshotPartA.kt`、
  `ListItemsSnapshotPartB.kt`（PartA 14 帧 / PartB 13 帧，每族至少一帧代表态；可选态族补选中态帧）。
- 纪律：未跑 gradle / javac / kotlinc / gradlew（编译只走云端 CI）；未 checkout / worktree /
  merge / reset / rm；未动 `refs/heads/main`、未 push；未碰 dialog / screen / sheet / view
  批次文件；未改 base 适配器契约。

## 一、归族表（族名 / 成员 / 骨架 / 差异点）

### F1 PlainTextRow · 单行文本族

- 成员：`item_1line_text`、`item_1line_text_and_close`、`item_1line_text_and_del`、
  `item_text_common`、`item_log`、`item_login_label`。
- 骨架：一行主文 + 可选尾部动作槽位；整行可点。
- 差异点：尾部槽位 `NONE / CLOSE / DELETE`；`standalone` 标记独立文本段（日志 / 标签行，
  不画行 ripple）；`centered` 居中口径（旧 `item_text_common`）。
- 组件：`PlainTextRow.kt`（`PlainTrailing` 枚举）。

### F2 ChoiceRow · 可选态单行族

- 成员：`item_check_box`、`item_font`、`item_group_select`、`item_highlight_channel`、
  `item_icon_preference`、`item_login_toggle`、`item_source_edit_check_box`、
  `item_selector_single`、`item_fillet_selector_single`、`item_spinner_dropdown`。
- 骨架：左侧选择控件 + 主文案 + 可选尾部动作（编辑 / 附加 / 样本块 / 下拉箭头）。
- 差异点：控件类型 `CHECKBOX / RADIO / SWITCH / CHECK_MARK / SPINNER / SWATCH`；
  `fillet` 胶囊底衬（旧 `item_fillet_selector_single`）；`divider` 底部发丝线（旧
  `item_source_edit_check_box`）；`actionLabel` 尾部动作文案。
- 组件：`ChoiceRow.kt`（`ChoiceKind` 枚举）。

### F3 ChipRow · 胶囊芯片族

- 成员：`item_fillet_text`、`item_fillet_complete_text`。
- 骨架：圆角胶囊底衬 + 一行文案；可点。
- 差异点：`editable` 自动补全变体（旧 `AutoCompleteTextView`），预留提交回调。
- 组件：`ChipRow.kt`。

### F4 InfoRow · 图文行族

- 成员：`item_search`、`item_change_source`、`item_arrange_book`、`item_import_book`、
  `item_download`、`item_rule_sub`、`item_toc_regex`、`item_txt_toc_rule`、
  `item_rss_source`、`item_highlight_rule`、`item_source_import`、`item_server_select`、
  `item_popup_action`、`item_rss_read_record`、`item_ink_my`。
- 骨架：左侧前导（复选 / 单选 / 封面 / 图标 / 无）+ 中间文案列（标题 / 副题 / 徽标 / 次级行）
  + 尾部动作槽位；可选进度条。
- 差异点：前导 `InfoLeading`；尾部动作集合 `EDIT / MORE / DELETE / CHECK / PLAY / EXPORT / OPEN`；
  次级行数量；`switchChecked` 尾部开关；`progress` 下载 / 导出进度；`badges` 徽标胶囊。
- 组件：`InfoRow.kt`（`InfoLeading`、`InfoAction` 枚举）。

### F5 TextCard · 文本卡片族

- 成员：`item_bookmark`、`item_highlight`、`item_search_list`。
- 骨架：绢帛卡片 + 文案列；左侧可选色条。
- 差异点：`accentBar` 色条颜色（null 不画，书签 / 建议卡口径）；次级文案行数。
- 组件：`TextCard.kt`。

### F6 RssArticleRow · RSS 文章族

- 成员：`item_rss_article`、`item_rss_article_1`、`item_rss_article_2`、
  `item_rss_article_3`、`item_rss_article_4`。
- 骨架：封面图 + 标题 + 发布日期；五件同源。
- 差异点：`RssArticleVariant` 密度变体——`SIDE_IMAGE`（左文右图 110×68）、
  `TOP_IMAGE_COMPACT`（高图 220dp）、`TOP_IMAGE_TALL`（高图 272dp 描边）、
  `CARD_TOP_IMAGE`（描边卡、标题多行）、`TOP_IMAGE_SHORT`（短图 182dp 描边）。
  图位、图高、标题字号字重、卡片描边均由枚举区分，不铺五个组件。
- 组件：`RssArticleRow.kt`。

### F7 ChapterRow · 章节目录族

- 成员：`item_chapter_list`、`item_video_chapter`、`item_video_chapter_volume`。
- 骨架：章节标题 + 可选时间 / 字数副行 + 尾部动作；紧凑卡变体居中标题。
- 差异点：`ChapterVariant`——`LIST`（目录行：锁标 / 对勾 / 展开箭头）、
  `VIDEO_CHIP`（100×50 卡 12sp）、`VIDEO_VOLUME`（80×40 卡 11sp）。
- 组件：`ChapterRow.kt`。

### F8 CoverCell · 封面 / 图标格族

- 成员：`item_cover`、`item_rss`（`item_bg_image` 为零引用孤儿，XML 已删；其 `BG_SQUARE`
  方形格骨架作为变体保留在 `CoverCell`，供后续视觉侧接线复用）。
- 骨架：图 / 图标 + 名称。
- 差异点：`CoverCellVariant`——`COVER_BANNER`（满宽横幅 100dp + 居中书名）、
  `BG_SQUARE`（66×88 方形格，对应已删孤儿 `item_bg_image`）、
  `RSS_ICON`（50dp 圆角图标 + 两行居中名）。
- 组件：`CoverCell.kt`。

### F9 GroupHeaderRow · 分组头族

- 成员：`item_group_manage`、`item_book_group_manage`、`item_find_book`。
- 骨架：标题行 + 可选尾部控件；折叠标签区。
- 差异点：`GroupControl`——`EDIT_DELETE`（编辑 / 删除文本动作）、`EDIT_SWITCH`（编辑 + 显隐开关）、
  `SPINNER_ARROW`（下拉 + 箭头 + chips 折叠区）。
- 组件：`GroupHeaderRow.kt`。

### F10 SourceEditRow · 规则编辑族

- 成员：`item_source_edit`。
- 骨架：绢帛底衬多行编辑区；宿主挂高亮 / 补全端口。
- 差异点：无成员变体；`hint` 占位文案。
- 组件：`SourceEditRow.kt`。

### F11 MangaPageRow · 漫画页族

- 成员：`item_book_manga_page`、`item_book_manga_edge`。
- 骨架：图面槽位 + 状态覆盖层。
- 差异点：`MangaVariant`——`PAGE`（整页图：加载 / 失败重试覆盖层）、`EDGE`（96dp 首尾横幅）；
  `MangaPageState` 三态 `LOADING / CONTENT / ERROR`。
- 组件：`MangaPageRow.kt`。

## 二、收敛账（59 → 11）

- main 树 `item_*.xml` 实数：59。
- 本批开工前已在工作区零引用删除（6 件，旧皮遗留）：`item_http_tts`、`item_read_style`、
  `item_reader_menu_config`、`item_review_comment`、`item_text`、`item_text_select_menu_config`；
  对应 Binding 类名在 `app/src/main/java` 全仓 0 引用，删除随本批 IT 树收口。
- 现场存活 53 件，归并为 **11 个 Compose 组件**：

| 族 | 组件文件 | 归并 XML 数 |
|---|---|---|
| F1 PlainTextRow | PlainTextRow.kt | 6 |
| F2 ChoiceRow | ChoiceRow.kt | 10 |
| F3 ChipRow | ChipRow.kt | 2 |
| F4 InfoRow | InfoRow.kt | 15 |
| F5 TextCard | TextCard.kt | 3 |
| F6 RssArticleRow | RssArticleRow.kt | 5 |
| F7 ChapterRow | ChapterRow.kt | 3 |
| F8 CoverCell | CoverCell.kt | 2 |
| F9 GroupHeaderRow | GroupHeaderRow.kt | 3 |
| F10 SourceEditRow | SourceEditRow.kt | 1 |
| F11 MangaPageRow | MangaPageRow.kt | 2 |
| 孤儿（删除，不立组件） | item_bg_image | 1 |

- 平铺对比：旧口径 59 个布局各挂一套 ViewBinding 转换；新口径 11 个无状态组件，成员差异全部
  收敛进枚举 / 形参，不按成员复制文件。

## 三、宿主接入点清单（旧 ViewBinding 宿主现状）

> 现状口径：本批只交付组件层与快照；宿主适配器仍绑定旧 XML（冻结视觉侧，见各 Adapter 头注）。
> 下表为后续视觉侧 ComposeView 接线的对照表，接入点按「宿主文件 → 旧布局 → 目标族」登记。

- `ui/font/FontAdapter.kt` → `item_font` → F2 ChoiceRow
- `lib/prefs/IconListPreference.kt` → `item_icon_preference` → F2 ChoiceRow
- `ui/association/ImportBookSourceDialog.kt` → `item_source_import` → F4 InfoRow
- `ui/association/ImportHighlightRuleDialog.kt` → `item_source_import` → F4 InfoRow
- `ui/association/ImportReplaceRuleDialog.kt` → `item_source_import` → F4 InfoRow
- `ui/association/ImportRssSourceDialog.kt` → `item_source_import` → F4 InfoRow
- `ui/book/bookmark/BookmarkAdapter.kt` → `item_bookmark` → F5 TextCard
- `ui/book/cache/CacheAdapter.kt` → `item_download` → F4 InfoRow
- `ui/book/changecover/CoverAdapter.kt` → `item_cover` → F8 CoverCell
- `ui/book/changesource/ChangeBookSourceAdapter.kt` → `item_change_source` → F4 InfoRow
- `ui/book/changesource/ChangeChapterSourceAdapter.kt` → `item_change_source` → F4 InfoRow
- `ui/book/changesource/ChangeChapterTocAdapter.kt` → `item_chapter_list` → F7 ChapterRow
- `ui/book/explore/ExploreShowAdapter.kt` → `item_search` → F4 InfoRow
- `ui/book/group/GroupManageDialog.kt` → `item_book_group_manage` → F9 GroupHeaderRow
- `ui/book/group/GroupSelectDialog.kt` → `item_group_select` → F2 ChoiceRow
- `ui/book/import/local/ImportBookAdapter.kt` → `item_import_book` → F4 InfoRow
- `ui/book/import/remote/RemoteBookAdapter.kt` → `item_import_book` → F4 InfoRow
- `ui/book/import/remote/ServerConfigDialog.kt` → `item_source_edit` → F10 SourceEditRow
- `ui/book/import/remote/ServersDialog.kt` → `item_server_select` → F4 InfoRow
- `ui/book/manage/BookAdapter.kt` → `item_arrange_book` → F4 InfoRow
- `ui/book/manage/SourcePickerDialog.kt` → `item_1line_text` → F1 PlainTextRow
- `ui/book/manga/recyclerview/MangaAdapter.kt` → `item_book_manga_edge` / `item_book_manga_page` → F11 MangaPageRow
- `ui/book/read/EffectiveReplacesDialog.kt` → `item_1line_text_and_close` → F1 PlainTextRow
- `ui/book/read/HighlightStyleDialog.kt` → `item_highlight_channel` → F2 ChoiceRow
- `ui/book/read/ManualReplaceRulesDialog.kt` → `item_check_box` → F2 ChoiceRow
- `ui/book/searchContent/SearchContentAdapter.kt` → `item_search_list` → F5 TextCard
- `ui/book/toc/BookmarkAdapter.kt` → `item_bookmark` → F5 TextCard
- `ui/book/toc/ChapterListAdapter.kt` → `item_chapter_list` → F7 ChapterRow
- `ui/book/toc/HighlightAdapter.kt` → `item_highlight` → F5 TextCard
- `ui/book/toc/PdfOutlineAdapter.kt` → `item_chapter_list` → F7 ChapterRow
- `ui/book/toc/rule/TxtTocRuleAdapter.kt` → `item_txt_toc_rule` → F4 InfoRow
- `ui/book/toc/rule/TxtTocRuleDialog.kt` → `item_toc_regex` → F4 InfoRow
- `ui/highlight/HighlightGroupManageDialog.kt` → `item_group_manage` → F9 GroupHeaderRow
- `ui/highlight/HighlightRuleAdapter.kt` → `item_highlight_rule` → F4 InfoRow
- `ui/login/SourceLoginDialog.kt` → `item_fillet_text` / `item_selector_single` / `item_source_edit` → F3 / F2 / F10
- `ui/login/SourceLoginV2Delegate.kt` → `item_fillet_text` / `item_login_label` / `item_login_toggle` / `item_source_edit` → F3 / F1 / F2 / F10
- `ui/main/explore/ExploreAdapter.kt` → `item_fillet_complete_text` / `item_fillet_selector_single` / `item_fillet_text` / `item_find_book` → F3 / F2 / F9
- `ui/main/my/MyInkFragment.kt` → `item_ink_my` → F4 InfoRow（前导 ICON + 尾部开关 / 值 / 箭头）
- `ui/main/rss/RssAdapter.kt` → `item_rss` → F8 CoverCell
- `ui/rss/article/ReadRecordDialog.kt` → `item_rss_read_record` → F4 InfoRow
- `ui/rss/article/RssArticlesAdapter.kt` → `item_rss_article` → F6 RssArticleRow
- `ui/rss/article/RssArticlesAdapter1.kt` → `item_rss_article_1` → F6 RssArticleRow
- `ui/rss/article/RssArticlesAdapter2.kt` → `item_rss_article_2` → F6 RssArticleRow
- `ui/rss/article/RssArticlesAdapter3.kt` → `item_rss_article_3` → F6 RssArticleRow
- `ui/rss/article/RssArticlesAdapter4.kt` → `item_rss_article_4` → F6 RssArticleRow
- `ui/rss/favorites/RssFavoritesAdapter.kt` → `item_rss_article` → F6 RssArticleRow
- `ui/rss/source/debug/RssSourceDebugAdapter.kt` → `item_log` → F1 PlainTextRow
- `ui/rss/source/edit/RssSourceEditAdapter.kt` → `item_source_edit` / `item_source_edit_check_box` → F10 / F2
- `ui/rss/source/manage/GroupManageDialog.kt` → `item_group_manage` → F9 GroupHeaderRow
- `ui/rss/source/manage/RssSourceAdapter.kt` → `item_rss_source` → F4 InfoRow
- `ui/rss/subscription/RuleSubAdapter.kt` → `item_rule_sub` → F4 InfoRow
- `ui/widget/PopupAction.kt` → `item_popup_action` → F4 InfoRow
- `ui/widget/keyboard/KeyboardAssistsConfig.kt` → `item_1line_text_and_del` → F1 PlainTextRow
- `ui/widget/keyboard/KeyboardToolPop.kt` → `item_fillet_text` → F3 ChipRow
- `ui/widget/code/CodeViewExtensions.kt` → `item_1line_text_and_del` → F1 PlainTextRow
- `ui/widget/text/AutoCompleteTextView.kt` → `item_1line_text_and_del` → F1 PlainTextRow

## 四、孤儿布局

- `item_bg_image.xml`：全仓 Binding 引用 0（`ItemBgImageBinding` 0 命中），无 Adapter / Dialog
   inflation；IT 树中删除，不立组件。
- 开工前已删的 6 件（见收敛账）同为零引用孤儿，删除随本批树收口，未在现场复活。
- 其余 52 件均有上表宿主绑定，旧 XML 本批保留：宿主适配器尚未改 ComposeView，提前删布局会
  打断 ViewBinding inflation（编译期 / 运行期双断）。旧布局的拆除排在视觉侧接线批次，遵循
  「新逻辑先接好再删旧，不留旧格式兼容层」。

## 五、越权形参自查

逐件扫描新组件目录（`components/list/*.kt`）：

- 形参仅：状态数据项（标题 / 副题 / 徽标 / 行数 / 选中态 / 变体枚举 / 画笔 `Painter?`）+
  回调 lambda（`onRow / onToggle / onAction / onSwitch / onSelect / onRetry / onTextChange`）。
- 禁止项扫描结果：`Context` 0、`ViewModel` 0、`SharedPreferences` 0、Room DAO 0、
  `Bitmap` 0；无 `R.string` / `R.drawable` 运行期解引用（图标画笔由宿主注入，组件不碰资源）。
- 颜色 / 圆角 / 间距：全部取自 `ComponentTokens`（12 色 + 圆角档）；目录内裸 `Color(0x…)`
  字面量 0 命中；未引 Material 主题 / material3 组件，未引 material-icons 依赖——旧 `ic_*`
  矢量图标由 `RowGlyph.kt` Canvas 路径自绘（仓库 Compose 块只收 foundation / ui / animation /
  runtime）。
- `Painter` 是 Compose 绘图类型，不是 Context / 位图句柄；离线快照可传 null 走占位底衬。

## 六、二阶影响（LazyColumn 改造 · 滚动性能与位置恢复）

- **滚动位置恢复**：本批组件为无状态 `@Composable`，不持有滚动态；当前宿主仍走既有
  `RecyclerView` + `DiffRecyclerAdapter`，布局管理器与 `layoutState` 保存 / 恢复链路未动，
  位置恢复口径不变。后续若迁 `LazyColumn`：必须给条目稳定 `key`（用书源 / 章节 / 文章主键），
  并提供稳定 `contentType`，否则列表重建时 item 复用错位、滚动回跳到旧锚点。
- **重组性能**：组件只在传入状态变化时重组；形参内不传 `Bitmap` / 不做图片解码，避免主线程
  解码抖动；徽标 / 次级行用 `List<String>` 不可变快照，宿主不要在 lambda 里回读可变对象。
- **复用与槽位**：一族一枚组件，枚举区分变体；新增成员只加形参 / 枚举档，不复制整行骨架，
  后续视觉侧接线时组件数不再随条目数膨胀。
- **封面 / 图标兜底**：画笔为 null 时画令牌色占位底衬，空数据 / 离线不抛异常、不留空白槽位。
- **风险边界**：基础适配器 `DiffRecyclerAdapter<ITEM, VB : ViewBinding>` 与 `ItemViewHolder(binding: ViewBinding)`
  是 VB 泛型契约；ComposeView 不是 `ViewBinding`，直插需要先扩基类契约——本批不动 base，
  该项记入视觉侧接线批次的前置改造。

## 七、纪律自证

- 未本地编译：无 gradlew / gradle / javac / kotlinc 调用；编译与单测以云端 CI 为准。
- 未做仓库改写：无 checkout / worktree / merge / reset / rm；未动 `refs/heads/main`；未 push。
- 批次边界：未改 dialog / screen / sheet / view 批次文件；未改 base 适配器、未改资源 values。
- 资源口径：新组件不写裸色值，色值单源 `ComponentPalette` / `ComponentTokens`；无新增白名单豁免。
- 快照口径：PartA / PartB 全部离线夹具文案，不起 ViewModel / 网络 / 路由；可选态族
  （F2）除代表态外补 `choiceRowChecked` 选中态帧。
