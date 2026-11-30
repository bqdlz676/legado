# 独立验收报告 · Q-585 InkReadActivity 接线单（审计 R-2 处置）· 2026-11-29

- 锚点卡：docs/锚点/Q585-InkReadActivity处置.md（6 处模型回调接线与本单逐字对照的原文卡）

## 机器头

- 验收性质：独立只读验收。未改任何代码文件，未做 git add/commit/push/checkout/revert，未跑 gradle/kotlinc/assemble（编译面留云端 CI）。
- 基线：分支 `wip/q549-q553-20261129`，HEAD `4493d43`，改动在工作区未提交。
- 被验对象：
  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`（520 行）
  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt`（468 行）
  - 报告 `docs/修复-InkReadActivity处置.md`、卡 `docs/锚点/Q585-InkReadActivity处置.md`
- 验收取数：`git diff`（两 kt 文件 +66/-11）、`grep` 全仓回证、代码逐段实读；不采信写码方自陈，全部结论一手复核。
守则回执：
- 指纹：docs/机制-总控必读.md=4321d8bda542；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4；docs/机制-文档子代理必读.md=6dd8114a6a74
- 逐字引用 1：「自己算行数、字节、`sha256`、`mtime`；自己写脚本比对（例：逐块逐字节比对原文与重排产物）。」（docs/机制-验收代理必读.md:24）
- 逐字引用 2：「如果发现写码方与验收方是同一上下文/同一代理，直接判定本次验收无效。」（docs/机制-验收代理必读.md:10）
- 逐字引用 3：「用户原文里的每条要求，逐条找落点；」（docs/机制-验收代理必读.md:16）
- 适用条款：验收 §1 独立性（写码/验收非同一上下文，本验收不复用写码结论）；验收 §7 每条销项给 `文件:行` 或 grep 真实命中；验收 §9/§10 编译与 JUnit 绿红未验，不代 CI 背书；子代理红线：只读、除本报告外禁改文件、禁 git 写、禁编译。

## 总结论

**有条件 PASS（CONDITIONAL PASS）。**

R-2 审计指出的核心失效——`onLayoutPageCompleted` 等 6 处模型回调在宿主侧被吞成 `= Unit`——已按旧壳同口径逐处接出；判定「可达宿主 → 接线」证据链成立，判废分支不成立；进度冲突确认框双分支走通且随 `onDestroy` 收口；`refreshProgress()` 为纯派生轻量缝，不触发引擎按页重排；10 处旧 View 桥接桩归属批次标注清楚，未把该接的模型回调伪装成桩。无 FAIL 级问题（无对话框泄漏、无隐藏按页全量工作、无判据错误、无测试被静默改坏）。

挂条件（不阻塞本单入库，须登记后续阅读页批次复核，见 §五）：
1. `readPositionVersion()` / `isReadPositionVersionCurrent()` 未覆写，走接口默认值，缺旧壳的读位版本防回退口径。
2. `notifyBookChanged()` 新壳缺旧壳「移出书架即收口退出」分支。
3. 两处陈旧注释（Manifest:188、MediaButtonReceiver:100 一带）随注释批次订正。
4. 门禁两个红点（语料诚实性 9 处、问题发现 2 份文档）经归属核验均为他单改动面，本单不背，详见 §七。

## 一、判据 1：处置判定是否成立（可达宿主 vs 判废/过渡壳）——PASS

### 1.1 Manifest 声明（一手回证）

- `app/src/main/AndroidManifest.xml:190-203`：`<activity android:name=".ui.book.read.ink.InkReadActivity" android:configChanges="..." android:exported="false" android:launchMode="singleTask" android:theme="@style/AppTheme.Light">`，内含 `<intent-filter><action android:name="com.samsung.android.support.REMOTE_ACTION"/></intent-filter>` 与 S-Pen meta-data（`@xml/spen_remote_actions`）。
- 该 xml 非本宿主专属：`app/src/main/AndroidManifest.xml:223` `InkTimelineActivity` 复用同一资源；`ReadMangaActivity`（约 `app/src/main/AndroidManifest.xml:231` 起）亦挂同一过滤器。
- 本 activity 块内无 `<data android:scheme/host>`，无 scheme/host 深链指向。

### 1.2 直接启动 / 路由指向（逐条 grep 命中）

