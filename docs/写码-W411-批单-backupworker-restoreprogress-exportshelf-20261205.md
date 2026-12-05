# 写码报告 W-411 · 批单一单三包（备份分片工作 / 恢复进度 / 书架导出）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{backupworker,restoreprogress,exportshelf}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1497：
  - 包 A `core/src/main/java/io/legado/app/core/host/backupworker/`：`BackupWorkerModel.kt`（84）、`BackupWorkerHost.kt`（219）、`BackupWorkerStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/backupworker/BackupWorkerHostTest.kt`（174，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/restoreprogress/`：`RestoreProgressModel.kt`（67）、`RestoreProgressHost.kt`（158）、`RestoreProgressStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/restoreprogress/RestoreProgressHostTest.kt`（186，16 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/exportshelf/`：`ExportShelfModel.kt`（86）、`ExportShelfHost.kt`（242）、`ExportShelfStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/exportshelf/ExportShelfHostTest.kt`（174，16 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 口径与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（Host 不取系统时钟，不读 `currentTimeMillis` / `nanoTime`）。
- 单文件物理行 ≤242（硬顶 600）；每包 `@Test` ≥11，合计 47 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录（含 backupsync / readrestore / readprogress）、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 备份分片工作状态机

公开签名：
- `enum WorkPhase { IDLE, RUNNING, PAUSED, DONE, FAILED }`（Model.kt:13）
- `data class WorkChunk(id: String, bytes: Long, done: Boolean)`（Model.kt:28）
- `data class WorkState(phase, chunks, totalBytes, doneBytes)`（Model.kt:42）
- `sealed interface BackupWorkerEvent`：`Plan(chunks)` / `Start` / `ChunkDone(id)` / `Pause` / `Resume` / `Fail(reason)` / `Reset`（Model.kt:50-70）
- `enum BackupWorkerMark { PLAIN, REJECTED, INVALID, CLAMPED, FINISHED }`（Model.kt:78）
- `class BackupWorkerHost`：`dispatch(event): WorkState`；可读字段 `state / phase / reason / lastMark / degraded / stats`（Host.kt:31）
- `data class BackupWorkerStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（totalBytes = 所有 chunk bytes 之和，负数按 0 计并计 invalid）：Host.kt:70-98 `onPlan`（负数片段 Host.kt:76-83 置 0 并累计 `invalidCount`；求和 Host.kt:84 `totalBytes = sum`）。
- 判据②（`ChunkDone` 对不存在或已完成 id 被拒计 rejected）：Host.kt:114-139 `onChunkDone`（不存在 Host.kt:122-127；已完成 Host.kt:131-136，两路均 `rejectedCount+1`、状态原样不动）。
- 判据③（doneBytes 累加不超过 totalBytes，超出钳并计 clamped）：Host.kt:141-150（`raw > totalBytes` 时钳到 `totalBytes`，Host.kt:142-145；`clampedCount+1` 且置 `degraded`，Host.kt:146-150）。
- 判据④（PAUSED 下 `ChunkDone` 被丢弃计 rejected，`Resume` 回 RUNNING）：Host.kt:115-120（非 RUNNING 一律丢弃计 rejected）；Host.kt:176-188 `onResume`（仅 PAUSED → RUNNING，其余相位被拒）。
- 判据⑤（全部完成自动进 DONE 计 finished）：Host.kt:153-158（`chunks.all { it.done }` → 相位 DONE、`finishedCount+1`、标记 FINISHED）。
- 判据⑥（五态如上，Degraded = 有 invalid/clamped）：Host.kt:90、Host.kt:147 `degraded` 置位；Host.kt:203 Reset 回落；五态枚举见 Model.kt:13。

### 2.2 包 B · 恢复进度状态机

公开签名：
- `enum RestoreStep { SCAN, VALIDATE, EXTRACT, APPLY, VERIFY }`（Model.kt:12）
- `data class RestoreState(step, percent: Float, failure: String?, retries: Int)`（Model.kt:28）
- `sealed interface RestoreProgressEvent`：`Begin` / `StepDone` / `SetPercent(v)` / `Fail(reason)` / `Retry` / `Reset`（Model.kt:36-53）
- `enum RestoreProgressMark { PLAIN, REJECTED, CLAMPED, EXHAUSTED, FINISHED }`（Model.kt:61）
- `class RestoreProgressHost`：`dispatch(event): RestoreState`；可读字段 `state / lastMark / degraded / stats`（Host.kt:33）
- `data class RestoreProgressStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（`StepDone` 推进到下一步，VERIFY 完成进 DONE（percent=1.0）计 finished）：Host.kt:67-87 `onStepDone`（VERIFY 收口 Host.kt:75-80，percent 落 1f、`finishedCount+1`；其余沿顺序表推一格 Host.kt:82-86）。
- 判据②（setPercent 钳到 [0,1] 且不得回退，小于当前值被拒计 rejected）：Host.kt:89-119 `onSetPercent`（越界钳制 Host.kt:97-104；回退 Host.kt:105-110 计 rejected；NaN 走 invalid 支路 Host.kt:92-95）。
- 判据③（`Fail` 记录 failure 并停在当前 step；`Retry` 次数 +1，≥3 后拒绝再试计 exhausted）：Host.kt:122-125 `onFail`（步骤不动）；Host.kt:128-145 `onRetry`（≥`MAX_RETRIES=3` Host.kt:134-137 计 `exhaustedCount`；否则 `retries+1` Host.kt:139-143）。
- 判据④（step 顺序严格，跳步不可能；Retry 后不得重置 percent）：顺序表 Host.kt:24-26 `ORDER`，每次只推一格；Retry 保留 percent Host.kt:140-141；进度单调不减 Host.kt:105。
- 判据⑤（`Reset` 全清 retries=0）：Host.kt:147-150 `onReset`（回 SCAN、percent=0、failure=null、retries=0）。
- 判据⑥（五态如上，Degraded = 有 retries>0）：Host.kt:156 `degraded = retries > 0`；五态枚举见 Model.kt:12。

