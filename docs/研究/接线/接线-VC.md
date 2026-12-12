# 接线 VC：AV 批保留的 36 件 view / fragment / popup / switch / video 布局逐个处置

## 概览

- 开工锚定：任务基线 `23212925cf483951e26dd6cde4436211681c9f7c`（main 祖先）；组装时 main 实测
  `2deda0a26fd46bc73151e64cadaaa7d6ccdfcfc4`（RD2 引擎拍帧并入，未触及本批 view / fragment 路径）。
  交付引用：`refs/heads/integ/VC`，单父提交
  `commit-tree -p <main>`，差异面仅 8 个新增文件。
- 任务域：`app/src/main/res/layout/` 下 AV 批判「保留」的 36 件（20 view + 7 fragment + 3 popup +
  3 switch + 3 video）。Legado 界面皮全弃，只留排版引擎；本批把每件落进 **重写 / 替换 / 删除 / 冻结**
  四类之一，不许「先保留」。
- 新组件目录：`app/src/main/java/io/legado/app/ui/components/viewlayer/`（5 件）。
- 快照：`screenshot/src/test/java/io/legado/app/ci/screenshot/ViewLayerSnapshotPartA.kt`（22 帧）、
  `ViewLayerSnapshotPartB.kt`（9 帧）。
- 处置口径：
  - **重写**：视觉仍在用、新侧无等价 Compose 组件 → 写 Compose，形参只有状态值 + 回调 lambda；
    独特绘制（字母索引气泡 / 轨道手柄、角标、刻度滑杆）抽 Canvas / 自绘几何。
  - **替换**：已有等价 Compose 组件 → 记录调用点应指向的既有组件；旧 XML / 旧壳宿主尚未切换，
    按「先接好再删旧」保留，退役顺序见二阶影响台账。
  - **删除**：四条件全零引用（Kotlin/Java 无 `R.layout` / Binding 委托、其他 XML 无 include、
    Manifest 无引用、test/androidTest 无文本契约）。本批复扫无达标件，清单为空，近孤儿入退役台账。
  - **冻结**：`view_book_page` / `PageView` 为排版引擎渲染载体，只加注入缝，不重写、不拆。

## 一、逐条处置表

### 1.1 view_（20 件）

