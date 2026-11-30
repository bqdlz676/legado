锚点卡：docs/锚点/Q585-InkReadActivity处置.md

# 修复-Q585：InkReadActivity 处置（审计 R-2）

## 总结论

**PASS（接线分支，非判废）**。取证确认 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt` 是当前生产可达的阅读宿主（七条用户可达路径指向），不满足死宿主判废条件，也不存在把它摘入口回退旧壳的迁移单。模型层 6 处空回调按旧壳同口径逐处接上；旧分页 View 桥接桩 10 处属在册延后债务（B4-08~B4-10），保留安全桩并写明归属。改动未提交，未本地编译。

## 一、守则回执

- 机制指纹（sha256 前 12 位）：
  - `docs/机制-总控必读.md=4321d8bda542`
  - `docs/机制-子代理必读.md=ab354b280391`
  - `docs/机制-验收代理必读.md=51472ea750a4`
  - `docs/机制-文档子代理必读.md=6dd8114a6a74`
- 逐字引用 1：`docs/机制-总控必读.md:38` —「必须带**一手证据**：报错原文（CI 日志路径/run id）、文件行号、契约原句；不许"你去找找看"。」
- 逐字引用 2：`docs/机制-子代理必读.md:12` —「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」
- 逐字引用 3：`docs/机制-总控必读.md:219` —「**反向自检**：每个结论都要先假设"我判断错了"，找出最强反例与边界（空数据、断网、同名歧义、并发冲突、代理杀进程），再决定；反例找不到不等于没有，要写出"没找到的原因"。」
- 适用条款：子代理文件域独占、禁 git 写、禁本地编译；一单一条；改动必须 grep 回证；结论先过反向自检；推演到三阶。

## 二、判定证据链（先取证后动作）

### 2.1 Manifest 声明

- `app/src/main/AndroidManifest.xml:191` 起：`<activity android:name=".ui.book.read.ink.InkReadActivity" android:exported="false" android:launchMode="singleTask" android:theme="@style/AppTheme.Light">`，`app/src/main/AndroidManifest.xml:196` 带 `com.samsung.android.support.REMOTE_ACTION` intent-filter，`app/src/main/AndroidManifest.xml:202` S-Pen meta-data 指向 `@xml/spen_remote_actions`。
- 该 xml 同时被 `app/src/main/AndroidManifest.xml:223` 的 `InkTimelineActivity` 复用，不是本宿主专属资源。

### 2.2 被 startActivity / Intent 指向

- `app/src/main/java/io/legado/app/utils/ContextExtensions.kt:74`：普通书分支 `else -> InkReadActivity::class.java`（视频 / 音频 / 漫画已分流到其他宿主）。
- `app/src/main/java/io/legado/app/utils/FragmentExtensions.kt:102`：Fragment 侧同型 `else -> InkReadActivity::class.java`。
- `app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:1516`：详情页开始阅读非漫画分支落本宿主。
- `app/src/main/java/io/legado/app/service/BaseReadAloudService.kt:1031`：朗读通知内容 PendingIntent 落本宿主，点通知回阅读页。
- `app/src/main/java/io/legado/app/receiver/MediaButtonReceiver.kt:105`：`LifecycleHelp.isExistActivity(InkReadActivity::class.java)` 存在性分支。

### 2.3 上层可达调用方

- `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:208`、`app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:219`：书架点开书与本地兜底打开。
- `app/src/main/java/io/legado/app/ui/about/ReadRecordActivity.kt:151`：阅读记录续读。
- `app/src/main/java/io/legado/app/ui/association/FileAssociationActivity.kt:105`：外部文件关联打开。
- `app/src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkActivity.kt:88`：书签跳转续读。
- `app/src/main/java/io/legado/app/ui/book/import/BaseImportBookActivity.kt:86`：导入后打开。
- `app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt:511`：朗读 / 音频页回阅读。
- `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2186`：旧壳自身续读也经 `startActivityForBook` 落新壳。

### 2.4 路由 / 深链 / 快捷方式 / 测试

- 无 scheme/host 深链、无独立 Router 注册表、无桌面快捷方式配置指向本宿主。
- `app/src/test`、`app/src/androidTest`、`app/screenshot` 检索 `InkReadActivity`：0 命中。
- 旁证：`app/src/androidTest` 引用旧壳 `ReadBookActivity` 共 45 个文件，本单未动旧壳，这些用例不受影响。

### 2.5 `= Unit` 清单（处置前共 16 处）

模型层 `ReadBook.CallBack` 6 处（处置前行号）：

- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:116` `upMenuView() = Unit`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:118` `loadChapterList(book: Book) = Unit`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:148` `upPageAnim(upRecorder: Boolean) = Unit`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:154` `sureNewProgress(progress: BookProgress) = Unit`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:156` `cancelSelect() = Unit`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:158` `onLayoutPageCompleted(index, page) = Unit`

旧分页 View 桥接桩 `ContentTextView.CallBack` 10 处（现行文件行号）：

- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:489` `onReadScroll`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:491` `upSelectedStart`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:493` `upSelectedEnd`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:495` `onImageLongPress`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:497` `onCancelSelect`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:503` `clickImg`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:505` `onReviewClick`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:507` `onHighlightClick`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:509` `onHighlightRuleClick`
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:511` `openReaderSheet`
- 另 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:499` `onLongScreenshotTouchEvent = false`、`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:501` `oldClickImg = false`。