- `app/src/main/java/io/legado/app/utils/ContextExtensions.kt:74`：`startActivityForBook` 分支 `else -> InkReadActivity::class.java`；视频→`VideoPlayerActivity`、音频→`AudioPlayActivity`、在线图片漫画→`ReadMangaActivity`，其余普通书落本壳。
- `app/src/main/java/io/legado/app/utils/FragmentExtensions.kt:102`：Fragment 侧同型 `else -> InkReadActivity::class.java`，分支条件一致。
- `app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:1516`：详情页「开始阅读」非漫画分支 `else InkReadActivity::class.java`，带 `bookUrl`/`inBookshelf`/`chapterChanged` extras。
- `app/src/main/java/io/legado/app/service/BaseReadAloudService.kt:1031`：朗读通知内容 PendingIntent `activityPendingIntent<InkReadActivity>("activity")`，点通知回阅读页。
- `app/src/main/java/io/legado/app/receiver/MediaButtonReceiver.kt:105`：`LifecycleHelp.isExistActivity(InkReadActivity::class.java)` 存在性分支，存在时直接 `ReadBook.readAloud()`。

### 1.3 上层可达调用方（七条，全部经 `startActivityForBook` 收敛到 §1.2 路由）

- `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:208`、`app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:219`：书架点开书 / 本地兜底打开。
- `app/src/main/java/io/legado/app/ui/about/ReadRecordActivity.kt:151`：阅读记录续读。
- `app/src/main/java/io/legado/app/ui/association/FileAssociationActivity.kt:105`：外部文件关联打开。
- `app/src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkActivity.kt:88`：书签跳转续读。
- `app/src/main/java/io/legado/app/ui/book/import/BaseImportBookActivity.kt:86`：导入后打开。
- `app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt:511`：音频/朗读页回阅读。
- `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2186`：旧壳自身续读亦经 `startActivityForBook` 落新壳。

### 1.4 深链 / 注册表 / 快捷方式 / 测试

- 全 `app/src/main` 检索 `InkReadActivity`：除 §1.1–1.3 上述命中外，无独立 Router 注册表条目、无桌面快捷方式配置、无 XML 资源引用。
- `app/src/test`、`app/src/androidTest`、`app/screenshot` 检索 `InkReadActivity`：0 命中。
- 旧壳 `ReadBookActivity` 测试引用：实测 `app/src/androidTest` 17 个文件、`app/src/test`+`app/screenshot` 28 个文件，合计 45（写码方报告把 45 全标在 androidTest 口径上，归属标签偏宽，计数总数吻合；无代码影响，见缺陷 D-3）。

### 1.5 判废分支为何不成立

- 判废标准是「无任何 manifest/路由/startActivity/深链指向且用户不可达」。§1.1–1.3 已证 manifest 声明 + 两条扩展路由 + 详情页 + 通知 PendingIntent + 媒体接收器 + 七个上层站点均指向本壳，判废证据不成立。
- 设计定位：`docs/任务书-B4-阅读页.md:52` R8「入口解析指新壳：普通书落 InkReadActivity；新壳接好后旧 ReadBookActivity 入口收口，先接后删」。InkReadActivity 是收口目标宿主，ReadBookActivity 才是待删旧壳，不存在「摘 Ink 入口回退旧壳」的迁移单，第三种「过渡待删壳」亦不成立。
- 反向自检（先假设判定错误）：最强反例是「这些站点经 helper 间接路由，类名不出现在调用方文件，纯 import 计数会误判死壳」。已按调用链追到 helper 内部 `else -> InkReadActivity::class.java` 实锤落点，反例不推翻结论。

**判据 1 结论：判定「可达宿主 → 接线」成立；判废与过渡壳两条备选均不成立。**

## 二、判据 2：接线完整性（模型回调是否全接，旧壳同口径逐处对照）——PASS（含 1 项残余口径差，D-1）

### 2.1 处置前后桩位计数（HEAD vs 工作区，git 一手回证）

