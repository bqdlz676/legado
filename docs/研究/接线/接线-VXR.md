# 接线-VXR：20 件 view_*.xml 宿主切换 / 孤儿删除复扫台账

## 〇、锚点与范围

- 开工锚定：任务基线 `9309f0e5a30d738040ed0851cf53fc50cff39cbe`；组装前复核 main 两次前移：`94b5e75cf`（DXR：清退漫画三件套 + 翻页键 4 个 dialog XML，宿主切 Compose 面板）→ `8c1892fe091f400d87cf273d74fb8859f79e0d1b`（ADPM：列表站点首批迁移 Compose 通道）。两批经 `git diff --name-only` 复核均未触碰本批任何 view_ 路径；本批复扫与树组装以最终父 `8c1892fe` 为准。
- 交付引用：`refs/heads/integ/VXR`；单父提交 `git commit-tree $T -p <main>`，只给一个父指针。
- 收口对象：`app/src/main/res/layout/` 下 20 件 `view_*`；`fragment_web_view_login.xml` 归 TR2（fragment）批次，不在本批复扫范围。
- 对照 VC 单（`docs/研究/接线/接线-VC.md`）view_ 域口径：重写 10、替换 9、冻结 1。
- 并行批次：DXR（42 dialog）、ACR（18 activity）、TR2（6 fragment）、ADPM（列表站点）。本批只收口 view 层；宿主 Activity / Dialog / Fragment 壳文件归各批次，本批不改动、不预留双格式兼容层。
- 本批未碰排版引擎：`view_book_page.xml` / `PageView.kt` 零改动。

## 一、分类口径（A / B / C）

- **A 已有 Compose 件**：VC 单造的 `ui/components/viewlayer/` 五件，或既有 Compose 组件（InkEmptyState / InkLoadingDots / InkSearchField / SettingRowShell / GroupHeader / ColorSwatchBlock / BadgeDot / ShellBadgeText / InkToast / InkToastHost / ToolActionButton / ToolGlyphButton）。处置：宿主切 Compose；旧 XML 待宿主切换落地后退役，退役顺序见第四节。
- **B 旧自绘 View**：`onDraw` / Canvas 自绘的旧控件（FastScroller、DetailSeekBar、LoadMoreView、SelectActionBar、TitleBar、BadgeView）。处置：逐件核对新 Compose 件的绘制行为等价性；缺口登记在迁移待办，不在本批降级裁剪。
- **C 孤儿**：四条件复扫全零（Kotlin/Java 无 `R.layout` / Binding 委托、其他 XML 无 include、Manifest 无引用、test/androidTest 无文本契约；另查 `getIdentifier` 动态取布局零命中）后删除。

## 二、逐条台账（20 件）

### 1. `view_book_page.xml` —— 冻结（引擎资产，不属 A/B/C）

- 类名：`io.legado.app.ui.book.read.page.PageView`；`PageView.kt:61` `ViewBookPageBinding.inflate(...)`。
- 处置：**冻结**。XML 不碰、`PageView.kt` 不碰；后续阅读壳 Compose 化只能在外加注入缝，书页测量 / 分页 / 渲染链路不动。
- 绘制核对：本件为引擎正文渲染载体，无 Compose 替代；新侧阅读壳（InkReaderShell 等）经既有表面槽位承接，不拆本件。
- 四扫：保留（引擎依赖，非孤儿）。

### 2. `view_action_button.xml` —— A（替换；宿主未切，保留 XML）

- 旧宿主：`utils/MenuExtensions.kt:82` `item.setActionView(R.layout.view_action_button)`。
- 新侧落点：`ToolActionButton` / `ToolGlyphButton`（`components/ToolScaffold.kt`，`ToolAction` 状态 + onClick）。
- 切法：旧工具栏菜单动作视图随工具栏退役批次改挂 `ToolActionButton`；本批不切。
- 绘制行为核对：旧件为 `ImageButton` + `?android:attr/actionButtonStyle`，无自绘透明度 / 圆角 / 描边；手势走平台动作按钮按压。新侧 `ToolAction` 携带 enabled / danger 状态，按压反馈走 `rememberInkGesture` 朱砂覆盖；等价缺口：旧 actionView 在工具栏内的图标尺寸 / 对齐，迁移时按新侧 `ToolGlyphButton` 槽位复核。
- 四扫：非孤儿。测试钉住：`SourceImmersiveBackgroundTest.kt` 钉 `MenuExtensions.kt` 源文本 `(impl.actionView as? SearchView)?.applyTint(tintColor)`，断言不得删。