| # | 布局 | 判定 | 证据（现役宿主 / 引用） | 落点（新侧组件 / 既有等价物） | 帧名 |
| --- | --- | --- | --- | --- | --- |
| 1 | `view_book_page` | **冻结** | `ui/book/read/page/PageView.kt:60` `ViewBookPageBinding.inflate(...)`；`PullBookmarkGestureTest.kt:98` 注释提及旧 PageView 书签指示 | 属排版引擎资产，冻结；外层阅读壳 Compose 化不得拆本件 | — |
| 2 | `view_action_button` | 替换 | `utils/MenuExtensions.kt:82` `item.setActionView(R.layout.view_action_button)`；`book/cache/CacheActivity.kt:126` `iconItemOnLongClick` | 既有 `ToolActionButton` / `ToolGlyphButton`（`components/ToolScaffold.kt`，`ToolAction` 状态 + onClick） | `actionButtonReplacement` |
| 3 | `view_book_intro` | 重写 | `book/info/BookInfoActivity.kt:243`、`video/VideoPlayerActivity.kt:114` inflate 为 `ScrollTextView`；另有 `layout-land/view_book_intro.xml` | `viewlayer/InkIntroParagraph`（可选中段落，纯文本 + modifier） | `introParagraph` |
| 4 | `view_detail_seek_bar` | 重写 | `widget/DetailSeekBar.kt:30` `ViewDetailSeekBarBinding.inflate`；被 `dialog_manga_epaper.xml:20`、`dialog_manga_color_filter.xml:20/27/34/41` 以自定义标签挂载 | `viewlayer/InkSeekRow`（title / value / min / max / step / valueLabel + `onValueChange`） | `seekRowDetail` |
| 5 | `view_dynamic` | 重写 | `widget/dynamiclayout/DynamicFrameLayout.kt:44` `View.inflate(context, R.layout.view_dynamic, this)`；`activity_explore_show.xml:25` attrs 装配 | `viewlayer/InkDynamicSlot`（CONTENT / ERROR / LOADING 三态 + message + onRetry） | `dynamicSlotError`、`dynamicSlotLoading` |
| 6 | `view_error` | 替换 | include 链：`view_dynamic.xml:11` `<include layout="@layout/view_error" />`；无独立 Java 委托 | 既有 `InkEmptyState`（message / offline / actionLabel / onAction），由 `InkDynamicSlot` ERROR 态承接 | `dynamicSlotError` |
| 7 | `view_fastscroller` | 重写 | `widget/recycler/scroller/FastScroller.kt:499` `View.inflate(context, R.layout.view_fastscroller, this)`；`FastScrollRecyclerView.kt:35` 持有 | `viewlayer/InkFastScroller`（progress / visible / sectionLabel + onScrolled；轨道 / 手柄 / 气泡 Canvas 自绘） | `fastScroller` |
| 8 | `view_icon` | 替换 | `lib/prefs/IconListPreference.kt:33` `widgetLayoutResource = R.layout.view_icon`；该 Preference 子类在 res/xml 与其他 Java 零实例化（近孤儿，随偏好框架批次退役） | 既有 `ColorSwatchBlock`（`config/settings/SettingControls.kt:323`）行内图标样片槽 | `preferenceIconReplacement` |
| 9 | `view_loading` | 替换 | include 链：`view_dynamic.xml:18` `<include layout="@layout/view_loading" />` | 既有 `InkLoadingDots`（`InkButton.kt:50`，三点暖金，几何错峰单源 `InkLoadingDotsSpec`），由 `InkDynamicSlot` LOADING 态承接 | `dynamicSlotLoading` |
| 10 | `view_load_more` | 重写 | `widget/recycler/LoadMoreView.kt:18` `ViewLoadMoreBinding.inflate`；`book/manga/ReadMangaActivity.kt:138`、`book/explore/ExploreShowActivity.kt:245/278` 挂载 | `viewlayer/InkLoadMoreFooter`（`LoadMoreState.LOADING / TEXT / GONE` + text） | `loadMoreFooterLoading`、`loadMoreFooterText` |
| 11 | `view_navigation_badge` | 替换 | `lib/theme/view/ThemeBottomNavigationVIew.kt:92` `ViewNavigationBadgeBinding.inflate`；宿主类在 Java / XML 零外部实例化（旧底栏已由 MainShell 拆除）；`SourceImmersiveBackgroundTest.kt:52` 钉住该 .kt 源文本 | 既有 `ShellBottomBar` 的 `BadgeDot` + `ShellBadgeText`（0 不显示 / 99+ 归并） | `navigationBadgeReplacement` |
| 12 | `view_preference` | 替换 | `lib/prefs/Preference.kt:30`、`ColorPreference.kt:44`、`EditTextPreference.kt:23`、`IconListPreference.kt:32`、`NameListPreference.kt:19`、`SwitchPreference.kt:19`、`PreferenceCategory.kt:22` 均 `layoutResource = R.layout.view_preference` | 既有 `SettingRowShell` + `RowTitleBlock`（`SettingControls.kt:262/292`） | `preferenceRowReplacement` |
| 13 | `view_preference_category` | 替换 | `lib/prefs/PreferenceCategory.kt:22`；`res/xml/pref_main.xml:114` `app:layout="@layout/view_preference_category"` | 既有 `GroupHeader`（`SettingControls.kt:244`） | `preferenceCategoryReplacement` |
| 14 | `view_preference_seekbar` | 重写 | `lib/prefs/SeekBarPreference.kt:33` `layoutResource = R.layout.view_preference_seekbar` | `viewlayer/InkSeekRow`（与 #4 同族复用） | `seekRowSpeed` |
| 15 | `view_search` | 替换 | include：`fragment_explore.xml:14`、`dialog_source_picker.xml:15`、`activity_txt_toc_rule.xml:21`、`activity_search_content.xml:12`、`activity_import_book.xml:14`、`activity_arrange_book.xml`、`dialog_toc_regex.xml:24` | 既有 `InkSearchField`（`SettingControls.kt:120`，query + onQueryChange + hint） | `searchFieldReplacement` |
| 16 | `view_select_action_bar` | 重写 | `widget/SelectActionBar.kt:49` `ViewSelectActionBarBinding` 委托；`activity_txt_toc_rule.xml:38`、`activity_import_book.xml:89`、`activity_highlight_rule.xml:45`、`activity_arrange_book.xml:25` 标签挂载 | `viewlayer/InkSelectActionBar`（allChecked / primaryLabel / revertVisible / moreVisible + 全选 / 反选 / 主动作 / 更多回调） | `selectActionBar` |
| 17 | `view_tab_layout` | 重写 | include：`activity_chapter_list.xml:14` `app:contentLayout="@layout/view_tab_layout"` | `viewlayer/InkTabRow`（tabs / selectedIndex + onSelect） | `tabRow` |
| 18 | `view_title_bar` | 重写 | `widget/TitleBar.kt:103` `inflate(context, R.layout.view_title_bar, this)`（亮档） | `viewlayer/InkTitleBar`（title / onBack / actions，`dark=false`） | `titleBarLight` |
| 19 | `view_title_bar_dark` | 重写 | `widget/TitleBar.kt:102` `inflate(context, R.layout.view_title_bar_dark, this)`（暗档） | `viewlayer/InkTitleBar` 同组件 `dark=true` 变体 | `titleBarDark` |
| 20 | `view_toast` | 替换 | `utils/ToastUtils.kt:32` `ViewToastBinding.inflate(layoutInflater)`；`toastOnUi` 全仓 100+ 调用点（ContextExtensions / 各 Activity / ViewModel / Service） | 既有 `InkToast` / `InkToastHost`（`InkToast.kt:77/95`，`ToastMessage` 状态 + onAction / onDismiss）；系统 Toast 宿主切换随 Toast 工具批次 | `toastReplacement` |