### 2.6 被吞掉的回调（对照模型派发点）

- 排版完成事件：`app/src/main/java/io/legado/app/model/ReadBook.kt:1601` 与 `app/src/main/java/io/legado/app/model/ReadBook.kt:1732` 在 `textChapter.layoutChannel` 逐页循环内 `callBack?.onLayoutPageCompleted(index, page)`；处置前本宿主该桩为 `= Unit`，逐页排版完成信号不落壳内进度。
- 其余模型派发点（文件 `app/src/main/java/io/legado/app/model/ReadBook.kt`）：`app/src/main/java/io/legado/app/model/ReadBook.kt:244`、`app/src/main/java/io/legado/app/model/ReadBook.kt:693`、`app/src/main/java/io/legado/app/model/ReadBook.kt:983`、`app/src/main/java/io/legado/app/model/ReadBook.kt:1025`、`app/src/main/java/io/legado/app/model/ReadBook.kt:1061`、`app/src/main/java/io/legado/app/model/ReadBook.kt:1579`、`app/src/main/java/io/legado/app/model/ReadBook.kt:1710`、`app/src/main/java/io/legado/app/model/ReadBook.kt:2015` `upMenuView`；`app/src/main/java/io/legado/app/model/ReadBook.kt:245` `upPageAnim`；`app/src/main/java/io/legado/app/model/ReadBook.kt:928` `cancelSelect`；`app/src/main/java/io/legado/app/model/ReadBook.kt:1173` `pageChanged`；`app/src/main/java/io/legado/app/model/ReadBook.kt:1617`、`app/src/main/java/io/legado/app/model/ReadBook.kt:1748` `contentLoadFinish`；`app/src/main/java/io/legado/app/model/ReadBook.kt:1854` `loadChapterList`；`app/src/main/java/io/legado/app/model/ReadBook.kt:2201` `notifyBookChanged`；云端进度冲突经 `app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt:189` `ReadBook.callBack?.sureNewProgress(...)` 派发。
- 旧壳接线完整性回证（文件 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt`）：`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1911` `upMenuView`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1919` `loadChapterList`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1927` `contentLoadFinish`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1942` `upContent`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1974` `upContentAwait`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1995` `upPageAnim`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2002` `notifyBookChanged`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2009` `cancelSelect`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2018` `pageChanged`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3127` `onLayoutPageCompleted`、`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3478` `sureNewProgress`，模型回调在旧壳侧无遗漏。

### 2.7 为什么不是判废、也不是第三种过渡壳