### 3. `view_book_intro.xml`（含 `layout-land/view_book_intro.xml`）—— A（重写；宿主未切，保留 XML）

- 旧宿主：`book/info/BookInfoActivity.kt:224`、`video/VideoPlayerActivity.kt:107`，inflate 为 `ScrollTextView`。
- 新侧落点：`viewlayer/InkIntroParagraph`（`SelectionContainer` 可选中段落，纯文本 + modifier）。
- 切法：旧 BookInfo / VideoPlayer 活动壳退役时，简介槽改挂 `InkIntroParagraph(text = ...)`；折叠 / 展开状态由宿主映射下行。
- 绘制行为核对：旧竖屏 `minHeight 48dp`、paddingStart 8 / paddingBottom 8、14sp、`secondaryText`、`textIsSelectable`、clickable/focusable；横屏 paddingStart 16 / top 8 / end 8。新侧 `InkIntroParagraph`：`heightIn(min = 48dp)`、四边 8dp、14sp、次级墨色、`SelectionContainer` 可选中，与旧竖屏对齐；缺口：旧横屏 16dp 起始边距、旧 `maxLines` 折叠计数（`BookIntroCollapseTest` 钉 `tvIntro.maxLines =`），迁移时由宿主折叠态承接。
- 四扫：非孤儿。测试钉住：`BookIntroCollapseTest.kt:19/20/71` 钉 Activity 源文本 `introExpanded` / `tvIntro.maxLines`。

### 4. `view_detail_seek_bar.xml` —— A（重写；宿主未切，保留 XML）

- 旧宿主：`widget/DetailSeekBar.kt:29-30` `ViewDetailSeekBarBinding.inflate`；以自定义标签挂在 `dialog_highlight_underline.xml:16/23`、`dialog_read_bg_text.xml:126/135`、`dialog_read_book_style.xml:137/147/156/165`、`dialog_read_padding.xml:115/126/137/148`、`dialog_tip_config.xml:55/63/171/179/215/223/482` 等 DXR 批次域布局（`dialog_manga_color_filter.xml` / `dialog_manga_epaper.xml` 已由 DXR 批次退役，不再计入现役宿主）。
- 新侧落点：`viewlayer/InkSeekRow`（title / value / min / max / step / valueLabel + `onValueChange`）。
- 切法：上述 Dialog 壳退役批次改挂 `InkSeekRow`；本批不切。
- 绘制行为核对：旧件 = 标题 60dp + 减号 24dp + `ThemeSeekBar`（max 10）+ 加号 24dp + 数值 60dp；减 / 加号支持长按连发（`repeatOnLongPress`，`repeatIntervalMillis` 100ms）、`TooltipCompat` 标题提示、底部背景明暗对比取色、`dispatchSaveInstanceState` 自存状态。新侧 `InkSeekRow`：标题 + `−` / `+` 步进钮 + 轨道拖拽（`detectHorizontalDragGestures` 归一化 0f..1f）+ 数值标签，value 夹取在 [min, max]；缺口登记：长按连发、Tooltip 提示、状态恢复、底部背景对比色，迁移批次补齐；旧 `isBottomBackground` / `adjustButtonSize` / `adjustButtonIconSize` 自定义属性映射到新侧 modifier 或参数。
- 四扫：非孤儿。测试钉住：androidTest `ReadPaddingControlsTest`、`ReadAloudScaleUiTest`、`EpubHierarchyNavigationTest`、`PdfOutlineNavigationTest`、`MouseWheelScrollTest` 及单测 `ReadPaddingBehaviorSourceTest` / `ReadPaddingLayoutTest` / `ReadStyleLineSpacingTest` 等读旧布局 / 源文本契约。

### 5. `view_dynamic.xml` —— C（孤儿，本批删除）