### 1.2 fragment_（7 件）

| # | 布局 | 判定 | 证据 | 落点 / 导航栈承接 | 帧名 |
| --- | --- | --- | --- | --- | --- |
| 21 | `fragment_bookmark` | 重写 | `book/toc/BookmarkFragment.kt:30` `VMBaseFragment<TocViewModel>(R.layout.fragment_bookmark)`、`:34` `FragmentBookmarkBinding::bind`；`HighlightFragment.kt:50/55` 共享同布局 | `viewlayer/BookmarkListScreen`（`List<BookmarkUi>` + onOpen / onDelete）；承接旧 Fragment 在 TocActivity 目录槽的位置，返回键拦截 / 多选态由宿主回调重建 | `bookmarkListScreen` |
| 22 | `fragment_chapter_list` | 重写 | `book/toc/ChapterListFragment.kt:52` `VMBaseFragment<TocViewModel>(R.layout.fragment_chapter_list)`、`:57` `FragmentChapterListBinding::bind` | `viewlayer/ChapterListScreen`（`List<ChapterUi>` + currentIndex + onSelect / currentInfo / onTop / onBottom）；底部当前章信息条 + 回顶 / 到底 | `chapterListScreen` |
| 23 | `fragment_explore` | 替换 | `main/explore/ExploreFragment.kt:76` `VMBaseFragment<ExploreViewModel>(R.layout.fragment_explore)`、`:89` `FragmentExploreBinding::bind`；生产侧已无挂载（MainActivity → MainShell）。**测试钉住**：`HomeFastScrollerContractTest.kt:17` 解析 `fragment_explore.xml`、`:25` 读 `ExploreFragment.kt`；`ExploreGroupMenuStateTest.kt:40/73`、`ExploreCategoriesTest.kt:90`、androidTest `ExploreRefreshUiTest.kt:130/133/307`、`ExploreExpansionUiTest.kt:74/77/222` 源文本契约 | 既有 `ExploreScreenHost` → `InkExploreScreen`（`main/explore/`）；旧 Fragment / XML 待测试退役批次拆除 | `exploreScreenReplacement` |
| 24 | `fragment_explore_ink` | 替换 | `main/explore/ExploreInkFragment.kt:44` `BaseFragment(R.layout.fragment_explore_ink)`、`:52` `FragmentExploreInkBinding::bind`；生产侧无挂载。**测试钉住**：`ShelfEntrySweepTest.kt:252` 读源断言两处 router 改道；`DesignTokenGuardTest.kt:202` 裸 hex 基线 | 既有 `ExploreScreenHost`（与 #23 同一发现页壳）；旧类 / XML 待测试退役批次拆除 | `exploreScreenReplacement` |
| 25 | `fragment_my_config` | 替换 | `main/my/MyFragment.kt:49` `BaseFragment(R.layout.fragment_my_config)`、`:59` `FragmentMyConfigBinding::bind`，`:115` `addPreferencesFromResource(R.xml.pref_main)`；生产侧无挂载。**测试钉住**：androidTest `MyPageCustomizationTest.kt:143` 反射取 `MyFragment.MyPreferenceFragment`；`AutoTaskPersistenceContractTest.kt:243`、`UpdateDialogLifecycleTest.kt:20` 源文本契约 | 既有 `B3SettingScreen`（`config/b3/`，ShellTab.SETTINGS 槽）；旧 PreferenceFragment / XML 随偏好框架退役批次拆除 | 无离线帧（B3SettingScreen 直挂 SP / Room / Context，离线不可渲染，口径同 `MainShellSnapshotTest.kt:57` 注记） |
| 26 | `fragment_my_ink` | 替换 | `main/my/MyInkFragment.kt:44` `BaseFragment(R.layout.fragment_my_ink)`、`:52` `FragmentMyInkBinding::bind`；生产侧无挂载。**测试钉住**：`DesignTokenGuardTest.kt:201` 裸 hex 基线 | 既有 `B3SettingScreen`（设置槽）；旧类 / XML 待测试退役批次拆除 | 无离线帧（同上） |
| 27 | `fragment_web_view_login` | 替换 | `login/WebViewLoginFragment.kt:44` `BaseFragment(R.layout.fragment_web_view_login)`、`:46` `FragmentWebViewLoginBinding::bind`；`SourceLoginActivity.kt:29` `.replace(R.id.fl_fragment, WebViewLoginFragment(), "webViewLogin")`。**测试钉住**：`SourceLoginWebViewLayoutTest.kt:12` 解析 XML、`:15` 读 Fragment 源 | 既有 `SourceLoginPanel`（`login/SourceLoginPanel.kt:76`，`SourceLoginState` 快照 + 六个回调）；WebView 表面仍由宿主 AndroidView 承接，本件只换表单编排 | `loginPanelReplacement` |