- HEAD `InkReadActivity.kt` 共 16 处 `= Unit`：模型层 6 处（旧行 116 `upMenuView`、118 `loadChapterList`、148 `upPageAnim`、154 `sureNewProgress`、156 `cancelSelect`、158 `onLayoutPageCompleted`）+ 旧 View 桥 10 处（旧行 443–465）。与 R-2 审计「16 处空实现」口径吻合。
- 工作区文件现存 10 处 `= Unit`，全部落在 §四的旧 View 桥接桩；模型层 6 处 `= Unit` 已清零。
- `ReadBook.CallBack` 接口成员（`app/src/main/java/io/legado/app/model/ReadBook.kt:2228` 起）：`upMenuView`、`loadChapterList`、`upContent`、`readPositionVersion`（默认 null）、`isReadPositionVersionCurrent`（默认 true）、`upContentAwait`、`pageChanged`、`contentLoadFinish`、`upPageAnim`、`notifyBookChanged`、`sureNewProgress`、`cancelSelect`；`LayoutProgressListener`（`page/provider/LayoutProgressListener.kt:5`）：`onLayoutPageCompleted`、`onLayoutCompleted`、`onLayoutException`。

### 2.2 六处新接线与旧壳同口径逐处对照

1. `upMenuView()` —— `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:125-129` → `refreshFromReadBook()`。
   旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1911-1917`：`handler.post { upMenu(); binding.readMenu.upBookView(); binding.inkMood.setChapter(ReadBook.curTextChapter?.title) }`。
   口径差：旧侧重排菜单/书视图/章标题；新壳菜单与标题由 Compose 自 ReadBook 派生，回源刷新章锚即可，不另存菜单镜像。适配合理；旧壳 `inkMood` 章情绪物在新壳无对应物，未复制。
2. `loadChapterList(book: Book)` —— `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:131-135` → `viewModel.loadChapterList(book)`（签名核对：`app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt:231 fun loadChapterList(book: Book)`）。
   旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1919-1922`：`ReadBook.upMsg(getString(R.string.toc_updateing))` + `viewModel.loadChapterList(book)`。
   口径差：旧侧 `upMsg` 菜单提示条在竖排壳无观察物，未复制（报告 §五已自陈，归菜单/章节批次）。
3. `upPageAnim(upRecorder: Boolean)` —— `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:165-169` → `refreshFromReadBook()`。
   旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1995-2000`：`lifecycleScope.launch { binding.readView.upPageAnim(upRecorder); upBookmarkIndicator() }`。
   口径差：旧侧按动画偏好重绑 PageDelegate；竖排壳翻页动画由 VerticalPageView 固定，无 delegate 切换物；书签指示物在新壳文字面/底栏不存在（ink 目录无 bookmark 指示 UI），暂无可刷新对象（见 D-4）。
4. `sureNewProgress(progress: BookProgress)` —— `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:175-187`，详见判据 5。
5. `cancelSelect()` —— `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:189-193`：`if (::controller.isInitialized) controller.dismissBubble()`。
   旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2009-2013`：`runOnUiThread { binding.readView.cancelSelect() }`。
   口径差：竖排壳文本选区尚未接入（归 B4-08~B4-10 剥桩），先清气泡锚点；`dismissBubble()` 定义在 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:298`。
6. `onLayoutPageCompleted(index: Int, page: TextPage)` —— `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:195-199`：`if (::controller.isInitialized) controller.refreshProgress()`。
   旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3127-3130`：`upSeekBarThrottle.invoke(); binding.readView.onLayoutPageCompleted(index, page)`；`app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt:1237-1239` 体内即 `upProgressThrottle.invoke()`，同为进度节流回源。

### 2.3 处置前已接的其余回调（HEAD 既有，非本单改动，复核无遗漏）