- 旧类：`widget/dynamiclayout/DynamicFrameLayout.kt:44` `View.inflate(context, R.layout.view_dynamic, this)`；同包 `ViewSwitcher.kt` 接口。
- 四扫证据（main）：
  1. Kotlin/Java：`DynamicFrameLayout` 仅自引用（类声明、attrs 读取、内部接口回调）；无第二处实例化；`ViewDynamicBinding` 零引用。
  2. 其他 XML include：无（`view_dynamic.xml` 自身含两个 ViewStub，无第三处 `@layout/view_dynamic`）。
  3. Manifest：零命中；`getIdentifier` 无按布局名反射。
  4. test/androidTest：`view_dynamic` / `error_view_stub` / `progress_view_stub` 零文本契约；`data_scripts/scan-orphan-res.*.json` 为历史扫描快照，未被 `app/src/test` / `app/src/androidTest` 任何测试消费（已核）。
- 新侧落点：`viewlayer/InkDynamicSlot`（CONTENT / ERROR / LOADING 三态 + message + onRetry），VC 阶段件；新壳接入时由宿主把三态状态下行。
- 切法：删除 `view_dynamic.xml`、`DynamicFrameLayout.kt`、`ViewSwitcher.kt`，并清 `attrs.xml` 中 `DynamicFrameLayout` styleable 块（五个 attr 仅块内局部声明，无全局复用）。
- 绘制核对：旧件经 ViewStub 懒加载错误 / 加载两子布局；新侧 `InkDynamicSlot` 按 state 直接渲染，无懒加载槽位；错误态走 `InkEmptyState`，加载态走 `InkLoadingDots`。

### 6. `view_error.xml` —— C（随 #5 删除；替换件 InkEmptyState）

- 旧引用：仅 `view_dynamic.xml:11` `<ViewStub android:layout="@layout/view_error" />`；无独立 Binding 委托。
- 四扫：除 #5 内部 include 外全零；Manifest / 测试零命中。
- 新侧落点：既有 `InkEmptyState`（message / offline / actionLabel / onAction），由 `InkDynamicSlot` ERROR 态承接；生产侧 50+ 新屏已在用 `InkEmptyState`。
- 绘制行为核对：旧件 = 图标 + 16dp 上下间距文案 + 重试按钮（`accent` 底色、minWidth 96dp）；新侧 `InkEmptyState` 为组件族统一空态卡，图标 / 文案 / 动作按钮按组件 token 排布；迁移时错误文案与重试回调由宿主映射。
- 切法：随 #5 删 XML；无独立旧类留存。

### 7. `view_fastscroller.xml` —— A（重写；宿主未切，保留 XML）

- 旧宿主：`widget/recycler/scroller/FastScroller.kt:499` inflate；`FastScrollRecyclerView.kt:35` 持有；旧列表壳挂载于 `activity_arrange_book.xml:17`、`activity_highlight_rule.xml:23`、`activity_import_book.xml:70`、`activity_txt_toc_rule.xml:30`、`dialog_book_change_source.xml:30`、`dialog_chapter_change_source.xml:29`、`dialog_recycler_view.xml:53`、`dialog_source_picker.xml:26`、`fragment_bookmark.xml:7`、`fragment_chapter_list.xml:9`。
- 新侧落点：`viewlayer/InkFastScroller`（progress / visible / sectionLabel + onScrolled；轨道 / 手柄 / 气泡 Canvas 自绘）。
- 切法：列表 / 壳批次退役旧 `FastScrollRecyclerView` 时，改挂 `InkFastScroller`；本批不切。
- 绘制行为核对：旧件 = 字母气泡 TextView（gone → alpha 1f 淡入动画）+ 轨道 / 手柄 ImageView（translationX + alpha 动画显隐），拖拽走 `onTouchEvent`；气泡 / 轨道 / 手柄背景取自 `fastscroll_bubble` / `fastscroll_track` / `fastscroll_handle` drawable。新侧 `InkFastScroller`：Canvas `drawRoundRect` 画 4dp 轨道（`goldStroke`）+ 18% 高手柄（`brandCopper`），气泡为圆角墨底衬线文案；拖拽上行归一化 0f..1f 位置。缺口登记：旧气泡 / 轨道的显隐动画时长与回弹、旧 `sectionLabel` 索引文字来源（宿主分组名），迁移批次复核。
- 四扫：非孤儿。测试钉住：`HomeFastScrollerContractTest.kt` 钉 `fragment_explore.xml` / `ExploreFragment.kt` 契约（TR2 域）；`FastScroller` 旧类本身无独立单测钉死。

