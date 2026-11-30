# Q585-InkReadActivity 处置锚点卡（审计 R-2）

- 订单：Q-585（审计 R-2「不工作的阅读宿主」处置：接线或判废）
- 日期：2026-11-29
- 分支：wip/q549-q553-20261129（HEAD 4493d43，改动未提交）
- 代码域：`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`、`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt`
- 红线：禁碰 B30-R1/R2、B29-R1、D14、D13 既有未提交改动；禁 git commit/push；禁本地编译。

## 一、事实（逐字回源，不转述）

1. 审计原文（`docs/审计-已入库提交质量-2026-11-29.md` 红 R-2 条）：`InkReadActivity 不工作的阅读宿主：单个文件内 16 处回调是空实现，其中包含翻页排版的核心回调（onLayoutPageCompleted）；要么接线（把 ReadView 侧实现接过来，按 ReadBookActivity:3129 同型委托），要么在入口层摘除，二选一。`
2. 旧壳真接线参照：`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3127` `override fun onLayoutPageCompleted(index: Int, page: TextPage)`，体内 `upSeekBarThrottle.invoke()` + `binding.readView.onLayoutPageCompleted(index, page)`。
3. 模型侧逐页派发：`app/src/main/java/io/legado/app/model/ReadBook.kt:1601` 与 `app/src/main/java/io/legado/app/model/ReadBook.kt:1732`，均为 `callBack?.onLayoutPageCompleted(index, page)`，在 `textChapter.layoutChannel` 逐页循环内触发。
4. 处置前宿主内桩位：`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt` 共 16 处 `= Unit`（模型回调 6 处 + 旧分页 View 桥接桩 10 处），另 2 处 `= false`。

## 二、可达性证据链（判废标准：是否有任何 manifest/路由/startActivity/深链指向且用户可达）

### 2.1 Manifest 声明
- `app/src/main/AndroidManifest.xml:191-203`：`<activity android:name=".ui.book.read.ink.InkReadActivity" android:exported="false" android:launchMode="singleTask" android:theme="@style/AppTheme.Light">`，带 `com.samsung.android.support.REMOTE_ACTION` intent-filter 与 S-Pen meta-data（`@xml/spen_remote_actions`，该 xml 同时被 `InkTimelineActivity` 复用，:223，非本宿主专属）。

### 2.2 直接启动 / 路由指向
- `app/src/main/java/io/legado/app/utils/ContextExtensions.kt:74`：普通非视频/非音频/非漫画书一律 `else -> InkReadActivity::class.java`。
- `app/src/main/java/io/legado/app/utils/FragmentExtensions.kt:102`：Fragment 侧同一 `else -> InkReadActivity::class.java`。
- `app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:1516`：书籍详情页「开始阅读」非漫画分支 `else InkReadActivity::class.java`。
- `app/src/main/java/io/legado/app/service/BaseReadAloudService.kt:1031`：朗读通知内容 PendingIntent `activityPendingIntent<InkReadActivity>("activity")`，点通知回阅读页。
- `app/src/main/java/io/legado/app/receiver/MediaButtonReceiver.kt:105`：`LifecycleHelp.isExistActivity(InkReadActivity::class.java)` 存在性分支。

### 2.3 上层调用方（普通书打开路径全部收敛到本宿主）
- `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:208`、`:219`：书架点开书 / 本地兜底。
- `app/src/main/java/io/legado/app/ui/about/ReadRecordActivity.kt:151`：阅读记录续读。
- `app/src/main/java/io/legado/app/ui/association/FileAssociationActivity.kt:105`：外部文件关联打开。
- `app/src/main/java/io/legado/app/ui/book/bookmark/AllBookmarkActivity.kt:88`：书签跳转续读。
- `app/src/main/java/io/legado/app/ui/book/import/BaseImportBookActivity.kt:86`：导入后打开。
- `app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt:511`：音频/朗读页回阅读。
- `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2186`：旧壳自身续读也经 `startActivityForBook` 落新壳。