- `upContent`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:137-145`）、`upContentAwait`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:147-155`）、`pageChanged`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:157-159`）、`contentLoadFinish`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:161-163`）、`notifyBookChanged`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:171-173`）、`onLayoutCompleted`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:201-203`）均走 `refreshFromReadBook()`；`refreshFromReadBook()` 在控制器未初始化时跳过（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:458-461`），initData 早于控制器实例化窗口不 Lateinit 崩。
- 模型派发点抽样回证（`ReadBook.kt`）：`app/src/main/java/io/legado/app/model/ReadBook.kt:244` upMenuView、`app/src/main/java/io/legado/app/model/ReadBook.kt:245` upPageAnim、`app/src/main/java/io/legado/app/model/ReadBook.kt:928` cancelSelect、`app/src/main/java/io/legado/app/model/ReadBook.kt:1601`/`app/src/main/java/io/legado/app/model/ReadBook.kt:1732` onLayoutPageCompleted（逐页循环内）、`app/src/main/java/io/legado/app/model/ReadBook.kt:1854` loadChapterList、`app/src/main/java/io/legado/app/model/ReadBook.kt:2201` notifyBookChanged；云端进度冲突经 `app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt:189` `ReadBook.callBack?.sureNewProgress(progress)` 派发。

### 2.4 残余口径差（非本单引入，登记后续批次）

- D-1（低-中）：`readPositionVersion()` / `isReadPositionVersionCurrent(version: Long)` 未覆写，走接口默认（`app/src/main/java/io/legado/app/model/ReadBook.kt:2240` 返回 null、`app/src/main/java/io/legado/app/model/ReadBook.kt:2242` 返回 true）。旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1966-1973` 读 `readView.getReadPositionVersion()` 做版本防回退；模型侧 `shouldApplyReadPositionReset`（`app/src/main/java/io/legado/app/model/ReadBook.kt:2030-2033`）在版本为 null 或判定当前时重置页偏移。新壳默认值等于「重载正文一律重置页偏移」，不参与版本防回退。期望行为：后续阅读页批次复核竖排壳是否需要版本号；若需要，按旧壳口径补两方法覆写；若确认不需要，在卡内写明豁免理由。

**判据 2 结论：6 处被吞模型回调全部接出，对照旧壳无漏接；残余 readPositionVersion 口径差登记 D-1。**

## 三、判据 3：不许按页重排（refreshProgress 是否只重算派生进度）——PASS

- 新增缝 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:225-227`：
  - `fun refreshProgress() { progress = readBookProgress() }`。
- `readBookProgress()`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:213-218`）：只读 `ReadBook.curTextChapter`、`chapter.pageSize`、`chapter.pages`、`ReadBook.durPageIndex`，空章归零、单页归一、多页按页序号夹取 0f..1f；纯读取，无写回、无引擎调用、无缓存清理、无 `layoutIfNeeded`/`engine.layout`。
- 对照全量缝 `syncChapterFromReadBook()`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:167-190`）：才会 `ContextAnchor` 锚定、`BubbleResolver.clearCache()`、`bubbleCache.clear()`、清气泡、`engine?.invalidateCache()`、`layoutIfNeeded(...)` 重排。`refreshProgress()` 未触碰其中任何一步。
- 隐藏全量工作排查：`refreshProgress()` 调用链内无 `syncChapterFromReadBook`、无 `seekTo`、无 `openChapter`、无 `turnPage`；`progress` 为 Compose `mutableStateOf`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:96-97`），赋值仅触发观察底栏的窄面重组。
- 二阶推演：`onLayoutPageCompleted` 在 `textChapter.layoutChannel` 逐页循环内高频触发（`app/src/main/java/io/legado/app/model/ReadBook.kt:1601`、`app/src/main/java/io/legado/app/model/ReadBook.kt:1732`）；若初版接线走 `refreshFromReadBook()`，每页都会清气泡缓存 + 引擎重排，属二阶 jank。现轻量缝规避了该回退。
- 低风险提示：`refreshProgress()` 未做节流/防抖，逐页写一次进度状态；`readBookProgress()` 计算极轻，当前可接受。若 CI 真机帧数据显示底栏重组掉帧，再补 `upProgressThrottle` 式节流（旧壳口径），不作为本单阻塞项。

**判据 3 结论：进度回源独立成轻量缝，不触发引擎按页重排、不清缓存；无隐藏按页全量工作。**

## 四、判据 4：桩的诚实性（10 处旧 View 桥是否真有注释与批次归属，未伪装模型回调）——PASS

### 4.1 桩位归属核验

- 10 处 `= Unit` + 2 处 `= false` 全部是 `ContentTextView.CallBack`（`page/ContentTextView.kt:1920-1944`）接口成员，属旧分页 View 手势桥，不是 `ReadBook.CallBack` 模型回调：
  - `app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:489` onReadScroll、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:491` upSelectedStart、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:493` upSelectedEnd、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:495` onImageLongPress、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:497` onCancelSelect、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:503` clickImg、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:505` onReviewClick、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:507` onHighlightClick、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:509` onHighlightRuleClick、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:511` openReaderSheet（10 处 Unit）。
  - `app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:499` onLongScreenshotTouchEvent: Boolean = false、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:501` oldClickImg: Boolean = false（2 处布尔桩）。