### 8. `view_icon.xml` —— A（替换；近孤儿，保留归偏好批次）

- 旧宿主：`lib/prefs/IconListPreference.kt:33` `widgetLayoutResource = R.layout.view_icon`。
- 新侧落点：既有 `ColorSwatchBlock`（`config/settings/SettingControls.kt:323`）行内图标样片槽。
- 四扫：res/xml 零实例化 `IconListPreference`（已核 `pref_main` / `pref_config_read*` / `pref_config_aloud*` 均无该类标签）；类内自引用 `getIdentifier` 取 mipmap 图标；测试零命中。生产侧已无挂载，属近孤儿；本批不删，随偏好框架退役批次连同 `ColorPreference` / `EditTextPreference` 等死子类收口。
- 绘制行为核对：旧件为 48dp `ImageView` 样片；新侧 `ColorSwatchBlock` 为色块样片槽，形状 / 尺寸按设置行族规范；迁移时图标数据源由宿主下行。

### 9. `view_loading.xml` —— C（随 #5 删除；替换件 InkLoadingDots）

- 旧引用：仅 `view_dynamic.xml:18` `<ViewStub android:layout="@layout/view_loading" />`；无独立 Binding 委托。
- 四扫：除 #5 内部 include 外全零；Manifest / 测试零命中。
- 新侧落点：既有 `InkLoadingDots`（`InkButton.kt:48`，三点暖金错峰动画内联实现），由 `InkDynamicSlot` LOADING 态承接。
- 绘制行为核对：旧件 = 48dp `ContentLoadingProgressBar` + 16dp 上间距文案；新侧三点错峰圆点 + 文案；加载态视觉节奏差异由组件 token 统一，迁移时文案由宿主映射。
- 切法：随 #5 删 XML；无独立旧类留存。

### 10. `view_load_more.xml` —— A（重写；宿主未切，保留 XML）

- 旧宿主：`widget/recycler/LoadMoreView.kt:18` `ViewLoadMoreBinding.inflate`；`book/manga/ReadMangaActivity.kt:135` `LoadMoreView(this)` / `:191` `ViewLoadMoreBinding.bind`；`rss/article/RssArticlesFragment.kt:67` / `:134` 绑定。
- 新侧落点：`viewlayer/InkLoadMoreFooter`（`LoadMoreState.LOADING / TEXT / GONE` + text）。
- 切法：manga 阅读壳 / RSS 文章壳退役批次改挂 `InkLoadMoreFooter`；本批不切。
- 绘制行为核对：旧件 = `RotateLoading` 36dp（`loading_width` 2dp）+ 一行 10dp 内边距 14sp 文案；三态 `startLoad / noMore / error`，错误态点击弹详情对话框（`error_load_msg` / 中性按钮重试），文案可设加载色 / 文字色。新侧 `InkLoadMoreFooter`：LOADING 画 36dp 金底圆点，TEXT 画一行提示，GONE 不占位。缺口登记：旧错误态详情对话框与重试回调、旧 `RotateLoading` 弧宽 / 阴影色，迁移批次补齐；`RotateLoading` 类本身被 8 处其他 XML 复用（见第四节），保留不删。
- 四扫：非孤儿（两壳现役挂载）。

### 11. `view_navigation_badge.xml` —— A（替换；测试钉住，保留）

- 旧宿主：`lib/theme/view/ThemeBottomNavigationVIew.kt:92` `ViewNavigationBadgeBinding.inflate`；类内 `addBadgeView(index)` 挂 `BadgeView`。
- 新侧落点：既有 `BadgeDot` + `ShellBadgeText`（0 不显示 / 99+ 归并）。
- 四扫：生产侧零外部实例化（旧底栏已由 MainShell 拆除）；测试钉住 `SourceImmersiveBackgroundTest.kt:52` 断言 `ThemeBottomNavigationVIew.kt` 含 `setBackgroundResource(R.drawable.bg_ink_bottom)`。TR2 分支尚未交付（仓库内无 `integ/TR2` 引用），本批不删断言、不拆旧类，避免与 TR2 冲突；退役随测试契约改写批次。
- 绘制行为核对：旧件 = `BadgeView` 角标（radius 8dp、`up_flat_angle` 斜角、18dp 高、marginLeft 12dp / marginTop 2dp）；新侧 `BadgeDot` / `ShellBadgeText` 为底栏徽标组件，0 隐藏、99+ 归并；角标几何细节迁移时按组件 token 复核。
- 备注：`BadgeView.kt` 另被 `dialog_text_view.xml:91`、`item_search.xml:51` 复用，类整体保留。

