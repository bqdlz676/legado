# 接线 AV：Activity 层 XML + 自定义视图 / Fragment / Popup / Switch / Video 布局甄别与收口

## 概览

- 开工锚定：`git rev-parse main` 首测 = `bc106f10780f8742091efa4113cc385be03c0394`（父提交锚点 `088b43e37` 已在 main 历史中）；组装期间 main 并发推进至 `980907d1ed9b802fce972ee605d953b1de7dec8e`（IT 列表项重写并入），AV 提交父提交即该当前 main；两基线间 main 仅动 item / 收纳面，未波及本批 26 activity 与 43 件视图布局路径，差异面已复核。
- 交付引用：`refs/heads/integ/AV`；本批无既有 theirs 引用，按 F3 口径单父提交（`commit-tree -p <main>`）。
- 收口对象：任务书第一批 A 的 26 个 `activity_*.xml`；第二批 B 的 24 view + 9 fragment + 4 popup + 3 switch + 3 video 布局。
- 结论先行：
  - A 批 26 件：15 件旧壳仍由 ViewBinding 委托 / `setContentView` 装配（保留）；8 件已确认为零功能引用孤儿（删 XML）；3 件虽为孤儿但被遗留契约测试按 XML 文本钉住（保留，列入待测试退役批次）。
  - B 批 43 件：36 件仍被现役旧壳 / Adapter / 偏好框架装配（保留）；7 件孤儿删除（4 view + 2 fragment + 1 popup）。
  - 本批不新增 Compose 组件；快照仅补 1 帧（`RssSourceEditShell` 新建空源态，此前无帧覆盖）。其余新侧承接屏既有帧已在 `ScreensSnapshotPartA/B.kt` 与其他 Part 出齐；旧壳宿主尚未切换，先接好再删旧，不在宿主外另造无宿主 Compose 死件。

## 判定口径（四条全查，对齐 X121 死壳甄别）

一件布局判「可安全删除」需同时满足：① 全仓 Kotlin/Java 无 `R.layout.<name>`、无 `<Name>Binding` 委托、无 `inflate` 装配；② 其他 XML 无 `@layout/<name>` include；③ `AndroidManifest.xml` 无布局级引用；④ `app/src/test`、`app/src/androidTest` 无源码文本契约读取 / 反射加载。**只要被测试按 XML 文本解析，即入「测试钉住」，不许判死。** 注释 / KDoc 中提及旧布局名不计功能引用。

复扫命令：

```
rg -n "<name>" app/src/main/java app/src/main/res/menu app/src/main/AndroidManifest.xml app/src/test
rg -n "@layout/<name>" app/src/main/res
```

---

## 一、A 批：26 个 `activity_*.xml` 孤儿判定表

### 1.1 在用（旧壳仍装配 XML，保留旧壳，待宿主重写批次迁 Compose）

