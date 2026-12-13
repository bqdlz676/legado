# 接线 VXS：VXR 保留 view_*.xml 宿主切 Compose 等价件复核与清退台账

## 〇、锚点与范围

- 开工锚定：任务基线派单记 `30a089e15cfc9a2893836fdef5e55e60c5dbb3be`；组装时 `git rev-parse main` 实测 =
  `fc0321724fd10959029f3518323d40f9c5e2b0dc`（main 其后并入 DXB-A：toc_regex_edit / source_picker 两弹窗切
  ComposeView 并删 XML；ADPM2：ReplaceAdapter 迁 ComposeRowAdapter。本批复扫与树组装以最终父 `fc0321724` 为准）。
- 上游台账：`docs/研究/接线/接线-VXR.md`（20 件 view_* 处置）。VXR 已删动态槽孤儿链
  （`view_dynamic` / `view_error` / `view_loading` + `DynamicFrameLayout` / `ViewSwitcher` + styleable）；
  `view_navigation_badge.xml` 已由 TR2 单删除，本批不再接、不再扫。
- 收口对象：当前 main 树现存 17 件 `view_*`：`view_book_page` 冻结；余 15 件为本单复核对象。
- 组件基线：`ui/components/viewlayer/` 五件 + `SettingControls.kt` / `GroupHeaderRow.kt` / `InkToast.kt` /
  `ToolScaffold.kt` 既有 Compose 等价件（逐件落点见下表）。
- 交付引用：`refs/heads/integ/VXS`；单父提交 `git commit-tree $T -p <main>`，只给一个父指针。
- 冻结面：`view_book_page.xml` 与 `ui/book/read/page/PageView.kt` 一个字节不动；排版引擎 / 分页 / 渲染链路零改动。

## 一、判定口径（对齐 VXR / ACR / ACP / DXB-A）

一件布局判「可安全删除」需同时满足：① 全仓 Kotlin/Java 无 `R.layout.<name>`、无 `<Name>Binding` 委托、
无 `inflate` 装配；② 其他 XML 无 `@layout/<name>` include / `contentLayout` / 自定义标签挂载；③
`AndroidManifest.xml` 无布局级引用；④ `app/src/test`、`app/src/androidTest` 无源码文本契约读取 / 反射加载。
**只要被测试按 XML 文本或旧类源文本钉住，即入「测试钉住」，不许判死，不删断言、不 `@Ignore`、不放宽强度。**

- **B 待接**：Compose 等价件已存在，宿主仍是旧 ViewBinding / 旧控件链；四扫未全过（现役壳挂载或测试钉住），
  XML 保留，先接好 Compose 壳再删旧，不留「旧 XML + 新组件」双轨。
- **C 近孤儿**：生产侧零挂载，类 / XML 仅自引用或被偏好框架死子类持有；随对应框架退役批次四扫终验后清退。
- **冻结**：排版引擎资产，不重写、不拆。

复扫命令（锁 main 树）：

```
git grep -n "R.layout.view_<name>" <main> -- app/src/main/java
git grep -n "<ViewName>Binding"   <main> -- app/src/main/java app/src/test app/src/androidTest
git grep -n "view_<name>"         <main> -- app/src/main/res/layout
git grep -n "view_"               <main> -- app/src/main/AndroidManifest.xml
git grep -n "getIdentifier"       <main> -- app/src/main/java
```

## 二、逐条台账（15 件 + 1 冻结）

> 引用点数口径：① Kotlin `R.layout` / Binding / inflate；② XML include / contentLayout / 自定义标签；
> ③ Manifest；④ 测试 / androidTest 文本契约。注释 / KDoc 提及旧布局名不计功能引用。

### 1. `view_action_button.xml` —— B 待接（ToolActionButton / ToolGlyphButton）

- 引用点：① `utils/MenuExtensions.kt:82` `item.setActionView(R.layout.view_action_button)`；
  `iconItemOnLongClick` 调用点 2 处文件：`ui/book/cache/CacheActivity.kt:126`、
  `ui/book/read/ReadBookActivity.kt:871/874`；`ViewActionButtonBinding` 零委托。② XML include 零。③ Manifest 零。④ 测试零。
- 对应件：`ToolActionButton` / `ToolGlyphButton`（`components/ToolScaffold.kt`，`ToolAction` 状态 + onClick）。
- 切法：旧工具栏菜单动作视图随工具栏退役批次改挂 `ToolActionButton`；`MenuExtensions.iconItemOnLongClick`
  退役。CacheActivity 旧壳、ReadBookActivity 阅读壳（阅读引擎内核不动）归 activity / read 批次。