### 1.3 popup_（3 件）

| # | 布局 | 判定 | 证据 | 落点 | 帧名 |
| --- | --- | --- | --- | --- | --- |
| 28 | `popup_action` | 重写 | `widget/PopupAction.kt:37` `PopupActionBinding.inflate`；`ToolbarOverflowMenuExtensions.kt:76`、`SelectActionBar.kt:107` 实例化 | `viewlayer/InkActionGrid`（`List<ActionGridItem>` + onItem 下标回调） | `actionGrid` |
| 29 | `popup_keyboard_tool` | 重写 | `widget/keyboard/KeyboardToolPop.kt:56` `PopupKeyboardToolBinding.inflate`；`code/CodeEditActivity.kt:87` 持有 | `viewlayer/InkKeyboardToolRow`（`List<KeyboardAction>` + onAction 文案回调） | `keyboardToolRow` |
| 30 | `popup_seek_bar` | 重写 | `book/audio/SliderPopup.kt:26` `PopupSeekBarBinding.inflate`；`AudioPlayActivity.kt:93` `speedControlPopup` | `viewlayer/InkSeekRow`（弹窗滑杆同族复用） | `seekRowSpeed` |

### 1.4 switch_（3 件）

| # | 布局 | 判定 | 证据 | 落点 | 帧名 |
| --- | --- | --- | --- | --- | --- |
| 31 | `switch_episode_video_dialog` | 重写 | `help/gsyVideo/ChoiceEpisodeDialog.kt:51` `inflater.inflate(R.layout.switch_episode_video_dialog, null)`；`VideoPlayer.kt:381` 弹出 | `viewlayer/InkChoiceListSheet`（title / `List<ChoiceOption>` + onPick）选集档 | `choiceEpisodeSheet` |
| 32 | `switch_speed_video_dialog` | 重写 | `help/gsyVideo/ChoiceSpeedDialog.kt:48` `inflater.inflate(R.layout.switch_speed_video_dialog, null)`；`VideoPlayer.kt:402` 弹出 | `viewlayer/InkChoiceListSheet` 倍速档 | `choiceSpeedSheet` |
| 33 | `switch_video_dialog_item` | 替换 | `help/gsyVideo/SwitchVideoAdapter.kt:19` `.inflate(R.layout.switch_video_dialog_item, parent, false)` | 既有 `ChipRow`（`components/list/ChipRow.kt`，label + onClick） | `videoDialogItemReplacement` |