| # | 布局 | 现役宿主（证据原文） |
| --- | --- | --- |
| 1 | `activity_all_bookmark.xml` | `app/src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkActivity.kt:32` `override val binding by viewBinding(ActivityAllBookmarkBinding::inflate)` |
| 2 | `activity_arrange_book.xml` | `app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageActivity.kt:78` `override val binding by viewBinding(ActivityArrangeBookBinding::inflate)` |
| 3 | `activity_audio_play.xml` | `app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt:91` `override val binding by viewBinding(ActivityAudioPlayBinding::inflate)`；另存 `layout-land/activity_audio_play.xml`；`AudioPlayLayoutTest.kt` / `AudioPlayLayoutContractTest.kt` 按 XML 文本做契约 |
| 4 | `activity_book_info.xml` | `app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:233` `override val binding by viewBinding(ActivityBookInfoBinding::inflate)`；另存 `layout-land/activity_book_info.xml`；多份 `BookInfo*Test` / `LabelsBarLayoutTest` 解析该 XML |
| 5 | `activity_book_info_edit.xml` | `app/src/main/java/io/legado/app/ui/book/info/edit/BookInfoEditActivity.kt:48` `override val binding by viewBinding(ActivityBookInfoEditBinding::inflate)`；`BookInfoEditLayoutTest.kt:132` 解析该 XML |
| 6 | `activity_cache_book.xml` | `app/src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt:73` `override val binding by viewBinding(ActivityCacheBookBinding::inflate)` |
| 7 | `activity_chapter_list.xml` | `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:46` `override val binding by viewBinding(ActivityChapterListBinding::inflate)`；`HighlightTocIntegrationTest.kt:54` `parseLayout("activity_chapter_list.xml")` |
| 8 | `activity_code_edit.xml` | `app/src/main/java/io/legado/app/ui/code/CodeEditActivity.kt:84` `override val binding by viewBinding(ActivityCodeEditBinding::inflate)`；`SafeEditorResultCodecTest.kt:117` 解析该 XML |
| 9 | `activity_import_book.xml` | `app/src/main/java/io/legado/app/ui/book/import/BaseImportBookActivity.kt:30` `final override val binding by viewBinding(ActivityImportBookBinding::inflate)` |
| 10 | `activity_person_detail.xml` | `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:51` `setContentView(R.layout.activity_person_detail)`（本批唯一直传资源 id 的 setContentView） |
| 11 | `activity_qrcode_capture.xml` | `app/src/main/java/io/legado/app/ui/qrcode/QrCodeActivity.kt:19` `override val binding by viewBinding(ActivityQrcodeCaptureBinding::inflate)` |
| 12 | `activity_source_login.xml` | `app/src/main/java/io/legado/app/ui/login/SourceLoginActivity.kt:15` `override val binding by viewBinding(ActivitySourceLoginBinding::inflate)` |
| 13 | `activity_txt_toc_rule.xml` | `app/src/main/java/io/legado/app/ui/book/toc/rule/TxtTocRuleActivity.kt:60` `override val binding by viewBinding(ActivityTxtTocRuleBinding::inflate)` |
| 14 | `activity_video_player.xml` | `app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt:104` `override val binding by viewBinding(ActivityVideoPlayerBinding::inflate)` |
| 15 | `activity_web_view.xml` | `app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt:89` `override val binding by viewBinding(ActivityWebViewBinding::inflate)` |

### 1.2 孤儿（Compose 宿主，四条全零引用，随本批删除 XML）

| # | 布局 | 宿主现状证据 | 新侧承接 |
| --- | --- | --- | --- |
| 16 | `activity_book_read.xml` | `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:293` `setContent {`；类内无 `ActivityBookReadBinding`；测试侧仅存退役注释（`SelectCursorTouchTest.kt:128`、`ReadAloudFloatingBarTest.kt:27`） | 阅读壳 `InkReadActivity` 内联 Compose；排版引擎 `PageView` / `ViewBookPageBinding` 仍由阅读页保留件使用，不在本批删除面 |
| 17 | `activity_manga.xml` | `app/src/main/java/io/legado/app/ui/book/manga/ReadMangaActivity.kt:219` `setContent {`；无 `ActivityMangaBinding`；全仓零引用 | 漫画宿主内联 Compose |
| 18 | `activity_place_map.xml` | `app/src/main/java/io/legado/app/ui/main/PlaceMapActivity.kt:105`、`:211` `setContentView(ComposeView(this).apply { ... })`；KDoc `:43` 明示「旧 `activity_place_map.xml`（WebView + 空态 TextView + 推演 chip）已拆除」 | 地图 Compose 壳 |
| 19 | `activity_rss_artivles.xml` | 无对应宿主 Activity / Fragment；Kotlin、menu、manifest、测试全零引用（文件名 `artivles` 为 Legado 原拼写，保留删除口径） | RSS 文章流由 `RssArticlesFragment` ComposeView 承接 |
| 20 | `activity_rss_favorites.xml` | `app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesActivity.kt:57` `setContent {`；无 `ActivityRssFavoritesBinding` | 新侧 `RssFavoritesScreen`（`ui/rss/favorites/RssFavoritesScreen.kt`），帧已在 `ScreensSnapshotPartB.kt` |
| 21 | `activity_rss_read.xml` | `app/src/main/java/io/legado/app/ui/rss/read/ReadRssActivity.kt:74` `setContent {`；无 `ActivityRssReadBinding` | RSS 阅读宿主内联 Compose |
| 22 | `activity_rss_source.xml` | `app/src/main/java/io/legado/app/ui/rss/source/manage/RssSourceActivity.kt:73` `setContent {`；无 `ActivityRssSourceBinding` | RSS 源管理 Compose 壳 |
| 23 | `activity_rule_sub.xml` | `app/src/main/java/io/legado/app/ui/rss/subscription/RuleSubActivity.kt:51` `setContent {`；无 `ActivityRuleSubBinding`；类内仅对话框复用 `DialogRuleSubEditBinding` | 订阅规则 Compose 壳 |