- 绘制核对：旧件为 `ImageButton` + `?android:attr/actionButtonStyle`，无自绘透明度 / 圆角 / 描边，按压走平台动作按钮；
  新侧 `ToolAction` 携带 enabled / danger 状态，按压反馈走 `rememberInkGesture` 朱砂覆盖。等价缺口：旧 actionView
  在工具栏内的图标尺寸 / 对齐，迁移时按新侧 `ToolGlyphButton` 槽位复核。
- 四扫：非孤儿（2 现役调用点），XML 保留。无钉住测试。

### 2. `view_book_intro.xml`（含 `layout-land/view_book_intro.xml`）—— B 待接（InkIntroParagraph）

- 引用点：① inflate 2 处：`ui/book/info/BookInfoActivity.kt:224`、`ui/video/VideoPlayerActivity.kt:107`，
  均 `as ScrollTextView` 挂入 `binding.tvIntroContainer`；`ViewBookIntroBinding` 零委托。② include 零。③ Manifest 零。
  ④ 测试钉住：`BookIntroCollapseTest.kt:19/20/71-77`、`BookIntroIndentTest.kt` 读 `BookInfoActivity.kt` 源文本
  `introExpanded` / `tvIntro.maxLines` / `tvIntro.maxMeasuredHeight` 及 `ScrollTextView.kt` 源文本契约。
- 对应件：`InkIntroParagraph`（`viewlayer/ViewLayerControls.kt:280`，`text` + modifier，`SelectionContainer` 可选中段落）。
- 切法：BookInfoActivity 已有 `BookInfoInkScreen` 承接，富文本简介经 `introHost` 插槽挂入 Compose；
  VideoPlayerActivity 壳退役时简介槽改挂 `InkIntroParagraph(text = ...)`。折叠 / 展开状态由宿主映射下行。
- 绘制核对：旧竖屏 `minHeight 48dp`、paddingStart 8 / paddingBottom 8、14sp、`secondaryText`、`textIsSelectable`、
  clickable / focusable；横屏 paddingStart 16 / top 8 / end 8。新侧 `heightIn(min = 48dp)`、四边 8dp、14sp、
  次级墨色、`SelectionContainer` 可选中，与旧竖屏对齐。等价缺口：旧横屏 16dp 起始边距、旧 `maxLines` 折叠计数
  （`BookIntroCollapseTest` 钉 `tvIntro.maxLines =`），迁移时由宿主折叠态承接；HTML / 图片富文本（GlideImageGetter /
  Spannable）不进 `InkIntroParagraph` 纯文本槽，仍走旧容器插槽。
- 四扫：未过（钉住），XML 保留；断言待新屏契约落地后改指 `BookInfoInkScreen` / `InkIntroParagraph`，强度不降。

### 3. `view_detail_seek_bar.xml` —— B 待接（InkSeekRow）

- 引用点：① `widget/DetailSeekBar.kt:29-30` `ViewDetailSeekBarBinding.inflate`；
  `ViewDetailSeekBarBinding` 仅本类委托。② XML 自定义标签 5 件：`dialog_highlight_underline.xml`、
  `dialog_read_bg_text.xml`、`dialog_read_book_style.xml`、`dialog_read_padding.xml`、`dialog_tip_config.xml`。
  ③ Manifest 零。④ 测试钉住 8 件：androidTest `ReadPaddingControlsTest.kt`（`findViewById<DetailSeekBar>` +
  `R.id.dsb_top/bottom`）；单测 `ReadPaddingBehaviorSourceTest.kt`、`ReadPaddingLayoutTest.kt`、
  `ReadStyleLineSpacingTest.kt`、`TipTextSizeTest.kt`、`TitleLineSpacingTest.kt`、`TitleNumberSpacingTest.kt`、
  `UnderlineConfigTest.kt`（按 XML 标签名 / 源文本契约断言）。
- 对应件：`InkSeekRow`（`viewlayer/ViewLayerControls.kt:56`，title / value / min / max / step / valueLabel +
  `onValueChange`）。
