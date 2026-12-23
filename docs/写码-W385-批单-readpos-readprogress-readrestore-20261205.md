# 写码 W-385 · 批单一单三包（阅读位置与恢复状态机）

> 派单：`docs/派单-W385-批单-阅读位置三机-20261205.md`。分支 `wip/q549-q553-20261129`。
> 本报告只记录本单交付；排版 / 渲染层既有件一律未碰。

## 1. 范围

白名单 12 文件，三包互不 import（siblingFree），纯 JVM（仅 kotlin 标准库 + `kotlin.math`）：

包 A `core/src/main/java/io/legado/app/core/host/readpos/`
- `ReadPosModel.kt`（`PosState` / `PosEvent` / `PosMark` / `PosStage`）
- `ReadPosHost.kt`（位置与翻页步进迁移器）
- `ReadPosStats.kt`（事件 / 拒 / 非法 / 钳制 / 成功计数）
- 测试 `core/src/test/java/io/legado/app/core/host/readpos/ReadPosHostTest.kt`

包 B `core/src/main/java/io/legado/app/core/host/readprogress/`
- `ReadProgressModel.kt`（`VolumePlan` / `ProgressState` / `ProgressEvent` / `ProgressMark` / `ProgressStage`）
- `ReadProgressHost.kt`（进度与剩余计算迁移器）
- `ReadProgressStats.kt`（事件 / 拒 / 非法 / 钳制 / 缺卷 / 成功计数）
- 测试 `core/src/test/java/io/legado/app/core/host/readprogress/ReadProgressHostTest.kt`

包 C `core/src/main/java/io/legado/app/core/host/readrestore/`
- `ReadRestoreModel.kt`（`Snapshot` / `RestoreState` / `RestoreEvent` / `RestoreMark` / `RestoreStage`）
- `ReadRestoreHost.kt`（恢复与撤销迁移器）
- `ReadRestoreStats.kt`（事件 / 拒 / 非法 / 去重 / 逐出 / 清空 / 成功计数）
- 测试 `core/src/test/java/io/legado/app/core/host/readrestore/ReadRestoreHostTest.kt`

