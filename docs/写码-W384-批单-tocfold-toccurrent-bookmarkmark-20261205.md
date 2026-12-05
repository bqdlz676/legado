# 写码报告 W-384 · 批单一单三包（目录与书签状态机）

## 1. 范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{tocfold,toccurrent,bookmarkmark}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；Model 与 Mark 各自声明。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/tocfold/`：`TocFoldModel.kt`、`TocFoldHost.kt`、`TocFoldStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/tocfold/TocFoldHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/toccurrent/`：`TocCurrentModel.kt`、`TocCurrentHost.kt`、`TocCurrentStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/toccurrent/TocCurrentHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/bookmarkmark/`：`BookmarkMarkModel.kt`、`BookmarkMarkHost.kt`、`BookmarkMarkStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/bookmarkmark/BookmarkMarkHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`。
- 本单只写状态机：不写渲染、不写数据库查询；未读 `docs/机制-*.md`、总纲、派单队列、任何 `验收-*.md`、其他 `docs/派单-W38*.md`；未碰避让清单目录（layertoggle / dynastyslider / volumetristate / shelf* / search* / read*）与工作区其他未提交改动。
- 规模：12 文件合计 1434 物理行；`@Test` 合计 41 条（A 14 / B 13 / C 14）。

## 2. 三包契约

### 2.1 包 A · 目录层级折叠

公开签名：
- `data class TocNode(id: String, title: String, depth: Int, parentId: String?)`（Model.kt:20）
- `data class FoldState(nodes: List<TocNode>, collapsed: Set<String>, visibleIds: List<String>)`（Model.kt:34）
- `sealed interface FoldEvent`：`DataReady(nodes)` / `DataMissing(reason)` / `Toggle(id)` / `ExpandAll` / `CollapseAll` / `Reset`（Model.kt:41-56）
- `enum class FoldMark { PLAIN, INVALID, DEGRADED }`（Model.kt:62）
- `enum class FoldStage { Ready, Degraded, Empty, Failed }`（Model.kt:68）
- `class TocFoldHost`：`dispatch(event): FoldState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:24、53）
- `data class TocFoldStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（depth 从 0 起；跳级 / 负深度视为非法，节点挂到最近存在的父、深度归一化为期望深度，计 invalidCount，不抛异常）：Host.kt:151-205 `normalize`；Host.kt:180-193 `expectedDepth` 递归；Host.kt:196-199 深度比对与 `copy(depth = expected)`；Host.kt:197 非法深度计数。
- 判据 2（Toggle 折叠某节点只遮蔽其子树 parentId 链，不隐藏兄弟；visibleIds 保持原始输入序）：Host.kt:106-118 `onToggle`；Host.kt:207-218 `computeVisible` 仅沿祖先链判定；过滤保持 `list` 原序。
- 判据 3（CollapseAll 只折叠确有子节点的节点；ExpandAll 清空 collapsed）：Host.kt:128-135 `onCollapseAll`（`childParentIds` 取有子节点者）；Host.kt:120-126 `onExpandAll`。
- 判据 4（父折叠时子节点即使不在 collapsed 也不可见；展开父后子节点恢复各自原折叠态，两级独立记忆）：Host.kt:50 `collapsed` 字段只存节点自身折叠态；Host.kt:207-218 父级遮蔽为派生结果，折叠父节点不改写子节点标记；`onToggle` 只增删目标 id。
- 判据 5（parentId 成环 → 起点及链上节点拔为根级，计 cycleCount，上溯带访问集不许死循环）：Host.kt:156-180 访问集 `visited` 上溯与 `cycleHit` 打断；Host.kt:171-176 链上节点 `copy(parentId = null)`。
- 判据 6（四态 Ready / Degraded（非法深度或环）/ Empty（零节点）/ Failed）：Host.kt:78-94 `onDataReady` 分态；Host.kt:96-104 `onDataMissing` 落 Failed 带 reason。

### 2.2 包 B · 当前章定位