- 切法：上述 DXR 域 Dialog 壳退役批次改挂 `InkSeekRow`；旧 `DetailSeekBar` 类随壳退役。
- 绘制核对：旧件 = 标题 60dp + 减号 24dp + `ThemeSeekBar`（max 10）+ 加号 24dp + 数值 60dp；减 / 加号长按连发
  （`repeatOnLongPress`，`repeatIntervalMillis` 100ms）、`TooltipCompat` 标题提示、底部背景明暗对比取色、
  `dispatchSaveInstanceState` 自存状态。新侧 `InkSeekRow`：标题 + `−` / `+` 步进钮 + 轨道拖拽（归一化 0f..1f）
  + 数值标签，value 夹取在 [min, max]。等价缺口登记：长按连发、Tooltip 提示、状态恢复、底部背景对比色；
  旧 `isBottomBackground` / `adjustButtonSize` / `adjustButtonIconSize` 自定义属性映射到新侧 modifier 或参数。
- 四扫：未过（钉住），XML 保留。

### 4. `view_fastscroller.xml` —— B 待接（InkFastScroller）

- 引用点：① `widget/recycler/scroller/FastScroller.kt:499` `View.inflate(context, R.layout.view_fastscroller, this)`；
  `FastScrollRecyclerView.kt:35` 持有 `mFastScroller`。② XML 标签 8 件（经 `FastScrollRecyclerView` 挂载）：
  `activity_highlight_rule.xml:23`、`activity_import_book.xml:70`、`activity_txt_toc_rule.xml:30`、
  `dialog_book_change_source.xml:30`、`dialog_chapter_change_source.xml:29`、`dialog_recycler_view.xml:53`、
  `fragment_bookmark.xml:7`、`fragment_chapter_list.xml:9`。③ Manifest 零。④ 测试：`HomeFastScrollerContractTest.kt`
  为负向契约——新书架 Compose 源码不得残留 `FastScroller` / `rvBookshelf` 绑定；旧类无独立单测钉死。
- 对应件：`InkFastScroller`（`viewlayer/ViewLayerBars.kt`，progress / visible / sectionLabel + onScrolled；
  轨道 / 手柄 / 气泡 Canvas 自绘）。
- 切法：列表 / 壳批次退役旧 `FastScrollRecyclerView` 时改挂 `InkFastScroller`；拖拽上行归一化 0f..1f 位置。
- 绘制核对：旧件 = 字母气泡 TextView（gone → alpha 1f 淡入动画）+ 轨道 / 手柄 ImageView（translationX + alpha
  显隐动画），拖拽走 `onTouchEvent`；气泡 / 轨道 / 手柄背景取自 `fastscroll_bubble` / `fastscroll_track` /
  `fastscroll_handle` drawable。新侧 `InkFastScroller`：Canvas `drawRoundRect` 画 4dp 轨道（`goldStroke`）+
  18% 高手柄（`brandCopper`），气泡为圆角墨底衬线文案。等价缺口：旧气泡 / 轨道的显隐动画时长与回弹、
  旧 `sectionLabel` 索引文字来源（宿主分组名），迁移批次复核。
- 四扫：非孤儿（8 壳现役挂载），XML 保留。

### 5. `view_icon.xml` —— C 近孤儿（ColorSwatchBlock，随偏好批次收口）

- 引用点：① `lib/prefs/IconListPreference.kt:33` `widgetLayoutResource = R.layout.view_icon`；类内自引用
  `R.styleable.IconListPreference` / `getIdentifier` 取 mipmap 图标；res/xml 零实例化标签，Kotlin 零外部实例化。
  ② XML include 零。③ Manifest 零。④ 测试零文本契约。
- 对应件：`ColorSwatchBlock`（`config/settings/SettingControls.kt:323`）行内图标 / 色块样片槽。
- 切法：随偏好框架退役批次连同 `IconListPreference` 死子类、`attrs.xml` 中 `IconListPreference` styleable 块
  （含 `icons` 局部属性）一并收口；本批不删（VXR 台账已登记近孤儿，归偏好框架批次四扫终验）。
- 绘制核对：旧件为 48dp `ImageView` 样片；新侧 24dp 圆形色块样片，描边暖灰细线便于浅色辨识；迁移时图标数据源由宿主下行。
- 四扫：生产零挂载；测试零；待偏好批次终验后删除。

### 6. `view_load_more.xml` —— B 待接（InkLoadMoreFooter）

- 引用点：① `widget/recycler/LoadMoreView.kt:18` `ViewLoadMoreBinding.inflate`；宿主 2 处：
  `ui/book/manga/ReadMangaActivity.kt:135` `LoadMoreView(this)` / `:191` `ViewLoadMoreBinding.bind`；
  `ui/rss/article/RssArticlesFragment.kt:66/67` 构造 / `:134` `ViewLoadMoreBinding.bind`。② XML 标签零（Kotlin 构造挂载）。
  ③ Manifest 零。④ 测试零。
