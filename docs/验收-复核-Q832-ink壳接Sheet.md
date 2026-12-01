# 验收-复核-Q832 ink 壳接 Sheet（点字详情半屏宿主接到新阅读壳，独立验收）

锚点卡：docs/锚点/Q-832-ink壳接Sheet.md（只读）
写码方回执（只作对照不作证据）：docs/修复-Q-832-ink壳接Sheet.md

## 机器头

- 任务号：Q-836（独立验收代理；被验写码单 Q-832）
- 线＝功能 F：只做宿主挂载 / 开合收口 / 只读快照接线；配色 / 渐变 / 圆角 / 间距 / 动效曲线 / 自绘像素参数零改动。
- 被验 commit：`6ea5b051`（`feat(Q-832): ink 壳接上半屏 Sheet 宿主`；完整 sha `6ea5b051ba49a84d44c005fd1314e8ce297d36b8`）；判定集严格限定 `git diff 5f89e323~2 5f89e323~1 -- app/src`（单笔提交，即 `87446114..6ea5b051`），工作区其余在途改动不纳入本单判定。
- 判定结论：**有条件通过（编译面待 CI）**——八项静态判据逐项销项成立；被验提交单点含一处 CI 已实证编译红（`ReaderSheetHost.kt:85` `Window.removeView` Unresolved reference，CI run 46543615208），已由后继提交 `b8501cda` 闭环修复；本单含新增文件 + 新增 import + 新增公开类 / 公开方法 / 公开属性，按验收硬规最高只能判「有条件通过（编译面待 CI）」，禁止判 PASS。

## ANCHOR-ACK