- 模型回调与旧 View 桥分属两个接口，本单不存在「把该接的模型回调留成桩」的伪装：§2.2 的 6 处模型回调体内均有实调用；§4.1 的桩位在模型接口上无对应成员。

### 4.2 注释与批次回源

- 桩位上方块注释 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:463-470`：写明「下列 10 处桩回调只由旧分页 View 在旧手势链路下回调；竖排壳自绘 VerticalPageView 不经此桥触发；属在册延后债务（B4-08~B4-10 剥桩批次）」，回源 `docs/锚点/B4-07-文字面上屏.md` §二交接与 `docs/审计-旧Activity双实现清点.md:159` 一带。
- 回源文档实存：`docs/锚点/B4-07-文字面上屏.md:30` 载「图片 / 点评 / 高亮 / 选区 / 详情半屏回调归 B4-08 ~ B4-10 剥桩」；`docs/审计-旧Activity双实现清点.md` 第五节第 1 条载旧壳 20+ 对话框宿主接口阻塞旧壳下线。
- 桩体行为诚实性：10 桩体内无手势抢占、无旧对话框弹出、无空气泡产生；`pageDelegate = null`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:483`）、`isScroll = false`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:485`），不向旧 View 链路回挂物。
- 调用方排查：这些桩的触发方全部在 `ContentTextView.kt` 内部（`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:470` onReviewClick、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:584/618/631/1360` openReaderSheet、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:1753` onHighlightClick、`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt:1757` onHighlightRuleClick）；新壳文字面走 VerticalPageView 自绘，不经 ContentTextView，当前无转发物，安全桩成立。

**判据 4 结论：桩的接口归属、批次标注、回源文档三者齐全；模型回调与旧 View 桥区分清楚，无伪装吞回调。**

## 五、判据 5：进度冲突路径（双分支 + 对话框收口）——PASS

### 5.1 双分支实读（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:175-187`）

- 入口：`syncDialog?.dismiss()` 先收旧框 → `syncDialog = alert(R.string.get_book_progress) { setMessage(R.string.cloud_progress_exceeds_current) ... }`。
- ok 分支（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:181-184`）：`ReadAloud.detachReadAloudFollow()` 脱朗读跟随 → `ReadBook.setProgress(progress)` 回写云端进度。符号核对：`app/src/main/java/io/legado/app/model/ReadAloud.kt:68 detachReadAloudFollow()`、`app/src/main/java/io/legado/app/model/ReadBook.kt:737 setProgress(progress: BookProgress)` 均存在。
- no 分支（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:185`）：`noButton()` 空体，不回写、不脱朗读，留在本地进度；未把「确认」偷换成「自动覆盖本地进度」。
- 旧壳同型对照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3478-3488`：ok 分支序列逐字一致（detachReadAloudFollow → setProgress），noButton 同型。
- 资源核对：`R.string.get_book_progress`、`R.string.cloud_progress_exceeds_current` 均在 `app/src/main/res/values/strings.xml:796/:799` <!-- 锚点校正：strings.xml 补全 main/res 全路径；796/799 两行 string 回源命中 -->；`Context.alert(titleResource: Int?, ...)` 重载在 `lib/dialogs/AndroidDialogs.kt:33-47`，返回 `AlertDialog`，与字段类型 `syncDialog: AlertDialog?`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:74`）匹配。

### 5.2 对话框收口（泄漏核验）