- 对应件：`InkLoadMoreFooter`（`viewlayer/ViewLayerControls.kt:190`，`LoadMoreState.LOADING / TEXT / GONE` + text）。
- 切法：manga 阅读壳 / RSS 文章壳退役批次改挂 `InkLoadMoreFooter`；adapter `addFooterView` 改 Compose 行
  （ADP 桥接 ComposeRowAdapter 通道），三态由宿主状态下行。
- 绘制核对：旧件 = `RotateLoading` 36dp（`loading_width` 2dp）+ 一行 10dp 内边距 14sp 文案；三态
  `startLoad / noMore / error`，错误态点击弹详情对话框（`error_load_msg` / 中性按钮重试），文案可设加载色 / 文字色。
  新侧 `InkLoadMoreFooter`：LOADING 画 36dp 金底圆点 + `···`，TEXT 画一行提示，GONE 不占位。等价缺口：旧错误态
  详情对话框与重试回调、旧 `RotateLoading` 弧宽 / 阴影色，迁移批次补齐；`RotateLoading` 类本身被 8 处其他 XML 复用，
  保留不删。
- 四扫：非孤儿（两壳现役挂载），XML 保留。

### 7. `view_preference.xml` —— B 待接（SettingRowShell + RowTitleBlock）

- 引用点：① 5 个偏好类 `layoutResource = R.layout.view_preference`：`lib/prefs/Preference.kt:30`、
  `EditTextPreference.kt:23`、`IconListPreference.kt:32`、`NameListPreference.kt:19`、`SwitchPreference.kt:19`。
  ② res/xml 标签 62 处：`Preference` 12、`SwitchPreference` 42、`NameListPreference` 8（`pref_config_read.xml`、
  `pref_config_aloud.xml`、`pref_config_aloud_controls.xml`）。③ Manifest 零。④ 测试零 XML 契约。
- 对应件：`SettingRowShell` + `RowTitleBlock`（`SettingControls.kt:262/292`）。
- 切法：偏好框架退役批次（`pref_config_read` / `pref_config_aloud` / `pref_config_aloud_controls` 链）改挂设置行族；
  图标 / widget 槽由宿主状态下行。现役到达链：`MoreConfigDialog.kt:86`、`ReadAloudConfigDialog.kt:68`
  `addPreferencesFromResource`。
- 绘制核对：旧件 = 18dp 左右 / 12dp 上下间距、minHeight 64dp、24dp 图标 + 16sp 标题 + 13sp 摘要 + 右侧 widget 槽，
  背景 `bg_prefs_color`，clickable / focusable。新侧 `SettingRowShell` 承接行槽与按压（minHeight 56dp、左右 20dp、
  上下 12dp），`RowTitleBlock` 承接 16sp 标题 / 13sp 摘要；图标 / widget 槽由宿主下行。
- 四扫：非孤儿（偏好链现役），XML 保留。

### 8. `view_preference_category.xml` —— B 待接（GroupHeaderRow）

- 引用点：① `lib/prefs/PreferenceCategory.kt:22` `layoutResource = R.layout.view_preference_category`。
  ② res/xml 标签 3 处（`PreferenceCategory`，`pref_config_aloud.xml:5`、`pref_config_aloud_controls.xml:4` 等）。
  ③ Manifest 零。④ 测试零。
- 对应件：`GroupHeaderRow`（`components/list/GroupHeaderRow.kt:58`；VXR 台账记 `GroupHeader`，现落点为 `GroupHeaderRow`）。
- 切法：随偏好框架批次退役。
- 绘制核对：旧件 = 上 8dp 分隔 + 标题（16dp 上 / 8dp 下、16dp 左、`accent` 字色、`bg_prefs_color` 底）+
  下 8dp 分隔（gone）。新侧 `GroupHeaderRow` 为分组头组件（title + 可选控制槽）；间距 / 字色按组件 token 对齐。
- 四扫：非孤儿（res/xml 现役引用），XML 保留。

### 9. `view_preference_seekbar.xml` —— B / 近孤儿（InkSeekRow，随偏好批次收口）