### 1.5 video_layout_（3 件）

| # | 布局 | 判定 | 证据 | 落点 | 帧名 |
| --- | --- | --- | --- | --- | --- |
| 34 | `video_layout_controller` | 重写 | `help/gsyVideo/VideoPlayer.kt:57` `else R.layout.video_layout_controller`（普通态） | `viewlayer/InkVideoControllerBar`（current / total / progress / playing / fullscreen=false + 播放暂停 / 全屏 / 弹幕 / 选集 / 倍速回调）；**播放器表面（surface_container / DanmakuView / 解码视图）仍由 gsyVideo AndroidView 包裹，不重建** | `videoControllerNormal` |
| 35 | `video_layout_controller_full` | 重写 | `help/gsyVideo/VideoPlayer.kt:56` `R.layout.video_layout_controller_full`（全屏态） | `viewlayer/InkVideoControllerBar` 同组件 `fullscreen=true` 变体，多出选集 / 倍速 / 弹幕槽 | `videoControllerFull` |
| 36 | `video_layout_floating` | 重写 | `help/gsyVideo/FloatingPlayer.kt:43` `return R.layout.video_layout_floating`；`service/VideoPlayService.kt:83` 取 `FloatingPlayer` | `viewlayer/InkFloatingController`（onClose / onFullscreen / onPlayPause + progress / playing）；悬浮窗表面保留 AndroidView | `floatingController` |

## 二、分类清单

### 2.1 重写件（20 件 → 5 个新组件文件）

- `InkSeekRow`：`view_detail_seek_bar`、`view_preference_seekbar`、`popup_seek_bar`
- `InkLoadMoreFooter`：`view_load_more`
- `InkTabRow`：`view_tab_layout`
- `InkIntroParagraph`：`view_book_intro`
- `InkActionGrid`：`popup_action`
- `InkKeyboardToolRow`：`popup_keyboard_tool`
- `InkTitleBar`：`view_title_bar`、`view_title_bar_dark`
- `InkSelectActionBar`：`view_select_action_bar`
- `InkFastScroller`：`view_fastscroller`
- `InkDynamicSlot`：`view_dynamic`
- `BookmarkListScreen`：`fragment_bookmark`
- `ChapterListScreen`：`fragment_chapter_list`
- `InkChoiceListSheet`：`switch_episode_video_dialog`、`switch_speed_video_dialog`
- `InkVideoControllerBar`：`video_layout_controller`、`video_layout_controller_full`
- `InkFloatingController`：`video_layout_floating`

组件文件：

