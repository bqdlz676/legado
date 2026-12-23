# 写码报告 W-407 · 批单一单三包（阅读器滚动条 / 章节列表面板 / 脚注弹窗）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{readerscrollbar,chapterlistpane,footnotepopup}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1384：
  - 包 A `core/src/main/java/io/legado/app/core/host/readerscrollbar/`：`ReaderScrollbarModel.kt`、`ReaderScrollbarHost.kt`、`ReaderScrollbarStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readerscrollbar/ReaderScrollbarHostTest.kt`（16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/chapterlistpane/`：`ChapterListPaneModel.kt`、`ChapterListPaneHost.kt`、`ChapterListPaneStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/chapterlistpane/ChapterListPaneHostTest.kt`（15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/footnotepopup/`：`FootnotePopupModel.kt`、`FootnotePopupHost.kt`、`FootnotePopupStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/footnotepopup/FootnotePopupHostTest.kt`（14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包状态迁移均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤199（硬顶 600）；每包 `@Test` ≥11，合计 45 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录与 `core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 阅读器滚动条状态机（readerscrollbar）

公开签名：
- `data class ScrollbarState(contentHeight, viewportHeight, offset, thumbVisible, dragging: Int/Int/Int/Boolean/Boolean)`（Model.kt:19）
- `sealed interface ScrollbarEvent`：`Measure(content, viewport)` / `Scroll(offset)` / `BeginDrag` / `DragTo(offset)` / `EndDrag` / `Reset`（Model.kt:30）
- `enum class ScrollbarMark { PLAIN, REJECTED, CLAMPED, GUARD, HIDDEN }`（Model.kt:55）
- `enum class ScrollbarStage { Ready, Degraded, Empty, Failed }`（Model.kt:68）
- `class ReaderScrollbarHost`：`dispatch(event): ScrollbarState`；可读 `state / stage / lastMark / stats / thumbHeight / progress`（Host.kt:31、36、40、45、55、63）
- `data class ReaderScrollbarStats(eventTotal, rejectedCount, clampedCount, guardCount, hiddenCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10、19、27）

判据编号 ↔ 落点 `文件:行`：
- 判据①（内容不高于视口时 thumb 不可见且 offset 恒 0，计 hidden）：Host.kt:94 `onMeasure` 隐藏分支（`thumbVisible=false`、`offset=0`、`hiddenCount+1`）。
- 判据②（offset 钳到 [0, content-viewport]，越界计 clamped）：Host.kt:165 `applyOffset`（`coerceIn(0, upper)`，越界 `clampedCount+1`、`hasClamped=true`）。
- 判据③（thumbHeight = viewport²/content，至少 24px；内容为 0 按 1 防除零计 guard）：Host.kt:55 `thumbHeight`（下限 `MIN_THUMB=24`，Host.kt:197）；Host.kt:87 内容 ≤0 分支 `guardCount+1`、`hasGuard=true`。
- 判据④（拖动中 `Scroll` 事件被忽略，计 rejected）：Host.kt:116 `onScroll`（`state.dragging` 为真 → `recordRejected()`，快照不动）。
- 判据⑤（progress = offset/(content-viewport)，分母 0 取 0.0）：Host.kt:63 `progress`（`span <= 0` 返回 `0.0`，否则 `offset/span`）。
- 判据⑥（Ready / Degraded(有 clamped/guard) / Empty(未测量) / Failed）：Host.kt:187 `recomputeStage`；Model.kt:68 `ScrollbarStage`。Failed 分支为契约对称预留，当前不可达。

### 2.2 包 B · 章节列表面板状态机（chapterlistpane）

公开签名：
- `enum class ChapterMark { NONE, READ, CURRENT, BOOKMARKED }`（Model.kt:14）
- `data class ChapterRow(index, title, mark: Int/String/ChapterMark)`（Model.kt:28）
- `data class PaneState(rows, current, reversed: List<ChapterRow>/Int/Boolean)`（Model.kt:41）
- `sealed interface PaneEvent`：`DataReady(rows)` / `DataMissing(reason)` / `Jump(index)` / `SetReversed(on)` / `MarkRead(index)` / `Reset`（Model.kt:50）
- `enum class PaneMark { PLAIN, REJECTED, PRIORITY, IDENTICAL }`（Model.kt:75）
- `enum class PaneStage { Ready, Degraded, Empty, Failed }`（Model.kt:86）
- `class ChapterListPaneHost`：`dispatch(event): PaneState`；可读 `state / stage / lastMark / stats / displayRows()`（Host.kt:28、33、37、41、75）
- `data class ChapterListPaneStats(eventTotal, rejectedCount, priorityCount, repeatedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10、18、25）

判据编号 ↔ 落点 `文件:行`：
- 判据①（`Jump` 越界 <0 或 ≥size 被拒并计 rejected，索引不动）：Host.kt:107 `onJump`（边界检查 → `rejectedCount+1`、`hasRejected=true`，`current` 不变）。
- 判据②（`MarkRead` 置 READ，current 行 mark 恒为 CURRENT，优先于 READ，计 priority）：Host.kt:80 `viewRows`（输出视图 current 行覆盖为 CURRENT）；Host.kt:147 `onMarkRead`（命中 current → `priorityCount+1`、`lastMark=PRIORITY`）。
- 判据③（reversed 只影响输出顺序，不影响 index 语义）：Host.kt:75 `displayRows`（仅翻转展示列表，`state.rows` 源顺序与 `current` 索引不动）。
- 判据④（同 index 重复 `MarkRead` 幂等，不重复计）：Host.kt:138 `onMarkRead`（原始 mark 已为 READ → `repeatedCount+1`、`IDENTICAL`，快照不改）。
- 判据⑤（空列表进 Empty；`DataMissing` 且已有数据进 Failed 并保留）：Host.kt:86 `onDataReady`（`hasData = rows.isNotEmpty()`）；Host.kt:99 `onDataMissing`（`failed=true`，既有行保留）。
- 判据⑥（Ready / Degraded(有 rejected) / Empty / Failed）：Host.kt:169 `recomputeStage`；Model.kt:86 `PaneStage`。

### 2.3 包 C · 脚注弹窗状态机（footnotepopup）

公开签名：
- `data class Footnote(id, label, text: String/String/String)`（Model.kt:17）
- `data class PopupState(footnotes, openedId, anchorY, phase: Map<String,Footnote>/String?/Int/String)`（Model.kt:31）
- `sealed interface PopupEvent`：`DataReady(list)` / `Open(id, anchorY)` / `Close` / `DataMissing(reason)` / `Reset`（Model.kt:41）
- `enum class PopupMark { PLAIN, REJECTED, CLAMPED, HIT, OVERWRITE, EMPTY_NOTE }`（Model.kt:64）
- `enum class PopupStage { Ready, Degraded, Empty, Failed }`（Model.kt:77）
- `class FootnotePopupHost`：`dispatch(event): PopupState`；可读 `state / stage / lastMark / stats`（Host.kt:27、32、36、40）
- `data class FootnotePopupStats(eventTotal, rejectedCount, clampedCount, hitCount, overwriteCount, emptyNoteCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10、20、29）

判据编号 ↔ 落点 `文件:行`：
- 判据①（`Open` 不存在的 id 被拒计 rejected，不改 openedId）：Host.kt:94 `onOpen`（`footnotes[id] == null` → `rejectedCount+1`、`REJECTED`，打开位与锚点不动）。
- 判据②（anchorY 钳到 [0, 10000]，越界计 clamped）：Host.kt:100 越界判定；Host.kt:114 `coerceIn(ANCHOR_MIN, ANCHOR_MAX)`；边界常量 Host.kt:172、175。
- 判据③（`Close` 只清 openedId 与 anchorY，缓存保留；再次 Open 同 id 直接命中计 hit）：Host.kt:126 `onClose`（`openedId=null`、`anchorY=0`，`footnotes` 不动）；Host.kt:107 同 id 再开 → `hitCount+1`、`HIT`。
- 判据④（同 id 重复 `DataReady` 后写覆盖计 overwrite）：Host.kt:78 `onDataReady`（已存在 id 逐条 `overwriteCount+1`，新表整体替换旧表）。
- 判据⑤（text 为空的脚注仍可打开，phase 标 Empty 计 emptyNote）：Host.kt:111 空正文判定 → `emptyNoteCount+1`；Host.kt:152 `currentPhase`（空正文相位 `EMPTY_NOTE`）。
- 判据⑥（Ready / Degraded(有 clamped) / Empty(无数据) / Failed）：Host.kt:161 `recomputeStage`；Model.kt:77 `PopupStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'readerscrollbar|chapterlistpane|footnotepopup'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/chapterlistpane
core/src/main/java/io/legado/app/core/host/footnotepopup
core/src/main/java/io/legado/app/core/host/readerscrollbar
core/src/test/java/io/legado/app/core/host/chapterlistpane
core/src/test/java/io/legado/app/core/host/footnotepopup
core/src/test/java/io/legado/app/core/host/readerscrollbar
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|interface|object)\s+(ReaderScrollbarHost|ReaderScrollbarStats|ScrollbarState|ScrollbarEvent|ScrollbarMark|ScrollbarStage|ChapterListPaneHost|ChapterListPaneStats|ChapterMark|ChapterRow|PaneState|PaneEvent|PaneMark|PaneStage|FootnotePopupHost|FootnotePopupStats|Footnote|PopupState|PopupEvent|PopupMark|PopupStage)\b' core/src app/src --include=*.kt | grep -vE '/host/(readerscrollbar|chapterlistpane|footnotepopup)/'
```
输出：0 行（exit 1）。三包目录之外无同名 class / object / enum / interface 声明。

### 3.3 符号层

命令：
```
grep -rnE '\b(ReaderScrollbarHost|ReaderScrollbarStats|ScrollbarState|ScrollbarEvent|ScrollbarMark|ScrollbarStage|ChapterListPaneHost|ChapterListPaneStats|ChapterMark|ChapterRow|PaneState|PaneEvent|PaneMark|PaneStage|FootnotePopupHost|FootnotePopupStats|Footnote|PopupState|PopupEvent|PopupMark|PopupStage)\b' core/src app/src --include=*.kt | grep -vE '/host/(readerscrollbar|chapterlistpane|footnotepopup)/'
```
输出：0 行（exit 1）。本包新符号在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(readerscrollbar|chapterlistpane|footnotepopup)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(readerscrollbar|chapterlistpane|footnotepopup)'
```
输出：0 行（exit 1）。本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行，规避 lint 对行内逗号条目捕获漏判。

2. core 纯净度（分包 main + test 各一遍，共 6 次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/<pkg>
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/<pkg>
```
末行原文（按包顺序）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单（默认根摸底）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs Reader Chapter Footnote` 复扫，扫描声明 18 个、无外部引用 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；同包跨文件互引（State / Stats 被 Host 构造）不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model / Stats 有效行 17–37、Host 有效行 118–145、Test 有效行 141–144。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ScrollbarState` / `PaneState` / `PopupState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：阅读器长文滚动条接包 A，目录 / 章节列表面板接包 B，正文脚注弹窗接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；本包简单名（`Footnote` / `PaneState` / `ScrollbarState`）与仓内其他域若将来重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未测量落 Empty，`BeginDrag` / `DragTo` 在未测量态被驳回；包 B `DataReady(emptyList())` 落 Empty，越界 Jump / MarkRead 不改快照；包 C 无数据落 Empty，`Open` 任意 id 均驳回。全程不留空白态、不抛异常。
2. 越界与非法输入：包 A 偏移双向钳 [0, content-viewport]，负偏移与超底偏移都限位；包 B 索引 <0 或 ≥size 一律驳回；包 C 锚点双向钳 [0, 10000]，负锚点与超高锚点都限位并计 clamped。
3. 时序与幂等：包 B 同索引重复 MarkRead 幂等，只记 repeated 不重复改标记；包 C 同 id 重复 DataReady 后写覆盖，覆盖数按新增交集逐条计；包 A 复位后累计统计不清零，避免观测打点丢失。
4. 拖动与并发交互：包 A 拖动期间编程式 `Scroll` 被忽略，防止手势与程序化滚动互相顶位置；`BeginDrag` 仅在内容高于视口时进入拖动，矮内容上不产生拖动态。
5. 时钟边界：三包状态迁移不依赖任何墙钟；本单事件集合内不携带毫秒值，Host 内部不读取系统时间，回放测试可构造任意事件序列。
6. 空正文脚注：包 C 正文为空串的脚注不阻断打开流程，相位单独标 `EMPTY_NOTE`，与「无数据 Empty」「已关闭 CLOSED」「正常打开 OPEN」四相可区分。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（ReaderScrollbar* / ChapterListPane* / FootnotePopup*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 guard / hidden，包 B 记 priority / repeated，包 C 记 hit / overwrite / emptyNote；`clamped` 在包 B 恒为 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 B 的 `displayRows()` 是事件封闭集合之外的只读辅助入口，不属于 `PaneEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ReaderScrollbarHost` / `ChapterListPaneHost` / `FootnotePopupHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为阅读器滚动条域、章节列表面板域、脚注弹窗域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：本单新符号在仓内三包目录之外零命中；后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{readerscrollbar,chapterlistpane,footnotepopup}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W407 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