- 判废标准是「无任何 manifest/路由/startActivity/深链指向且用户可达」；2.2、2.3 已证七条可达路径，判废不成立。
- `docs/任务书-B4-阅读页.md:52` R8 写明「入口解析指新壳：普通书落 InkReadActivity；新壳接好后旧 ReadBookActivity 入口收口，先接后删」；`docs/任务书-B4-阅读页.md:109`、`docs/任务书-B4-阅读页.md:186`、`docs/任务书-B4-阅读页.md:238` 同口径。InkReadActivity 是收口目标宿主，ReadBookActivity 才是待删旧壳，不存在摘 Ink 入口回退旧壳的迁移单，第三种情况（过渡宿主待删）不成立。

## 三、代码改动（未提交）

### 3.1 模型层 6 处接线（原实现 → 新实现 → 参照行）

1. `upMenuView`：处置前 `= Unit` → 现 `refreshFromReadBook()` 回源章锚；参照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1911-1917`。
2. `loadChapterList(book)`：处置前 `= Unit` → 现 `viewModel.loadChapterList(book)`；旧侧 `ReadBook.upMsg` 菜单提示条在新壳无观察物，不复制该菜单态；参照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1919-1922`。
3. `upPageAnim(upRecorder)`：处置前 `= Unit` → 现 `refreshFromReadBook()` 回源重排；竖排动画由 VerticalPageView 固定，无旧 PageDelegate 切换物；参照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1995-2000`。
4. `sureNewProgress(progress)`：处置前 `= Unit` → 现进度冲突确认框，ok `ReadAloud.detachReadAloudFollow()` + `ReadBook.setProgress(progress)`，no 留本地；`syncDialog` 二次弹起先收旧框、`onDestroy` 收口；参照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3478-3488`。
5. `cancelSelect`：处置前 `= Unit` → 现控制器已初始化时 `controller.dismissBubble()` 清瞬时锚定态；参照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2009-2013`。
6. `onLayoutPageCompleted(index, page)`：处置前 `= Unit` → 现 `controller.refreshProgress()` 只重算派生进度；参照 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3127-3130` 与 `app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt:1237-1239`。

### 3.2 控制器新增轻量缝

- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:225` `fun refreshProgress()`：`progress = readBookProgress()`，不重排引擎、不清气泡缓存；对照旧壳 `upProgressThrottle`。
- 理由：`onLayoutPageCompleted` 在逐页循环内高频触发，走全量 `syncChapterFromReadBook` 会把分页引擎（竖排模式）按页重排一遍（二阶性能回退），故进度回源独立成轻量缝。

### 3.3 旧 View 桥接桩 10 处处置

- 保留安全桩，桩体不抢手势、不弹旧对话框、不出空气泡；桩位注释已写明归属 B4-08~B4-10 剥桩批次，回源 `docs/锚点/B4-07-文字面上屏.md` §二交接与 `docs/审计-旧Activity双实现清点.md:159`，剥桩批次逐条替换。

### 3.4 grep 回证

- 模型层 6 处桩位已无 `= Unit`：`grep -n "= Unit" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt` 剩余 10 处，均为 3.3 桥接桩。
- 新增符号回证：`syncDialog` 字段与 `onDestroy` 收口、`refreshProgress()` 定义与调用均已写入文件（行号见 3.1、3.2）。

## 四、自查反例 / 改坏推演

- 反例 1（会不会误杀可达宿主）：逐条核了 manifest、两层工具扩展、详情页、通知、媒体接收器与七个上层调用方；若只看 import 计数会误判死壳，故判废标准按「用户可达路径」而非「有无 import」取证。
- 反例 2（逐页回调会不会把引擎按页重排）：初版接线 `onLayoutPageCompleted` 也走 `refreshFromReadBook()`；假设方案错误后回到模型派发点 `app/src/main/java/io/legado/app/model/ReadBook.kt:1601` 逐页循环，确认全量重排是二阶 jank，遂改为 `refreshProgress` 轻量缝。
- 反例 3（进度确认框会不会静默采用云端进度）：旧口径是先问用户；接线保留 ok/no 双分支，拒绝不回写、不脱朗读，避免把「确认」偷换成「自动覆盖本地进度」。
- 反例 4（控制器未初始化回调先到会不会 Lateinit 崩溃）：`cancelSelect`、`onLayoutPageCompleted` 均以 `::controller.isInitialized` 判空守卫；`refreshFromReadBook()` 既有守卫不变。
- 反例 5（对话框会不会持有已销毁宿主）：`syncDialog` 在 `onDestroy` dismiss 并置空；二次弹起先收旧框，不叠第二个框。
- 改坏面：未新增 layout / 资源 / 深链；未改 Manifest；未动旧壳与任何测试桩；`refreshProgress` 是控制器具体类方法，未上提 `ReaderShellHost` 接口，既有测试假实现无需补方法。

## 五、新发现问题（跨模块记录，移交对应批次）

- `app/src/main/AndroidManifest.xml:188` 注释仍写「翻页键处理待新壳接入」，实际媒体键 / 硬件键已在本壳接好（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:244` 媒体键、`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:281` 硬件键通道）——状态：待裁，本单未改 Manifest，留 manifest 注释批次订正。
- `ReadBook.upMsg` 菜单提示条在新壳无观察物（章节更新提示不上屏）——状态：已入队，归菜单 / 章节批次。
- 10 处旧 View 桥接桩未接线——状态：已入队，B4-08~B4-10 剥桩批次。
- 旧壳 20+ 旧对话框宿主接口在新壳仍未实现（`docs/审计-旧Activity双实现清点.md:159`），旧壳下线继续阻塞——状态：已入队，归 B4-31 单源化批次。