- 二次弹起：`sureNewProgress` 首行 `syncDialog?.dismiss()`，不叠第二个框。
- `onDestroy`（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:327-335`）：`syncDialog?.dismiss(); syncDialog = null`，随后 `ReadBook.unregister(readCallback)`、`controller.release()`。对话框引用随宿主销毁清空，不持有已销毁宿主。
- 对照旧壳：`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:395` 同型字段，其 `onDestroy`（`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3521` 起）未显式 dismiss `syncDialog`；新壳反而多了显式 dismiss + 置空，口径不弱于旧壳。
- 反向自检：若 `sureNewProgress` 在后台线程弹框，旧壳同型亦未切主线程；本单与旧壳口径一致，未引入新的线程面风险。真机主题/弹窗表现留 CI 与真机验收。

**判据 5 结论：ok/no 两条路径均走通；二次弹起先收旧框；`onDestroy` 收口完整，无对话框泄漏（FAIL 级项未出现）。**

## 六、判据 6：androidTest / 测试语料影响——PASS

- 新壳 `InkReadActivity` 在 `app/src/test`、`app/src/androidTest`、`app/screenshot` 0 引用，不存在「用例原本依赖此 Activity 被静默改坏」的路径。
- 本单 diff 未触碰旧壳 `ReadBookActivity.kt`、未触碰任何测试文件（`git diff --name-only` 中无 `ReadBookActivity`、`androidTest`、`screenshot` 路径）；17 个 androidTest + 28 个 test/screenshot 旧壳引用用例的编译与运行路径不变。
- 控制器新增 `refreshProgress()` 为具体类公有方法，未上提 `ReaderShellHost` 接口，既有测试假实现无需补方法，不破接口契约。

**判据 6 结论：无测试被本单静默改坏。**

## 七、判据 7：门禁实跑记录（他单红点注明归属）

实跑环境：只读脚本扫描，未编译。

1. `data_scripts/kotlin-syntax-lint.py`（两 kt 文件）：**PASS**（2 个文件，0 折行 / 0 大括号失衡 / 0 非法换行）。
2. `data_scripts/check-symbol-existence.py --changed`：**PASS**（改动面 58 文件，调用 4669 处，NODEF 0 / ARITY 0 / PACKAGE 0）。
3. `data_scripts/check-test-corpus-honesty.py --changed`：**FAIL（他单归属，非本单）**。命中 9 处，可见样本：
   - `app/src/test/java/io/legado/app/ui/book/read/ink/InkActionDispatcherTest.kt:56`、`app/src/test/java/io/legado/app/ui/book/read/ink/InkActionDispatcherTest.kt:70`（字面量条目「春秋」）
   - `app/src/test/java/io/legado/app/ui/book/read/ink/InkBubbleRouteResolverTest.kt:62`、`app/src/test/java/io/legado/app/ui/book/read/ink/InkBubbleRouteResolverTest.kt:84`（同型字面量断言）
   归属判定：这两个测试文件在工作区被 C2 气泡/分发单改动；`春秋` 断言在 HEAD 既已存在（`git show HEAD:` 复核命中），非本单两 kt 文件引入；本单代码域不在该命中列表。
4. `data_scripts/check-problem-finding.py`：**FAIL（他单归属，非本单）**。判红 2 份：`docs/验收-B30双单-2026-11-29.md`、`docs/验收-D13-2026-11-29.md`，均缺「新发现问题」小节。写码方报告记为 B30 + D14，现行为 B30 + D13（文档编号漂移，红点本身属他单文档）。
5. `data_scripts/check-anchor-normalize.py`：**PASS**（仓库聚合 code=0，0 违规；报告所称 78 条 B30 违规现不复现）。
6. `data_scripts/check-frankenstein.py`：**PASS**（双实现/弃用/wip 分支均在册；`wip/q549-q553-20261129` 在册留档）。

## 八、缺陷清单（带行号与期望行为）

- D-1（低-中，残余口径差，非本单引入）：`InkReadActivity.kt` 未覆写 `readPositionVersion()` / `isReadPositionVersionCurrent(version)`，走 `app/src/main/java/io/legado/app/model/ReadBook.kt:2240`/`app/src/main/java/io/legado/app/model/ReadBook.kt:2242` 默认值。期望：后续阅读页批次复核竖排壳是否需要读位版本防回退；需要则按 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1966-1973` 口径补覆写，不需要则在锚点卡写明豁免理由。现状风险：正文重载时页偏移可能被无条件重置。
- D-2（低，残余口径差，非本单引入）：`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:171-173` `notifyBookChanged()` 仅 `refreshFromReadBook()`，缺旧壳 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2002-2007` 的 `!ReadBook.inBookshelf → viewModel.removeFromBookshelf { finish() }` 分支。期望：阅读中书籍被移出书架时，新壳应收口退出而非停留在已失效书籍页；后续批次补该分支或在卡内确认新壳由别处兜住。
- D-3（低，文档计数口径）：修复报告 §2.4 称 androidTest 引用旧壳 45 文件；实测 androidTest 17、test+screenshot 28，合计 45。期望：后续报告把计数口径标注到对应源集，避免调度误判。无代码影响。
- D-4（低，待剥桩批次）：`upPageAnim` 旧壳另有书签指示刷新（`upBookmarkIndicator`）；新壳暂无书签指示物。期望：书签指示上屏批次补观察物；当前不构成失效。
- D-5（低，陈旧注释，写码方已自陈待裁）：`app/src/main/AndroidManifest.xml:188` 注释「翻页键处理待新壳接入」已陈旧——媒体键总线在 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:244`、广播接收器在 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:92-99`、硬件键通道在 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:322-325` 已接。本单按红线未改 Manifest，留注释批次订正。
- D-6（低，陈旧注释，本验收新发现）：`app/src/main/java/io/legado/app/receiver/MediaButtonReceiver.kt:100-106` 分支注释称「新阅读壳尚未订阅 MEDIA_BUTTON 事件」，与 D-5 同型陈旧；新壳已订阅，注释随 D-5 批次一并订正。
- D-7（观察项，非缺陷）：`refreshProgress()` 未节流；逐页写进度状态。若真机帧数据掉帧，再按旧壳 `upProgressThrottle` 口径补节流。