公开签名：
- `data class ChapterRef(id: String, index: Int, title: String)`（Model.kt:15）
- `data class CurrentState(currentId: String?, scrollTarget: Int?, volumeIndex: Int)`（Model.kt:28）
- `sealed interface CurrentEvent`：`SetChapters(chapters, volumeBoundaries=emptyList())` / `ReadPosition(chapterIndex, offsetRatio)` / `Select(id)` / `DataMissing(reason)`（Model.kt:35-50）
- `enum class CurrentMark { PLAIN, CLAMPED, INVALID, DEGRADED }`（Model.kt:53）
- `enum class CurrentStage { Ready, Degraded, Empty, Failed }`（Model.kt:58）
- `class TocCurrentHost`：`dispatch(event): CurrentState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:25、54）
- `data class TocCurrentStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（chapterIndex 越界钳到边界并 mark=CLAMPED；offsetRatio 钳到 [0,1]）：Host.kt:104-147 `onReadPosition`；Host.kt:112-121 下标双端钳制；Host.kt:123-131 比例双端钳制；Host.kt:139-143 标记与计数。
- 判据 2（currentId 取对应章节；scrollTarget 为全量列表下标，与折叠无关）：Host.kt:134-138 定位赋值；Host.kt:74 去重后 `mapIndexed` 重排全量下标。
- 判据 3（章节 id 重复只保留首条，计 deduped）：Host.kt:68-73 `seen.add` 去重留首。
- 判据 4（卷序号由调用方分卷边界推算章节落段；边界缺失整本算一卷）：Host.kt:178 `volumeOf` 边界计数；Host.kt:76 边界归一化（过滤负下标、去重、排序）；空边界恒 0。
- 判据 5（Select 不存在的 id 不动作，mark=INVALID）：Host.kt:149-158 `onSelect` 空命中分支只记 invalidCount。
- 判据 6（四态 Ready / Degraded（章节缺失或 id 重复）/ Empty（零章节）/ Failed）：Host.kt:84-100 `onSetChapters` 分态；Host.kt:116-119 下标越界落 Degraded；Host.kt:165-176 `onDataMissing`。

### 2.3 包 C · 书签增删

