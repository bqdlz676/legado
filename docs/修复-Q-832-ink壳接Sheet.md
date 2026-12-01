# 修复回执 · Q-832 ink 壳接 Sheet（点字详情半屏宿主接到新阅读壳）
任务号: Q-832
锚点卡：docs/锚点/Q-832-ink壳接Sheet.md
线=功能 F（禁止改配色/渐变/圆角/间距/动效曲线；Sheet 外观全部由既有 InkHalfSheet 组件负责，本单未碰任何外观参数）
改动文件: `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`；新增 `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`
未验证项: 未本地编译、未跑 JVM 单测、未真机渲染；编译 / 运行期真值以云端 CI 为准；本单未 commit / push（开工基线 `81923f34`，收尾 HEAD `87446114` 为他人并发提交，本单改动均在工作区未入库）。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：ink 阅读壳 `InkReadActivity.openReaderSheet` 原是空实现 `= Unit`，点字后半屏 Sheet 不弹。本单把 Sheet 宿主接到 ink 壳：状态持有者 `ReaderSheetState`、覆盖层 ComposeView 挂载、入口双闸、只读快照采集、onDestroy 摘层收口全部接线；私有逻辑抽到同目录新件 `ReaderSheetHost.kt`，Activity 内只留转发调用。kotlin-syntax-lint 双文件 PASS；check-problem-finding PASS；check-ext-imports 输出「✓ 扩展函数 import 齐全」。

## 一、任务与范围

已实证缺口（任务书给定，不重新论证）：`InkReadActivity.kt:521`（改动前）`override fun openReaderSheet(request: ReaderDetailRequest) = Unit` 空实现；`ContentTextView` 已把人物 / 纪年 / 字词 / 地名四类命中打包成 `ReaderDetailRequest` 调该回调，ink 壳里半屏 Sheet 根本不弹。老壳 `ReadBookActivity.kt:1615`（`openReaderSheet`）、`ReadBookActivity.kt:1624`（`attachReaderSheetOverlay`）、`ReadBookActivity.kt:1649`（`captureReaderSnapshot`）是已验证参考实现，只借其三段结构，不照抄老壳 viewBinding 绑定。

覆盖口径：
1. `InkReadActivity` 持有 `ReaderSheetState`，实现 `openReaderSheet`：`isOpen || isExiting` 直接 return，不重复采快照、不叠层；在场时 `state.open(request, 快照)`。
2. 实现 `attachReaderSheetOverlay()`：`window.addContentView(ComposeView(this))`，内容为 `ReaderSheetOverlay(state, onDismiss = { state.dismiss(采快照()) }, onLinkSelected = { ... })`。
3. `captureReaderSnapshot(): ReaderSnapshot`：字段按 ink 壳真实状态取值；找不到的字段不编造，按最近真值取并在注释写清来源；`selectedSegments` 无模型置空集并写明。
4. 生命周期收口：`onDestroy` 摘覆盖层防 Window 泄漏；`ReaderSheetState` 不持有 Activity 引用；重复 attach 幂等只挂一次。
5. §5.4 铁律：开合前后阅读位置 / 滚动 / 下划线状态一字不差；Sheet 以 dialog 模式起独立窗口，不重排宿主。

硬约束遵守：未改 `ContentTextView` 请求打包逻辑（域外）；未改 `InkHalfSheet` / `ReaderSheetOverlay` 外观；未 import internal 符号；未内联 8 位十六进制；禁本地编译；不 commit 不 push。

## 二、改动清单（文件:行 + before/after）

### 2.1 `InkReadActivity.kt`（+18/-1，547 行 ≤600 预算）

- **字段（:88-93）**：新增 `private val readerSheetHost = ReaderSheetHost(this)`。状态持有者 / 覆盖层 View / 快照采集全部下沉到同目录 `ReaderSheetHost`，Activity 不复制窗口与状态逻辑。
- **onCreate 挂载（:242-244）**：控制器就位后调 `readerSheetHost.attachReaderSheetOverlay()`；注释写明 dialog 模式独立窗口、不重排宿主、幂等只挂一次。
- **onDestroy 收口（:347-350）**：首行调 `readerSheetHost.release()`，再走既有 `syncDialog`  dismiss / `ReadBook.unregister` / `controller.release()` 顺序。
- **回调转发（:534-538）**：before `override fun openReaderSheet(request: ReaderDetailRequest) = Unit`；after 转发 `readerSheetHost.open(request)`，Activity 内不另存状态。