未触碰避让清单：`layertoggle/`、`dynastyslider/`、`volumetristate/`、`shelf*`、`search*`、`toc*`、`bookmark*`，以及工作区既有改动 `.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 契约（判据编号 ↔ 落点）

### 包 A · 位置与翻页步进（派单 §2）

| 判据 | 落点 |
| --- | --- |
| A1 `pageInChapter` 合法域 `[0, pageCount-1]`，越界钳制并 mark=`CLAMPED` | `ReadPosHost.onNextPage/onPrevPage` 边界挡回分支；`ReadPosHostTest` `next page at chapter end…`、`prev page at chapter start…` |
| A2 `NextPage` 章末 `atChapterEnd=true`，不自动跨章，state 不变 | `onNextPage` 末页分支置 `atChapterEnd`，`pos` 不复制；同测断言 `before.pageInChapter` 不变 |
| A3 `PrevPage` 章首 `atChapterStart=true`，state 不变 | `onPrevPage` 首页分支；`prev page at chapter start…` 测 |
| A4 `SetChapter` 切章后 `pageInChapter` 归 0；`pageCount<=0` 非法进 Failed 给 reason，不除零 | `onSetChapter`；`zero page count fails with reason…`、`set chapter resets in chapter page to zero` |
| A5 `JumpPage` 非法页不动作，mark=`INVALID` | `onJumpPage`；`jump to negative page…`、`jump beyond last page…` |
| A6 四态 Ready / Degraded / Empty / Failed | `PosStage`；`four stages empty ready degraded failed` 测 |

口径拆分（见 §6 未验证项 U1）：`pageCount == 0` 进 Failed；`pageCount < 0` 视为页数缺失，退化按 1 处理进 Degraded；有效页数一律 `coerceAtLeast(1)`，全程无除零。

### 包 B · 进度与剩余（派单 §3）

| 判据 | 落点 |
| --- | --- |
| B1 `percent=已读/总页数 ∈ [0,1]`；总页数 0 → `0f` 进 Empty，不许 NaN | `recompute()` 零页分支；`zero total pages yields zero percent not NaN and empty`（断言 `!isNaN()`、`0f`、Empty） |
| B2 `remainingPages=总页数-已读页数`，不得为负，越界钳 0 记 `CLAMPED` | `recompute()` `max(0, rawRemaining)`，负差补钳制计数；`remaining never negative clamps to zero` |
| B3 分卷按卷页数加权；缺页卷 `-1f` 占位并计 `missingVolume`，不丢卷 | `recompute()` `perVolume` 分支；`missing volume kept as minus one slot and counted`（断言卷数仍为 2、占位 `-1f`、计数 1、Degraded） |
| B4 `Update` 章下标超总章数钳末章，mark=`CLAMPED` | `onUpdate` 钳制分支；`chapter beyond total clamps to last chapter`、`negative chapter index clamps to zero` |
| B5 浮点断言给容差，禁 `==` 比 Float | 测试统一 `eps=1e-4f`；Host 暴露 `EPSILON=1e-4f`；全包无 `assertEquals(Float, Float)` 无重载调用 |
| B6 四态 Ready / Degraded / Empty / Failed | `ProgressStage`；`four stages ready degraded empty failed` 测 |

### 包 C · 恢复与撤销（派单 §4）

| 判据 | 落点 |
| --- | --- |
| C1 `Save` 入栈，深度上限 20；超限丢最旧并计 `evicted` | `onSave` 栈长判定（`MAX_DEPTH=20`）；`stack beyond depth cap evicts oldest and degrades`（深度 20、逐出 1、Degraded、栈底为第 1 章） |
| C2 `Undo` 弹栈顶成 current；栈空只记 `REJECTED` 不崩 | `onUndo`；`undo pops previous…`、`undo on empty stack rejected without crash` |
| C3 `SwitchBook` 只换 current，清空撤销栈，计 `cleared` | `onSwitchBook`；`switch book clears undo stack and swaps current`、`switch to unknown book clears stack and nulls current` |
| C4 `Restore` 找不到书 → current=null 进 Empty，不抛异常；找到进 Ready | `onRestore`；`restore known book…`、`restore unknown book yields null current and empty` |
| C5 同快照（bookId+chapterIndex+pageInChapter）连续 Save 只留最新，`atMs` 更新，计 `deduped` | `onSave` `sameSpot` 分支；`consecutive same spot save dedupes and refreshes timestamp` |
| C6 四态 Ready / Degraded / Empty / Failed | `RestoreStage`；`four stages ready degraded empty failed` 测 |

## 3. 查重五层

### L1 目录层

命令：`find core app -type d | grep -iE 'readpos|readprogress|readrestore'`

```
core/src/main/java/io/legado/app/core/host/readpos
core/src/main/java/io/legado/app/core/host/readprogress
core/src/main/java/io/legado/app/core/host/readrestore
core/src/main/java/io/legado/app/core/text/layout/readpos
core/src/test/java/io/legado/app/core/host/readpos
core/src/test/java/io/legado/app/core/host/readprogress
core/src/test/java/io/legado/app/core/host/readrestore
core/src/test/java/io/legado/app/core/text/layout/readpos
```

说明：`core/text/layout/readpos` 是排版层既有同名目录，全限定名 `io.legado.app.core.text.layout.readpos.*`，与本单 `io.legado.app.core.host.readpos.*` 不撞；本单未 import 它（siblingFree）。

### L2 Host 类名层

命令：`grep -rn 'class ReadPosHost\|class ReadProgressHost\|class ReadRestoreHost' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/readpos/ReadPosHost.kt:21:class ReadPosHost {
core/src/main/java/io/legado/app/core/host/readprogress/ReadProgressHost.kt:21:class ReadProgressHost {
core/src/main/java/io/legado/app/core/host/readrestore/ReadRestoreHost.kt:21:class ReadRestoreHost {
core/src/test/java/io/legado/app/core/host/readpos/ReadPosHostTest.kt:18:class ReadPosHostTest {
core/src/test/java/io/legado/app/core/host/readprogress/ReadProgressHostTest.kt:18:class ReadProgressHostTest {
core/src/test/java/io/legado/app/core/host/readrestore/ReadRestoreHostTest.kt:17:class ReadRestoreHostTest {
```

命中全部为本单新文件自身定义与测试类；仓内既有代码 0 处同名 Host。

### L3 新符号层

命令：`rg -n -g '*.kt' --glob '!core/src/**/host/readpos/**' --glob '!core/src/**/host/readprogress/**' --glob '!core/src/**/host/readrestore/**' '\b(PosState|PosEvent|PosMark|PosStage|ReadPosHost|ReadPosModel|ReadPosStats|ProgressState|ProgressEvent|ProgressMark|ProgressStage|VolumePlan|ReadProgressHost|ReadProgressModel|ReadProgressStats|RestoreState|RestoreEvent|RestoreMark|RestoreStage|ReadRestoreHost|ReadRestoreModel|ReadRestoreStats)\b' core/src app/src`

```
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:26:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:37:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:48:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:76:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:93:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:104:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:123:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:135:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:174:        val stats = ReadPosStats()
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt:208:        val stats = ReadPosStats()
core/src/main/java/io/legado/app/core/text/layout/readpos/Restore.kt:33:    fun restore(ledger: Ledger?, bookKey: String, stats: ReadPosStats? = null): RestoreResult {
core/src/main/java/io/legado/app/core/text/layout/readpos/ReadPosStats.kt:50:class ReadPosStats {
core/src/main/java/io/legado/app/core/text/layout/readpos/Ledger.kt:59:            stats: ReadPosStats? = null,
core/src/main/java/io/legado/app/core/text/layout/readpos/Diff.kt:44:    fun diff(a: Slot?, b: Slot?, stats: ReadPosStats? = null): DiffResult? {
```

唯一既有同名符号：排版层 `io.legado.app.core.text.layout.readpos.ReadPosStats`（类名，非 Host）；全限定名与本单 `io.legado.app.core.host.readpos.ReadPosStats` 不同，不撞。`Snapshot` 顶层类型另查：`rg -n -g '*.kt' --glob '!core/src/**/host/readrestore/**' '^(data )?class Snapshot'` 仅命中 `app/src/test/.../SnapshotDiffTest.kt`（测试类名 `SnapshotDiffTest`，非 `Snapshot`）；既有 `Snapshot` 均为其他 Stats 类的嵌套类型，FQN 不撞。

### L4 HEAD 树

命令：`git ls-tree -r --name-only HEAD | grep -iE 'readpos|readprogress|readrestore'`

```
app/src/main/java/io/legado/app/help/config/BookshelfReadProgressMode.kt
app/src/main/java/io/legado/app/ui/book/read/page/ReadPositionVersion.kt
app/src/test/java/io/legado/app/ui/book/read/page/ReadPositionVersionTest.kt
app/src/test/java/io/legado/app/ui/book/read/page/ScrollReadPositionContractTest.kt
app/src/test/java/io/legado/app/ui/main/bookshelf/BookshelfReadProgressTest.kt
core/src/main/java/io/legado/app/core/reading/position/ReadPosition.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Diff.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Ledger.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/ReadPosStats.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Restore.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Slot.kt
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt
```

HEAD 无 `core/host/readpos|readprogress|readrestore` 路径；既有命中均为排版层 / ui 层 / reading-position 既有件。

### L5 origin/green 树

命令：`git ls-tree -r --name-only origin/green | grep -iE 'readpos|readprogress|readrestore'`

```
app/src/main/java/io/legado/app/help/config/BookshelfReadProgressMode.kt
app/src/main/java/io/legado/app/ui/book/read/page/ReadPositionVersion.kt
app/src/test/java/io/legado/app/ui/book/read/page/ReadPositionVersionTest.kt
app/src/test/java/io/legado/app/ui/book/read/page/ScrollReadPositionContractTest.kt
app/src/test/java/io/legado/app/ui/main/bookshelf/BookshelfReadProgressTest.kt
core/src/main/java/io/legado/app/core/reading/position/ReadPosition.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Diff.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Ledger.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/ReadPosStats.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Restore.kt
core/src/main/java/io/legado/app/core/text/layout/readpos/Slot.kt
core/src/test/java/io/legado/app/core/text/layout/readpos/ReadPosLedgerTest.kt
```

与 HEAD 同口径：绿基线无本单三包路径，0 行新增冲突。

## 4. 四闸末行

闸 1（语法预检）：
命令：`python3 data_scripts/kotlin-syntax-lint.py <12 个文件>`
末行：`KOTLIN-LINT: PASS（12 个文件）`（rc=0）

闸 2（core 纯净度）：
命令：`python3 data_scripts/check-core-purity.py`
末行：`✓ core 纯净：3473 个 .kt 无平台/androidx 与 ui 反向依赖`（rc=0）

闸 3（孤儿入口摸底）：
命令：`python3 data_scripts/check-orphan-entries.py --list`
末行：`扫描声明 19 个；无外部引用 0 个：`（rc=0；默认根为 globe astro/host/render，本单 core/host 件不在其扫描根内）

闸 4（行数预算，只报不拦）：
命令：`python3 data_scripts/check-line-budget.py <12 个文件>`
末行：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`（rc=0）

## 5. 三节自检

### 5.1 单项自检（12 文件逐一）

- 包 A Model：包名正确；仅声明 `PosState`/`PosEvent`/`PosMark`/`PosStage`；无平台 import；51 物理行。
- 包 A Host：同包显式 import Model 四符号；`dispatch` 收口五分支；状态私有只读；173 物理行。
- 包 A Stats：五字段 + `snapshot(): Map<String,Int>` + `companion object { val Empty }`；32 物理行。
- 包 A Test：17 条 `@Test`；枚举 / Int / String / Boolean 断言走 `assertEquals`，无 Float 裸比；无 `@Ignore`、无占位断言。
- 包 B Model：`VolumePlan`/`ProgressState`/`ProgressEvent`/`ProgressMark`/`ProgressStage` 独立声明；57 物理行。
- 包 B Host：同包显式 import 七符号；`kotlin.math.max`；零页 / 缺卷 / 钳制支路齐备；197 物理行。
- 包 B Stats：六字段 + snapshot + Empty；34 物理行。
- 包 B Test：14 条 `@Test`；浮点断言全部带 `1e-4f` 容差；NaN 有反断言。
- 包 C Model：`Snapshot`/`RestoreState`/`RestoreEvent`/`RestoreMark`/`RestoreStage` 独立声明；67 物理行。
- 包 C Host：同包显式 import 七符号；栈上限 20、去重、清栈、未命中支路齐备；171 物理行。
- 包 C Stats：七字段 + snapshot + Empty；36 物理行。
- 包 C Test：15 条 `@Test`；跨书清栈、栈空撤销、逐出最旧、时间戳更新均有专测。

### 5.2 整体自检

- siblingFree：三包 main 源 import 仅同包符号 + `kotlin.math.max`；无跨包 import（grep 已核）。
- 纯 JVM：12 文件无 `android.*`、`androidx.*`、`java.io`、`java.nio`、`System.currentTimeMillis()`（grep 已核，exit=1 无命中）。
- 测试总量：17 + 14 + 15 = 46 条 `@Test`，合计 ≥33，每包 ≥11。
- 白名单闭合：新增 `.kt` 恰为 §1 列 12 件；未改既有源文件。
- 行数：合计 1382 物理行；单文件最高 206 行，均 <600 硬顶；line-budget 12 件全 IN-BAND、超档 0。

### 5.3 边界自检

- 除零防护：A 包有效页数 `coerceAtLeast(1)`；`pageCount==0` 直接 Failed 不进入除法；B 包总页数 0 走 `0f` 短路，不做除法。
- NaN 防护：B 包 `totalPages==0 → percent=0f`，测试反断言 `!percent.isNaN()`。
- 跨书撤销清空：C 包 `SwitchBook` 先取回匹配快照再 `undoStack.clear()`；专测 `switch book clears…` 与 `restore after switch cannot reach old book`。
- 空栈撤销：C 包 `Undo` 空栈只记 `REJECTED`，不抛异常。
- 缺卷不丢：B 包缺卷保留在 `perVolume` 中，以 `-1f` 占位。
- 负下标 / 越界页：A 包 `JumpPage` 非法不动作；B 包章下标与章内页双侧钳制。
- 时间戳：C 包 `atMs` 由调用方传入，Host 不取系统时钟。

## 6. 未验证项

- U1 判据口径拆分：派单 §2 判据4 写 `pageCount <= 0` 进 Failed，§2 判据6 又列 Degraded「pageCount 缺失已按 1 处理」。二者张力下本实现拆为：`==0` 非法空章 → Failed；`<0` 缺失 sentinel → Degraded 按 1。若验收口径要求 `<0` 也进 Failed，需改 `onSetChapter` 分支并补测。
- U2 编译与单测未在本地运行（禁本地编译 / 禁 gradlew）；语法、类型、断言行为以云端 CI 与验收代理复核为准。
- U3 `missingVolumeCount` 口径：按当前计划缺卷数计（换计划时刷新为当前缺卷数），不随每次 `Update` 累加；若要求按「占位次数」累计，需调 `onSetPlan/onUpdate` 计数点。
- U4 `perVolume` 加权口径：前置卷记 `1f`、当前卷记「卷内已读 / 卷页数」、后置卷记 `0f`；若验收要求跨卷累计进度口径，需复核 `recompute()` 归约。
- U5 未接上层：三包均为独立状态机，尚无阅读页 / 书架调用方；孤儿闸默认根不覆盖本目录，接线覆盖率待后续单验证。

## 7. 交接

- 跨章决策留给上层：A 包 `NextPage` 章末只置 `atChapterEnd`，不自动跨章；上层读到该标志后再发 `SetChapter`。
- 全局章下标约定：B 包 `Update(chapterIndex, pageInChapter)` 的 `chapterIndex` 为跨卷全局下标，定位归约在 `locate()`。
- 既有同名件：`core/text/layout/readpos/ReadPosStats` 与本包 A Stats 同名不同包，后续接线注意 import 全限定名；本单未复用、未改动排版层。
- 避让目录（shelf* / search* / toc* / bookmark* / layertoggle / dynastyslider / volumetristate）为其他在飞单，本单未读写；工作区既有未提交改动（`.gitignore`、assets、ForceLayout、docs）保持原样。
- 未发现跨模块阻断问题；无顺手优化记录。

## 8. 尾部

域: core/host/readpos · core/host/readprogress · core/host/readrestore（纯 JVM 状态机，不碰排版与渲染）
未验证: U1 pageCount 负零口径待验收；U2 本地未编译未跑单测；U3 缺卷计数口径；U4 分卷加权口径；U5 上层接线覆盖率
state: 待验
RECEIPT: W385 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