公开签名：
- `data class Bookmark(id: String, chapterIndex: Int, offset: Int, note: String?)`（Model.kt:16）
- `data class MarkState(bookmarks: List<Bookmark>, max: Int)`（Model.kt:29）
- `sealed interface MarkEvent`：`DataReady(list)` / `DataMissing(reason)` / `Add(bookmark)` / `Remove(id)` / `Rename(id, note)` / `Reset`（Model.kt:35-52）
- `enum class MarkMark { PLAIN, REJECTED, INVALID, CLAMPED, DEGRADED }`（Model.kt:56）
- `enum class MarkStage { Ready, Degraded, Empty, Failed }`（Model.kt:61）
- `class BookmarkMarkHost`：`dispatch(event): MarkState`；可读字段 `state / stage / reason / lastMark / stats`；常量 `DEFAULT_MAX=50`、`NOTE_MAX=500`（Host.kt:24、50、202、205）
- `data class BookmarkMarkStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（默认上限 50；达上限后 Add 拒绝并 mark=REJECTED）：Host.kt:119-125 上限拦截；Host.kt:202 `DEFAULT_MAX`。
- 判据 2（同 (chapterIndex, offset) 重复添加只留一条、覆盖旧 note，计 deduped，不占新位）：Host.kt:106-117 同位置命中分支保留旧槽位与旧 id，仅 `copy(note=...)` 覆盖备注。
- 判据 3（Remove 不存在的 id 不动作，mark=INVALID）：Host.kt:132-140 `onRemove` 空命中分支。
- 判据 4（按 (chapterIndex, offset) 升序，相等按 id 字典序，确定性排序）：Host.kt:193-194 `sortBookmarks` 三级 `compareBy`。
- 判据 5（Rename note >500 截断记 CLAMPED；note null 与空串等价为无注）：Host.kt:184-191 `normalizeNote`（trim、空白归 null、超长 take 500 回告截断）；Host.kt:146-162 `onRename`。
- 判据 6（四态 Ready / Degraded（有重复已合并）/ Empty（零书签）/ Failed；Reset 清空并回默认上限）：Host.kt:84-99 `onDataReady` 分态；Host.kt:165-172 `onReset`；Host.kt:174-182 `onDataMissing`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'tocfold|toccurrent|bookmarkmark'
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookmarkmark
core/src/main/java/io/legado/app/core/host/toccurrent
core/src/main/java/io/legado/app/core/host/tocfold
core/src/test/java/io/legado/app/core/host/bookmarkmark
core/src/test/java/io/legado/app/core/host/toccurrent
core/src/test/java/io/legado/app/core/host/tocfold
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class TocFoldHost\|class TocCurrentHost\|class BookmarkMarkHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookmarkmark/BookmarkMarkHost.kt:21:class BookmarkMarkHost {
core/src/main/java/io/legado/app/core/host/toccurrent/TocCurrentHost.kt:21:class TocCurrentHost {
core/src/main/java/io/legado/app/core/host/tocfold/TocFoldHost.kt:24:class TocFoldHost {
core/src/test/java/io/legado/app/core/host/bookmarkmark/BookmarkMarkHostTest.kt:16:class BookmarkMarkHostTest {
core/src/test/java/io/legado/app/core/host/toccurrent/TocCurrentHostTest.kt:15:class TocCurrentHostTest {
core/src/test/java/io/legado/app/core/host/tocfold/TocFoldHostTest.kt:17:class TocFoldHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（21 个新公开符号并集，core/src + app/src，排除本单三包目录，只看声明位置）：
```
grep -rEn '^\s*(data class|sealed interface|enum class|class|object)\s+(TocNode|FoldState|FoldEvent|FoldMark|FoldStage|TocFoldStats|TocFoldHost|ChapterRef|CurrentState|CurrentEvent|CurrentMark|CurrentStage|TocCurrentStats|TocCurrentHost|Bookmark|MarkState|MarkEvent|MarkMark|MarkStage|BookmarkMarkStats|BookmarkMarkHost)\b' core/src app/src | grep -vE 'tocfold|toccurrent|bookmarkmark'
```
输出（命中均为其他包内同名短名，FQN 不同，本单未 import、未触碰）：
```
core/src/main/java/io/legado/app/core/compute/CatalogFoldState.kt:82:    data class FoldState(
core/src/main/java/io/legado/app/core/health/LibraryHealthScan.kt:79:    data class Bookmark(
core/src/main/java/io/legado/app/core/index/TocFlattener.kt:41:    data class TocNode(
app/src/main/java/io/legado/app/data/entities/Bookmark.kt:14:data class Bookmark(
app/src/main/java/io/legado/app/help/artifact/ErrataCollation.kt:36:data class ChapterRef(
```
逐条口径：
- `core.compute.CatalogFoldState.FoldState`（嵌套，字段 `defaultMode / collapsedIds`）与本单 `tocfold.FoldState(nodes, collapsed, visibleIds)` 字段不同；
- `core.health.LibraryHealthScan.Bookmark`（嵌套，字段 `bookmarkId / bookId / chapterId`）与本单 `bookmarkmark.Bookmark(id, chapterIndex, offset, note)` 字段不同；
- `core.index.TocFlattener.TocNode`（嵌套，字段 `level / children`）与本单 `tocfold.TocNode(id, title, depth, parentId)` 字段不同；
- `app.data.entities.Bookmark`（Room 持久化实体，含 android 依赖）与本单单纯 JVM 书签记录无关；
- `app.help.artifact.ChapterRef`（字段 `sequence / title / edition`）与本单 `toccurrent.ChapterRef(id, index, title)` 字段不同。
其余 16 个符号（FoldEvent / FoldMark / FoldStage / TocFoldStats / TocFoldHost / CurrentState / CurrentEvent / CurrentMark / CurrentStage / TocCurrentStats / TocCurrentHost / MarkState / MarkEvent / MarkMark / MarkStage / BookmarkMarkStats / BookmarkMarkHost）全仓零撞名。Kotlin 按全限定名解析，三包互不 import，也未 import 这些既有件。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'tocfold|toccurrent|bookmarkmark'
```
输出 0 行（exit=1）：本单三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'tocfold|toccurrent|bookmarkmark'
```
输出 0 行（exit=1）：本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；Stage 枚举条目各占一行，避免 lint 条目捕获正则漏判；未为过闸拆类或复制类。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3473 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根为 astro/ 与 host/Sky*，不含本单三个新子目录；本单公开符号暂无生产调用方，待壳层接线（见 §7 交接）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件有效行均落 IN-BAND：Model 27/27/26，Host 183/149/162，Stats 21/21/21，Test 158/141/139。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`FoldState` / `CurrentState` / `MarkState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：目录面板折叠接包 A，当前章高亮与滚动锚点接包 B，书签标记增删接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：新增 `Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类；命名前缀（Fold* / Current* / Mark*）需在接线单里与既有 `core.index.TocFlattener.TocNode`、`core.compute.CatalogFoldState.FoldState`、`app.data.entities.Bookmark` 等同名短名按全限定名显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 非法深度输入：跳级（0→2）、负深度、父级缺失均不抛异常；节点挂到最近存在的父（父缺失则落根级），深度归一化为期望深度并计 invalidCount，状态落 Degraded。
2. 环输入：parentId 链成环时上溯带访问集，命中重复即打断，起点与链上节点拔为根级并计 cycleCount；递归深度计算在断链后进行，不会死循环。
3. 折叠态幽灵 id：Toggle 一个不在当前节点集的 id 不动作，记 INVALID / rejectedCount，现有 collapsed 与可见序不变。
4. 章节下标越界：负下标钳到首章、超尾钳到末章；比例越界钳到 0 / 1；钳制记 CLAMPED，下标越界同时落 Degraded（章节记录缺失口径）。零章节状态下 ReadPosition 不动作，记 INVALID，不崩。
5. 重复章节 id：只留首条，后续同 id 丢弃计 deduped；去重后按下标重排，scrollTarget 始终是全量下标。
6. 书签达上限：同位置重复添加优先走合并覆盖分支，不占新位、不被上限拒；只有新位置 Add 在满员时记 REJECTED。装载清单超上限按排序后截断，溢出条数计 rejectedCount。
7. 备注脏值：null、纯空白一律归为无注（null）；超长截断到 500 字符并记 CLAMPED；Rename 目标不存在不动作，记 INVALID。
8. 数据缺失：DataMissing 清空当前快照并落 Failed 带 reason；Reset 清空书签并把上限回默认 50，统计累计值不清零（只读累计口径）。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中部分字段在本包语义下恒为 0（包 A `clampedCount`、包 B `rejectedCount`），是对齐三包统计契约的保留字段位，不是漏实现；后续接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据与 `@Test` 数。
- 壳层接线：三包公开状态机暂无生产调用方，目录折叠 / 当前章定位 / 书签增删尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`TocFoldHost` / `TocCurrentHost` / `BookmarkMarkHost` 及各自 State/Stats 公开符号暂无外部引用；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。
- 同名类型口径：既有 `core.index.TocFlattener.TocNode`、`core.compute.CatalogFoldState.FoldState`、`core.health.LibraryHealthScan.Bookmark`、`app.data.entities.Bookmark`、`app.help.artifact.ChapterRef` 与本单简单类型同名，后续两路口径若需合并，应按全限定名核对；本单未改既有件。
- 观察项（非本单缺陷）：包 B 的分卷边界由调用方经 `SetChapters.volumeBoundaries` 传入；若接线层后续要从章节标题正则推算卷界，需另立规则件，本单不内置解析。包 C 装载超上限按排序后截断保留前 50 条；若产品口径要求「超限时保留最新书签」，改 `BookmarkMarkHost.kt:80-82` 的截断策略即可。
- 观察项：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{tocfold,toccurrent,bookmarkmark}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W384 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
