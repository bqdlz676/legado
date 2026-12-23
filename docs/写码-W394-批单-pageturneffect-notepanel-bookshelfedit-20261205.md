# 写码报告 W-394 · 批单一单三包（翻页效果 / 笔记面板 / 书架编辑）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{pageturneffect,notepanel,bookshelfedit}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1554：
  - 包 A `core/src/main/java/io/legado/app/core/host/pageturneffect/`：`PageTurnEffectModel.kt`（88）、`PageTurnEffectHost.kt`（208）、`PageTurnEffectStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/pageturneffect/PageTurnEffectHostTest.kt`（207，18 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/notepanel/`：`NotePanelModel.kt`（81）、`NotePanelHost.kt`（170）、`NotePanelStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/notepanel/NotePanelHostTest.kt`（191，17 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/bookshelfedit/`：`BookshelfEditModel.kt`（96）、`BookshelfEditHost.kt`（198）、`BookshelfEditStats.kt`（36）；测试 `core/src/test/java/io/legado/app/core/host/bookshelfedit/BookshelfEditHostTest.kt`（207，18 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math.abs`、`org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`（Host 不取系统时钟，时间相关量全部由事件入参携带）。
- 单文件物理行 ≤208（硬顶 600）；每包 `@Test` ≥11，合计 53 条；无 `@Ignore`、无占位断言。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录、`core/a2/expr2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 翻页效果状态机