### 12. `view_preference.xml` —— A（替换；偏好框架批次域，保留 XML）

- 旧宿主：`lib/prefs/Preference.kt:30`、`EditTextPreference.kt:23`、`IconListPreference.kt:32`、`NameListPreference.kt:19`、`SwitchPreference.kt:19` 均 `layoutResource = R.layout.view_preference`。
- 新侧落点：既有 `SettingRowShell` + `RowTitleBlock`（`SettingControls.kt:262/292`）。
- 切法：偏好框架退役批次（`pref_main` / `pref_config_read*` / `pref_config_aloud*` 链）改挂设置行族；本批不切。
- 绘制行为核对：旧件 = 18dp 左右 / 12dp 上下间距、minHeight 64dp、24dp 图标 + 16sp 标题 + 13sp 摘要 + 右侧 widget 槽，背景 `bg_prefs_color`，clickable/focusable。新侧 `SettingRowShell` 承接行槽与按压，`RowTitleBlock` 承接标题 / 摘要；图标 / widget 槽由宿主状态下行。
- 四扫：非孤儿。偏好链现役：`MoreConfigDialog.kt:86`、`ReadAloudConfigDialog.kt:68`、`MyFragment.kt:115` `addPreferencesFromResource`。

### 13. `view_preference_category.xml` —— A（替换；偏好批次域，保留 XML）

- 旧宿主：`lib/prefs/PreferenceCategory.kt:22`；`res/xml/pref_main.xml:114` `app:layout="@layout/view_preference_category"`。
- 新侧落点：既有 `GroupHeader`（`SettingControls.kt:244`）。
- 切法：随偏好框架批次退役。
- 绘制行为核对：旧件 = 上 8dp 分隔 + 标题（16dp 上 / 8dp 下、16dp 左、`accent` 字色、`bg_prefs_color` 底）+ 下 8dp 分隔（gone）。新侧 `GroupHeader` 为分组头组件；间距 / 字色按组件 token 对齐。
- 四扫：非孤儿（`pref_main.xml` 现役引用）。

### 14. `view_preference_seekbar.xml` —— A（重写；偏好批次域，保留 XML）

- 旧宿主：`lib/prefs/SeekBarPreference.kt:33` `layoutResource = R.layout.view_preference_seekbar`。
- 新侧落点：`viewlayer/InkSeekRow`（与 #4 同族复用）。
- 切法：随偏好框架批次退役；滑杆行改挂 `InkSeekRow`。
- 绘制行为核对：旧件 = 左侧标题 16sp + 摘要 14sp，右侧减号 24dp + `ThemeSeekBar`（max 100，weight 1）+ 加号 24dp + 30dp 右对齐数值；minHeight 60dp、16dp 左右 / 10dp 上下。新侧 `InkSeekRow` 同族：标题 + 步进钮 + 轨道拖拽 + 数值标签；缺口同 #4（长按连发 / 状态恢复 / 对比色），迁移批次补齐。
- 四扫：非孤儿。

### 15. `view_search.xml` —— A（替换；各壳批次域，保留 XML）