### 2.4 深链 / 路由表 / 快捷方式 / 测试
- 无 scheme/host 深链指向本宿主（Manifest 内 scheme/host 检索仅命中其他 Activity）；无独立 Router 注册表；无桌面快捷方式配置。
- `app/src/test`、`app/src/androidTest`、`app/screenshot` 检索 `InkReadActivity`：0 命中。
- 旁证：`app/src/androidTest` 引用旧壳 `ReadBookActivity` 共 45 个文件（本单不动旧壳）。

### 2.5 设计定位（否决「过渡待删壳」）
- `docs/任务书-B4-阅读页.md:52` R8：「入口解析指新壳：普通书落 InkReadActivity；新壳接好后旧 ReadBookActivity 入口收口，先接后删」。
- 即：InkReadActivity 是目标宿主，ReadBookActivity 才是待删旧壳；不存在「把 InkReadActivity 摘入口、回退旧壳」的迁移单。

## 三、判定结论

- **不是死宿主**：书架 / 记录 / 书签 / 导入 / 关联文件 / 朗读通知 / 详情页七条用户可达路径均指向它。
- **不是第三种过渡壳**：设计文档明确新壳为收口目标，旧壳待新壳接线完成后再删（`docs/任务书-B4-阅读页.md:109`、`:186`、`:238`）。
- **处置分支：可达入口 → 接线**。模型层 6 处 `= Unit` 按旧壳同口径逐处接上；旧分页 View 桥接桩 10 处属在册延后债务（B4-08~B4-10），保留安全桩并写明归属，不静默吞回调。

## 四、接线对照表（原实现 → 新实现 → 旧壳参照行）

| # | 桩位（处置前） | 旧壳同口径实现 | 新壳接线 | 参照行 |
|---|---|---|---|---|
| 1 | `upMenuView() = Unit` | handler.post 重排菜单 / 书视图 / 章标题 | `refreshFromReadBook()` 回源章锚；菜单标题由 Compose 自 ReadBook 派生，不存镜像 | `ReadBookActivity.kt:1911-1917` |
| 2 | `loadChapterList(book) = Unit` | `ReadBook.upMsg(toc_updateing)` + `viewModel.loadChapterList(book)` | `viewModel.loadChapterList(book)`；旧侧 upMsg 菜单提示条在新壳无观察物，不复制 | `ReadBookActivity.kt:1919-1922` |
| 3 | `upPageAnim(upRecorder) = Unit` | `readView.upPageAnim(upRecorder)` 按动画偏好重绑 PageDelegate | `refreshFromReadBook()` 回源重排；竖排动画由 VerticalPageView 固定，无 delegate 切换物 | `ReadBookActivity.kt:1995-2000` |
| 4 | `sureNewProgress(progress) = Unit` | 进度冲突确认框，ok → `ReadAloud.detachReadAloudFollow()` + `ReadBook.setProgress(progress)`，no 留本地 | 同型确认框（`alert(R.string.get_book_progress)` + `cloud_progress_exceeds_current`），ok 脱朗读跟随并回写进度；`syncDialog` 随宿主销毁 dismiss | `ReadBookActivity.kt:3478-3488` |
| 5 | `cancelSelect() = Unit` | `runOnUiThread { readView.cancelSelect() }` 清选中 | 已初始化时 `controller.dismissBubble()` 清瞬时锚定态；文本选区本身归 B4-08~B4-10 | `ReadBookActivity.kt:2009-2013` |
| 6 | `onLayoutPageCompleted(index, page) = Unit` | `upSeekBarThrottle` + `readView.onLayoutPageCompleted`（进度节流） | `controller.refreshProgress()`：只重算派生进度，不按页重排引擎、不清气泡缓存 | `ReadBookActivity.kt:3127-3130`；`ReadView.kt:1237-1239` |