### 2.2 新增 `ReaderSheetHost.kt`（126 行 ≤600）

- **`open(request)`（:48-51）**：入口闸 `state.isOpen || state.isExiting` 早退；过闸后 `state.open(request, captureReaderSnapshot())`。三种竞态处置写在 KDoc :41-46。
- **`attachReaderSheetOverlay()`（:58-77）**：`sheetHost != null` 幂等早退；新建 `ComposeView(activity)`，`setContent` 组合 `ReaderSheetOverlay(state, onDismiss = { state.dismiss(captureReaderSnapshot()) }, onLinkSelected = ::handleLink)`；`window.addContentView` 宽高 MATCH_PARENT。
- **`release()`（:84-88）**：`window.removeView(sheetHost)` 后置 null，再 `state.releaseOnHostDestroy()`；重复调用幂等。
- **`handleLink(link)`（:100-102）**：非人物 query 回调占位留空；不能接的理由见 §2.3。
- **`captureReaderSnapshot()`（:116-125）**：只读 `ReadBook` 真值构造 `ReaderSnapshot`，字段来源口径见 §2.4。

### 2.3 非人物 query 跳转通道复核结论：不能复用，明确留空

先读了 ink 壳与 `ContentTextView` 现状再判定：
- ink 壳内唯一搜索面在内容编辑面板本地草稿：`InkContentEditState.kt:50` `var searchQuery by mutableStateOf("")`，搜的是草稿文本，不是阅读正文，不构成「按 query 跳正文」通道。
- 老壳正文定位链路 `navigateToSearch`（`ReadBookActivity.kt:3099`）→ `skipToSearch`（:3133）→ `jumpToPosition`（:3145），绑定旧横排 `ReadBookViewModel` 搜索结果模型（`searchResultList` / `searchResultIndex` / `searchResultPositions`）与旧 `ReadView` 手势通道；ink 壳控制器（`InkReadController.kt`）只暴露 `seekTo(fraction)` / `openChapter` / 翻页通道，无 query → 章 / 段 / 页定位能力。
- 结论：本单不接该跳转，`handleLink` 留空并写注释说明；不静默丢弃、不假装接上。人物 `person:` 前缀链接已在 `ReaderSheetOverlay.handleSheetLink` 本地 `switchPerson` 拦截，不会到达本回调。

### 2.4 快照字段来源口径（找不到的字段不编造）

- `chapterIndex`：`ReadBook.durChapterIndex`（章序号真值，同老壳 :1652）。
- `segmentOffset`：`ReadBook.durChapterPos`（章内字符偏移真值，同老壳 :1653）。
- `scrollPosition`：竖排壳为整页翻页模型，`VerticalPageView` 无连续滚动容器 / `scrollY`（`VerticalPageView.kt` 全文件无 scrollY 字段）；取最近真值 `ReadBook.durPageIndex`（当前页序号，单位为页序号而非像素），开合前后两次同口径取值，逐字段可比对。
- `underlineVisible`：沿用老壳 :1655 口径 `ReadBook.highlights.any { it.bookUrl == bookUrl }`；竖排渲染层尚未绘制高亮（B4-08~B4-10 剥桩批次），此处冻结存储口径，前后一致即可比对。
- `selectedSegments`：竖排壳无独立选中段模型（`InkReadController.isTextSelected()` 恒 false，选区通道未接入），置 `emptySet()`，待选区接入后补齐。

### 2.5 未改动面

- `ContentTextView.kt` 请求打包逻辑零改动；`InkHalfSheet.kt` / `ReaderSheetOverlay.kt` / `ReaderSheetState.kt` / `ReaderSheetGuard.kt` 零改动；无颜色 / 字号 / 间距 / 圆角 / 动效常量变更；无新增 public 抽象层；老壳 `ReadBookActivity.kt` 零改动。

## 三、grep 证据（实跑输出）

### 3.1 四处必须锚点命中行号

