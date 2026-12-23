# 接线 ACP：11 件 B 类 activity 旧壳 Compose 化台账（ACR 台账承接）

## 概览

- 开工基线：`git rev-parse main` 实测 = `30a089e15cfc9a2893836fdef5e55e60c5dbb3be`（ACP 提交单父即该 main）。
- 上游台账：`docs/研究/接线/接线-ACR.md`。ACR 判定 18 件 `activity_*.xml`：删 3 孤儿、4 件测试钉住暂留、11 件旧壳在用（B 类）保留。本单承接这 11 件，逐条核对旧行为、契约、生命周期、返回键、菜单 / 多选条与保留面，规定后续 Compose 化承接口径。
- 交付引用：`refs/heads/integ/ACP`，单父提交 `commit-tree -p <main>`；索引口径 `GIT_INDEX_FILE=docs/研究/接线/工作区/idx-ACP`，`rm -f` 临时索引 → `git read-tree <main>` → 差异面 `git -c core.quotePath=false diff --name-only $(git merge-base <main> <theirs>) <theirs>` → 逐件 `B=$(git rev-parse '<theirs>:<path>')` → `git update-index --add --cacheinfo 100644,$B,"<path>"`（删除件 `--force-remove`）→ `git write-tree` → `git commit-tree $T -p <main> -m "..."`（只给一个父）→ `git update-ref refs/heads/integ/ACP $C`。
- 本批树变更：仅新增本回执 1 件；未改任何 Kotlin/Manifest/菜单/测试源码。

## 判定与四扫口径（对齐 ACR / AV / X121）

一件布局判「可安全删除」需同时满足：① 全仓 Kotlin/Java 无 `R.layout.<name>`、无 `<Name>Binding` 委托、无 `inflate` 装配；② 其他 XML 无 `@layout/<name>` include；③ `AndroidManifest.xml` 无布局级引用（仅类名入口不算）；④ `app/src/test`、`app/src/androidTest` 无源码文本契约读取 / 反射加载。**只要被测试按 XML 文本解析，即入「测试钉住」，不许判死，不删断言、不 `@Ignore`、不放宽。**

复扫命令（锁 main 树）：

```
git grep -n "activity_<name>" <main> -- app/src/main/java app/src/main/res app/src/main/AndroidManifest.xml app/src/test app/src/androidTest
git grep -n "@layout/activity_<name>" <main> -- app/src/main/res
```

---

## 一、11 件逐条台账

### 1. `activity_audio_play.xml` —— 音频播放页（播放器内核保留，只清 UI 壳）

