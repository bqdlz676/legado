# 接线 ACR：18 个 activity_*.xml 逐件处置（切 Compose / 孤儿删除 / 钉住保留）

## 概览

- 开工基线：派单锚点 `173be4947`；组装时点 `git rev-parse main` 实测 = `b8d50e2362f3dfc5d166f514dabf275fd9954c83`（ACR 提交单父即该 main；其后 main 并发推进 S1G / RDS / DXR / ADPM / VXR，本批处置面已按组装时点 main 复扫复核）。
- 交付引用：`refs/heads/integ/ACR`，单父提交 `commit-tree -p <main>`。
- 处置口径：A 新屏已有（宿主 main 已是 Compose 壳）→ 摘旧壳、删孤儿 XML；B 旧壳在用 → 保留并逐条核对旧行为；C 孤儿 → 四条件全零后删。被遗留契约测试按 XML 文本钉住的件，condition④ 未过，本批不改测试源码、不放宽断言、不删断言，列入测试退役批次。
- 基线计数（当前 main 实测）：`activity_*.xml` 18 件；`setContentView` 文件 21；`viewBinding(` 委托文件 71。
- 本批树变更：删除孤儿 XML 3 件；新增本回执 1 件。未改任何 Kotlin/Manifest/菜单/测试源码。

## 判定口径（四条全查，对齐 AV / X121 死壳甄别）

一件布局判「可安全删除」需同时满足：① 全仓 Kotlin/Java 无 `R.layout.<name>`、无 `<Name>Binding` 委托、无 `inflate` 装配；② 其他 XML 无 `@layout/<name>` include；③ `AndroidManifest.xml` 无布局级引用；④ `app/src/test`、`app/src/androidTest` 无源码文本契约读取 / 反射加载。注释 / KDoc 中提及旧布局名不计功能引用。

复扫命令（锁 main 树）：

```
git grep -n "activity_<name>" <main> -- app/src/main/java app/src/main/res app/src/main/AndroidManifest.xml app/src/test app/src/androidTest
git grep -n "@layout/activity_<name>" <main> -- app/src/main/res
```

---

## 一、逐条台账（18 件）

### 1. `activity_all_bookmark.xml` —— A 新屏已有，孤儿删除

- 宿主：`app/src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkActivity.kt`。
- 宿主现状：`VMBaseActivity<ViewBinding, AllBookmarkViewModel>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { AllBookmarkScreen(...) }`；类内无 `ActivityAllBookmarkBinding`、无 `setContentView`、无 findViewById 链。
- 切法：宿主 main 已是 Compose 壳，旧 Binding 全摘；旧 XML 四扫全零，随本批删除。
- 旧行为核对（Compose 壳已等价承接）：书签流 `appDb.bookmarkDao.flowAll()` 收集到 `bookmarksState`；导出契约 `exportDir`（requestCode 1 导出 / 2 导出 MD）；行点击 `onItemClick` 经 `bookDao.getBook` 判空后跳转 `startActivityForBook` 或弹 `BookmarkDialog`；长按 `onItemLongClick` 弹 `BookmarkDialog`；返回键走 `onBackPressedDispatcher.onBackPressed()`。
- 删件四扫：① `ActivityAllBookmarkBinding` main 引用 0；无 `R.layout.activity_all_bookmark`、无 inflate；② res 无 `@layout/activity_all_bookmark` include；③ Manifest 无布局引用；④ test/androidTest 零文本契约。
- 钉住测试：无。

### 2. `activity_arrange_book.xml` —— A 新屏已有，孤儿删除