### 1.3 孤儿但被遗留契约测试钉住（保留 XML，阻塞项入台账）

| # | 布局 | 宿主现状 | 钉住证据（测试仍按 XML 文本解析） |
| --- | --- | --- | --- |
| 24 | `activity_highlight_rule.xml` | `HighlightRuleActivity.kt:84` `setContent {`，`:49` 基类泛型为 `ViewBinding`，已不挂旧壳 | `app/src/test/java/io/legado/app/ui/highlight/HighlightRuleUiContractTest.kt:46` `parseXml("src/main/res/layout/activity_highlight_rule.xml")`；`:54-55` 断言 `tv_empty_msg`、`select_action_bar` 存在 |
| 25 | `activity_rss_source_debug.xml` | `RssSourceDebugActivity.kt:58` `setContent {`，`:30` 基类泛型 `ViewBinding` | `app/src/test/java/io/legado/app/ui/source/SourceImmersiveBackgroundTest.kt:147` `val layout = "activity_rss_source_debug.xml"`，`:149-150` 断言 `help` 背景色与子节点背景属性 |
| 26 | `activity_rss_source_edit.xml` | `RssSourceEditActivity.kt:49` `setContent {`，`:25` 基类泛型 `ViewBinding` | `app/src/test/java/io/legado/app/ui/rss/source/edit/RssSourceEditLayoutTest.kt:183` `const val LAYOUT_PATH = "app/src/main/res/layout/activity_rss_source_edit.xml"`，用例按 XML 文本断言旧壳形态 |

> 阻塞口径：这 3 件待对应遗留契约测试随测试退役批次改写为新侧 Screen 断言后，再删 XML；本批不删、不放宽断言、不改测试源码。

---

## 二、B 批：view / fragment / popup / switch / video 逐条去留判定

### 2.1 view_ 自定义视图（24 件）