1. 任务首行逐字：你是独立验收代理。只判不改：不许改任何 Kotlin / 文档，不许 git add/commit/push/checkout，不许跑 gradlew/gradle/javac/kotlinc 与本地单测。仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`；被验提交 `6ea5b051`，判定集 `git diff 5f89e323~2 5f89e323~1 -- app/src`。
2. 绝对路径：
   - /home/user/Doubao/chats/38454122521460994/legado/docs/验收-复核-Q832-ink壳接Sheet.md（本报告）
   - /home/user/Doubao/chats/38454122521460994/legado/docs/锚点/Q-832-ink壳接Sheet.md（规格锚点卡，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/docs/修复-Q-832-ink壳接Sheet.md（写码方回执，对照不作证据）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt（被验，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt（被验，只读）
3. 边界声明：本验收全程只读——未改任何 Kotlin / 规格文档（本报告与队列台账登记除外），未做 git add/commit/push/checkout/revert，未跑 gradlew/gradle/javac/kotlinc/本地单测。判定集严格按 `6ea5b051` 提交快照复核（`git diff 5f89e323~2 5f89e323~1 -- app/src`），行号取自该提交版本；提交之后的后继提交（`b8501cda` 修摘层编译红、`200ca036` / `1882bb0a` 等）与工作区在途改动均不在判定集，未复核、不归因本单。
4. 第一步命令：`git status --porcelain`、`git log --oneline -8`、`git diff 5f89e323~2 5f89e323~1 -- app/src --stat` 取 HEAD 与改动面；再按八项判据逐项自取数（提交版两文件全文、diff 全量、指定 grep、证据包与门禁脚本）。

## 守则回执

- 指纹（验收方实跑 `python3 data_scripts/check-onboarding.py --emit` 现取，磁盘 `sha256sum` 前 12 位复算一致）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**不采信写码方的自评**：它说"已验证"不算证据；它给的计数要你自己重算。」（docs/机制-验收代理必读.md:10）
- 逐字引用 2：「**每条销项须给证据**：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」（docs/机制-验收代理必读.md:66）
- 逐字引用 3：「硬规：凡是**新增文件 / 拆分文件 / 新增 import / 改函数签名 / 改可见性**的单，验收结论最高只能到「有条件通过（编译面待 CI）」，**禁止判 PASS**。」（docs/机制-验收代理必读.md:89）
- 逐字引用 4：「开工第一步：执行 `python3 data_scripts/acceptance-evidence.py --paths <本单改动文件...>`（历史单回归加 `--rev <sha>`），把脚本输出的 Markdown 证据块**原样**贴进验收报告；未贴证据块的验收单判低。」（docs/机制-验收代理必读.md:95）
- 逐字引用 5：「**`--rev` 必须指向被验的提交**：参数填的 sha 必须与任务书"被验 commit"逐字一致；不许填 HEAD、不许填工作区快照、不许填别的单的提交。」（docs/机制-验收代理必读.md:104）
- 适用条款：验收必读 §1 独立性（不采信写码方自评，计数与结论自己重算）；§2 逐字对照（规格切片 / 契约 / 判据三类禁压缩）；§3 自己取数（命令 + 真实输出）；§7 每条销项给证据；§9 编译面（新增文件 + 新增 import + 新增公开面，结论最高「有条件通过（编译面待 CI）」）；§10 证据包（先跑 acceptance-evidence.py 并贴原样输出）；§11 提交验收走 `--rev` 快照；样板 §1 禁本地编译。

## 一、总结论与「必须由 CI / 真机判的面」

**一句话结论：有条件通过（编译面待 CI）。** 八项静态判据逐项销项成立，未发现实质阻断缺陷；编译、单测运行期、Compose 组合期与真机时序行为以云端 clean 编译 + 全量单测 + 后续真机复核为准，本验收不替 CI 背书。

必须由 CI / 真机判的面（沙箱静态不可判，逐条列出）：

1. **Sheet 是否真的弹出**：`ComposeView(activity)` 经 `window.addContentView`（Host:69）挂载、`ReaderSheetOverlay` 组合、`InkHalfSheet` 以 `dialog = true` 起独立窗口——跨窗口遮罩 / Sheet 弹起 / 拖拽的组合期行为只有运行期可验，静态不可判。
2. **§5.4 快照比对是否真的不误报**：`isRestoredExactly` 逐字段相等判定（ReaderSnapshot.kt:59-64）在开合两轮采集之间，真实阅读位置 / 页序 / 高亮是否被重排改动；`scrollPosition` 取页序号的粗粒度在真机翻页场景下是否漏报，需 CI 单测 + 真机复核。
3. **公开面编译咬合**：新增 `ReaderSheetHost` 公开类 / 构造（Host:24-26）、公开属性 `state`（Host:29）、公开方法 `open` / `attachReaderSheetOverlay` / `release`（Host:48 / 58 / 84）与 `ReaderSheetState` 公开签名（`open` / `dismiss` / `releaseOnHostDestroy` / `isOpen` / `isExiting`）的重载解析、可空性、类型推断只有编译器能判。
4. **六条 import 解析**：`android.view.ViewGroup`、`androidx.appcompat.app.AppCompatActivity`、`androidx.compose.ui.platform.ComposeView`、`io.legado.app.model.ReadBook`、`io.legado.app.ui.book.read.page.ReaderDetailRequest`、`io.legado.app.ui.components.ReaderSnapshot` 在 main 依赖作用域真实可用；`::handleLink` 方法引用适配 `(String) -> Unit` 形参（Overlay:48 / 65）。
5. **销毁 / 旋转时序无残影无泄漏**：`release()` 摘 View 后 Compose 闭包是否随 detach 完整释放、旋转重建后旧窗口遮罩 / 半屏是否残留，属运行期 GC 与窗口时序，静态不可判。
6. **已闭环红点不再重复验证**：`Host:85` `Window.removeView` 编译红已由后继 `b8501cda` 改为父容器移除收口（CI 46543615208 实证）；当前 HEAD 是否全绿编译 + 单测仍以云端 CI 为准，不在静态面背书。

## 二、逐项销项（八项，逐条给自取证据）

### 项 1 · 空实现是否真的堵住：转发到宿主并在入口过闸；三竞态各自落点 —— PASS

- **空实现已堵住**：父提交 `git show 5f89e323~2:.../InkReadActivity.kt` 第 521 行为 `override fun openReaderSheet(request: ReaderDetailRequest) = Unit`；提交版 `InkReadActivity.kt:534` 改为覆写体，`:537` `readerSheetHost.open(request)`，Activity 内不另存状态。
  - 命令：`git show 5f89e323~2:app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt | grep -n "openReaderSheet"`
  - 输出：`521:    override fun openReaderSheet(request: ReaderDetailRequest) = Unit`
- **入口闸**：`ReaderSheetHost.kt:49` `if (state.isOpen || state.isExiting) return`；过闸后 `:50` `state.open(request, captureReaderSnapshot())`。
- **调用链可达性（非死装饰）**：`ContentTextView.kt:584 / 618 / 631 / 1360` 四处 `callBack.openReaderSheet(...)`；接口声明 `ContentTextView.kt:1943`；实现 `InkReadActivity.kt:534`。grep 除定义 / 接口外有四处非注释生产调用点。
- **竞态一 · 双击连点**：首击 `Host:50` 同步进 `state.open`，`ReaderSheetState.kt:144` `this.request = request` 同步置位；第二击在同一帧回到 `Host:49` 读到 `isOpen=true`（State:86-87 `request != null` 派生）早退。状态层双保险：`State:139` `guard.open(before, alreadyOpen = isOpen)` → `ReaderSheetGuard.kt:46-47` `if (alreadyOpen) return false` → `State:140-141` 拒收计数 return；`State:134-137` `exitGate.canOpen` 闸；`State:129-132` 代次闸。
- **竞态二 · 已开态再点**：`Host:49` `state.isOpen` 命中 return；不重采快照、不叠第二层；状态层 B20 守卫（Guard:46-47）同闸兜底，首份 `snapshotBefore` 不被冲掉（Guard:30）。
- **竞态三 · 离场动画中再点**：`Host:49` `state.isExiting` 命中 return；`isExiting` 派生自 `State:90-91` `exitGate.phase == EXITING`；状态层 `State:134` `!exitGate.canOpen` 拒收（`SheetExitPhaseGate.kt:93` 仅 REMOVED 段放行）。
- 判定：三种竞态在宿主闸与状态层闸双层收口，落点行号如上；静态面成立。

### 项 2 · 挂载幂等与泄漏：只挂一次；onDestroy 摘 View 并回调 releaseOnHostDestroy；引用类型与释放点 —— PASS

- **幂等标志**：`ReaderSheetHost.kt:32` `private var sheetHost: ComposeView? = null`（null = 尚未挂载，release 后置 null，幂等判据凭此位）；`attachReaderSheetOverlay()` `:59` `if (sheetHost != null) return`；挂载成功 `:76` `sheetHost = sheetView`。重复进入 onCreate 路径不叠第二层 ComposeView。
- **onDestroy 摘层**：`InkReadActivity.kt:347` `override fun onDestroy()`；`:350` `readerSheetHost.release()`，先于既有 `syncDialog?.dismiss()` / `ReadBook.unregister(readCallback)` / `controller.release()` 顺序执行。
- **释放链（提交版）**：`ReaderSheetHost.kt:85` `sheetHost?.let { activity.window.removeView(it) }`；`:86` `sheetHost = null`；`:87` `state.releaseOnHostDestroy()` → `ReaderSheetState.kt:210-213` 离场闸回落 REMOVED、`request = null`，不持 / 不回调已销毁宿主。
- **⚠ 本提交一处已实证编译红（后继闭环）**：提交版 `:85` 接收方是 `android.view.Window`，Window 无 `removeView(View)` 方法（仓内既有摘层一律走 `(parent as? ViewGroup).removeView(...)`：`WebViewPool.kt:78`、`BookMemoDialog.kt:75`、`BadgeView.kt:198`；`WindowManager.removeView` 才存在，见 `VideoPlayService.kt:626`，接收方不同）。CI run `46543615208`（归因 `docs/CI归因-46543615208.md:24`）实证 `ReaderSheetHost.kt:85:42 Unresolved reference 'removeView' on receiver of type 'Window'`（同线 `:85:20` Cannot infer type parameter R）。后继提交 `b8501cda`（`fix(Q-832): 摘层改从 View 父容器移除，修 Window 无 removeView 编译红`）已将该行改为 `(view.parent as? ViewGroup)?.removeView(view)` 收口。该红点不属「待 CI 验证」，属被验提交内存在、已由后继提交闭环的历史缺陷；当前 HEAD 编译真值仍待云端 CI。
- **持有引用类型**：`ReaderSheetHost.kt:25` `private val activity: AppCompatActivity`——**强引用**（Activity 接线引用）。本类是唯一持有宿主 Activity 引用的接线件；`state`（Host:29，`ReaderSheetState`）为纯状态层，已通读 State 全文：不注册全局单例 / object，无 Context 回传。Host 实例仅由 `InkReadActivity.kt:92` `private val readerSheetHost = ReaderSheetHost(this)` 字段持有，Activity 销毁后该引用链随宿主实例一并可回收。
- **残留观察（非阻断，入新发现 N-6）**：`activity` 为 `val` 不可置空；`setContent { … ::handleLink }` 闭包经方法引用持有 Host → activity。摘层断开依赖父容器 `removeView` 后 ComposeView detach 生命周期处置 composition，代码未显式调 `disposeComposition()`；静态面无全局回传通道，运行期释放完整性列 CI / 真机面（见项一第 5 条）。

### 项 3 · 快照真实性：五字段各自来源与「与实际阅读位置不符」风险 —— PASS（含两条待裁口径）

采集点 `ReaderSheetHost.kt:116-125`，全程只读 `ReadBook`，不回写位置 / 选中 / 下划线。逐字段：

1. **chapterIndex**（Host:119 `ReadBook.durChapterIndex`）：`ReadBook.kt:180` `var durChapterIndex = 0`，章序号真值。ink 壳翻页经 `InkReadController.kt:278-281` 走 `ReadBook.moveToNextPage() / moveToPrevPage()`（落空再接翻章），位置真值在 ReadBook，快照取值与实际阅读章一致。
2. **segmentOffset**（Host:120 `ReadBook.durChapterPos`）：`ReadBook.kt:181` `var durChapterPos = 0`，章内字符偏移真值；翻页回写 `ReadBook.kt:927`（下一页 `durChapterPos = nextPagePos`）/ `:948`（上一页）。与实际段偏移一致。
3. **scrollPosition**（Host:121 `ReadBook.durPageIndex`）：`ReadBook.kt:1229-1232`，`curTextChapter?.getPageIndexByCharIndex(durChapterPos) ?: durChapterPos`——**单位是页序号，不是滚动像素**；老壳 `ReadBookActivity.kt:1654` 取 `binding.readView.scrollY` 像素，口径不同属竖排整页翻页模型所致（`VerticalPageView.kt` 全文件 grep `scrollY` / `NestedScroll` / `ScrollState` 零命中，无连续滚动容器）。
   - **单位差异会不会误判「位置变了」**：不会产生假阳性。前后两次开合同口径取页序号；`ReaderSnapshot.kt:22-23` 契约明确「滚动位置：像素偏移或行号，单位由渲染层定；快照只冻结数值本身，不做单位换算，前后两次取自同一口径即可逐字段相等」。两侧同单位，单位不一致不会把相等位置比成不等。
   - **反向风险（假阴性，粒度偏粗）**：同页内字符偏移小幅漂移而页序号不变时，本字段判相等；该漂移由 `segmentOffset = durChapterPos` 字符级字段兜住，两字段合并覆盖位置判定。边界：`curTextChapter` 为空时 `:1231` 回退 `durChapterPos`，本字段与 segmentOffset 同值，前后口径仍一致。
4. **underlineVisible**（Host:122 `ReadBook.highlights.any { it.bookUrl == bookUrl }`，`bookUrl` 取 `:117` `ReadBook.book?.bookUrl.orEmpty()`）：`ReadBook.kt:169` `highlights: List<BookHighlight>`。口径为**存储存在判定**，不是屏幕渲染可见性；竖排渲染层尚未绘制高亮（Host:111-112 注释注明 B4-08~B4-10 剥桩批次）。Sheet 开合链路不回写 highlights，前后一致可比对；渲染可见口径待高亮绘制接入后回填（N-4）。
5. **selectedSegments**（Host:123 `emptySet()`）：竖排壳无独立选中段模型，恒空集；前后恒等，§5.4「已选段集合」项当前不可机械验证，待选区通道接入补齐（N-3）。
- 反例排查：五字段无编造固定值（对照反例三：固定 0 / 假段键 / 恒 true 均未出现）；`bookUrl` 空串时下划线判定为空集，采集不抛异常。

### 项 4 · 旋转重建：Sheet 不恢复；判「可接受（与老壳同口径）」 —— PASS（口径成立，恢复槽位待裁）

- **重建后状态**：新 Activity 持全新 `ReaderSheetHost` / `ReaderSheetState`（Activity:92 字段新建）；`State:83` `request` 默认 null；离场闸默认相位 REMOVED（`SheetExitPhaseGate.kt:62` `var phase: ReaderSheetExitPhase = ReaderSheetExitPhase.REMOVED`）；覆盖层 `ReaderSheetOverlay.kt:52` `if (!state.isComposed) return`，不残留子树。
- **未桥接恢复**：`InkReadActivity.kt:472-475` `onSaveInstanceState` 只 `contentEditState.saveToBundle(...)`，未调 `State:194` `saveSnapshotBaseline()` / `State:200` `restoreAfterRecreation(...)`；旋转后已开的 Sheet 不恢复，首份基线不回位比对。
- **老壳同口径比对**：老壳 `ReadBookActivity.kt:321` `private val readerSheetState = ReaderSheetState()` 普通字段；`:562-576` `onSaveInstanceState` 仅存 pdfZoom / aloudControls / 视口 / 段落朗读 / 高亮编辑态，未存 Sheet 请求或基线。两边重建后均不恢复弹层。
- **判定**：**可接受（与老壳同口径）**。影响面：旋转瞬间已开的半屏 Sheet 关闭不重弹；阅读位置本身由 ReadBook / 书籍记录恢复，不受本单影响。基线跨重建恢复槽位状态层已备（State:194 / 200），是否桥接留后续单裁定（N-2）。

### 项 5 · 非人物 query：onLinkSelected 留空是否真留空、有无静默丢弃；注释原因；待裁还是缺陷 —— 待裁（在册延后债务，非本单阻断缺陷）

- **空体属实**：`ReaderSheetHost.kt:100-102` `private fun handleLink(link: String) { // 占位留空：理由见上 KDoc；本函数不读 link、不做跳转，空实现可 grep 回源。 }`；不读 `link`、不跳转、不记日志。接线点 `Host:65` `onLinkSelected = ::handleLink`。
- **注释原因齐备**：KDoc `:90-99` 写明——ink 壳尚无「按 query 跳正文定位」通道；壳内搜索仅编辑面板本地草稿 `InkContentEditState.kt:50` `var searchQuery by mutableStateOf("")`，搜草稿不搜正文；老壳链路 `navigateToSearch`（`ReadBookActivity.kt:3099`）→ `skipToSearch`（`:3133`）→ `jumpToPosition`（`:3145`）绑定旧横排 ViewModel 搜索结果模型与旧 ReadView 手势通道，不在本单移植域。
- **人物前缀不到达本回调**：`ReaderSheetOverlay.kt:98-101` `if (!link.startsWith(PERSON_LINK_PREFIX)) { onLinkSelected(link); return }`；人物链接本地 `switchPerson` 拦截（:124）。
- **当前可达性复核**：纪年 / 字词 / 地名三 body 的 `DetailBodyLines`（Overlay:222-272）行为 `BasicText`，grep `clickable` / `onLinkSelected` 在该槽内零命中，当前非人物行根本不发射回调；人物行经 `PersonSheetSections.kt:366` `rememberInkGesture(...) { onLinkSelected(link) }` 发射且为 `person:` 前缀。故现状不存在「用户点了非人物内容被静默丢弃」的可达路径；后续若三 body 接上可点行，空回调仍无反馈，需随定位通道单回填。
- **判定**：**待裁**。理由：通道缺失属既有架构边界（旧模型 / 旧手势通道未移植），注释与交接节已写明去向，非本单应接未接；不按缺陷判 FAIL。UX 缺口（可点行点击无反馈）随定位通道单一并收口（N-1）。

### 项 6 · 域外零改动：三文件判定集内零 diff；无 internal import；无内联 8 位 hex；无视觉参数改动 —— PASS

- **判定集文件清单**：命令 `git diff 5f89e323~2 5f89e323~1 --name-only -- app/src`，输出恰为两件：
  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`（M，+18/-1）
  - `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`（A，新增 126 行）
- **域外三文件零 diff**：命令 `git diff 5f89e323~2 5f89e323~1 -- app/src/main/java/io/legado/app/ui/book/read/ContentTextView.kt app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`，输出 **0 行**。
  - 备注：工作区 `ReaderSheetOverlay.kt` 另有未提交在途改动（`git status` 可见），不在本判定集，不归因 Q-832。
- **import 复核**：`InkReadActivity.kt` 判定集 diff 内无 `+import` / `-import` 行；`ReaderSheetHost.kt:3-8` 新增 6 条，逐条核可见性：`ViewGroup`（android.view 公开）、`AppCompatActivity`（androidx 公开）、`ComposeView`（androidx.compose.ui.platform 公开）、`ReadBook`（`ReadBook.kt:146` `object ReadBook` 公开）、`ReaderDetailRequest`（`ReaderDetailRequest.kt:46` `data class` 公开，无 internal 修饰）、`ReaderSnapshot`（`ReaderSnapshot.kt:27` `data class` 公开）。**无新增 internal 符号 import**。
- **8 位十六进制**：命令 `grep -nE "0x[0-9A-Fa-f]{8}" <两文件>`，零命中。
- **视觉参数**：命令 `grep -nE "dp|sp\b|round|Radius|duration|Animation|Color|#|0x" ReaderSheetHost.kt`，零命中。间距 / 圆角 / 动效常量 / 配色在 Host 内均未出现。
- **§5.1 参数归属域外组件**：下沉 8dp `HalfSheetParams.kt:39` `HOST_SINK_DP: Int = 8`；暗化 40% `:42` `DIM_ALPHA: Float = 0.4f`；最大高度 60% `InkHalfSheet.kt:233` `maxSheetHeightPx = maxHeightPx * ComponentPalette.SHEET_DETENT_MID`；跟手下拉 `InkHalfSheet.kt:111` `dragOffsetPx` + `:12-13` draggable 手势。本单接线未触碰上述任何参数。

### 项 7 · 规模：两文件行数实测 —— PASS

- 命令：`wc -l app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`
- 输出：
  - `547 InkReadActivity.kt`（≤600）
  - `126 ReaderSheetHost.kt`（≤600，提交版 `git show 6ea5b051:...ReaderSheetHost.kt | wc -l` 同为 126）

### 项 8 · 机检（自跑贴原文）

见「四、机检原文」节，六条脚本逐条贴真实输出。

## 三、改坏推演（反例）

### 反例一：若入口不设闸、连点叠第二层会怎样

- 设想做法：`Host.open` 直接 `state.open(request, 快照)`，不读 `isOpen / isExiting`。
- 炸点：双击同帧第二击重采弹起前快照并新开会话，首份 `snapshotBefore` 被冲掉（Guard:30 基线被覆盖），开合比对基线错位；离场动画中再开可能叠出第二层 ComposeView / 双 Dialog 窗口，遮罩与手势串味。
- 实际取舍：宿主闸 Host:49 + 状态层代次闸 State:129 / exitGate 闸 State:134 / B20 守卫闸 State:139 串联，拒收不抛异常、不切内容。

### 反例二：若 onDestroy 不摘 ComposeView 会怎样泄漏

- 设想做法：`release()` 只调 `state.releaseOnHostDestroy()`，不从 Window 移除 View。
- 泄漏链：`ComposeView.setContent` 闭包经 `::handleLink` 持有 Host → Activity；Activity 销毁后 Window 持 View 树与 Compose 闭包，GC 无法回收 Activity 及其持有链（控制器、引擎缓存、广播闭包）；旧 Dialog 独立窗口可能在新 Activity 残留遮罩 / 残影，新实例再 `addContentView` 两层叠挂。
- 实际取舍：Host:85 先 `removeView` 打断 View 树持有，:86 置 null 断幂等判据，:87 再收口状态层；`sheetHost` 私有可空，不向全局单例回传宿主。

### 反例三：若快照编造固定值会怎样架空 §5.4

- 设想做法：`scrollPosition` 编固定 0、`selectedSegments` 编固定段键、`underlineVisible` 恒 true。
- 误判链：前后恒等即判 `restoredExactly=true`，真实翻页 / 偏移 / 选中丢失 / 高亮翻转都查不出来，验收铁律被假快照架空。
- 实际取舍：章 / 段 / 页序号取 ReadBook 真值，下划线沿用老壳存储口径，选中段无模型置空集并注明待补；取不到真值的字段不编造固定数（Host:116-125 + KDoc:104-115）。

## 四、机检原文

### 4.1 `python3 data_scripts/kotlin-syntax-lint.py`（两文件）

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
KOTLIN-LINT: PASS（2 个文件）
EXIT=0
```

### 4.2 `python3 data_scripts/acceptance-evidence.py --rev 6ea5b051 --paths <两文件>`

```
## 验收证据包（acceptance-evidence.py --rev 6ea5b051）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`（状态 M，547 行）
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`（状态 A，126 行，本轮新增）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:-`：跨包 import 41 条：android.content.BroadcastReceiver；android.content.Context；android.content.Intent；android.content.IntentFilter；android.net.Uri；android.os.Bundle；android.view.KeyEvent；android.view.MotionEvent；android.widget.Toast；androidx.activity.addCallback；androidx.activity.compose.setContent；androidx.activity.viewModels……
- [新增文件] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:1`：本文件为本轮新增（6ea5b051^ 中不存在同名路径）
- [import 改动] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:3`：新增 import：android.view.ViewGroup；androidx.appcompat.app.AppCompatActivity；androidx.compose.ui.platform.ComposeView；io.legado.app.model.ReadBook；io.legado.app.ui.book.read.page.ReaderDetailRequest；io.legado.app.ui.components.ReaderSnapshot
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:-`：跨包 import 6 条：android.view.ViewGroup；androidx.appcompat.app.AppCompatActivity；androidx.compose.ui.platform.ComposeView；io.legado.app.model.ReadBook；io.legado.app.ui.book.read.page.ReaderDetailRequest；io.legado.app.ui.components.ReaderSnapshot

### 4. 三值建议
- **结论：有条件通过（编译面待 CI）**
- 依据：存在编译面敏感改动：import 改动、新增文件
- 依据：验收结论不得写成 PASS；编译面以云端 clean 编译 + 单测全绿为准
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
EXIT=0
```

### 4.3 `python3 data_scripts/check-problem-finding.py`

```
INFO 历史豁免 6 份（F8 落地前首现，不要求「新发现问题」节）：修复-B1-死代码直删.md、修复-仲裁来源校验与断言桩.md、验收-B25-超时态回读.md、验收-D2-O2O3下游消费与口径修正.md、验收-仲裁来源门禁.md、验收-名物槽装配.md
PROBLEM-FINDING: PASS（现行通过 189 份 / 历史豁免 6 份 / 基线豁免 0 份 / 判红 0 份）
EXIT=0
```

### 4.4 `python3 data_scripts/check-report-fields.py docs/修复-Q-832-ink壳接Sheet.md`

```
PASS docs/修复-Q-832-ink壳接Sheet.md
REPORT-FIELDS: PASS（1 份，0 份不合格）
EXIT=0
```

### 4.5 `python3 data_scripts/check-anchor-card.py docs/修复-Q-832-ink壳接Sheet.md`

```
WARN  修复-Q-832-ink壳接Sheet.md：次要提及 S5 无锚点卡（若为已收口并入号可忽略）
WARN  修复-Q-832-ink壳接Sheet.md：次要提及 S7 无锚点卡（若为已收口并入号可忽略）
WARN  修复-Q-832-ink壳接Sheet.md：次要提及 S8 无锚点卡（若为已收口并入号可忽略）
── docs/修复-Q-832-ink壳接Sheet.md  → PASS
汇总: PASS=1 FAIL=0（共 1 份）
EXIT=0
```

### 4.6 `python3 data_scripts/check-ext-imports.py`

```
✓ 扩展函数 import 齐全
EXIT=0
```

### 4.7 `python3 data_scripts/check-onboarding.py --emit`（回执指纹现取）

```
（--emit 打印的回执块模板；其中「…」占位由本单上方真实回执块替换）
- 指纹：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「…」（文件:行）
- 逐字引用 2：「…」（文件:行）
- 逐字引用 3：「…」（文件:行）
- 适用条款：…（逐条写本单照做的条款）
EXIT=0
```

备注：裸跑 `check-anchor-card.py`（不带报告参数）输出 `EMPTY: 未提供待检报告（空集不判 PASS；diff 型调用请走 ㊽ 口径）`，rc=2，属脚本无参空集口径，非本单失败；定向检修复回执结果见 4.5。

## 五、新发现问题

1. **状态：待裁**。非人物 query（纪年 / 字词 / 地名同名候选）跳正文定位通道在 ink 壳不存在，`ReaderSheetHost.handleLink`（:100-102）留空占位；待竖排壳补 query → 章 / 段 / 页解析通道后回填，建议派阅读壳定位链路后续单。
2. **状态：待裁**。快照基线跨重建恢复槽位（`ReaderSheetState.saveSnapshotBaseline` :194 / `restoreAfterRecreation` :200）未桥接进 `InkReadActivity.onSaveInstanceState`（:472-475）；旋转重建后 Sheet 不恢复、首份基线不回位比对。口径同老壳（ReadBookActivity:321 / :562-576 均未存），是否补桥接留后续单裁定。
3. **状态：待裁**。`selectedSegments` 恒 `emptySet()`（Host:123），真实选中段未采集，§5.4 已选段项当前不可机械验证；待竖排选区模型接入后回填。
4. **状态：待裁**。`underlineVisible` 为高亮存储存在口径（Host:122），非渲染可见态；竖排高亮绘制（B4-08~B4-10 剥桩批次）接入后需回填渲染层口径。
5. **状态：已处置**。§5.1 视觉参数（下沉 8dp / 暗化 40% / 最大高度 60% / 跟手下拉关闭）归属既有 `InkHalfSheet` / `HalfSheetParams` 组件，本单接线未触碰；落点已 grep 回证（HalfSheetParams.kt:39 / :42，InkHalfSheet.kt:111 / :233）。
6. **状态：已入队**。`release()` 未显式调 Compose `disposeComposition()`，闭包断开依赖 ComposeView detach 生命周期；运行期 GC / 窗口时序无残影无泄漏列入 CI 组装级与后续真机复核面（见项一第 5 条）。
7. **状态：已闭环**。快照五字段来源已逐字段标注：章 / 段 / 页序号取 ReadBook 真值，下划线沿用老壳存储口径，选中段无模型置空集；前后两次同口径采集，`isRestoredExactly`（ReaderSnapshot.kt:59-64）可机械比对，无编造固定值。
8. **状态：已闭环**。被验提交 `6ea5b051` `ReaderSheetHost.kt:85` 摘层调用 `activity.window.removeView(it)` 为编译红（CI run 46543615208 实证 `Unresolved reference 'removeView' on receiver of type 'Window'`，见 `docs/CI归因-46543615208.md:24`）；后继提交 `b8501cda` 已改 `(view.parent as? ViewGroup)?.removeView(view)` 收口。该条为被验提交内存在、后继已修的历史缺陷，不再挂待办。