- 宿主：`app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageActivity.kt`。
- 宿主现状：`VMBaseActivity<ViewBinding, BookshelfManageViewModel>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { BookshelfManageScreen(...) }`；无 `ActivityArrangeBookBinding`。
- 切法：宿主 main 已是 Compose 壳；旧 XML 四扫全零，删除。
- 旧行为核对（Compose 壳承接）：分组/多选/批量换源/批量分组/批量删除/启停更新/清缓存/封面持久化与恢复/区间全选/目录更新/更新任务创建；选择集 `SelectionState<Book>`；请求码 `groupRequestCode=22`、`addToGroupRequestCode=34`、`removeToGroupRequestCode=42`、`adapterGroupRequestCode=12`；导出契约 `exportDir`；`waitDialog`；回调 `SourcePickerDialog.Callback`、`GroupSelectDialog.CallBack`。
- 删件四扫：① `ActivityArrangeBookBinding` main 引用 0；② include=0；③ Manifest 无；④ test=0。
- 钉住测试：无。

### 3. `activity_person_detail.xml` —— A 新屏已有，孤儿删除

- 宿主：`app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt`。
- 宿主现状：`AppCompatActivity`，`onCreate` 内 `setContentView(ComposeView(this).apply { setContent { PersonDetailScreen(...) } })`；无旧 Binding。
- 切法：宿主 main 已是 Compose 壳；旧 XML 四扫全零，删除。唯一 java 命中为类 KDoc 注释（明示旧 XML 已拆除），按口径不计功能引用。
- 旧行为核对（Compose 壳承接）：Intent 解析 name/personId；`HanConv.ensureLoaded` / `Chronology.ensureLoaded` 预热；`onNewIntent`（Manifest singleTop 栈顶复用，先 `setIntent` 再整页重建）；回填协程轮次号防旧结果覆盖；档案 / 别名 / 同名分组 / 出场摘要 / 同章同现五块；图谱邻居 / 可达路径；返回 `finish()`。
- 删件四扫：① 无 setContentView/Binding/inflate；② include=0；③ Manifest 无布局引用；④ test/androidTest 零文本契约。
- 钉住测试：无。

### 4. `activity_book_info_edit.xml` —— A 新屏已有，测试钉住，暂留待退役

- 宿主：`app/src/main/java/io/legado/app/ui/book/info/edit/BookInfoEditActivity.kt`。
- 宿主现状：`VMBaseActivity<ViewBinding, BookInfoEditViewModel>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { BookInfoEditScreen(...) }`；无旧 Binding。
- 切法：宿主已 Compose；XML 因 condition④ 被测试钉住，本批保留，待断言指针迁到 `BookInfoEditScreen` 后再删。
- 旧行为核对（Compose 壳承接）：`bookData` 回填；保存结果 `setResult(RESULT_OK)` + `finish()`；选封面 `selectCover` 契约（IMAGE）；`ChangeCoverDialog`；封面落盘 IO；表单态（书名/作者/类型/封面 URL/简介）双向绑定。
- 删件四扫：① `ActivityBookInfoEditBinding` main 引用 0；② include=0；③ Manifest 无；④ **未过**：`app/src/test/java/io/legado/app/ui/book/info/edit/BookInfoEditLayoutTest.kt:132` `LAYOUT_PATH` 解析旧 XML。
- 钉住测试：`BookInfoEditLayoutTest` 两用例——滚动视口有界（标题栏/滚动容器/封面/书名/作者/类型/封面 URL/选封面/换封面/刷新封面/简介均随表单滚动）、封面头与动作约束宽度（三动作等分、maxLines、minHeight、gravity）。退役步骤：改指 `BookInfoEditScreen` 源契约（`CoverPane` / `TypeChips` / 字段回调绑定），再删 XML。

### 5. `activity_highlight_rule.xml` —— A 新屏已有，测试钉住，暂留待退役