- 引用点：① `lib/prefs/SeekBarPreference.kt:33` `layoutResource = R.layout.view_preference_seekbar`。
  ② res/xml 零标签——`pref_config_aloud_controls.xml` 等使用的是 `androidx.preference.SeekBarPreference`，
  非本 lib 类。③ Manifest 零。④ 测试：androidTest `MouseWheelScrollTest.kt`、`ReadAloudScaleUiTest.kt`
  `findPreference<androidx.preference.SeekBarPreference>` 链（钉 androidx 偏好链，非本 lib 类）。
- 对应件：`InkSeekRow`（与 #3 同族复用）。
- 切法：随偏好框架退役；滑杆行改挂 `InkSeekRow`。
- 绘制核对：旧件 = 左侧标题 16sp + 摘要 14sp，右侧减号 24dp + `ThemeSeekBar`（max 100，weight 1）+ 加号 24dp +
  30dp 右对齐数值；minHeight 60dp、16dp 左右 / 10dp 上下。新侧 `InkSeekRow` 同族；缺口同 #3（长按连发 / 状态恢复 /
  对比色），迁移批次补齐。
- 四扫：lib 类未被 XML 标签；androidTest 钉 androidx 链，XML 保留待偏好退役批次终验。

### 10. `view_search.xml` —— B 待接（InkSearchField）

- 引用点：① 代码宿主 9 文件：`ChangeBookSourceDialog.kt:168/169`、`ChangeChapterSourceDialog.kt:260/261`、
  `BaseImportBookActivity.kt:33/152`、`SearchContentActivity.kt:108/109`、`TxtTocRuleActivity.kt:124/127`、
  `BookSourceDebugActivity.kt`（Compose 壳）、`TocActivity.kt`、`ImportBookSourceDialog.kt`、`ImportRssSourceDialog.kt`
  （后两者走菜单 actionView `SearchView` 链）。② XML include / contentLayout 4 件：`activity_import_book.xml:14`、
  `activity_rss_source_debug.xml:15`、`activity_txt_toc_rule.xml:21`、`dialog_toc_regex.xml:24`。
  ③ Manifest 零。④ 测试零 XML 契约。
- 对应件：`InkSearchField`（`SettingControls.kt:120`，query + onQueryChange + hint）。
- 切法：各 Activity / Dialog / Fragment 壳退役批次改挂 `InkSearchField`；焦点与提交回调映射。
- 绘制核对：旧件为自定义 `SearchView`，高 30dp、上下 10dp，`bg_searchview` 底，`searchIcon` / `queryBackground` /
  `submitBackground` 置空，`searchHintIcon` 图标、`iconifiedByDefault=false`、IME actionSearch。新侧 `InkSearchField`
  承接 query 文案 / 回调 / hint；搜索图标 / 光标 / IME 行为由组件统一，迁移时焦点与提交回调映射。
- 四扫：非孤儿（4 旧壳 include + 9 代码宿主），XML 保留。
- 并入口径：`dialog_source_picker.xml` 已由 DXB-A 批次删除，`view_search` 现役 include 由 VXR 台账记的 5 处降为 4 处；
  `dialog_toc_regex.xml` 仍在现役。

### 11. `view_select_action_bar.xml` —— B 待接（InkSelectActionBar）

- 引用点：① `widget/SelectActionBar.kt:49` `ViewSelectActionBarBinding.inflate` 委托。② XML 标签 3 件：
  `activity_highlight_rule.xml:45`、`activity_import_book.xml:89`、`activity_txt_toc_rule.xml:38`。③ Manifest 零。
  ④ 测试钉住 2 件：`SelectActionBarPopupActionMigrationTest.kt:32` 钉旧类源文本序列（`selMenu` / `MenuBuilder` /
  `SupportMenuInflater` / `showMoreMenu` / `setDangerValues` 等）；`SourceImmersiveBackgroundTest.kt` 钉
  `if (context.transparentNavBar) context.backgroundColor else context.bottomBackground` 对比 hook。
- 对应件：`InkSelectActionBar`（`viewlayer/ViewLayerBars.kt`，allChecked / primaryLabel / revertVisible /
  moreVisible + 全选 / 反选 / 主动作 / 更多回调）。