控制器新增轻量缝：`InkReadController.refreshProgress()`（`progress = readBookProgress()`），不重排、不清缓存；对照旧壳 `upProgressThrottle`。

## 五、可测判据（编译/CI 后由验收代理逐条核对）

1. 书架点开一本普通书，进入 `InkReadActivity`；章节排版逐页完成时，底部进度条随 ReadBook 当前页序号推进，不回退、不卡住。
2. 关闭「云端进度领先本地」时不弹框；开启同步且云端进度更新时弹确认框，确认后进度回写且朗读跟随被脱开，取消则留在本地进度；退出页面后对话框不泄漏。
3. 章节列表因编码切换重载时，`viewModel.loadChapterList(book)` 被调用，章节列表随之刷新。
4. 内容更新前 `cancelSelect` 清掉已展开气泡；翻页 / 章切换不留残留高亮锚点。
5. 10 处旧 View 桥接桩（滚动 / 选区起止 / 图片长按点击 / 点评 / 高亮点击 / 规则点击 / 详情半屏）在竖排壳自绘路径下不抢手势、不弹旧对话框、不出空气泡。
6. `kotlin-syntax-lint.py`、`check-frankenstein.py`、`check-problem-finding.py`、`check-anchor-normalize.py` 全 PASS。

## 六、边界兜底

- 控制器未初始化前模型回调先到：`cancelSelect` / `onLayoutPageCompleted` 均以 `::controller.isInitialized` 判空守卫，不 Lateinit 崩溃。
- 空章 / 单页：`readBookProgress()` 已在控制器内归零 / 归一，`refreshProgress()` 沿用该口径。
- 进度冲突二次弹起：先 `syncDialog?.dismiss()` 再开新框；`onDestroy` 收口销毁引用。
- 旧分页 View 桥接桩不可达：竖排壳文字面为自绘 VerticalPageView，不经 ContentTextView 旧手势桥；桩体只在旧 View 链路下被回调，当前无转发物。

## 七、二阶 / 三阶推演

- 二阶（ReadBook 回调链）：6 处接线全部回源 ReadBook 唯一状态源（R5），未在壳内建第二份章 / 页 / 进度镜像；`refreshProgress` 只读 `ReadBook.durChapterIndex / durPageIndex`，不写回。
- 二阶（性能）：`onLayoutPageCompleted` 逐页触发，若走全量 `syncChapterFromReadBook` 会把分页引擎（竖排模式）按页重排一遍；故新增 `refreshProgress` 轻量缝，重排仍只由章就绪 / 翻页 / 书变更等既有回调承担。
- 二阶（朗读）：确认采用云端进度时先脱朗读跟随再回写，避免朗读停在旧章旧页；拒绝则朗读状态不动。
- 三阶（androidTest）：本单未改旧壳，45 个引用 `ReadBookActivity` 的用例不受影响；新壳 0 测试引用，后续补阅读页用例时以本卡判据 1-4 为基线。
- 三阶（包体 / 启动路径）：无新增 layout / 资源 / 深链；Manifest 条目未改；`spen_remote_actions.xml` 为共享资源，不随本单增减。
- 三阶（单源化）：旧壳删除仍被 20+ 旧对话框宿主接口阻塞（`docs/审计-旧Activity双实现清点.md:159`），本单不推进旧壳下线；B4-08~B4-10 剥桩批次须逐条替换 10 处桥接桩。

## 八、交接与遗留挂账

- 已入队：10 处 ContentTextView.CallBack 桩（B4-08~B4-10 剥桩）；`ReadBook.upMsg` 菜单提示条无壳内观察物（菜单批次）。
- 待裁：`app/src/main/AndroidManifest.xml:188` 注释「翻页键处理待新壳接入」已陈旧（媒体键 / 硬件键在本壳已接，注释待后续批次订正）。
- 未验证：本单禁本地编译，对话框主题 / 进度条上屏表现留云端 CI 与真机验收。