| # | 布局 | 判定 | 依据 / 承接口径 |
| --- | --- | --- | --- |
| 1 | `view_action_button.xml` | 保留 | `utils/MenuExtensions.kt:82` `item.setActionView(R.layout.view_action_button)`：工具栏溢出动作按钮壳；旧菜单宿主仍在用 |
| 2 | `view_book_intro.xml` | 保留 | `BookInfoActivity.kt:243`、`VideoPlayerActivity.kt:114` `inflater.inflate(R.layout.view_book_intro, binding.tvIntroContainer, false) as ScrollTextView`；另有 `layout-land/view_book_intro.xml` |
| 3 | `view_book_page.xml` | 保留 | `ui/book/read/page/PageView.kt:60` `ViewBookPageBinding.inflate(...)`；阅读页正文书页壳，属排版引擎保留件，不在换皮面 |
| 4 | `view_detail_seek_bar.xml` | 保留 | `widget/DetailSeekBar.kt:30` `ViewDetailSeekBarBinding.inflate(...)`；标题 + 减号 + `ThemeSeekBar` 复合滑杆，宿主为旧壳配置条 |
| 5 | `view_dynamic.xml` | 保留 | `widget/dynamiclayout/DynamicFrameLayout.kt:44` `View.inflate(context, R.layout.view_dynamic, this)`；动态错误 / 进度桩容器，`activity_explore_show.xml` 经 attrs 装配 |
| 6 | `view_error.xml` | 保留（间接引用） | 被 `view_dynamic.xml:11` `<include layout="@layout/view_error" />`；新侧等价物为 `components/InkEmptyState.kt`，待宿主迁移时切换 |
| 7 | `view_fastscroller.xml` | 保留 | `widget/recycler/scroller/FastScroller.kt:499` `View.inflate(context, R.layout.view_fastscroller, this)`；字母索引气泡 + 轨道自绘，独特绘制逻辑待宿主迁移时抽 Compose `Canvas`/`drawBehind` |
| 8 | `view_icon.xml` | 保留 | `lib/prefs/IconListPreference.kt:33` `widgetLayoutResource = R.layout.view_icon`；偏好框架图标位 |
| 9 | `view_loading.xml` | 保留（间接引用） | 被 `view_dynamic.xml:18` `<include layout="@layout/view_loading" />`；新侧等价物为 `components/InkProgress.kt` / `InkLoadingDotsSpec.kt`（三暖金点） |
| 10 | `view_load_more.xml` | 保留 | `widget/recycler/LoadMoreView.kt:18` `ViewLoadMoreBinding.inflate(...)`；列表加载更多脚；`ReadMangaActivity.kt:311`、`ExploreShowActivity.kt:245/278` 仍挂载 |
| 11 | `view_manga_menu.xml` | **删除（孤儿）** | 全仓 Kotlin / XML include / menu / manifest / 测试零引用；旧 `MangaMenu` 宿主随漫画 Activity Compose 化退役 |
| 12 | `view_navigation_badge.xml` | 保留 | `lib/theme/view/ThemeBottomNavigationVIew.kt:92` `ViewNavigationBadgeBinding.inflate(...)`；底栏角标（`BadgeView`），独特角标绘制待宿主迁移抽 Compose |
| 13 | `view_preference.xml` | 保留 | `lib/prefs/Preference.kt:30`、`ColorPreference.kt:44`、`EditTextPreference.kt:23`、`IconListPreference.kt:32`、`NameListPreference.kt:19`、`SwitchPreference.kt:19` 均以 `layoutResource = R.layout.view_preference` 装配；旧偏好框架仍现役 |
| 14 | `view_preference_category.xml` | 保留 | `lib/prefs/PreferenceCategory.kt:22` `layoutResource = R.layout.view_preference_category` |
| 15 | `view_preference_seekbar.xml` | 保留 | `lib/prefs/SeekBarPreference.kt:33` `layoutResource = R.layout.view_preference_seekbar` |
| 16 | `view_read_aloud_float_bar.xml` | **删除（孤儿）** | 无宿主 inflate；测试侧仅存退役注释（`ReadAloudFloatingBarTest.kt:26`、`ReadAloudBackToSpeechActionTest.kt:11` 明示「布局为无宿主引用的残留资源」） |
| 17 | `view_read_menu.xml` | **删除（孤儿）** | 无宿主 inflate；`VerticalSeekBarMigrationTest.kt:10` 退役注释原锁旧 `view_read_menu.xml` 滑杆形态；类内 `InkReadBar` / `VerticalSeekBarWrapper` 存活与否属另一代码清理批次 |
| 18 | `view_search.xml` | 保留（间接引用） | 被 `fragment_explore.xml:14`、`dialog_source_picker.xml:15`、`activity_txt_toc_rule.xml:21`、`activity_search_content.xml:12`、`activity_import_book.xml:14` 以 `contentLayout` / include 挂载；宿主旧壳保留期间不得删 |
| 19 | `view_search_menu.xml` | **删除（孤儿）** | 全仓零引用；旧搜索动作菜单退役 |
| 20 | `view_select_action_bar.xml` | 保留 | `widget/SelectActionBar.kt:49` `ViewSelectActionBarBinding` 委托；多选操作条，`HighlightFragment` / 列表旧壳仍在用 |
| 21 | `view_tab_layout.xml` | 保留（间接引用） | 被 `activity_chapter_list.xml:14` `app:contentLayout="@layout/view_tab_layout"` 挂载 |
| 22 | `view_title_bar.xml` | 保留 | `widget/TitleBar.kt:103` `inflate(context, R.layout.view_title_bar, this)` |
| 23 | `view_title_bar_dark.xml` | 保留 | `widget/TitleBar.kt:102` `inflate(context, R.layout.view_title_bar_dark, this)` |
| 24 | `view_toast.xml` | 保留 | `utils/ToastUtils.kt:32` `ViewToastBinding.inflate(layoutInflater)`；新侧 `components/InkToast.kt` 已就位，切换随 Toast 工具批次 |