- 旧宿主：include 于 `activity_arrange_book.xml:13`、`activity_import_book.xml:14`、`activity_rss_source_debug.xml:15`、`activity_txt_toc_rule.xml:21`、`dialog_source_picker.xml:15`、`dialog_toc_regex.xml:24`、`fragment_explore.xml:14`（main 实测 7 处；VC 单记 7 处，`activity_search_content` 已无 include）。代码侧 `initSearchView` 宿主：`ChangeBookSourceDialog.kt:168`、`ChangeChapterSourceDialog.kt:260`、`BaseImportBookActivity.kt:152`、`SearchContentActivity.kt:108`、`TxtTocRuleActivity.kt:124`。
- 新侧落点：既有 `InkSearchField`（`SettingControls.kt:120`，query + onQueryChange + hint）。
- 切法：各 Activity / Dialog / Fragment 壳退役批次改挂 `InkSearchField`；本批不切。
- 绘制行为核对：旧件为自定义 `SearchView`，高 30dp、上下 10dp 间距，`bg_searchview` 底，`searchIcon` / `queryBackground` / `submitBackground` 置空，`searchHintIcon` 图标、`iconifiedByDefault=false`、IME actionSearch。新侧 `InkSearchField` 承接 query 文案 / 回调 / hint；搜索图标 / 光标 / IME 行为由组件统一，迁移时焦点与提交回调映射。
- 四扫：非孤儿（7 处 include + 5 处代码宿主）。

### 16. `view_select_action_bar.xml` —— A（重写；活动批次域 + 测试钉住，保留 XML）

- 旧宿主：`widget/SelectActionBar.kt:49` `ViewSelectActionBarBinding` 委托；标签挂在 `activity_arrange_book.xml:25`、`activity_highlight_rule.xml:45`、`activity_import_book.xml:89`、`activity_txt_toc_rule.xml:38`。
- 新侧落点：`viewlayer/InkSelectActionBar`（allChecked / primaryLabel / revertVisible / moreVisible + 全选 / 反选 / 主动作 / 更多回调）。
- 切法：上述活动壳退役批次改挂 `InkSelectActionBar`；本批不切。
- 绘制行为核对：旧件 = 全选 `ThemeCheckBox`（weight 1）+ 反选 / 主动作 `AccentStrokeTextView`（minWidth 72dp、描边按钮、`isBottomBackground=true`）+ 更多三点 `ImageView`；elevation 2dp，透明导航栏时背景透明，否则取 `bottomBackground`，文字色随明暗对比；更多项弹 `PopupAction` 动作格。新侧 `InkSelectActionBar`：全选勾选框 18dp + ✓、反选 / 主动作 / 更多按可见性排布，按压走 `rememberInkGesture`；缺口登记：旧底部背景对比 hook（透明栏 / 底色）、导航栏 padding、更多菜单弹层，迁移批次复核。
- 四扫：非孤儿。测试钉住：`SourceImmersiveBackgroundTest.kt` 钉 `if (context.transparentNavBar) context.backgroundColor else context.bottomBackground`；`SelectActionBarPopupActionMigrationTest.kt:32` 钉旧类源文本序列。

### 17. `view_tab_layout.xml` —— A（重写；目录壳批次域，保留 XML）

- 旧宿主：`activity_chapter_list.xml:14` `app:contentLayout="@layout/view_tab_layout"`。
- 新侧落点：`viewlayer/InkTabRow`（tabs / selectedIndex + onSelect）。
- 切法：目录壳退役批次改挂 `InkTabRow`；本批不切。
- 绘制行为核对：旧件为 Material `TabLayout`，透明背景 / 透明 tab 背景 / 透明 ripple，`actionBarStyle` 主题；新侧 `InkTabRow` 等宽横排，选中档暖金下划线 18dp×2dp，未选次级墨色；点击回调上行下标。缺口：旧 tab 多选滚动 / 标签长度溢出处理，目录壳迁移时复核。
- 四扫：非孤儿。

### 18. `view_title_bar.xml` —— A（重写；活动批次域 + 测试钉住，保留 XML）