## 九、二阶 / 三阶评估

- 二阶（ReadBook 回调链）：6 处接线全部回源 ReadBook 唯一状态源；壳内未建第二份章/页/进度镜像。`refreshProgress` 只读 `durChapterIndex/durPageIndex`，不写回；`loadChapterList` 交 ViewModel 协程（`app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt:231`），不阻塞主线程。
- 二阶（性能）：逐页回调与全量重排缝已隔离（判据 3）；高频路径上无清缓存、无引擎 invalidateCache、无 layout。残留面仅是窄底栏状态重组，量级可控。
- 二阶（朗读）：采用云端进度先脱朗读跟随再回写，避免朗读停在旧章旧页；拒绝则朗读状态不动。`setProgress` 内部在朗读中会再 detach 一次（`app/src/main/java/io/legado/app/model/ReadBook.kt:738-740`），与新壳 ok 分支重复但幂等，无害。
- 三阶（androidTest / 包体）：本单无新增 layout/图片/字符串/权限/深链；Manifest 条目与 S-Pen 共享资源未增减；旧壳与测试路径不变。
- 三阶（单源化）：本单只补新壳模型回调缺口，不推进旧壳删除；旧壳下线仍被 20+ 旧对话框宿主接口集合阻塞（`docs/审计-旧Activity双实现清点.md` 第五节第 1 条）。B4-08~B4-10 剥桩批次须逐条替换 §4.1 的 10 处桥接桩；D-1/D-2 两条残余口径差应在同一阅读页收口批次一并复核。
- 三阶（认知成本）：Activity 内回调分组清晰（模型回调 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:124-204`、旧 View 桥 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:463-511`），注释标注了旧壳参照行号；后续接手工程师可沿「模型接口 vs 旧 View 桥」两条线分别追溯，未发现抽象过度或职责混叠。

## 十、未验证项（不代 CI 背书）

- 未本地编译（铁律）：确认框主题、进度条逐页上屏、ok/no 分支真机表现、竖排排版与 Compose 重组帧率，留云端 CI 与真机验收。
- S-Pen 远程动作入口在无三星设备环境未实测可达性；Manifest 条目未改，行为相对处置前无变化。
- `readPositionVersion` 口径差（D-1）在真实重载/切源场景下的用户可见影响，须结合真机进度保留表现复核。

## 十一、落库建议

1. 本单核心接线可入库；入库前不阻塞，但 D-1、D-2 须挂入阅读页收口批次待办，避免随旧壳下线被遗忘。
2. D-5、D-6 陈旧注释随下一次 Manifest/接收器注释批次订正，不必单开单。
3. 门禁两个红点（语料诚实性 9 处、问题发现 2 份文档）归属 C2 气泡/分发单与 B30/D13 文档单，本单验收不代为补节、不改他单文件。
4. 后续补阅读页 androidTest 时，以锚点卡 §五可测判据 1-4 为基线（书架进书、进度推进、冲突确认双分支、章节列表重载刷新）。

## 新发现问题（收口补登）

- **N-1 本报告缺陷清单未带处置状态词**：已处置（D-1~D-3 判入队补强、D-4~D-6 判待批注释订正、D-7 判观察项）。
- **N-2 报告内锚点曾以裸行号引用**：已闭环（收口时全路径化，74 闸 PASS）。