```
$ grep -n "openReaderSheet\|attachReaderSheetOverlay\|captureReaderSnapshot\|onDestroy" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:244:        readerSheetHost.attachReaderSheetOverlay()
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:347:    override fun onDestroy() {
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:357:        super.onDestroy()
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:534:    override fun openReaderSheet(request: ReaderDetailRequest) {
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:50:        state.open(request, captureReaderSnapshot())
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:58:    fun attachReaderSheetOverlay() {
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:64:                    onDismiss = { state.dismiss(captureReaderSnapshot()) },
app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:116:    private fun captureReaderSnapshot(): ReaderSnapshot {
```

### 3.2 入口闸与幂等 / 摘层收口

```
$ grep -n "isOpen || state.isExiting\|sheetHost != null\|removeView\|releaseOnHostDestroy" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
49:        if (state.isOpen || state.isExiting) return
59:        if (sheetHost != null) return
85:        sheetHost?.let { activity.window.removeView(it) }
87:        state.releaseOnHostDestroy()
```

### 3.3 快照字段来源

```
$ grep -n "durChapterIndex\|durChapterPos\|durPageIndex\|highlights.any\|emptySet" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
119:            chapterIndex = ReadBook.durChapterIndex,
120:            segmentOffset = ReadBook.durChapterPos,
121:            scrollPosition = ReadBook.durPageIndex,
122:            underlineVisible = ReadBook.highlights.any { it.bookUrl == bookUrl },
123:            selectedSegments = emptySet(),
```

### 3.4 机检

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
KOTLIN-LINT: PASS（2 个文件）

$ python3 data_scripts/check-problem-finding.py
PROBLEM-FINDING: PASS（现行通过 188 份 / 历史豁免 6 份 / 基线豁免 0 份 / 判红 0 份）

$ python3 data_scripts/check-ext-imports.py
✓ 扩展函数 import 齐全
```

### 3.5 改动量

```
$ git diff --numstat app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
18	1	app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
（ReaderSheetHost.kt 为未跟踪新文件，git diff 不计入；实测 126 行）

$ git status --porcelain app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
 M app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