### 2.2 fragment_（9 件）

| # | 布局 | 判定 | 依据 / 承接口径 |
| --- | --- | --- | --- |
| 1 | `fragment_bookmark.xml` | 保留 | `ui/book/toc/BookmarkFragment.kt:30` `VMBaseFragment<TocViewModel>(R.layout.fragment_bookmark)`；`HighlightFragment.kt:50` 共享同一布局；`:34`/`:55` `FragmentBookmarkBinding::bind` |
| 2 | `fragment_chapter_list.xml` | 保留 | `ui/book/toc/ChapterListFragment.kt:52` `VMBaseFragment<TocViewModel>(R.layout.fragment_chapter_list)`；`:57` `FragmentChapterListBinding::bind` |
| 3 | `fragment_explore.xml` | 保留 | `ui/main/explore/ExploreFragment.kt:76` `VMBaseFragment<ExploreViewModel>(R.layout.fragment_explore)`；`:89` `FragmentExploreBinding::bind`；`HomeFastScrollerContractTest.kt:17` 解析该 XML |
| 4 | `fragment_explore_ink.xml` | 保留 | `ui/main/explore/ExploreInkFragment.kt:44` `BaseFragment(R.layout.fragment_explore_ink)`；`:52` `FragmentExploreInkBinding::bind`；壳内已内嵌 ComposeView |
| 5 | `fragment_my_config.xml` | 保留 | `ui/main/my/MyFragment.kt:49` `BaseFragment(R.layout.fragment_my_config)`；`:59` `FragmentMyConfigBinding::bind` |
| 6 | `fragment_my_ink.xml` | 保留 | `ui/main/my/MyInkFragment.kt:44` `BaseFragment(R.layout.fragment_my_ink)`；`:52` `FragmentMyInkBinding::bind` |
| 7 | `fragment_rss.xml` | **删除（孤儿）** | 全仓零引用；旧 `RecyclerViewAtPager2` + `item_rss` + `view_search` 组合壳，RSS 主页已由 Compose 链路承接 |
| 8 | `fragment_rss_articles.xml` | **删除（孤儿）** | `ui/rss/article/RssArticlesFragment.kt:39` KDoc 明示「旧 XML 布局已不 inflate：onCreateView 直接挂 ComposeView，基类构造传 0 占位」；无 `FragmentRssArticlesBinding` |
| 9 | `fragment_web_view_login.xml` | 保留 | `ui/login/WebViewLoginFragment.kt:44` `BaseFragment(R.layout.fragment_web_view_login)`；`:46` `FragmentWebViewLoginBinding::bind`；`SourceLoginWebViewLayoutTest.kt:12` 解析该 XML |

### 2.3 popup_（4 件）