公开签名：
- `enum class TurnKind { CURL, SLIDE, FADE }`（Model.kt:17）
- `data class TurnState(kind: TurnKind, dragging: Boolean, dragRatio: Float, settleMs: Long)`（Model.kt:36）
- `sealed interface PageTurnEvent`：`BeginDrag(x)` / `Drag(x)` / `EndDrag(velocityPx)` / `SetKind(kind)` / `Tick(nowMs)` / `Reset`（Model.kt:44-61）
- `enum class TurnMark { PLAIN, REJECTED, CLAMPED, DEGRADED, INVALID }`（Model.kt:65）
- `enum class TurnStage { Ready, Degraded, Empty, Failed }`（Model.kt:83）
- `class PageTurnEffectHost`：`dispatch(event): TurnState`；可读字段 `state / stage / reason / lastMark / lastHint / stats / lastTickMs / viewAspectRatio`（Host.kt:22）
- `data class PageTurnEffectStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（dragRatio 恒在 [0,1] 且单调随 x 增加，越界钳制计 clamped）：Host.kt:85 `onDrag`（线性折算后 `coerceIn(0f,1f)`，越界累加 `clampedCount`）；折算跨度 Host.kt:206 `DRAG_SPAN_PX`。
- 判据 ②（松手速度超 1200px/s 走翻页完成，否则回弹）：Host.kt:104 `onEndDrag`；速度阈值 Host.kt:191 `VELOCITY_THRESHOLD`。
- 判据 ③（回弹/完成动画时长按剩余距离线性映射到 [120,320]ms，超限钳制）：Host.kt:113-120（`120 + 200*remaining` 后 `coerceIn`）；上下限 Host.kt:197 / :200。
- 判据 ④（CURL 只在横屏宽高比 ≥1.2 时可用，否则回落 SLIDE 计 degraded）：Host.kt:128 `onSetKind`；宽高比阈值 Host.kt:203 `LANDSCAPE_ASPECT`。
- 判据 ⑤（拖到 ratio≥0.5 才允许按速度完成，否则回弹）：Host.kt:111 完成双条件；比例阈值 Host.kt:194 `COMPLETE_RATIO`。
- 判据 ⑥（Ready / Degraded(回落/钳制) / Empty(未开始) / Failed）：Host.kt:180 `refreshStage`；Model.kt:83 `TurnStage`。

### 2.2 包 B · 笔记面板状态机

公开签名：
- `data class NoteEntry(id: String, chapterIndex: Int, charOffset: Int, text: String)`（Model.kt:19）
- `data class NotePanelState(entries: List<NoteEntry>, selectedId: String?, jumpTarget: Int?)`（Model.kt:33）
- `sealed interface NotePanelEvent`：`DataReady(entries)` / `DataMissing(reason)` / `Select(id)` / `Jump(id)` / `ConsumeJump` / `Delete(id)`（Model.kt:40-57）
- `enum class NoteMark { PLAIN, REJECTED, MERGED, INVALID }`（Model.kt:61）
- `enum class NoteStage { Ready, Degraded, Empty, Failed }`（Model.kt:76）
- `class NotePanelHost`：`dispatch(event): NotePanelState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:22）
- `data class NotePanelStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（Jump 产出 jumpTarget=chapterIndex 并保留 selectedId；ConsumeJump 后清空，一次性不可重复消费）：Host.kt:102 `onJump`（只写 `jumpTarget`，不动 `selectedId`）；Host.kt:116 `onConsumeJump`（无目标计 rejected）。
- 判据 ②（同 chapterIndex 多条按 charOffset 升序，稳定排序）：Host.kt:144 `normalize`（`compareBy({chapterIndex},{charOffset})`，Kotlin 排序稳定）。
- 判据 ③（Delete 不存在 id 计 rejected，不抛）：Host.kt:128 `onDelete`（先 `none` 判存在，拒绝分支不改表）。
- 判据 ④（删除当前选中项后 selectedId 置 null）：Host.kt:138-140（`keptSelected` 清空）。
- 判据 ⑤（entries 为空进 Empty 不是 Failed；DataMissing 且已有数据进 Failed 并保留）：Host.kt:61 `onDataReady` 空表分支；Host.kt:77 `onDataMissing`（空表→Empty，有数据→Failed 保留原表）。
- 判据 ⑥（Ready / Degraded(有重复 charOffset 已合并) / Empty / Failed）：Host.kt:66-73 落态；Host.kt:144-153 同章节同偏移去重；Host.kt:162 `refreshStage`。

### 2.3 包 C · 书架批量编辑状态机

公开签名：
- `enum class EditMode { NONE, SELECT, MOVE }`（Model.kt:12）
- `data class ShelfRow(id: String, title: String, groupId: String?)`（Model.kt:30）
- `data class EditState(mode: EditMode, selected: Set<String>, targetGroup: String?, moveOps: List<Pair<String,String>>)`（Model.kt:44）
- `sealed interface ShelfEditEvent`：`EnterSelect` / `ToggleSelect(id)` / `SelectAll` / `ClearSelect` / `BeginMove(groupId)` / `CommitMove` / `ExitEdit`（Model.kt:52-72）
- `enum class EditMark { PLAIN, REJECTED, CLAMPED, INVALID }`（Model.kt:76）
- `enum class EditStage { Ready, Degraded, Empty, Failed }`（Model.kt:91）
- `class BookshelfEditHost(rows: List<ShelfRow> = emptyList())`：`dispatch(event): EditState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:22）
- `data class BookshelfEditStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（NONE 态下 ToggleSelect 被拒计 rejected）：Host.kt:77 `onToggleSelect`（NONE 分支拒绝，不改集合）。
- 判据 ②（MOVE 态必须选非空且 targetGroup 非空才能 Commit，否则 rejected 且保持 MOVE）：Host.kt:141 `onCommitMove`（模式 / 选择 / 目标组三道校验，失败均不改模式）。
- 判据 ③（SelectAll 上限 500 条，超出部分不选计 clamped）：Host.kt:95 `onSelectAll`（`take(SELECT_ALL_LIMIT)`，溢出累加 `clampedCount`）；上限 Host.kt:196。
- 判据 ④（ExitEdit 清空选择并回 NONE）：Host.kt:169 `onExitEdit`。
- 判据 ⑤（Commit 成功产出 moveOps（id→targetGroup）列表且清选择、回 NONE）：Host.kt:153-163（`ops = selected.map { it to target }`，新状态 NONE / 空选择 / 空目标组）。
- 判据 ⑥（Ready / Degraded(有截断) / Empty(无可编辑项) / Failed）：Host.kt:185 `refreshStage`；Model.kt:91 `EditStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'pageturneffect|notepanel|bookshelfedit'
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookshelfedit
core/src/main/java/io/legado/app/core/host/notepanel
core/src/main/java/io/legado/app/core/host/pageturneffect
core/src/test/java/io/legado/app/core/host/bookshelfedit
core/src/test/java/io/legado/app/core/host/notepanel
core/src/test/java/io/legado/app/core/host/pageturneffect
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class PageTurnEffectHost\|class NotePanelHost\|class BookshelfEditHost\|class PageTurnEffectStats\|class NotePanelStats\|class BookshelfEditStats' core/src app/src
```
输出：全部为本单自定义定义（Host/Stats 主件 6 个 + Test 类 3 个），无既有同名 Host / Stats 类；Test 类位于 test 源集，不与 main 件冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(PageTurnEffectHost|PageTurnEffectStats|TurnState|PageTurnEvent|TurnKind|TurnMark|TurnStage|NotePanelHost|NotePanelStats|NoteEntry|NotePanelState|NotePanelEvent|NoteMark|NoteStage|BookshelfEditHost|BookshelfEditStats|EditMode|ShelfRow|EditState|ShelfEditEvent|EditMark|EditStage)\b' core/src app/src | grep -vE '/(pageturneffect|notepanel|bookshelfedit)/'
```
输出：无任何本单符号的外部 import 或引用（`NO EXTERNAL IMPORT`，已用 import 行复核）。