- 宿主：`app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt`。
- 现状：`VMBaseActivity<ActivityAudioPlayBinding, AudioPlayViewModel>(toolBarTheme = Theme.Dark)`，`binding by viewBinding(ActivityAudioPlayBinding::inflate)` 委托装配；旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口（`isComposeContentView = true` + `renderCompose()` 内 `setContent { AudioPlayScreen(...) }`，泛型 `ViewBinding`，摘 `ActivityAudioPlayBinding` 委托）；**播放器内核（AudioPlay 服务 / 播放状态机）不动**。LyricViewX、滑杆、封面、控制按钮、调速 / 定时标签等原生表面在 Compose 内以 `AndroidView` 包裹，宿主持有视图引用与监听器；不硬改内核。
- 契约承接：`tocActivityResult(TocActivityResult)`（目录回传跳章）、`sourceEditResult(StartActivityContract(BookSourceEditActivity))`（换源编辑回传）、`audioCacheDirSelect(HandleFileContract)`（音频缓存目录选择，含可用性校验与挂起动作）。
- 生命周期：`onNewIntent`（singleTop 栈顶复用，先 `setIntent` 再按 bookUrl 判复用 / 重 init）；`onDestroy`（非 PLAY 态停播 + `AudioPlay.unregister(this)`）；`observeLiveBus`（MEDIA_BUTTON / AUDIO_STATE / AUDIO_SUB_TITLE / AUDIO_SIZE / AUDIO_PROGRESS / AUDIO_BUFFER_PROGRESS / AUDIO_SPEED / AUDIO_DS / AUDIO_CHAPTER_STOP）。
- 返回键 / 菜单 / 多选条：返回 `onBackPressedDispatcher.addCallback { finish() }`；菜单 `audio_play`（`onCompatCreateOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）；滑杆 `onProgressChanged` / `onStartTrackingTouch` / `onStopTrackingTouch`；播放点击 / 长按停播；定时休眠 `onSleepTimerMinute` / `onSleepTimerChapter`；`upLoading(loading)`。
- 保留面：`layout-land/activity_audio_play.xml` 横屏变体同属保留面，本轮未动；音频播放服务内核、LyricViewX 原生控件。
- 删件四扫：① 宿主 `ActivityAudioPlayBinding` 委托 + `R.layout.activity_audio_play` 引用 1 处（宿主自身）；② res `@layout/activity_audio_play` include 0；③ Manifest 仅类名入口，无布局级引用；④ **未过（钉住）**：`AudioPlayLayoutTest.kt:16/17/44/45`、`AudioPlayLayoutContractTest.kt:11`（竖屏 + 横屏 XML 文本契约）。本 XML 保留，待断言指针迁到 `AudioPlayScreen` 后随测试退役批次删除。

### 2. `activity_book_info.xml` —— 书籍详情（已有 BookInfoInkScreen，切过去）

- 宿主：`app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt`。
- 现状：`VMBaseActivity<ActivityBookInfoBinding, BookInfoViewModel>(toolBarTheme = Theme.Dark, showOpenMenuIcon = false)`，`binding` 委托装配；内含 ink 镜像持有态。旧壳在用（B）。
- 既有承接屏：`app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt`（`BookInfoInkUi` 扁平状态 + `BookInfoInkLabels` 文案集 + `introHost` 插槽 + 30 余项点击回调）。
- 转法规定：宿主把 ViewModel / LiveData 折算成 `BookInfoInkUi`，文案走 `BookInfoInkLabels`，业务回调（换源 / 目录 / 分组 / 类型 / 简介折叠 / 阅读 / 书架 / 刷新 / 自定义按钮 / 编辑 / 分享 / 上传 / 更新任务 / 登录 / 置顶 / 变量 / 复制链接 / 可更新 / 拆章 / 删除提醒 / 清缓存 / 日志）回挂 Activity；富文本简介（HTML / Markdown / WebView）仍由 Activity 侧旧容器经 `introHost` 插槽挂进 Compose。摘 `ActivityBookInfoBinding` 委托。
- 契约承接：`tocActivityResult(TocActivityResult)`（目录回传，含高亮标题长度 / 锚点回传；空结果且未入架则 `delBook()`）；`localBookTreeSelect(HandleFileContract)`（选书籍保存目录）；`readBookResult(StartActivityForResult)`（阅读回传，RESULT_OK 入架 / RESULT_DELETED 删除）；`infoEditResult(StartActivityContract(BookInfoEditActivity))`；`editSourceResult(StartActivityContract(BookSourceEditActivity))`（CANCELED 直接返回，否则回刷源与书）。
- 生命周期：`observeLiveBus`（actionLive 选目录、`REFRESH_BOOK_INFO` 事件刷新）；`onStart` / `onStop`（GlideImageGetter 启停）；`onDestroy`（简介渲染协程取消、WebView 归还、Getter 清理）。
- 返回键 / 菜单 / 多选条：菜单 `book_info`（`onCompatCreateOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）；封面 / 简介折叠 / 目录行 / 书架 / 分组 / 类型行点击；`WaitDialog` 加载态；`PooledWebView` + `ForegroundWebViewGate` 简介闸。
- 保留面：`layout-land/activity_book_info.xml` 横屏变体同属保留面。
- 删件四扫：① 宿主 `ActivityBookInfoBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ **未过（钉住）**：`BookInfoIconLayoutTest.kt:57/58`、`BookInfoLoadingIndicatorTest.kt:190/191`、`BookInfoShelfActionStyleTest.kt:13/14`、`BookIntroCollapseTest.kt:80/81`、`widget/LabelsBarLayoutTest.kt:16/17`（含横屏变体）。本 XML 保留，待测试退役批次删除。

### 3. `activity_cache_book.xml` —— 缓存管理页

- 宿主：`app/src/main/java/io/legado/app/ui/book/cache/CacheActivity.kt`。
- 现状：`VMBaseActivity<ActivityCacheBookBinding, CacheViewModel>`，`binding` 委托装配；`CacheAdapter.CallBack`。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；列表由 Compose 行组件承接（`CacheAdapter` 行通道已在 ADPM 批次迁 Compose，行渲染走新侧 `InfoRow` 动作槽 / 进度条）；选择集 / 分组态上提 Activity，Screen 只渲染与回传点击。摘 `ActivityCacheBookBinding` 委托。
- 契约承接：`exportDir(HandleFileContract)`（导出目录选择，requestCode 分流单本 / 全部 / 自定义导出）。
- 生命周期：`observeLiveBus`（upAdapterLiveData、EXPORT_BOOK / UP_DOWNLOAD / UP_DOWNLOAD_STATE / SAVE_CONTENT 事件）；无 `onResume/onPause/onDestroy` 覆写。
- 返回键 / 菜单 / 多选条：菜单 `book_cache`（`onCompatCreateOptionsMenu` / `onPrepareOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）；下载长按弹 `popupActionMenu`（续下 / 全下）；分组子菜单动态构建；行回调 `export(position)`、`exportProgress(bookUrl)`、`exportMsg(bookUrl)`。
- 保留面：缓存 / 下载服务内核、`CacheBook` 任务调度。
- 删件四扫：① 宿主 `ActivityCacheBookBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ test 0 文本契约。宿主 Compose 化、确认旧 Binding 类零引用后，本 XML 可按四扫删除。

### 4. `activity_chapter_list.xml` —— 目录页（Fragment 槽保留，不动 ChapterListAdapter）

- 宿主：`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt`。
- 现状：`VMBaseActivity<ActivityChapterListBinding, TocViewModel>`，`binding` 委托装配；`TxtTocRuleDialog.CallBack`。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；**目录 / 书签 / 高亮三个 Fragment 槽保留**（`ChapterListFragment` / `BookmarkFragment` / `HighlightFragment` 仍由旧壳 Fragment 承载），Compate 壳内以 FragmentContainerView / Tab 槽内嵌；**不动 `ChapterListAdapter`（Batch D 批次）**。摘 `ActivityChapterListBinding` 委托。
- 契约承接：`exportDir(HandleFileContract)`（书签导出 / 导出 MD，requestCode 1/2）。
- 生命周期：`onDestroy`（摘除批注弹窗离场收束 `Runnable`）；Fragment 恢复 / 销毁回调（`NoteDialogExitGate` 宿主闸镜像注册）；批注弹窗宿主级打开闸 `openHighlightNoteDialog`。
- 返回键 / 菜单 / 多选条：菜单 `book_toc`（`onCompatCreateOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）；`SearchView` 查询提交 / 变化；`TabLayout` 选择 / 反选 / 重选监听；目录正则弹窗 `onTocRegexDialogResult`；菜单分组可见性随页签与 `isLocalTxt` 切换；翻转 / 展开 / 替换 / 字数 / 拆章等勾选态回读。
- 保留面：三 Fragment 及其 Adapter；批注弹窗闸体系。
- 删件四扫：① 宿主 `ActivityChapterListBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ **未过（钉住）**：`HighlightTocIntegrationTest.kt:54` `parseLayout("activity_chapter_list.xml")`。本 XML 保留，待测试退役批次删除。

### 5. `activity_code_edit.xml` —— 代码编辑页（编辑器表面 AndroidView 包裹）

- 宿主：`app/src/main/java/io/legado/app/ui/code/CodeEditActivity.kt`。
- 现状：`VMBaseActivity<ActivityCodeEditBinding, CodeEditViewModel>`，`binding` 委托装配；`KeyboardToolPop.CallBack` / `ChangeThemeDialog.CallBack` / `SettingsDialog.CallBack` / `CurlAnalyzeUrlDialog.Callback`。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；**编辑器表面（rosemoe `CodeEditor` 与安全编辑 WebView）以 `AndroidView` 包裹保留**，不硬改编辑器内核；搜索组 / 键盘工具弹层随原生表面保留。摘 `ActivityCodeEditBinding` 委托。
- 契约承接：无 ActivityResult 注册契约；结果经 `setResult(RESULT_OK, Intent)` 回传（`text` / `textFile` / `cursorPosition` / `resultAction`）。
- 生命周期：`onSaveInstanceState`（非安全编辑器回写草稿 + 持久化）；`onDestroy`（弹窗收起、搜索停止、editor release、安全 WebView 归还销毁、读挂起取消）。
- 返回键 / 菜单 / 多选条：返回 `onBackPressedDispatcher.addCallback`（文本动作窗未收起则先收起，否则 finish）；菜单 `code_edit_activity`（`onCompatCreateOptionsMenu` / `onPrepareOptionsMenu` / `onCompatOptionsItemSelected`）；帮助动作 `onHelpActionSelect`；CURL 分析插入 `onCurlAnalyzeUrlInsert`；撤销 / 重做回调；搜索 / 替换 / 正则 / 主题 / 配置 / 自动换行 / 格式化 / JS 语法检查 / 粘贴 / 分享等动作。
- 保留面：`CodeEditor` 内核、安全编辑 WebView 文档、键盘工具弹层。
- 删件四扫：① 宿主 `ActivityCodeEditBinding` 委托 1 处（binding 引用 10 站点）；② include 0；③ Manifest 仅类名入口；④ **未过（钉住）**：`SafeEditorResultCodecTest.kt:117` 解析旧 XML。本 XML 保留，待测试退役批次删除。

### 6. `activity_import_book.xml` —— 基类双子类分叉（local 已 Compose、remote 仍旧壳，基类 XML/binding 随 remote 保留）

- 宿主：基类 `app/src/main/java/io/legado/app/ui/book/import/BaseImportBookActivity.kt`（抽象）；子类 `local/ImportBookActivity.kt`、`remote/RemoteBookActivity.kt`。
- 现状：基类 `VMBaseActivity<ActivityImportBookBinding, VM>`，`final override val binding by viewBinding(ActivityImportBookBinding::inflate)`；`local/ImportBookActivity` 已 Compose `ImportBookInkScreen`（`ImportBookInkLabels` + 行回调），`remote/RemoteBookActivity` 仍旧壳。旧壳在用（B）。
- 分叉约束：**基类 XML 与 binding 在 remote 子类仍活，不得随 local 壳一并拆**。两条合规路线：① 基类一并 Compose 化，两子类都走 Compose 屏；② local 拆出基类，基类 XML/binding 仅随 remote 保留。拆基类前必须先迁 remote 子类。
- 契约承接：基类 `localBookTreeSelect(HandleFileContract)`（书籍保存目录选择，`setBookStorage()` 挂起回调）。
- 生命周期：基类 `onCreate` 内 `initSearchView()`；local 无额外覆写；remote 无额外覆写。
- 返回键 / 菜单 / 多选条：返回 `onBackPressedDispatcher.addCallback`（目录可回退则 `goBackDir()`，否则 finish）；菜单 `import_book`（local：选目录 / 排序 / 扫描目录 / 文件名规则 / 保存路径）、`book_remote`（remote：刷新 / 排序 / 服务器配置 / 帮助 / 日志）；`SearchView` 查询提交 / 变化，抽象 `onSearchTextChange`；`SelectActionBar` 多选条（全选 / 反选 / 主动作）。
- 保留面：remote 子类 `RemoteBookAdapter` / `RemoteBookAdapter.CallBack`、远程书架列表；基类目录树遍历 / 压缩包解析链。
- 删件四扫：① 基类 `ActivityImportBookBinding` 委托 1 处；② include 0；③ Manifest 仅 local/remote 两个类名入口；④ test 0 文本契约。**本 XML 本批保留**（remote 活链），待 remote 子类 Compose 化后再按四扫处置。

### 7. `activity_qrcode_capture.xml` —— 扫码页（相机预览面 AndroidView 保留）

- 宿主：`app/src/main/java/io/legado/app/ui/qrcode/QrCodeActivity.kt`。
- 现状：`BaseActivity<ActivityQrcodeCaptureBinding>(), ScanResultCallback`，`binding` 委托装配；`QrCodeFragment`（`BarcodeCameraScanFragment`）挂 `R.id.fl_content`。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；**相机预览面随 `QrCodeFragment` 原生表面保留**，Compate 壳内 FragmentContainerView 承载 Fragment；摘 `ActivityQrcodeCaptureBinding` 委托。
- 契约承接：`selectQrImage(HandleFileContract)`（相册选图解析二维码）。
- 生命周期：无 `onResume/onPause/onDestroy` 覆写；Fragment 由 FragmentManager 生命周期接管。
- 返回键 / 菜单 / 多选条：菜单 `qr_code_scan`（`onCompatCreateOptionsMenu` / `onCompatOptionsItemSelected`）；`action_choose_from_gallery` 走相册选图；`onScanResultCallback(Result?)` 回传 `result` 文本并 `setResult(RESULT_OK)` + `finish()`。
- 保留面：相机扫描 Fragment、zxing 解码链。
- 删件四扫：① 宿主 `ActivityQrcodeCaptureBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ test 0 文本契约。宿主 Compose 化后本 XML 可按四扫删除。