- 切法：上述活动壳退役批次改挂 `InkSelectActionBar`；全选 / 反选 / 主动作 / 更多回调上行。
- 绘制核对：旧件 = 全选 `ThemeCheckBox`（weight 1）+ 反选 / 主动作 `AccentStrokeTextView`（minWidth 72dp、描边按钮、
  `isBottomBackground=true`）+ 更多三点 `ImageView`；elevation 2dp，透明导航栏时背景透明，否则取 `bottomBackground`，
  文字色随明暗对比；更多项弹 `PopupAction` 动作格。新侧 `InkSelectActionBar`：全选勾选框 18dp + ✓、反选 / 主动作 /
  更多按可见性排布，按压走 `rememberInkGesture`。等价缺口：旧底部背景对比 hook（透明栏 / 底色）、导航栏 padding、
  更多菜单弹层，迁移批次复核。
- 四扫：未过（钉住），XML 保留。

### 12. `view_tab_layout.xml` —— B 待接（InkTabRow）

- 引用点：① `TocActivity.kt:49/80/85` 持有 `TabLayout`（`binding.titleBar.findViewById(R.id.tab_layout)` +
  `addOnTabSelectedListener`）。② XML：`activity_chapter_list.xml:14` `app:contentLayout="@layout/view_tab_layout"`。
  ③ Manifest 零。④ 测试零。
- 对应件：`InkTabRow`（`viewlayer/ViewLayerControls.kt:235`，tabs / selectedIndex + onSelect）。
- 切法：目录壳退役批次改挂 `InkTabRow`；页签清单与选中下标由宿主下行。
- 绘制核对：旧件为 Material `TabLayout`，透明背景 / 透明 tab 背景 / 透明 ripple，`actionBarStyle` 主题。新侧 `InkTabRow`
  等宽横排，选中档暖金下划线 18dp×2dp，未选次级墨色；点击回调上行下标。等价缺口：旧 tab 多选滚动 / 标签长度溢出处理，
  目录壳迁移时复核。
- 四扫：非孤儿（目录壳现役），XML 保留。

### 13. `view_title_bar.xml` —— B 待接（InkTitleBar 亮档）

- 引用点：① `widget/TitleBar.kt:103` 亮档 `inflate(context, R.layout.view_title_bar, this)`；
  `BaseActivity.kt:123/148/155/168/169`、`BaseFragment.kt:50/58` `findViewById` 取 `TitleBar`。
  ② XML 标签 15 件：`activity_audio_play.xml:24`、`activity_book_info.xml:24`、`activity_book_info_edit.xml:8`、
  `activity_cache_book.xml:8`、`activity_chapter_list.xml:9`、`activity_code_edit.xml:9`、`activity_highlight_rule.xml:10`、
  `activity_import_book.xml:8`、`activity_qrcode_capture.xml:8`、`activity_rss_source_debug.xml:10`、
  `activity_rss_source_edit.xml:9`、`activity_txt_toc_rule.xml:8`、`activity_video_player.xml:9`、
  `activity_web_view.xml:14`、`fragment_web_view_login.xml:7`。③ Manifest 仅类名入口，无布局级引用。
  ④ 测试钉住 6 件：`TitleBarAccessibilityTest.kt:17/18`、`SourceImmersiveBackgroundTest.kt` 多条标题栏源文本断言
  （`automaticForeground`、`!AppConfig.isEInkMode && background?.alpha == 0`、`getToolbarTextColor`、
  `navigationIcon?.colorFilter`、`setTabTextColors`、`toolbar.menu.forEach` 等）、`ManagePopupActionMigrationTest.kt:99`、
  androidTest `MangaReadingDirectionTest.kt:561/620/633`、`EpubHierarchyNavigationTest.kt:312/318`、
  `PdfOutlineNavigationTest.kt:105/116`。
- 对应件：`InkTitleBar`（`viewlayer/ViewLayerBars.kt:48`，title / onBack / actions，`dark=false`）。
- 切法：活动壳退役批次改挂 `InkTitleBar`；菜单动作列经 `ToolAction` 下行。
- 绘制核对：旧件为 `Toolbar`，`ToolbarTitle` 标题外观、`AppTheme.PopupOverlay` 弹层主题；透明前景 hook
  （`usesTransparentForeground`、E-Ink 模式、`background?.alpha == 0`）、导航图标 / 溢出图标 `colorFilter` 着色、
  菜单 `toolbar.menu.forEach` 分发、内嵌 `SearchView` / `TabLayout` 取色。新侧 `InkTitleBar`：56dp 高，返回 48dp 槽 +
  衬线标题 + 右侧 `ToolAction` 动作列。等价缺口：旧沉浸式透明 hook、菜单分发、内嵌搜索 / 页签取色，迁移批次在壳层复核。
- 四扫：未过（钉住），XML 保留。

### 14. `view_title_bar_dark.xml` —— B 待接（InkTitleBar 暗档）