- 旧宿主：`widget/TitleBar.kt:103` 亮档 `inflate(context, R.layout.view_title_bar, this)`；标签挂在 `activity_all_bookmark.xml:7`、`activity_arrange_book.xml:8`、`activity_audio_play.xml:24`、`activity_book_info.xml:24`、`activity_book_info_edit.xml:8`、`activity_cache_book.xml:8`、`activity_chapter_list.xml:9`、`activity_code_edit.xml:9`、`activity_highlight_rule.xml:10`、`activity_import_book.xml:8`、`activity_qrcode_capture.xml:8`、`activity_rss_source_debug.xml:10`、`activity_rss_source_edit.xml:9`、`activity_txt_toc_rule.xml:8`、`activity_video_player.xml:9`、`activity_web_view.xml:14` 及 `layout-land` 两件。
- 新侧落点：`viewlayer/InkTitleBar`（title / onBack / actions，`dark=false`）。
- 切法：活动壳退役批次改挂 `InkTitleBar`；本批不切。
- 绘制行为核对：旧件为 `Toolbar`，`ToolbarTitle` 标题外观、`AppTheme.PopupOverlay` 弹层主题；透明前景 hook（`usesTransparentForeground`、E-Ink 模式、`background?.alpha == 0`）、导航图标 / 溢出图标 `colorFilter` 着色、菜单 `toolbar.menu.forEach` 分发、内嵌 `SearchView` / `TabLayout` 取色。新侧 `InkTitleBar`：56dp 高，返回 48dp 槽 + 衬线标题 + 右侧 `ToolAction` 动作列；缺口登记：旧沉浸式透明 hook、菜单分发、内嵌搜索 / 页签取色，迁移批次在壳层复核。
- 四扫：非孤儿。测试钉住：`TitleBarAccessibilityTest.kt:17/18`、`SourceImmersiveBackgroundTest.kt` 多条标题栏源文本断言（`automaticForeground`、`!AppConfig.isEInkMode && background?.alpha == 0`、`getToolbarTextColor`、`navigationIcon?.colorFilter`、`setTabTextColors` 等）。

### 19. `view_title_bar_dark.xml` —— A（重写；活动批次域 + 测试钉住，保留 XML）

- 旧宿主：`widget/TitleBar.kt:102` 暗档 `inflate(context, R.layout.view_title_bar_dark, this)`。
- 新侧落点：`viewlayer/InkTitleBar` 同组件 `dark=true` 变体（底色压深、正文反白）。
- 切法：随 #18 活动壳批次退役。
- 绘制行为核对：旧件 `Toolbar` 主题 `AppTheme.AppBarOverlay.Dark`、弹层 `AppTheme.PopupOverlay`；其余透明 hook / 图标着色同 #18。新侧 `dark=true` 分支取墨底纸字；明暗两档由宿主状态切换。
- 四扫：非孤儿；测试钉住同 #18。

### 20. `view_toast.xml` —— A（替换；Toast 工具批次域，保留 XML）

- 旧宿主：`utils/ToastUtils.kt:32` `ViewToastBinding.inflate(layoutInflater)`；`toastOnUi` / `longToastOnUi` / `longToastOnUiLegacy` 全仓 100+ 调用点（ContextExtensions / 各 Activity / ViewModel / Service / Fragment 扩展）。
- 新侧落点：既有 `InkToast` / `InkToastHost`（`InkToast.kt:77/95`，`ToastMessage` 状态 + onAction / onDismiss）。
- 切法：系统 Toast 宿主切换归 Toast 工具批次；本批不切 `ToastUtils`。
- 绘制行为核对：旧件 = `CardView` 圆角 10dp、elevation 2dp、`cardUseCompatPadding=true`，底色 `bottomBackground`，文案取主文本色（随明暗），全局单例 `toast` 互斥取消；`longToastOnUiLegacy` 走平台 `Toast.makeText` 长文案兜底。新侧 `InkToast`：圆角 14dp、1dp divider 描边、左 4dp 色条（成功暖金 / 失败朱砂 / 提示石青）、进场淡入；`InkToastHost` 渲染消息队列，宿主定时收起。缺口登记：旧全局单例互斥取消机制、Legacy 长文案兜底、系统 Toast 生命周期，迁移批次由宿主消息队列 + onDismiss 承接。
- 四扫：非孤儿（100+ 调用点）；无测试钉住。

## 三、本批实际落树清单

### 3.1 删除（C 孤儿链，四扫全零）

| 路径 | 处置 |
| --- | --- |
| `app/src/main/res/layout/view_dynamic.xml` | `update-index --force-remove` |
| `app/src/main/res/layout/view_error.xml` | `update-index --force-remove` |
| `app/src/main/res/layout/view_loading.xml` | `update-index --force-remove` |
| `app/src/main/java/io/legado/app/ui/widget/dynamiclayout/DynamicFrameLayout.kt` | `update-index --force-remove` |
| `app/src/main/java/io/legado/app/ui/widget/dynamiclayout/ViewSwitcher.kt` | `update-index --force-remove` |
| `app/src/main/res/values/attrs.xml` | 移除 `DynamicFrameLayout` styleable 块（5 个局部 attr），其余原样 |