### 8. `activity_source_login.xml` —— 登录活链（保 fl_fragment 容器与 WebViewLoginFragment，fragment XML 不动）

- 宿主：`app/src/main/java/io/legado/app/ui/login/SourceLoginActivity.kt`。
- 现状：`VMBaseActivity<ActivitySourceLoginBinding, SourceLoginViewModel>`，`binding` 委托装配。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；**保 `R.id.fl_fragment` 容器与 `WebViewLoginFragment()` 活链**（tag `webViewLogin`），`fragment_web_view_login.xml` 不动；无表单分支 `replace(R.id.fl_fragment, WebViewLoginFragment(), "webViewLogin")`，有表单分支 `showDialogFragment<SourceLoginDialog>()`，error 分支 `finish()`。摘 `ActivitySourceLoginBinding` 委托。
- 契约承接：无注册契约；`initData(intent, success, error)` 解析 bookType（text/audio/video/else 含 key+type）。
- 生命周期：无 `onResume/onPause/onDestroy` 覆写；Fragment 由 FragmentManager 接管。
- 返回键 / 菜单 / 多选条：无菜单；返回走系统默认 / 宿主回退；无多选条。
- 保留面：`WebViewLoginFragment` 及其 `fragment_web_view_login.xml`（被 `SourceLoginWebViewLayoutTest` 钉住，非本 activity XML）。
- 删件四扫：① 宿主 `ActivitySourceLoginBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ 本 activity XML test 0；钉住点在 fragment XML（`SourceLoginWebViewLayoutTest:12` 解析 `fragment_web_view_login.xml`）。本 activity XML 宿主 Compose 化后可按四扫删除；fragment XML 随登录 Fragment 退役批次处置。

### 9. `activity_txt_toc_rule.xml` —— TXT 目录规则页

- 宿主：`app/src/main/java/io/legado/app/ui/book/toc/rule/TxtTocRuleActivity.kt`。
- 现状：`VMBaseActivity<ActivityTxtTocRuleBinding, TxtTocRuleViewModel>`，`binding` 委托装配；`TxtTocRuleAdapter.CallBack` / `SelectActionBar.CallBack` / `TxtTocRuleEditDialog.Callback` / `PopupMenu.OnMenuItemClickListener`。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；规则列表由 Compose 行组件承接；拖拽排序 / 多选通道在新侧补齐前，旧拖拽脚手架（`DragSelectTouchHelper` / `ItemTouchCallback`）随原生 RecyclerView 表面保留；选择集 / 搜索态上提 Activity。摘 `ActivityTxtTocRuleBinding` 委托。
- 契约承接：`qrCodeResult(QrCodeResult)`（二维码导入 → `ImportTxtTocRuleDialog`）；`importDoc(HandleFileContract)`（本地文件导入）；`exportResult(HandleFileContract)`（导出 JSON，含直链上传 / 口令分享 / 复制）。
- 生命周期：`onResume`（adapter `upResumed(true)`）；`onPause`（adapter `upResumed(false)`）。
- 返回键 / 菜单 / 多选条：菜单 `txt_toc_rule`（添加 / 本地导入 / 在线导入 / 二维码导入 / 导入默认 / 帮助）；多选条 `txt_toc_rule_sel`（启用 / 禁用选择、分享源、导出选择）；`SearchView` 查询过滤；选择条主动作 `onClickSelectBarMainAction`；`onMenuItemClick`；行回调 `del` / `edit` / `saveTxtTocRule` / `update` / `toTop` / `toBottom` / `upOrder` / `upCountView`。
- 保留面：拖拽排序脚手架、规则编辑弹窗。
- 删件四扫：① 宿主 `ActivityTxtTocRuleBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ test 0 文本契约。宿主 Compose 化后本 XML 可按四扫删除。