### 2.3 包 C · 书架导出状态机

公开签名：
- `enum ExportFormat { TXT, CSV, JSON }`（Model.kt:9）
- `data class ExportRow(id: String, title: String, author: String?)`（Model.kt:22）
- `data class ExportState(rows, format, selected: Set<String>, lastPath: String?)`（Model.kt:36）
- `sealed interface ExportShelfEvent`：`DataReady(rows)` / `Select(id)` / `SelectAll` / `ClearSelect` / `SetFormat(f)` / `Finish(path)` / `Reset`（Model.kt:44-64）
- `enum ExportShelfMark { PLAIN, REJECTED, CLAMPED, FALLBACK, ESCAPED }`（Model.kt:72）
- `enum ExportShelfStage { Ready, Degraded, Empty, Failed }`（Model.kt:81）
- `class ExportShelfHost`：`dispatch(event): ExportState`；可读字段 `state / stage / lastMark / lastExportLines / stats`（Host.kt:37）
- `data class ExportShelfStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据①（空选择时 `SetFormat` / `Finish` 被拒计 rejected）：Host.kt:136-143 `onSetFormat`；Host.kt:151-157 `onFinish`（两路 `selected.isEmpty()` 即 `rejectedCount+1`，状态不动）。
- 判据②（`SelectAll` 上限 1000，超出不选并计 clamped）：Host.kt:111-126 `onSelectAll`（超 `SELECT_ALL_LIMIT=1000` Host.kt:26 截断取前 1000，Host.kt:113-116；`clampedCount+1`）。
- 判据③（author 为 null 导出时写「佚名」计 fallback）：Host.kt:29 `FALLBACK_AUTHOR`；Host.kt:203 兜底取值；Host.kt:163-167 计数 `fallbackCount`。
- 判据④（`Finish` 记录 lastPath 并清选择）：Host.kt:171-175（`lastPath=path`；`selected.clear()`；渲染行快照 Host.kt:176）。
- 判据⑤（CSV 标题含逗号或引号需转义，转义次数计 escaped）：Host.kt:212-218 `csvTitleField`（含逗号 / 引号整体加双引号、内部引号翻倍；计数 Host.kt:169-171 `escapedCount`）。
- 判据⑥（Ready / Degraded(有 fallback/escaped) / Empty(无书) / Failed）：Host.kt:233-240 `refreshStage`；Failed 枚举保留供后续扩展，当前无内部触发路径。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name backupworker -o -name restoreprogress -o -name exportshelf \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/backupworker
core/src/main/java/io/legado/app/core/host/exportshelf
core/src/main/java/io/legado/app/core/host/restoreprogress
core/src/test/java/io/legado/app/core/host/backupworker
core/src/test/java/io/legado/app/core/host/exportshelf
core/src/test/java/io/legado/app/core/host/restoreprogress
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前 `ls` 实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE '(class|object|interface|enum class) (BackupWorkerHost|BackupWorkerStats|WorkPhase|WorkChunk|WorkState|BackupWorkerEvent|BackupWorkerMark|RestoreProgressHost|RestoreProgressStats|RestoreStep|RestoreState|RestoreProgressEvent|RestoreProgressMark|ExportShelfHost|ExportShelfStats|ExportFormat|ExportRow|ExportState|ExportShelfEvent|ExportShelfMark|ExportShelfStage)\b' core/src app/src | grep -vE '/(backupworker|restoreprogress|exportshelf)/'
```
输出：本单 12 文件之外，仅一处既有同名简单类型 `RestoreState`（详见 §3.3），无既有同名 Host / Stats 类，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(BackupWorkerHost|BackupWorkerStats|WorkPhase|WorkChunk|WorkState|BackupWorkerEvent|BackupWorkerMark|RestoreProgressHost|RestoreProgressStats|RestoreStep|RestoreState|RestoreProgressEvent|RestoreProgressMark|ExportShelfHost|ExportShelfStats|ExportFormat|ExportRow|ExportState|ExportShelfEvent|ExportShelfMark|ExportShelfStage)\b' core/src app/src | grep -vE '/(backupworker|restoreprogress|exportshelf)/'
```
输出：`BackupWorker*` / `Work*` / `Export*` / `RestoreProgress*` 全仓无外部命中；唯一既有同名简单类型为不同包 FQN，本单未 import、未触碰：
- `core/src/main/java/io/legado/app/core/host/readrestore/ReadRestoreModel.kt:30`：`data class RestoreState(current: Snapshot?, undoStack: List<Snapshot>, undoDepth: Int)`，包 `...core.host.readrestore`；本单 `RestoreState(step, percent, failure, retries)` 在 `...core.host.restoreprogress`，字段与语义均不同。
- 同包既有 `RestoreEvent` / `RestoreMark`（readrestore）与本单 `RestoreProgressEvent` / `RestoreProgressMark` 名字不同，无碰撞。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'backupworker|restoreprogress|exportshelf'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'backupworker|restoreprogress|exportshelf'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；`bytes` 一律 Long 口径，Int×Long 处无混乘；命名参数与 data class 字段逐字对账；未使用 `IntRange.end` / `split` 谓词重载 / `Char.isHexDigit()` 等不存在 API。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/backupworker
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/restoreprogress
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/exportshelf
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/backupworker
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/restoreprogress
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/exportshelf
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs BackupWorker* RestoreProgress* ExportShelf*`，list 模式只列不拦）：
```
扫描声明 18 个；无外部引用 18 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；18 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 21-39、Host 有效行 118-185、Test 有效行 152-163。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`WorkState` / `RestoreState` / `ExportState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：备份链路接包 A（分片计划下发、分片完成回调、暂停 / 恢复 / 失败），恢复链路接包 B（扫描 / 校验 / 解包 / 应用 / 校验五步推进、失败重试），书架导出链路接包 C（选书、切格式、落盘路径回写）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark` / `Stats` 两件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；`RestoreState` 与 `core.host.readrestore` 既有简单同名类型需在接线单按全限定名区分。
- 回收面：三包条目 / 选择表都是 Host 内内存集合，不落盘；后续若要跨会话保留备份清单 / 导出记录，应另起持久化件，不要在本 Host 内引入 IO。包 A 的负字节兜底、包 B 的重试上限 3、包 C 的全选上限 1000 与兜底词「佚名」都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 未设计划 `Start` 被拒，不崩；包 B 未 `Begin` 时事件按初始 SCAN 快照处理，NaN 进度走 invalid 支路不产生 NaN 快照；包 C 空书架落 Empty，未选书时切格式 / 导出一律被拒。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 分片负字节按 0 收并计 invalid；包 B 进度越界双向钳到 [0,1]，钳后仍低于当前值才按回退拒绝；包 C 全选超 1000 截断到 1000，不把溢出部分塞进选择集。
3. 重复与一次性：包 A 已完成分片重复报完成被拒，不重复累计字节；包 B 无失败时 `Retry` 被拒，重试达上限后再试只计 exhausted 不继续加次数；包 C 重复 `Select` 同一书号集合幂等，`Finish` 后选择清空，不会把上一批选中书带进下一次导出。
4. 模式迁移死路：包 A FAILED / DONE 相位不接 `ChunkDone` / `Pause`；包 B 失败未处理前 `StepDone` 被拒，须先 `Retry`；包 C 空选择不接受切格式与导出。
5. 能力回落：包 A doneBytes 钳制是防御支路——按负字节归一与每片一次完成的口径，公开路径数学上不会溢出，钳制保留给未来异常回调；包 B `Retry` 只清失败标记不回退进度；包 C CSV 转义只计标题字段，作者缺省写「佚名」不参与转义计数；JSON 分支不做 CSV 式引号翻倍，接线侧若后续要 JSON 严格转义应另立规则。

### 5.3 认知成本

- 本单延续既有 HostState/Mark/Stats 口径，每包再加 `Mark`（事件处置标记）；包 C 另带 `Stage`（宿主显式状态），包 A / B 的阶段直接由 `WorkPhase` / `RestoreStep` 枚举加 `degraded` 布尔表达。三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 fallback/escaped 键位，包 B 无 fallback/escaped/overwrite 键位，包 C 无 invalid/exhausted 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。包 A / B 的 `degraded`、包 C 的 `fallbackSeen` / `escapedSeen` 是一次性置位的降级标记，复位只走 Reset / DataReady 或重建 Host，不在常规事件里清零。
- 保留位说明：包 C `Stage.Failed` 当前无内部触发路径（本单事件集没有失败入口），枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。包 B `RestoreState` 与 readrestore 包同名不同构，接线时务必按全限定名引用。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：47 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`BackupWorkerHost` / `RestoreProgressHost` / `ExportShelfHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为备份分片工作域、恢复进度域、书架导出域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`core.host.readrestore.ReadRestoreModel.RestoreState` 与本单 `restoreprogress.RestoreState` 简单名相同、FQN 不同；后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的分片清单由壳层 `Plan` 注入，Host 不自取备份文件清单；包 B 的五步推进顺序与重试上限 3 是本包内收口，壳层不要再另立一套步骤表；包 C 的 CSV 转义口径只覆盖标题字段，导出落盘（路径写入、文件编码）归后续持久化件，本层只出内存渲染行。

## 8. 回执

域: core/host/{backupworker,restoreprogress,exportshelf}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W411 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