| # | 布局 | 判定 | 依据 / 承接口径 |
| --- | --- | --- | --- |
| 1 | `popup_action.xml` | 保留 | `widget/PopupAction.kt:37` `PopupActionBinding.inflate(...)`；共享纵向动作弹窗底座，`ItemPopupActionBinding` 条目仍在用 |
| 2 | `popup_action_menu.xml` | **删除（孤儿）** | `widget/PopupActionMenu.kt` 为 `PopupActionMenuBuilder` 纯构建器类，不 inflate 本 XML；全仓无 `PopupActionMenuBinding`、无 `R.layout.popup_action_menu` |
| 3 | `popup_keyboard_tool.xml` | 保留 | `widget/keyboard/KeyboardToolPop.kt:56` `PopupKeyboardToolBinding.inflate(...)` |
| 4 | `popup_seek_bar.xml` | 保留 | `ui/book/audio/SliderPopup.kt:26` `PopupSeekBarBinding.inflate(...)`；音频滑杆弹窗 |

### 2.4 switch_（3 件）

| # | 布局 | 判定 | 依据 / 承接口径 |
| --- | --- | --- | --- |
| 1 | `switch_episode_video_dialog.xml` | 保留 | `help/gsyVideo/ChoiceEpisodeDialog.kt:51` `inflater.inflate(R.layout.switch_episode_video_dialog, null)`；选集弹窗 |
| 2 | `switch_speed_video_dialog.xml` | 保留 | `help/gsyVideo/ChoiceSpeedDialog.kt:48` `inflater.inflate(R.layout.switch_speed_video_dialog, null)`；倍速弹窗 |
| 3 | `switch_video_dialog_item.xml` | 保留 | `help/gsyVideo/SwitchVideoAdapter.kt:19` `.inflate(R.layout.switch_video_dialog_item, parent, false)`；弹窗条目 |

### 2.5 video_layout_（3 件）

| # | 布局 | 判定 | 依据 / 承接口径 |
| --- | --- | --- | --- |
| 1 | `video_layout_controller.xml` | 保留 | `help/gsyVideo/VideoPlayer.kt:57` `else R.layout.video_layout_controller`；播放器普通态控制壳 |
| 2 | `video_layout_controller_full.xml` | 保留 | `help/gsyVideo/VideoPlayer.kt:56` `R.layout.video_layout_controller_full`；播放器全屏态控制壳 |
| 3 | `video_layout_floating.xml` | 保留 | `help/gsyVideo/FloatingPlayer.kt:43` `return R.layout.video_layout_floating`；悬浮窗壳 |

---

## 三、改动面

main 树 → `integ/AV` 树，本批仅两类变更：

1. **删除孤儿布局 XML（15 件）**：
   - A 批 8 件：`activity_book_read.xml`、`activity_manga.xml`、`activity_place_map.xml`、`activity_rss_artivles.xml`、`activity_rss_favorites.xml`、`activity_rss_read.xml`、`activity_rss_source.xml`、`activity_rule_sub.xml`
   - B 批 7 件：`view_manga_menu.xml`、`view_search_menu.xml`、`view_read_menu.xml`、`view_read_aloud_float_bar.xml`、`popup_action_menu.xml`、`fragment_rss.xml`、`fragment_rss_articles.xml`
2. **新增快照帧 1 件**：`screenshot/src/test/java/io/legado/app/ci/screenshot/ActivityAndViewSnapshotPartA.kt`（`rssSourceEditShellEmpty` 用例，灌空源 + 空回调，对齐 `RssSourceEditShell(source, onSave, onPaste, onImport, onBack)` 签名）。
3. **新增本回执**：`docs/研究/接线/接线-AV.md`。

未改动：任何 Kotlin/Java 源码、Manifest、菜单 XML、item / dialog / screen / sheet 批次文件、测试断言与既有快照基线；`layout-land/` 四件（`activity_audio_play.xml`、`activity_book_info.xml`、`item_rss_article_3.xml`、`view_book_intro.xml`）均属保留面，未动。未新建 `ActivityAndViewSnapshotPartB.kt`：本批无第二组新转 Compose 界面，不单立空帧文件。