- 引用点：① `widget/TitleBar.kt:102` 暗档 `inflate(context, R.layout.view_title_bar_dark, this)`；
  宿主链同 #13（`BaseActivity` / `BaseFragment` + 15 件 XML 标签）。② 同 #13。③ Manifest 零布局级引用。
  ④ 测试钉住同 #13。
- 对应件：`InkTitleBar` 同组件 `dark=true` 变体（底色压深、正文反白）。
- 切法：随 #13 活动壳批次退役；明暗两档由宿主状态切换。
- 绘制核对：旧件 `Toolbar` 主题 `AppTheme.AppBarOverlay.Dark`、弹层 `AppTheme.PopupOverlay`；其余透明 hook / 图标着色
  同 #13。新侧 `dark=true` 分支取墨底纸字。
- 四扫：未过（钉住），XML 保留。

### 15. `view_toast.xml` —— B 待接（InkToast / InkToastHost，Toast 工具批次）

- 引用点：① `utils/ToastUtils.kt:32` `ViewToastBinding.inflate(layoutInflater)`；`toastOnUi` /
  `longToastOnUi` / `longToastOnUiLegacy` 全仓 100+ 调用点（ContextExtensions / 各 Activity / ViewModel / Service /
  Fragment 扩展）。② XML include 零。③ Manifest 零。④ 测试零钉住。
- 对应件：`InkToast` / `InkToastHost`（`components/InkToast.kt:77/95`，`ToastMessage` 状态 + onAction / onDismiss）。
- 切法：系统 Toast 宿主切换归 Toast 工具批次；全局 Compose 消息队列宿主挂载后，`ToastUtils` 推送改 `InkToastHost`
  队列 + onDismiss 定时收起。本批不切 `ToastUtils`。
- 绘制核对：旧件 = `CardView` 圆角 10dp、elevation 2dp、`cardUseCompatPadding=true`，底色 `bottomBackground`，文案取
  主文本色（随明暗），全局单例 `toast` 互斥取消；`longToastOnUiLegacy` 走平台 `Toast.makeText` 长文案兜底。新侧
  `InkToast`：圆角 14dp、1dp divider 描边、左 4dp 色条（成功暖金 / 失败朱砂 / 提示石青）、进场淡入；`InkToastHost`
  渲染消息队列，宿主定时收起。等价缺口：旧全局单例互斥取消机制、Legacy 长文案兜底、系统 Toast 生命周期，迁移批次由
  宿主消息队列 + onDismiss 承接。
- 四扫：非孤儿（100+ 调用点），XML 保留。

### 冻结. `view_book_page.xml` —— 排版引擎资产（不属 A/B/C）

- 类名：`ui/book/read/page/PageView`；`PageView.kt` `ViewBookPageBinding.inflate(...)`。
- 处置：**冻结**。XML 不碰、`PageView.kt` 不碰；后续阅读壳 Compose 化只能在外加注入缝，书页测量 / 分页 / 渲染链路不动。
- 绘制核对：本件为引擎正文渲染载体，无 Compose 替代；新侧阅读壳（`InkReaderShell` 等）经既有表面槽位承接，不拆本件。
- 四扫：保留（引擎依赖，非孤儿）。

## 三、本批实际落树清单

### 3.1 树变更

- 本批无 Kotlin / XML / Manifest / 菜单 / 测试源码改动；15 件现役 view XML 全部保留（见第二节逐条四扫）。
- 新增本回执 1 件：`docs/研究/接线/接线-VXS.md`。
- 未删除任何旧 XML：逐件四扫均未同时满足四条全零（现役壳挂载或测试钉住）；按「先接好再删旧」纪律，避免删 XML 后
  ViewBinding 符号悬空 / 编译红。

### 3.2 待后续批次收口（阻塞项登记）

- 偏好框架批次：`view_preference` / `view_preference_category` / `view_preference_seekbar` / `view_icon` 连同
  `lib/prefs` 死子类（`IconListPreference`、未被标签的 `SeekBarPreference` 等）四扫终验后清退；先改测试契约为新屏
  行为断言，再删 XML 与死子类。
- 活动 / 弹窗 / 列表壳批次：`view_title_bar` / `view_title_bar_dark` / `view_select_action_bar` /
  `view_fastscroller` / `view_detail_seek_bar` / `view_search` / `view_tab_layout` / `view_load_more` /
  `view_book_intro` / `view_action_button` 随对应 Compose 壳落地后切等价件并删 XML。