- 宿主：`app/src/main/java/io/legado/app/ui/highlight/HighlightRuleActivity.kt`。
- 宿主现状：`VMBaseActivity<ViewBinding, HighlightRuleViewModel>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { HighlightRuleScreen(...) }`；无旧 Binding。
- 切法：宿主已 Compose；XML condition④ 未过，保留待退役。
- 旧行为核对（Compose 壳承接）：规则流收集；导入 / 导出契约；分组管理 / 分组过滤；多选切换；置顶 / 置底 / 编辑；导入导出对话框；选择集本地维护。
- 删件四扫：① `ActivityHighlightRuleBinding` main 引用 0；② include=0；③ Manifest 无；④ **未过**：`app/src/test/java/io/legado/app/ui/highlight/HighlightRuleUiContractTest.kt:61` `parseXml("src/main/res/layout/activity_highlight_rule.xml")`。
- 钉住测试：`HighlightRuleUiContractTest.rule list has empty state and row actions`——断言 `tv_empty_msg`、`select_action_bar`；同用例另解析 `item_highlight_rule.xml`（`cb_name`/`swt_enabled`/`iv_edit`/`iv_menu_more`）与 `menu/highlight_rule.xml`（`menu_import_local`/`menu_export_all`）。退役步骤：改指 `HighlightRuleScreen`（空态槽 / `SelectionBar` / `RuleRow` 动作槽）+ Activity 回调接线静态断言。

### 6. `activity_rss_source_debug.xml` —— A 新屏已有，测试钉住，暂留待退役

- 宿主：`app/src/main/java/io/legado/app/ui/rss/source/debug/RssSourceDebugActivity.kt`。
- 宿主现状：`VMBaseActivity<ViewBinding, RssSourceDebugModel>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { RssSourceDebugScreen(...) }`；无旧 Binding。
- 切法：宿主已 Compose；XML condition④ 未过，保留待退役。
- 旧行为核对（Compose 壳承接）：`initData(key)`；调试日志流；我的 / 系统 / 分类三入口调试；分类长按选择；源码弹窗；帮助面板 / 空态 / 加载态单向状态流。
- 删件四扫：① `ActivityRssSourceDebugBinding` main 引用 0；② include=0；③ Manifest 无；④ **未过**：`app/src/test/java/io/legado/app/ui/source/SourceImmersiveBackgroundTest.kt:147` `val layout = "activity_rss_source_debug.xml"`。
- 钉住测试：`SourceImmersiveBackgroundTest.debugHelpBackgroundBelongsToScrollablePanel`——断言 `help` 背景 `@color/background`、单子节点无背景属性。退役步骤：改指 `RssSourceDebugScreen` `HelpPanel` 背景令牌 `ComponentTokens.bgSurface` + 日志 / 空态 / 加载分支静态断言。

### 7. `activity_rss_source_edit.xml` —— A 新屏已有，测试钉住，暂留待退役

- 宿主：`app/src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditActivity.kt`。
- 宿主现状：`BaseActivity<ViewBinding>()`，`isComposeContentView = true`，`renderCompose()` 内 `setContent { RssSourceEditShell(...) }`；无旧 Binding。
- 切法：宿主已 Compose；XML condition④ 未过，保留待退役。
- 旧行为核对（Compose 壳承接）：`initData(intent)`；源加载 / 粘贴 / 二维码导入 / 落库；返回回调 `finish()`；QR 结果契约 `qrCodeResult`。
- 删件四扫：① `ActivityRssSourceEditBinding` main 引用 0；② include=0；③ Manifest 无；④ **未过**：`app/src/test/java/io/legado/app/ui/rss/source/edit/RssSourceEditLayoutTest.kt:183` `LAYOUT_PATH` 解析旧 XML。
- 钉住测试：`RssSourceEditLayoutTest` 三用例——紧凑选项卡卡片 + 可访问头部、四开关折叠在内容内、类型选择器位于折叠卡片外。退役步骤：改指 `RssSourceEditShell` `FormSection` / `FormField` / `EnabledToggle` 源契约。

### 8. `activity_audio_play.xml` —— B 旧壳在用，保留（播放器表面保留）