同名简单类型备查（FQN 不同，非冲突，本单未触碰）：
- `core/compute/BookshelfStack.kt` 内有私有/局部 `ShelfRow`（包 `io.legado.app.core.compute`），与本包 `io.legado.app.core.host.bookshelfedit.ShelfRow` 全限定名不同。
- `core/host/sandboxturn/` 既有 `TurnState / TurnMark / TurnStage`（包名不同）；`core/text/layout/noteref/NoteRegistry.kt` 有 `NoteEntry`；`core/text/layout/xrefit/NoteMark.kt` 有 `NoteMark`——均为不同包 FQN，接线单须按全限定名区分。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'pageturneffect|notepanel|bookshelfedit'
```
输出：空（0 行）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'pageturneffect|notepanel|bookshelfedit'
```
输出：空（0 行）；本单三包路径在远支不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；三个 Stage / Mark / Mode 枚举条目各占一行，规避 lint 对行内逗号推进条目的捕获漏判。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/pageturneffect
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/notepanel
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/bookshelfedit
```
分包末行原文：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单（默认根口径，对齐基线）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根为 astro/ 与 host/Sky*，不含本单三个新子目录；本单公开符号暂无生产调用方，待壳层接线（见 §7 交接）。补充复扫（`--roots` 指向本单三包、`--globs '*.kt'`）：扫描声明 19 个，均为本层待接线契约，非死链路。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 32-38、Host 有效行 130-158、Test 有效行 166-182。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`TurnState` / `NotePanelState` / `EditState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 谁将来消费：翻页手势层接包 A，笔记列表面板接包 B，书架批量编辑面板接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；命名前缀（PageTurn*/Note*/Edit*/Shelf*）需在接线单里与 `core.compute`、`core.text.layout` 既有同名简单类型按全限定名显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 B `DataReady(emptyList())` 落 Empty；包 C 构造空行表落 Empty；包 A 未开始即为 Empty。全程不抛异常、不留空白态。包 B 空表时 `Select / Jump / Delete` 均走拒绝分支；包 C 空书架 `EnterSelect` 拒绝。
2. 越界与非法入参：包 A ratio / 时长双向钳制；锚点 / 速度为 NaN 或无穷时落 Failed 并计 invalid，不参与迁移。包 C 全选超 500 只截断不报错；空白目标组拒绝。包 B 重复章节偏移只留首条，排序稳定不串位。
3. 一次性与重复消费：包 B `ConsumeJump` 在无待跳转目标时计 rejected，不会把上一次目标二次派发；删除未知 id 只计数不抛 `NoSuchElement`。
4. 模式迁移死路：包 C 在 NONE 态一切选择类操作拒绝；MOVE 态提交条件不足时保持 MOVE，不会滑回 SELECT 或清空已选；`ExitEdit` 与提交成功两条出路都会清选择回 NONE。
5. 能力回落：包 A 请求 CURL 而宽高比不足时回落到 SLIDE 并落 Degraded，不会保留不可用的 CURL 状态；回落计数与钳制计数分开统计，便于接线侧区分「能力降级」与「数值越界」。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中各包只取自己的统计子集（包 A 无 mergedCount，包 B/C 的 clampedCount 或 mergedCount 为预留恒零键位），缺省键位不是漏实现；后续接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。包 C 的 `moveOps` 是 Commit 成功后留存的最近一次操作记录，不参与后续判定。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：53 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`PageTurnEffectHost` / `NotePanelHost` / `BookshelfEditHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为翻页手势域、笔记列表面板域、书架批量编辑域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`core/compute/BookshelfStack.kt` 的局部 `ShelfRow`、`core/text/layout/noteref` 的 `NoteEntry`、`core/text/layout/xrefit` 的 `NoteMark`、`core/host/sandboxturn` 的 `Turn*` 均与本单简单名相近，后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的横屏宽高比由壳层在 `SetKind` 前注入 `viewAspectRatio`（纯数据属性，不持有平台类型）；接线时若壳层已有视口尺寸来源，应在接线单把该属性与真实视口对位，勿在 Host 内自取系统显示度量。

## 8. 回执

域: core/host/{pageturneffect,notepanel,bookshelfedit}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W394 | 新建 12 | 测试 53 条 | 判废 0 | 对照组 0