- `app/src/main/java/io/legado/app/ui/components/viewlayer/ViewLayerControls.kt`（SeekRow / LoadMoreFooter / TabRow / IntroParagraph / ActionGrid / KeyboardToolRow）
- `app/src/main/java/io/legado/app/ui/components/viewlayer/ViewLayerBars.kt`（TitleBar / SelectActionBar / FastScroller / DynamicSlot）
- `app/src/main/java/io/legado/app/ui/components/viewlayer/ViewLayerChoice.kt`（ChoiceListSheet + ChoiceOption）
- `app/src/main/java/io/legado/app/ui/components/viewlayer/ViewLayerVideo.kt`（ControllerBar / FloatingController）
- `app/src/main/java/io/legado/app/ui/components/viewlayer/ViewLayerScreens.kt`（BookmarkListScreen / ChapterListScreen + Ui 状态类）

### 2.2 替换件（15 件 → 既有 Compose 组件）

| 旧件 | 既有等价物 |
| --- | --- |
| `view_action_button` | `ToolActionButton` / `ToolGlyphButton`（ToolScaffold） |
| `view_error` | `InkEmptyState`（components） |
| `view_loading` | `InkLoadingDots`（InkButton，几何错峰单源 InkLoadingDotsSpec） |
| `view_search` | `InkSearchField`（SettingControls） |
| `view_preference` | `SettingRowShell` + `RowTitleBlock`（SettingControls） |
| `view_preference_category` | `GroupHeader`（SettingControls） |
| `view_icon` | `ColorSwatchBlock`（SettingControls） |
| `view_navigation_badge` | `BadgeDot` + `ShellBadgeText`（ShellBottomBar / ShellBadgeText） |
| `view_toast` | `InkToast` / `InkToastHost`（components） |
| `fragment_explore` | `ExploreScreenHost` → `InkExploreScreen` |
| `fragment_explore_ink` | `ExploreScreenHost` |
| `fragment_my_config` | `B3SettingScreen` |
| `fragment_my_ink` | `B3SettingScreen` |
| `fragment_web_view_login` | `SourceLoginPanel` |
| `switch_video_dialog_item` | `ChipRow`（list） |

### 2.3 删除件（0 件）

四条件复扫（Kotlin/Java `R.layout.<name>` / `<Binding>` 委托、其他 XML `@layout/<name>` include、
Manifest、test/androidTest 文本契约）后，本批 36 件均仍有现役宿主或被测试按源文本 / XML 钉住，
无一件达标零引用，故本批不删任何旧 XML / 旧类。

近孤儿退役台账（生产侧已无挂载，仅测试钉住或死类自引用，随测试退役 / 偏好框架批次一并拆除）：

- `fragment_explore` + `ExploreFragment`：钉住方 `HomeFastScrollerContractTest`、`ExploreGroupMenuStateTest`、`ExploreCategoriesTest`、androidTest `ExploreRefreshUiTest` / `ExploreExpansionUiTest`。
- `fragment_explore_ink` + `ExploreInkFragment`：钉住方 `ShelfEntrySweepTest`、`DesignTokenGuardTest` 基线。
- `fragment_my_config` + `MyFragment` / `MyPreferenceFragment`：钉住方 androidTest `MyPageCustomizationTest`、`AutoTaskPersistenceContractTest`、`UpdateDialogLifecycleTest`；偏好链 `pref_main.xml`。
- `fragment_my_ink` + `MyInkFragment`：钉住方 `DesignTokenGuardTest` 基线。
- `view_navigation_badge` + `ThemeBottomNavigationVIew`：钉住方 `SourceImmersiveBackgroundTest:52`。
- `view_icon` + `IconListPreference`：res/xml 零实例化，待偏好框架退役批次连同 `ColorPreference` / `EditTextPreference` 等死 Preference 子类收口。

### 2.4 冻结件（1 件 · 引擎资产）

- `view_book_page` / `PageView`：阅读排版引擎正文渲染载体。本批未改其 XML、未改 `PageView.kt`、
  未抽 Compose 替代；后续阅读壳 Compose 化只能在其外加注入缝，书页测量 / 分页 / 渲染链路不动。

## 三、形参与组件契约自查