### 10. `activity_video_player.xml` —— 视频播放页（gsy 播放器表面 AndroidView 保留）

- 宿主：`app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt`。
- 现状：`VMBaseActivity<ActivityVideoPlayerBinding, VideoPlayerViewModel>`，`binding` 委托装配；`SettingsDialog.CallBack` / `RssFavoritesDialog.Callback`。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；**gsyVideo 播放器表面（`VideoPlayer` / surface 容器）以 `AndroidView` 包裹保留**，播放器内核不动；集数 / 卷列表、简介容器、封面、标题栏在 Compose 壳内编排，原生 RecyclerView 表面按需包裹。摘 `ActivityVideoPlayerBinding` 委托。
- 契约承接：`bookSourceEditResult` / `rssSourceEditResult(StartActivityContract)`（源编辑回传）；`tocActivityResult(TocActivityResult)`（目录 / 选集回传，切集 / 卷、回写播放位置）。
- 生命周期：`onConfigurationChanged`（全屏 / 横竖屏切换）；`onStart` / `onStop`（GlideImageGetter 启停）；`onDestroy`（WebView 归还、Getter 清理、非悬浮窗释放播放器）。
- 返回键 / 菜单 / 多选条：返回 `onBackPressedDispatcher.addCallback`（全屏先退出全屏，否则 finish）；菜单 `video_play`（`onCompatCreateOptionsMenu` / `onPrepareOptionsMenu` / `onMenuOpened` / `onCompatOptionsItemSelected`）；`setupPlayerView()`；`onPrepared` 回调；自定义按钮 / 收藏 / 悬浮窗 / 配置 / 登录 / 复制地址 / 外部播放器 / 编辑源 / 日志。
- 保留面：gsy 播放器内核、集数 / 卷 `ChapterAdapter`、简介 WebView 池。
- 删件四扫：① 宿主 `ActivityVideoPlayerBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ test 0 文本契约。宿主 Compose 化后本 XML 可按四扫删除。

### 11. `activity_web_view.xml` —— 内置浏览器（WebView AndroidView 保留）

- 宿主：`app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt`。
- 现状：`VMBaseActivity<ActivityWebViewBinding, WebViewModel>`，`binding` 委托装配。旧壳在用（B）。
- 转法规定：宿主壳转 Compose 入口；**WebView 原生表面以 `AndroidView` 包裹保留**，网页渲染内核不动；标题栏 / 进度条 / 全屏视频容器在 Compose 壳内编排，原生 `WebView` / 自定义视频视图经插槽挂载。摘 `ActivityWebViewBinding` 委托。
- 契约承接：`saveImage(HandleFileContract)`（长按存图）。
- 生命周期：`onPause`（亮屏 `currentWebView.onPause()`，记熄屏态）；`onResume`（非熄屏 `onResume()`）；`onDestroy`（自定义视频视图隐藏、池归还、前台闸释放）。
- 返回键 / 菜单 / 多选条：返回 `onBackPressedDispatcher.addCallback`（网页全屏视图 → `hideCustomView()`；按钮全屏 → `toggleFullScreen()`；多级历史按栈步回退 / 末步 finish）；菜单 `web_view`（刷新 / 确定 / 浏览器打开 / 复制链接 / 全屏 / 网页日志 / 禁用源 / 删除源）；`WebChromeClient.CustomViewCallback`；进度回调；前台闸 `ForegroundWebViewGate`。
- 保留面：WebView 池 / 前台闸、JS 桥、下载监听、SSL 错误放行、Cloudflare 挑战识别。
- 删件四扫：① 宿主 `ActivityWebViewBinding` 委托 1 处；② include 0；③ Manifest 仅类名入口；④ test 0 文本契约。宿主 Compose 化后本 XML 可按四扫删除。

---

## 二、处置汇总

- **测试钉住（XML 保留，待断言退役）5 件**：`activity_audio_play`、`activity_book_info`、`activity_chapter_list`、`activity_code_edit`、`activity_source_login`（钉住点在 fragment XML）。对应遗留契约测试见各件四扫 ④。
- **未钉住、可随宿主 Compose 化后四扫删除 6 件**：`activity_cache_book`、`activity_import_book`（随 remote 迁 Compose 后）、`activity_qrcode_capture`、`activity_txt_toc_rule`、`activity_video_player`、`activity_web_view`。
- **保留内核 / 表面**：音频 / 视频播放器服务与状态机、rosemoe 编辑器与安全编辑 WebView、扫码相机 Fragment、登录 WebView Fragment、内置浏览器 WebView 池与前台闸、目录三 Fragment 及其 Adapter、remote 远程书架列表。

## 三、冲突处理

1. **import 基类分叉**：local 已 Compose、remote 仍旧壳；基类 XML/binding 在 remote 仍活，本批不拆基类、不留旧格式兼容层之外的双轨；待 remote 子类 Compose 化后统一处置基类。
2. **测试钉住件**：宿主 Compose 化不得改动断言、不得 `@Ignore`、不放宽；XML 保留到测试断言指针迁到新侧 Screen / 组件契约后再删。顺序颠倒会直接红测。
3. **横屏变体**：`layout-land/activity_audio_play.xml`、`layout-land/activity_book_info.xml` 属保留 B 壳面，本轮未动；后续横屏 Compose 化同步处置。
4. **Fragment 活链耦合**：`SourceLoginActivity` 无表单分支强依赖 `fragment_web_view_login.xml`；该 fragment 退役须与宿主壳 Compose 化同批进行，避免容器 id 悬空。`TocActivity` 三 Fragment 槽与 `ChapterListAdapter` 归 Batch D，本批不动。

## 四、二阶 / 三阶影响推演

1. **契约面不能漏**：逐件 Compose 化时须等价承接全部 ActivityResult 契约（文件选 / 目录树 / 目录 / 换源 / 二维码 / 阅读回传 / 源编辑 / 选集回传 / 存图），以及菜单与多选操作条、返回键拦截（多级历史 / 全屏 / 目录回退）、`onResume` / `onPause` / `onDestroy` / `onNewIntent` / `onConfigurationChanged` / `onSaveInstanceState` 生命周期，播放器 / WebView 表面与前台闸。
2. **状态上提边界**：选择集 / 搜索 / 分组 / 播放态由 Activity 持有 Compose 状态，Screen 只渲染与回传点击；不在 Screen 侧另下沉第二份状态，避免双源不一致。
3. **原生表面互操作槽**：播放器 / 编辑器 / WebView / 相机 Fragment 以 `AndroidView` 包裹，工厂内创建 / 配置原生视图，回调与销毁归宿主编排层；组件内不持有原生视图实例、不读 Context / VM / SP / DAO。
4. **删除残留不产生双轨**：宿主 Compose 化、旧 Binding 类零引用后再删 XML；复扫无 `getIdentifier` 按名动态取布局；空目录不进 git 树。
5. **拖拽 / 多选通道先行**：`txt_toc_rule` 拖拽排序、多选条依赖旧 `RecyclerAdapter` 内部脚手架；新侧拖拽 / 多选通道补齐前，该原生表面随 RecyclerView 保留，不强行 Compose 化导致交互退化。
6. **跨模块联动**：换源 / 登录 / 目录 / 阅读回传等跳转经既有路由（`startActivityForBook` / `SourceCallBack` / 各 Contract）收口，宿主壳换皮不改跳转契约与回传码。

## 五、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 工作树 `rm`（`rm -f` 仅按口径清临时索引文件 `idx-ACP`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未改 Kotlin/Java 源码、Manifest、菜单 XML、item/dialog/screen/sheet 批次文件；未删测试断言、未 `@Ignore`、未放宽断言；未改 `verify.yml` / `build.gradle`；未动排版引擎（`PageView` / `ViewBookPageBinding` 等引擎保留件不在本批删除面）。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-ACP` → `rm -f` 索引 → `git read-tree <main>` → 本回执 `hash-object -w` + `update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree` → `git commit-tree $T -p <main>`（单父）→ `git update-ref refs/heads/integ/ACP $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only <main> refs/heads/integ/ACP`。