## 六、二阶 / 三阶影响

- 对 ReadBook 回调链：6 处接线全部回源 ReadBook 唯一状态源（R5），壳内未建第二份章 / 页 / 进度镜像；`refreshProgress` 只读 `ReadBook.durChapterIndex / durPageIndex`，不写回；`loadChapterList` 交 ViewModel 协程，不阻塞主线程。
- 对 androidTest：本单未改旧壳，45 个引用 `ReadBookActivity` 的用例编译与运行路径不变；新壳 0 测试引用，后续阅读页用例以锚点卡判据 1-4 为基线补。
- 对包体与启动路径：无新增布局 / 图片 / 字符串 / 权限 / 深链；Manifest 条目与 S-Pen 复用资源未增减；启动路径仍是书架 → `startActivityForBook` → 本宿主。
- 对后续单源化：本单只补齐新壳模型回调缺口，不推进旧壳删除；旧壳删除仍被对话框宿主接口集合阻塞；剥桩批次完成后，新壳才具备承接旧壳全部手势链路的条件。

## 七、门禁自测

- `data_scripts/kotlin-syntax-lint.py`（改动 2 个 kt 文件）：PASS（100% 校验通过，0 折行 / 0 大括号失衡 / 0 非法换行）。
- `data_scripts/check-frankenstein.py`（⑳ 双实现 / 弃用 / wip 分支）：PASS。
- `data_scripts/check-problem-finding.py`：本单报告单跑 PASS（现行通过 1 份 / 判红 0 份）；仓库聚合口径判红 2 份，分别为 `docs/验收-B30双单-2026-11-29.md` 与 `docs/验收-D14-2026-11-29.md`（B30 / D14 红线单既有未提交文档），本单零判红，按红线不代为补节。
- `data_scripts/check-report-fields.py`（显式判本单报告）：PASS（锚点卡 / 结论 / 反例节 / ≥5 锚点齐全）。
- `data_scripts/check-anchor-card.py`（M-08 编号反查）：PASS（主对象 Q585 命中 `docs/锚点/Q585-InkReadActivity处置.md`）。
- `data_scripts/check-symbol-existence.py`：PASS（NODEF 0 / ARITY 0 / PACKAGE 0）。
- `data_scripts/check-anchor-normalize.py`：本单报告单跑 code=0、0 违规；仓库聚合口径 FAIL 共 78 条，全部位于 `docs/验收-B30双单-2026-11-29.md`（B30-R1/R2 红线单既有未提交文档），本单零违规，按红线不代为修改。

## 八、未验证项

- 未本地编译（铁律）：对话框主题、进度条逐页上屏、确认 / 取消分支的真机表现，留云端 CI 与验收代理核对。
- S-Pen 远程动作入口在无三星设备环境未实测可达性；Manifest 条目未改，行为相对处置前无变化。