## 四、形参与组件契约自查

- 本批未新增任何 Compose 函数 / 状态数据类；不存在「内容体传入 Context / ViewModel / SharedPreferences / Room / Bitmap」的新增面。
- 既有新侧 Screen（`RssFavoritesScreen`、`RssSourceDebugScreen`、`RssSourceEditShell`、`HighlightRuleScreen` 等）形参口径由其各自批次验收；本批未改签名。
- 保留面旧壳的 ViewBinding 委托仅出现在 Activity / Fragment 壳层；壳内旧视图不属于本批 Compose 化范围，待宿主重写批次按「状态数据类 + 回调 lambda」口径迁移。
- 颜色 / 圆角 / 时长：本批无新绘制定义；新侧既有组件色值取自 `components/ComponentPalette.kt`（12 色 token + 覆盖透明度 + 时长 / 弹簧 / 尺寸常数），未在他处另造色值。

## 五、二阶 / 三阶影响推演

1. **Fragment → Screen 迁移对导航栈与返回行为**：本批保留的 7 个 Fragment 仍挂在主界面 ViewPager / 旧 Activity 上，返回栈与转场行为零变化。后续若把 `fragment_explore` / `fragment_my_*` 迁成 Compose Screen，需注意：旧 Fragment 的 `MainFragmentInterface` 菜单项分发、`onResume` 刷新、`viewModel` 共享作用域要在 Screen 级承接；返回键拦截（搜索态 / 多选态）须由 Screen 回调重建，避免压栈后空白。
2. **删除孤儿 XML 的资源符号面**：15 件孤儿无任何 `R.layout` / Binding 符号引用，删除后 Databinding 不再生成对应 Binding 类；已复扫无 `getIdentifier` 按名动态取布局（现存 `getIdentifier` 仅用于状态栏 / 导航栏高度 dimen 与偏好图标 mipmap，与本批无关）。
3. **被 include 链保护的部件**：`view_error`、`view_loading` 经 `view_dynamic` 间接存活；`view_search`、`view_tab_layout` 经旧 Activity 布局 include 存活。删除任一直接宿主前必须先拆 include 链，本批已逐件标注。
4. **测试钉住项的后续收口顺序**：`activity_highlight_rule` / `activity_rss_source_debug` / `activity_rss_source_edit` 三件，须先由测试退役批次把 XML 文本断言改写为新 Screen 行为 / 代码静态断言，再删 XML；顺序颠倒会直接红测。
5. **旧部件独特绘制逻辑留存**：`view_fastscroller`（字母索引气泡 + 轨道）、`view_navigation_badge`（角标）、`view_detail_seek_bar`（刻度滑杆）三件的自绘几何尚未有 Compose 等价物；宿主迁移时应抽为 `Canvas` / `drawBehind`，不允许在切换时丢功能。
6. **阅读引擎边界**：`view_book_page` 及其 `PageView` 属排版引擎保留件，本批与后续换皮批次均不得拆除；本批删除的 `activity_book_read.xml` 仅为旧外壳，阅读正文渲染链路不受影响。
7. **无兼容层残留**：删除件未保留旧 XML 回退、未留占位 include；空目录不进 git 树。

## 六、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅按口径清临时索引文件 `idx-AV`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未碰 dialog / item / screen / sheet 批次文件；未改测试期望、未放宽断言、未加 `@Ignore`、未删测试；`verify.yml`、`build.gradle` 未改。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-AV` → `rm -f` 索引 → `git read-tree main` → 15 件 `update-index --force-remove` → 回执 `hash-object -w` + `update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree` → `git commit-tree $T -p <main>` → `git update-ref refs/heads/integ/AV $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only main refs/heads/integ/AV`。