- Toast 工具批次：`view_toast` 待全局 Compose 消息队列宿主挂载后收口。
- 测试退役批次：钉住旧类源文本的断言（TitleBar / SelectActionBar / MenuExtensions / DetailSeekBar /
  BookInfoActivity 简介 / androidx SeekBarPreference 链）在新屏契约落地后改指新组件，强度不降。

## 四、二阶 / 三阶影响推演

1. **include 链拆除顺序**：`view_search` 经 4 件旧壳 include；`view_tab_layout` 经 `activity_chapter_list.xml`
   `contentLayout`。拆直接宿主前必须先断 include 链，否则 Binding 符号悬空。
2. **偏好框架退役连锁**：`view_preference` / `_category` / `_seekbar` / `view_icon` 绑定的 `lib/prefs` 类只经
   `MoreConfigDialog` / `ReadAloudConfigDialog` / `ReadAloudControlsDialog` 偏好链到达；B3 设置屏已用 Compose 行族
   承接。拆旧 Preference 框架时先改测试契约为新屏行为断言，再删 XML 与死子类，避免红测。
3. **自绘控件复用点**：`RotateLoading` 被 8 处其他 XML 复用（`activity_rss_source_debug.xml`、
   `dialog_chapter_change_source.xml`、`dialog_content_edit.xml`、`dialog_login.xml`、`dialog_recycler_view.xml`、
   `dialog_source_picker.xml`〔DXB-A 已删〕、`item_find_book.xml`、`view_load_more.xml`）；`BadgeView` 被
   `dialog_text_view.xml`、`item_search.xml` 复用。本批只核 view 壳，这两个自绘类保留不删。
4. **测试钉住阻塞**：`TitleBar` / `SelectActionBar` 被多条沉浸式 / 迁移测试钉死；`DetailSeekBar` 被 8 件读样式 /
   间距契约测试钉住；简介折叠被 `BookIntroCollapseTest` 钉 `tvIntro.maxLines`。退役批次先把契约测试改写为新屏 /
   新组件断言，再拆旧件；本批不改测试期望、不放宽断言、不加 `@Ignore`。
5. **新组件挂载缺口**：`InkSeekRow` / `InkLoadMoreFooter` / `InkTabRow` / `InkIntroParagraph` /
   `InkSelectActionBar` / `InkFastScroller` / `InkTitleBar` 为 VC 阶段件，生产侧新屏尚未批量挂载；壳迁移批次按各件
   形参契约（状态值 + 回调 lambda）下行，组件不持有 Context / ViewModel / SP / Room 实例。
6. **阅读引擎边界**：`view_book_page` / `PageView` 冻结；本批保留与新增组件无一引用书页渲染链。
7. **无兼容层残留**：旧 XML 保留仅因宿主尚未切换；新组件内未保留旧 XML 回退分支，不留双轨。
8. **并发批次并入口径**：DXB-A 已删 `dialog_source_picker.xml`（其 `view_search` include 随之拆除）；ADPM2 已迁
   ReplaceAdapter。本批复扫以 `fc0321724` 树为准，未回退并发批次改动。

## 五、纪律自证

- **本地编译禁令**：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- **仓库操作禁令**：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅按口径清临时索引 `idx-VXS`）；
  未动 `refs/heads/main`；未 push 远端。
- **批次边界**：未碰 dialog / activity / fragment / item 既有批次文件；未改测试期望、未放宽断言、未删测试、未加
  `@Ignore`；`view_book_page` 与阅读引擎源码零改动。
- **索引组装口径**：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-VXS` → `rm -f` 临时索引 → `git read-tree <main>` →
  差异面 `git -c core.quotePath=false diff --name-only $(git merge-base <main> <theirs>) <theirs>` → 逐件
  `B=$(git rev-parse '<theirs>:<path>')` → `git update-index --add --cacheinfo 100644,$B,"<path>"`（删除件
  `--force-remove`）→ `git write-tree` → `git commit-tree $T -p <main> -m "..."`（只给一个父）→
  `git update-ref refs/heads/integ/VXS $C`。
- **复扫命令**：`git grep -n "R.layout.view_<name>" <main> -- app/src/main/java`；`git grep -n "<Binding>" <main> --
  app/src/main/java app/src/test app/src/androidTest`；`git grep -n "view_<name>" <main> -- app/src/main/res/layout`；
  Manifest 与 `getIdentifier` 动态取布局复扫零命中。