- 宿主：`app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt`。
- 判定：B。旧壳仍由 `ActivityAudioPlayBinding` 委托装配；音频播放服务表面属播放器内核，本轮只清 UI 壳口径下不动内核，未转 Compose。
- 旧行为核对（保留面，后续 Compose 化须逐项承接）：返回 `onBackPressedDispatcher.addCallback { finish() }`；`onNewIntent`；契约 `tocActivityResult(TocActivityResult)`、`BookSourceEditActivity(StartActivityContract)`、`audioCacheDirSelect(HandleFileContract)`；菜单 `audio_play`（`onCompatCreateOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）；滑杆 `onProgressChanged` / `onStartTrackingTouch` / `onStopTrackingTouch`；播放点击回调；`onDestroy`；定时休眠 `onSleepTimerMinute` / `onSleepTimerChapter`。
- 钉住测试：`AudioPlayLayoutTest.kt:16/17/44/45`、`AudioPlayLayoutContractTest.kt:11`（竖屏 + `layout-land/activity_audio_play.xml` 横屏 XML 文本契约；横屏变体同属保留面）。

### 9. `activity_book_info.xml` —— B 旧壳在用，保留

- 宿主：`app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt`。
- 判定：B。旧壳 `ActivityBookInfoBinding` 委托装配（内含 ink 镜像持有态）；未转 Compose。
- 旧行为核对（保留面）：契约 `tocActivityResult` / `localBookTreeSelect` / `readBookResult` / `infoEditResult` / `editSourceResult`；菜单 `book_info`；`onMenuOpened`；`PooledWebView` + `CustomWebViewClient`（页面开始 / 结束 / 按钮点击）；封面 / 简介折叠 / 目录行 / 书架 / 分组 / 类型行；前景闸 `ForegroundWebViewGate`。
- 钉住测试：`BookInfoIconLayoutTest.kt:57/58`、`BookInfoLoadingIndicatorTest.kt:190/191`、`BookInfoShelfActionStyleTest.kt:13/14`、`BookIntroCollapseTest.kt:80/81`、`widget/LabelsBarLayoutTest.kt:16/17`（含 `layout-land/activity_book_info.xml` 横屏变体）。

### 10. `activity_cache_book.xml` —— B 旧壳在用，保留

- 宿主：`app/src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt`。
- 判定：B。`ActivityCacheBookBinding` 委托装配。
- 旧行为核对（保留面）：导出目录契约 `exportDir(HandleFileContract)`；菜单 `book_cache`；`onPrepareOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`。
- 钉住测试：无。

### 11. `activity_chapter_list.xml` —— B 旧壳在用，保留

- 宿主：`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt`。
- 判定：B。`ActivityChapterListBinding` 委托装配；目录 / 书签 Fragment 槽仍由旧壳承载。
- 旧行为核对（保留面）：导出契约 `exportDir(HandleFileContract)`；`TabLayout` 选择 / 反选 / 重选监听；Fragment 恢复 / 销毁回调；菜单 `book_toc`；`SearchView` 查询提交 / 变化；目录正则弹窗 `onTocRegexDialogResult`。
- 钉住测试：`HighlightTocIntegrationTest.kt:54` `parseLayout("activity_chapter_list.xml")`。

### 12. `activity_code_edit.xml` —— B 旧壳在用，保留（WebView 安全编辑器表面）

- 宿主：`app/src/main/java/io/legado/app/ui/code/CodeEditActivity.kt`。
- 判定：B。`ActivityCodeEditBinding` 委托装配；安全编辑器为本地生成文档的 WebView 表面。
- 旧行为核对（保留面）：`safeEditor` WebView；返回 `addCallback`；`onSaveInstanceState` / `onDestroy`；菜单 `code_edit_activity` / `onPrepareOptionsMenu`；帮助动作 `onHelpActionSelect`；CURL 分析插入 `onCurlAnalyzeUrlInsert`；撤销 / 重做回调。
- 钉住测试：`SafeEditorResultCodecTest.kt:117` 解析旧 XML。

### 13. `activity_import_book.xml` —— B 旧壳基类在用，保留

- 宿主：`app/src/main/java/io/legado/app/ui/book/import/BaseImportBookActivity.kt`（抽象基类）。
- 判定：B。基类 `ActivityImportBookBinding` 委托装配；子类 `local/ImportBookActivity` 已 Compose `ImportBookInkScreen`，`remote/RemoteBookActivity` 仍旧壳。基类 XML 与 binding 在 remote 子类仍活，不得随 local 壳一并拆。
- 旧行为核对（保留面）：本地书目录选件契约 `localBookTreeSelect(HandleFileContract)`；`onCreate` `initSearchView`；`SearchView` 查询提交 / 变化；抽象 `onSearchTextChange`。
- 钉住测试：无（本 XML 无测试文本契约）。

### 14. `activity_qrcode_capture.xml` —— B 旧壳在用，保留（扫码表面）

- 宿主：`app/src/main/java/io/legado/app/ui/qrcode/QrCodeActivity.kt`。
- 判定：B。`ActivityQrcodeCaptureBinding` 委托装配；扫码预览表面保留。
- 旧行为核对（保留面）：选图契约 `selectQrImage(HandleFileContract)`；菜单 `qr_code_scan`；`onScanResultCallback` 扫码结果回传。
- 钉住测试：无。

### 15. `activity_source_login.xml` —— B 旧壳活链，保留

- 宿主：`app/src/main/java/io/legado/app/ui/login/SourceLoginActivity.kt`。
- 判定：B。`ActivitySourceLoginBinding` 委托装配；活链依赖 `fragment_web_view_login.xml`。
- 旧行为核对（保留面）：`initData(intent, success, error)`；无登录表单分支 `replace(R.id.fl_fragment, WebViewLoginFragment(), "webViewLogin")`；有表单分支 `showDialogFragment<SourceLoginDialog>()`；error 分支 `finish()`。
- 关联：`fragment_web_view_login.xml` 由 `WebViewLoginFragment` 旧壳装配，`SourceLoginWebViewLayoutTest` 钉该 fragment XML（非本 activity XML）；TR2 单回执未见交付，本批无冲突改动。
- 钉住测试：本 XML 无；钉住点在 fragment XML。

### 16. `activity_txt_toc_rule.xml` —— B 旧壳在用，保留

- 宿主：`app/src/main/java/io/legado/app/ui/book/toc/rule/TxtTocRuleActivity.kt`。
- 判定：B。`ActivityTxtTocRuleBinding` 委托装配。
- 旧行为核对（保留面）：契约 `qrCodeResult(QrCodeResult)` / `importDoc` / `exportResult(HandleFileContract)`；`onResume` / `onPause`；菜单 `txt_toc_rule` + 多选条 `txt_toc_rule_sel`；`SearchView` 查询；选择条主动作 `onClickSelectBarMainAction`；`onMenuItemClick`。
- 钉住测试：无。

### 17. `activity_video_player.xml` —— B 旧壳在用，保留（gsy 播放器内核保留）

- 宿主：`app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt`。
- 判定：B。`ActivityVideoPlayerBinding` 委托装配；只清 UI 壳口径下播放器内核（gsyVideo 表面）保留。
- 旧行为核对（保留面）：`playerView = binding.playerView`；契约 `BookSourceEdit` / `RssSourceEdit(StartActivityContract)`、`tocActivityResult(TocActivityResult)`；返回 `addCallback`；`setupPlayerView()`；`onConfigurationChanged`；`onPrepared` 回调；菜单 `video_play` / `onPrepareOptionsMenu` / `onMenuOpened`；`PooledWebView` + `CustomWebViewClient`；`onStart`。
- 钉住测试：无。

### 18. `activity_web_view.xml` —— B 旧壳在用，保留

- 宿主：`app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt`。
- 判定：B。`ActivityWebViewBinding` 委托装配。
- 旧行为核对（保留面）：存图契约 `saveImage(HandleFileContract)`；`WebViewPool.acquire` / `PooledWebView` 装入 `webViewContainer`；前台闸 `ForegroundWebViewGate`；`WebChromeClient.CustomViewCallback`；返回 `addCallback`（多级历史 / 全屏回退）；菜单 `web_view` / `onPrepareOptionsMenu`；`onPause` / `onResume` / `onDestroy`；进度回调。
- 钉住测试：无。

---

## 二、处置汇总

- **A 类 · 宿主 main 已是 Compose（7 件）**：
  - 孤儿删除（四扫全零，3 件）：`activity_all_bookmark.xml`、`activity_arrange_book.xml`、`activity_person_detail.xml`。
  - 测试钉住暂留（4 件）：`activity_book_info_edit.xml`、`activity_highlight_rule.xml`、`activity_rss_source_debug.xml`、`activity_rss_source_edit.xml`。
- **B 类 · 旧壳在用保留（11 件）**：`activity_audio_play`、`activity_book_info`、`activity_cache_book`、`activity_chapter_list`、`activity_code_edit`、`activity_import_book`、`activity_qrcode_capture`、`activity_source_login`、`activity_txt_toc_rule`、`activity_video_player`、`activity_web_view`。
- **C 类 · 纯孤儿**：本批 18 件中无「宿主已 Compose 之外的纯孤儿」；3 件删除件均为 A 类宿主切换后的残留 XML。

## 三、二阶 / 三阶影响推演

1. **删除残留 XML 不产生双轨**：3 件宿主 main 已是 Compose 壳，旧 Binding 类 main 引用 0；删除后 Databinding 不再生成对应 Binding 类；复扫无 `getIdentifier` 按名动态取布局（现存 `getIdentifier` 仅用于状态栏 / 导航栏高度 dimen 与偏好图标 mipmap、编辑器 dimen，与本批无关）。
2. **钉住件退役顺序风险**：4 件被测试钉住的 Compose 宿主，必须先由测试退役批次把 XML 文本断言改写为新 Screen 行为 / 静态源契约断言，再删 XML；顺序颠倒会直接红测。本批未动测试源码。
3. **B 壳后续 Compose 化承接清单**：逐件迁移时须等价承接 ActivityResult 契约（文件选 / 目录树 / 目录 / 换源 / 二维码 / 阅读回传 / 源编辑）、菜单与多选操作条、返回键拦截（含多级历史 / 全屏 / 目录回退）、`onResume` / `onPause` / `onDestroy` / `onNewIntent` / `onConfigurationChanged` / `onSaveInstanceState` 生命周期，以及播放器 / WebView 表面与前台闸。
4. **import 基类双子类分叉**：local 已 Compose、remote 仍旧壳；基类 XML 与 binding 在 remote 仍活，后续不得按 local 壳口径整体拆除；拆基类前须先迁 remote 子类。
5. **source_login 活链耦合**：`SourceLoginActivity` 的无表单分支强依赖 `fragment_web_view_login.xml`；该 fragment 退役须与 `SourceLoginActivity` 壳 Compose 化同批进行，避免容器 id 悬空。
6. **横屏变体保留面**：`layout-land/activity_audio_play.xml`、`layout-land/activity_book_info.xml` 属保留 B 壳面，本轮未动；后续横屏 Compose 化时同步处置。
7. **无兼容层残留**：删除件未保留旧 XML 回退、未留占位 include；空目录不进 git 树。

## 四、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 工作树 `rm`（`rm -f` 仅按口径清临时索引文件 `idx-ACR`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未改 Kotlin/Java 源码、Manifest、菜单 XML、item/dialog/screen/sheet 批次文件；未删测试断言、未 `@Ignore`、未放宽断言；未改 `verify.yml` / `build.gradle`；未动排版引擎（`PageView` / `ViewBookPageBinding` 等引擎保留件不在本批删除面）。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-ACR` → `rm -f` 索引 → `git read-tree <main>` → 3 件 `update-index --force-remove` → 回执 `hash-object -w` + `update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree` → `git commit-tree $T -p <main>`（单父）→ `git update-ref refs/heads/integ/ACR $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only <main> refs/heads/integ/ACR`。