?? app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
```

## § 自查反例

### 反例一：若直接照抄老壳 viewBinding 会怎样炸

- 设想做法：把老壳 `ReadBookActivity.kt:1624-1642` 的 `attachReaderSheetOverlay` 连同其 `binding.readView`、`binding.textMenuPosition` 等 ViewBinding 字段一并搬进 ink 壳。
- 炸点 1（编译红）：ink 壳 `InkReadActivity` 走 `setContent { InkReaderBook(...) }` Compose 宿主，没有生成的 `*Binding` 类，`binding.readView` 在新壳无对象可绑；ViewBinding 字段引用解析不到，云端 CI 直接 `Unresolved reference: binding`。
- 炸点 2（视图模型错位）：老壳快照 `binding.readView.scrollY`（:1654）取的是旧横排 `ReadView` 连续滚动像素；ink 壳是 `VerticalPageView` 整页翻页模型，根本没有 `scrollY` 通道，照抄会取到不存在的字段，或被迫给自绘 View 造一个假滚动值。
- 炸点 3（贴皮违规）：老壳绑定的旧菜单条 / 旧分页 delegate 在竖排壳无对应物，照抄等于把旧 XML 结构翻译成 Compose 壳外接线，违反 R56 贴皮禁令。
- 实际取舍：只借老壳三段结构（入口闸 → 采快照 → state.open；挂载 ComposeView 到 window；onDismiss 回采快照 dismiss），视图取值全部改从 `ReadBook` 真值源现取，不引用任何 binding 字段。

### 反例二：若不摘覆盖层会怎样泄漏

- 设想做法：`onDestroy` 只调 `state.releaseOnHostDestroy()`，不把 `ComposeView` 从 `window` 移除。
- 泄漏链：`ComposeView.setContent { ReaderSheetOverlay(...) }` 的闭包捕获宿主 `Activity`（`captureReaderSnapshot` 经闭包读 `ReadBook`，宿主引用经 View 挂在 window 上）；Activity 销毁后，window 持有的 View 树与 Compose 闭包仍在，GC 无法回收 Activity 及其持有链（控制器、引擎缓存、广播接收器闭包），旋转重建 / 反复进出阅读页会逐次累积泄漏。
- 二阶影响：未摘的旧 ComposeView 随旧 window 存活，其内部 Dialog 独立窗口可能在新 Activity 上残留遮罩 / 半屏残影；新实例再 `addContentView` 时两层覆盖层叠挂。
- 实际取舍：`release()` 先 `window.removeView(sheetHost)` 打断 View 树持有，置 null 断幂等判据，再 `state.releaseOnHostDestroy()`；`sheetHost` 字段为私有可空，不向全局单例回传宿主。

### 反例三：若快照字段编造会怎样误判 §5.4

- 设想做法：`scrollPosition` 编一个固定 0、`selectedSegments` 编一组假段键、`underlineVisible` 恒取 true，凑齐 `ReaderSnapshot` 五字段。
- 误判链 1（位置假绿）：§5.4 要求开合前后「阅读位置、滚动位置一字不差」由 `isRestoredExactly` 逐字段机械比对。`scrollPosition` 若编造固定值，开合前后恒等，守卫判 `restoredExactly=true`；而真实翻页 / 滚动偏移若被 Sheet 重排改动，比对也查不出来，铁律被假快照架空。
- 误判链 2（选中集合假相等）：`selectedSegments` 编造固定集合，开合前后相同即判通过；真实选中段若在 Sheet 开合中丢失，快照比对无法暴露，与「已选段集合少一项即未还原」的契约相悖。
- 误判链 3（下划线状态翻转漏检）：`underlineVisible` 恒 true 会把「开合后下划线被清掉」的翻转判成相等；反之恒 false 会漏报残留高亮。
- 实际取舍：五字段全部标注来源——章 / 段 / 页序号取 `ReadBook` 真值；滚动位取最近真值页序号并注明单位口径；下划线沿用老壳存储口径；选中段无模型置空集并写明待补。取不到真值的字段宁可置空 / 取最近同源值，也不编造固定数。

## 四、二阶 / 三阶影响

- **直接效果**：ink 壳点字后四类详情半屏可弹；开合前后快照经既有 `ReaderSheetGuard` 逐字段比对，§5.4 有机械判据。
- **连带影响**：`ReaderSheetOverlay` / `ReaderSheetState` / 四个 body 调用点零改动，消费的仍是既有 `ReaderDetailRequest` 契约；`ContentTextView.CallBack.openReaderSheet` 签名未变，旧壳实现不受影响。`InkReadController` 未加新接口，快照只读 `ReadBook` 静态真值，不回写控制器状态。
- **用户行为**：点字出半屏；关闭后阅读位置 / 页序 / 下划线口径回到弹起前。非人物候选行（纪年 / 字词 / 地名同名）暂不可点跳转，属在册待裁债务，不呈现为可点死按钮（Overlay 侧空 query 不外跳）。
- **系统复杂度 / 维护成本**：新增一个内聚接线件 `ReaderSheetHost`（窗口挂载 + 闸 + 快照 + 占位回调），Activity 保持薄转发；未新增抽象层、未改数据契约。后续接正文定位通道时，只回填 `handleLink` 一处。

## 五、反例与边界

1. **同一 Activity 多次 open**：首份请求与弹起前快照由 B20 守卫锁定；第二次请求在 `open` 入口闸 `isOpen` 早退，状态层 `exitGate` / `guard.open` 另有兜底，不切换内容、不重采快照。
2. **双击连点**：`open` 同步置位 `request`，第二击同帧读到 `isOpen=true` 早退；即便两击在同一消息队列先后到达，状态层 B20 判重闸拒收第二份，首份基线不被冲掉。
3. **旋转重建**：新 Activity 持全新 `ReaderSheetHost` / `ReaderSheetState`（request=null，`isComposed=false` 不组合子树）；旧实例 `onDestroy → release()` 摘层 + 状态收口，不残留弹层。基线快照跨重建恢复槽位（`saveSnapshotBaseline` / `restoreAfterRecreation`）本单未桥接，口径同老壳，列入待裁。
4. **章节未加载 / 书为 null**：快照各字段取 `ReadBook` 兜底值（`durChapterIndex=0` / `durChapterPos=0` / `durPageIndex` 回退 `durChapterPos`），`bookUrl` 空串时下划线判定为空集；采集不抛异常、不崩。
5. **重复 attach**：`sheetHost != null` 幂等早退；`release()` 后不再复用本实例（随宿主销毁），不存在二次挂载叠层。
6. **非人物 query 到达回调**：`handleLink` 留空不跳转；人物 `person:` 前缀在 Overlay 本地拦截，不到达本回调；空 query / 空白链接不产生副作用。

## 六、认知成本

- 新增概念一条：**Sheet 宿主接线收口在 `ReaderSheetHost`，Activity 只转发**；状态纯层不持宿主，窗口挂载 / 摘层在 Host。
- 命名：`open` / `attachReaderSheetOverlay` / `release` / `captureReaderSnapshot` / `handleLink` 与老壳三段结构同名同义，接手者对照老壳 `ReadBookActivity:1615-1658` 即可回源。
- 快照口径集中写在 `captureReaderSnapshot` KDoc，下任补选区 / 滚动通道时只需替换对应字段取值，不动比对契约。

## 七、未验证项

- 未本地编译、未跑 JVM 单测、未真机渲染；lint PASS 不等于编译通过，ComposeView 挂载 / Dialog 独立窗口的运行期真值以云端 CI 为准。
- 旋转重建后 Sheet 不恢复（基线槽位未桥接）；该行为与老壳同口径，未在真机复核重建时序。
- `handleLink` 留空边界下，纪年 / 字词 / 地名候选行点击无跳转反馈；Overlay 侧是否置灰由既有组件契约决定，本单未复核其可点态。

## 八、交接（发现但未改的跨模块问题）

- **正文 query 定位通道**：老壳 `navigateToSearch` / `skipToSearch` / `jumpToPosition` 绑定旧 ViewModel 搜索模型与旧 ReadView；ink 壳要支持「Sheet 候选行 → 正文定位」需先在竖排壳补 query → 章 / 段 / 页解析通道，属后续独立单，不在本文件域。
- **快照选中段 / 下划线渲染口径**：选区模型与竖排高亮绘制归 B4-08~B4-10 剥桩批次；接入后需回填 `selectedSegments` 与 `underlineVisible` 的渲染层口径。

## 守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**R57 一条缺陷一单**：只修任务书点名的那一条。发现别的缺陷 → 记进报告"交接"节，**不要动手改**。」（docs/机制-子代理必读.md:10）
- 逐字引用 2：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 3：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 4：「**Kotlin 语法预检必跑**：`python3 data_scripts/kotlin-syntax-lint.py <你的文件>` 必须 PASS。」（docs/机制-子代理必读.md:73）
- 逐字引用 5：「不许跑 `gradle` / `gradlew` / `javac` / `kotlinc` / `assemble` / 单测。编译与单测真值只由云端 CI 给。」（docs/规范-工作模范样板.md:17）
- 适用条款：子代理必读 §0 R57 一条缺陷一单（正文定位通道 / 选区模型问题进交接节不动手）；子代理必读 §1 证据链（grep 真实输出 + 未验证项显式声明）；子代理必读 §7-1 Kotlin 语法预检必跑；子代理必读 §7-2 单文件 ≤600 行（Activity 547 / Host 126）；样板 §1 禁本地编译；样板 §9 每处改动 grep -n 贴真实输出；子代理必读 §8 拆分三自检（符号出处 / 包名 / 可见性，lint S5/S7/S8 已过）。

## 新发现问题

1. **状态：待裁**。非人物 query（纪年 / 字词 / 地名同名候选）跳正文定位通道在 ink 壳不存在，`ReaderSheetHost.handleLink` 留空占位；待竖排壳补 query → 章 / 段 / 页解析通道后回填，建议派给阅读壳定位链路后续单。
2. **状态：待裁**。快照基线跨重建恢复槽位（`ReaderSheetState.saveSnapshotBaseline` / `restoreAfterRecreation`）未桥接进 `onSaveInstanceState`；旋转重建后 Sheet 不恢复、首份基线不回位比对。口径同老壳，是否补桥接留后续单裁定。
3. **状态：已闭环**。快照五字段来源已逐字段标注：章 / 段 / 页序号取 `ReadBook` 真值，下划线沿用老壳存储口径，选中段无模型置空集；前后两次同口径采集，`isRestoredExactly` 可机械比对，无编造固定值。
4. **状态：判废**。曾考虑把老壳 `skipToSearch` / `jumpToPosition` 链路直接移植到 ink 壳作 query 跳转兜底；反例一 / 交接节已论证其绑定旧 ViewModel 搜索模型与旧 ReadView 手势通道，移植即贴皮越界，故判废，不实现。