- 新组件形参只收状态值（String / Int / Float / Boolean / 枚举 / 纯数据 Ui 列表）与回调 lambda；
  无 Context / ViewModel / SharedPreferences / Room / Bitmap / 导航实例下行。
- 状态数据类：`ActionGridItem`、`KeyboardAction`、`ChoiceOption`、`BookmarkUi`、`ChapterUi`；
  枚举：`LoadMoreState`、`DynamicSlotState`。
- 颜色只取 `ComponentTokens` / `EasternTokens` / `ComponentPalette`，新文件内联 hex 零命中；
  未引 Material ripple / Material3 Slider；按压反馈统一走 `rememberInkGesture` 朱砂覆盖。
- 滑杆拖拽、快速滚动条、角标、刻度几何均为 Canvas / 自绘，不嵌套旧自定义 View。
- 替换件未在本批改宿主调用点：旧壳 Binding 委托仍在 Activity / Fragment 壳层；新侧组件先行就位，
  宿主切换归入对应壳迁移批次，不在本批留双格式兼容层。

## 四、二阶 / 三阶影响推演

1. **Fragment → Screen 导航承接**：`BookmarkListScreen` / `ChapterListScreen` 替代旧 Fragment 在
   TocActivity 目录槽的位置；迁移时需承接：`MainFragmentInterface` 菜单分发、`onResume` 刷新、
   共享 TocViewModel 作用域、返回键在搜索态 / 多选态的拦截压栈。本批画面层不持 ViewModel，
   列表状态由宿主映射成 `BookmarkUi` / `ChapterUi` 列表下行。
2. **偏好框架退役连锁**：`view_preference` / `_category` / `_seekbar` / `view_icon` 四件绑定的
   `lib/prefs` 类只经死 `MyFragment` → `pref_main.xml` 链到达；B3 设置屏已用 Compose 行族承接。
   拆旧 Preference 框架时须同步退役 `pref_main.xml` / `pref_config_read*.xml` / `pref_config_aloud*.xml`
   及其死子类，顺序：先改测试契约为新屏行为断言，再删 XML 与类，避免红测。
3. **include 链拆除顺序**：`view_error` / `view_loading` 经 `view_dynamic` 间接存活；`view_search`
   经 7 处旧 Activity / Dialog include 存活；`view_tab_layout` 经 `activity_chapter_list` 存活。
   拆任一直接宿主前必须先断 include 链，否则 Binding 符号悬空。
4. **gsyVideo 边界**：控制器 Compose 化后，播放器表面 / 弹幕 View / 解码视图仍在 AndroidView 内；
   进度、播放态、选集 / 倍速档位由宿主 `VideoPlayer` 状态下行，回调上行，组件不持有播放器实例。
   悬浮窗 `FloatingPlayer` 服务绑定（`VideoPlayService` / `VideoPlay` saveState）不动。
5. **测试钉住阻塞**：6 件近孤儿被 androidTest / 单测按 XML 文本或源文本钉住；本批不改测试期望、
   不放宽断言、不加 `@Ignore`。退役批次先把契约测试改写为新 Screen 行为 / 静态断言，再拆旧件。
6. **阅读引擎边界**：`view_book_page` / `PageView` 冻结；本批新增组件无一引用书页渲染链。
7. **无兼容层残留**：新组件未保留旧 XML 回退分支；旧 XML 保留仅因宿主尚未切换，退役台账已点名顺序。

## 五、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅按口径清临时索引
  `idx-VC`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未碰 dialog / item / screen / sheet 既有批次文件；未改测试期望、未放宽断言、未删测试；
  `view_book_page` 与阅读引擎源码零改动。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-VC` → `rm -f` 索引 → `git read-tree <main>`
  → 新文件 `hash-object -w` + `update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree`
  → `git commit-tree $T -p <main> -m "..."`（单父）→ `git update-ref refs/heads/integ/VC $C`。
- 复扫命令：`rg -n "R.layout.<name>|<Binding>" app/src/main/java app/src/test app/src/androidTest`；
  `rg -n "@layout/<name>" app/src/main/res`；Manifest 与 getIdentifier 动态取布局复扫无命中。