### 3.2 保留（17 件，含冻结 1）

- 冻结：#1 `view_book_page.xml`。
- A 保留待切：#2、#3、#4、#7、#8、#10、#11、#12、#13、#14、#15、#16、#17、#18、#19、#20。
- 保留原因归类：现役壳挂载归并行批次域（DXR / ACR / TR2 / ADPM / 偏好框架 / Toast 工具）；或被单测 / androidTest 按源文本 / XML 钉住（断言不得删、不得 `@Ignore`）。

## 四、二阶 / 三阶影响推演

1. **include 链拆除顺序**：`view_error` / `view_loading` 仅经 `view_dynamic` 间接存活；本批三链同删，无悬空 include。其余间接存活件（`view_search` 经 7 处旧壳、`view_tab_layout` 经 `activity_chapter_list`）拆直接宿主前必须先断 include 链，否则 Binding 符号悬空。
2. **遗留未用字符串**：`dynamic_click_retry`、`dynamic_loading` 在删链后失去唯一引用；10 套翻译串本批不跨语言删改（避免漏译 / 失配），归资源清扫批次统一收口。
3. **偏好框架退役连锁**：`view_preference` / `_category` / `_seekbar` / `view_icon` 绑定的 `lib/prefs` 类只经 `MyFragment` → `pref_main.xml` 链及阅读 / 朗读配置 Dialog 到达；B3 设置屏已用 Compose 行族承接。拆旧 Preference 框架时先改测试契约为新屏行为断言，再删 XML 与死子类，避免红测。
4. **自绘控件复用点**：`RotateLoading` 被 8 处其他 XML 复用（`activity_rss_source_debug.xml:28`、`dialog_chapter_change_source.xml:163`、`dialog_content_edit.xml:152`、`dialog_login.xml:50`、`dialog_recycler_view.xml:60`、`dialog_source_picker.xml:33`、`item_find_book.xml:32`、`view_load_more.xml:8`）；`BadgeView` 被 `dialog_text_view.xml:91`、`item_search.xml:51` 复用。本批只删动态链，这两个自绘类保留。
5. **测试钉住阻塞**：`view_navigation_badge` + `ThemeBottomNavigationVIew` 被 `SourceImmersiveBackgroundTest.kt:52` 钉源文本；`TitleBar` / `SelectActionBar` 被多条沉浸式 / 迁移测试钉死。退役批次先把契约测试改写为新屏 / 新组件断言，再拆旧件；本批不改测试期望、不放宽断言、不加 `@Ignore`。
6. **新组件挂载缺口**：`InkDynamicSlot` / `InkSeekRow` / `InkLoadMoreFooter` / `InkTabRow` / `InkIntroParagraph` / `InkSelectActionBar` / `InkFastScroller` / `InkTitleBar` 为 VC 阶段件，生产侧新屏尚未批量挂载；壳迁移批次按各件形参契约（状态值 + 回调 lambda）下行，组件不持有 Context / ViewModel / SP / Room 实例。
7. **阅读引擎边界**：`view_book_page` / `PageView` 冻结；本批删除与新增组件无一引用书页渲染链。
8. **无兼容层残留**：旧 XML 保留仅因宿主尚未切换；本批未在新组件内保留旧 XML 回退分支，退役顺序已在台账逐件点名。

## 五、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅按口径清临时索引 `idx-VXR`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未碰 dialog / activity / fragment / item 既有批次文件；未改测试期望、未放宽断言、未删测试、未加 `@Ignore`；`view_book_page` 与阅读引擎源码零改动。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-VXR` → `rm -f` 索引 → `git read-tree <main>` → 删除件 `git update-index --force-remove` → 改动件 / 新增件 `git update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree` → `git commit-tree $T -p <main> -m "..."`（单父）→ `git update-ref refs/heads/integ/VXR $C`。
- 复扫命令：`git grep -n "R.layout.<name>" main -- app/src/main/java app/src/test app/src/androidTest`；`git grep -n "<Binding>" main -- ...`；`git grep -n "@layout/<name>" main -- app/src/main/res`；Manifest 与 `getIdentifier` 动态取布局复扫零命中。
