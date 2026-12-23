# 写码报告 W-403 · 批单一单三包（阅读统计图表 / 备份同步 / 书架搜索过滤）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{readingstatschart,backupsync,shelfsearchfilter}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1503：
  - 包 A `core/src/main/java/io/legado/app/core/host/readingstatschart/`：`ReadingStatsChartModel.kt`（96）、`ReadingStatsChartHost.kt`（200）、`ReadingStatsChartStats.kt`（41）；测试 `core/src/test/java/io/legado/app/core/host/readingstatschart/ReadingStatsChartHostTest.kt`（155，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/backupsync/`：`BackupSyncModel.kt`（108）、`BackupSyncHost.kt`（238）、`BackupSyncStats.kt`（41）；测试 `core/src/test/java/io/legado/app/core/host/backupsync/BackupSyncHostTest.kt`（186，13 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/shelfsearchfilter/`：`ShelfSearchFilterModel.kt`（101）、`ShelfSearchFilterHost.kt`（155）、`ShelfSearchFilterStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/shelfsearchfilter/ShelfSearchFilterHostTest.kt`（147，13 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（时间序号全部由事件入参携带，Host 不取系统时钟）。
- 单文件物理行 ≤238（硬顶 600）；每包 `@Test` ≥11，合计 40 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录与 `core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改；未执行任何 git 写操作。

## 2. 三包契约

### 2.1 包 A · 阅读时长统计图（readingstatschart）

公开签名：
- `enum class RangeKind { WEEK, MONTH, YEAR }`（Model.kt:20）
- `data class DayReading(dayIndex: Int, minutes: Int)`（Model.kt:32）
- `data class ChartState(range, points, maxMinutes, bucketCount)`；`companion object { val Empty }`（Model.kt:45、54）
- `sealed interface ChartEvent`：`DataReady(points)` / `DataMissing(reason)` / `SetRange(range)` / `Reset`（Model.kt:64）
- `enum class ChartStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）；`enum class ChartMark { PLAIN, INVALID, PADDED, GUARD, MERGED, REJECTED, FAILED }`（Model.kt:88）
- `class ReadingStatsChartHost`：`dispatch(event): ChartState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:57）
- `data class ReadingStatsChartStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:16、27、39）

判据编号 ↔ 落点 `文件:行`：
- 判据①（桶数 WEEK 7 / MONTH 30 / YEAR 12，按桶聚合，点数恒等桶数，缺桶补 0 计 padded）：Host.kt:188 `bucketCountOf`；Host.kt:145 `rebuild`（`sourceBuckets` 记源覆盖桶、未覆盖桶计 padded）；Host.kt:195 `bucketOf`（周 / 月取模，年并桶）。
- 判据②（minutes 为负按 0 计并记 invalid；dayIndex 为负同支路兜底）：Host.kt:73 `onDataReady`（负值分支 `invalid += 1`、取值 0）。
- 判据③（maxMinutes 取聚合后最大值，全 0 置 1 防除零计 guard）：Host.kt:145 `rebuild`（`max == 0` 分支置 1、`guardCount + 1`）。
- 判据④（同 dayIndex 重复点先求和再入桶计 merged）：Host.kt:73 `onDataReady`（`mergedPairs` 累计额外记录条数）。
- 判据⑤（空数据进 Empty 态，仍输出全 0 桶，图面不留白）：Host.kt:73 `onDataReady` 空表分支（清账后走 `rebuild` 补全 0 桶）；Model.kt:45 `ChartState`。
- 判据⑥（Ready / Degraded(有 invalid 或 padded) / Empty / Failed）：Host.kt:181 `deriveStage`（Failed 优先，其次 Empty，再 Degraded，否则 Ready）；Model.kt:80 `ChartStage`。

### 2.2 包 B · 备份同步（backupsync）

公开签名：
- `enum class SyncPhase { IDLE, UPLOADING, DOWNLOADING, CONFLICT, DONE, FAILED }`（Model.kt:20）
- `data class SyncEntry(key, localRev: Long, remoteRev: Long, hash: String)`（Model.kt:37）
- `data class SyncState(phase, entries, conflicts, bytesMoved)`；`companion object { val Empty }`（Model.kt:52、61）
- `sealed interface SyncEvent`：`Scan(local, remote)` / `Upload(key, bytes = 0L)` / `Download(key, bytes = 0L)` / `ResolveConflict(key, takeLocal)` / `Fail(reason)` / `Reset`（Model.kt:71）
- `enum class SyncMark { PLAIN, UPLOAD, DOWNLOAD, CONFLICT, SKIPPED, CLAMPED, REJECTED, RESOLVED, NOOP, INVALID, FAILED }`（Model.kt:93）；`const val BYTES_CAP: Long = 1_073_741_824L`（Model.kt:108）
- `class BackupSyncHost`：`dispatch(event): SyncState`；可读字段 `state / phase / degraded / reason / lastMark / stats`（Host.kt:56）
- `data class BackupSyncStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:16、27、39）

判据编号 ↔ 落点 `文件:行`：
- 判据①（localRev>remoteRev 需上传；remoteRev>localRev 需下载；相等且 hash 不同判 CONFLICT；相等且 hash 相同判 skip）：Host.kt:73 `onScan`（四类分支归类，`hashConflict` 入 conflicts，其余同号计 skipped）。
- 判据②（CONFLICT 未解决前 Upload / Download 一律 rejected）：Host.kt:107 `onUpload`、Host.kt:125 `onDownload`（`key in conflicts` → `reject()` 不改条目）。
- 判据③（bytesMoved 累加，负数或超上限计 clamped）：Host.kt:187 `acceptBytes`（负值不计入；超 `BYTES_CAP` 截到上限；两类越界均 `clampedCount + 1`）；Model.kt:108 上限常量。
- 判据④（全部无待办直接 DONE 计 noop）：Host.kt:73 `onScan`（`conflicts.isEmpty() && !pending` → `noopCount + 1`）。
- 判据⑤（ResolveConflict 解决后移出 conflicts，剩 0 回 IDLE）：Host.kt:143 `onResolveConflict`（移出集合、按 takeLocal 对齐两侧修订号；空集 → IDLE，否则留 CONFLICT）。
- 判据⑥（六态如上；Degraded = 有 skip 或钳制）：Model.kt:20 `SyncPhase`；Host.kt:203 `derivePhase`；Host.kt `degraded` 只读属性（`skippedCount > 0 || clampedCount > 0`）。

### 2.3 包 C · 书架搜索过滤（shelfsearchfilter）

公开签名：
- `enum class FilterKind { ALL, UNREAD, READING, FINISHED, AUTHOR }`（Model.kt:19）
- `data class FilterRow(id, title, author: String?, progress: Int, groupId: String?)`（Model.kt:36；类名刻意用 `FilterRow`，避让既有 `ShelfRow`）
- `data class FilterState(kind, keyword, rows, matched)`；`companion object { val Empty }`（Model.kt:52、61）
- `sealed interface FilterEvent`：`DataReady(rows)` / `SetKind(kind)` / `SetKeyword(kw)` / `Reset`（Model.kt:71）
- `enum class FilterStage { Ready, Degraded, Empty, Failed }`（Model.kt:87）；`enum class FilterMark { PLAIN, NORMALIZED, AUTHOR_ONLY, INVALID, REJECTED }`（Model.kt:95）
- `class ShelfSearchFilterHost`：`dispatch(event): FilterState`；可读字段 `state / stage / lastMark / stats`（Host.kt:50）
- `data class ShelfSearchFilterStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14、23、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（先按 kind 粗筛：UNREAD progress=0；READING 0<p<100；FINISHED p≥100）：Host.kt:119 `kindMatches`（四档比较分支；ALL / AUTHOR 粗筛放行）。
- 判据②（keyword 首尾 trim、连续空格折叠计 normalized）：Host.kt:142 `normalize`（`trim` 后按 `\s+` 折叠拼接）；Host.kt:78 `onSetKeyword`（归一化结果与原文不同计 `normalizedCount + 1`）。
- 判据③（matched 恒等于过滤结果条数，不与源全量混淆）：Host.kt:103 `rebuild`（`matched = matchedList.size`，快照 `matched` 同源同值）。
- 判据④（AUTHOR 类型下 keyword 只匹配 author 计 authorOnly）：Host.kt:127 `keywordMatches`（AUTHOR 分支仅查 `row.author`）；Host.kt:68 `onSetKind`（切到 AUTHOR 计 `authorOnlyCount + 1`）。
- 判据⑤（结果为空仍是 Ready，「无匹配」由界面读 matched=0）：Host.kt:150 `deriveStage`（空源才进 Empty；过滤空结果不落 Empty）。
- 判据⑥（Ready / Degraded(有 normalized) / Empty(源数据为空) / Failed）：Host.kt:150 `deriveStage`；Model.kt:87 `FilterStage`。本包事件集无 `Fail` 支路，`Failed` 枚举位为契约预留。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'readingstats|backupsync|shelfsearch'
```
输出（本单新建 6 个目录，main/test 各三包）：
```
core/src/main/java/io/legado/app/core/host/backupsync
core/src/main/java/io/legado/app/core/host/readingstatschart
core/src/main/java/io/legado/app/core/host/shelfsearchfilter
core/src/test/java/io/legado/app/core/host/backupsync
core/src/test/java/io/legado/app/core/host/readingstatschart
core/src/test/java/io/legado/app/core/host/shelfsearchfilter
```
三包路径在 `core/host/` 下此前不存在；find 未命中任何同名既有目录。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface)\s+(ReadingStatsChartHost|ReadingStatsChartStats|ReadingStatsChartModel|BackupSyncHost|BackupSyncStats|BackupSyncModel|ShelfSearchFilterHost|ShelfSearchFilterStats|ShelfSearchFilterModel|RangeKind|DayReading|ChartState|ChartStage|ChartMark|SyncPhase|SyncEntry|SyncState|SyncMark|FilterKind|FilterRow|FilterState|FilterStage|FilterMark)\b' core/src app/src | grep -vE '/host/(readingstatschart|backupsync|shelfsearchfilter)/'
```
输出：仅 1 处嵌套成员同名（见 3.3），三包目录之外无本单公开类型的顶层声明。

### 3.3 符号层

命令：
```
grep -rnE '\b(RangeKind|DayReading|ChartState|ChartStage|ChartMark|SyncPhase|SyncEntry|SyncState|SyncMark|FilterKind|FilterRow|FilterState|FilterStage|FilterMark|BYTES_CAP)\b' core/src app/src | grep -vE '/host/(readingstatschart|backupsync|shelfsearchfilter)/'
```
输出：唯一同名简单名为 `core/src/main/java/io/legado/app/core/host/annotlist/AnnotListModel.kt:58` 的嵌套 `data class AnnotEvent.FilterKind(val set: Set<AnnotKind>)`；本包为顶层 `enum class FilterKind`（包 `core.host.shelfsearchfilter`），二者包不同、声明层级不同，本单未 import annotlist 包，无解析冲突。既有 `core.compute.BookshelfStack.ShelfRow`、`core.host.bookshelfedit.ShelfRow` 与本包 `FilterRow` 名字不同，未命中。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(readingstatschart|backupsync|shelfsearchfilter)'
```
输出：0 行（exit 1）。三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(readingstatschart|backupsync|shelfsearchfilter)'
```
输出：0 行（exit 1）。三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头均加显式同包 import；枚举条目各占一行，规避 lint 对行内逗号条目的捕获漏判。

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
补充：以本包三包 main 目录为根、前缀 `Reading Backup Shelf` 复扫，扫描声明 20 个、无外部引用 20 个——20 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 23–52、Host 有效行 118–197、Test 有效行 124–166。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ChartState` / `SyncState` / `FilterState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：阅读页统计柱图接包 A，设置页备份 / 恢复流程接包 B，书架页搜索框与档位 Tab 接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名（`FilterKind`）与 annotlist 嵌套成员重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 缺侧：包 A 空表进 Empty 仍补全 0 桶；包 B 条目单侧缺失修订号记 -1L，不会被误判成同号跳过；包 C 源数据为空进 Empty，而过滤结果为空仍是 Ready，两条空态不混淆。
2. 非法与越界：包 A 负 minutes 按 0 计、负 dayIndex 不入账；包 B 负搬运字节不计入、超 1 GiB 截到上限；包 C 作者为 null 时不参与作者匹配，空关键字不过滤。
3. 时序与幂等：包 A / 包 B 落 Failed 后常规事件一律拒收，`Reset` 是唯一能脱出 Failed 的事件；包 B 冲突未决时上传 / 下载双拦；包 C 切档位 / 改关键字都在既有源数据上重算，不重复累积源条目。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：所有时间序号由事件入参携带（包 A 的 `dayIndex`、包 B 的两侧修订号、包 C 的进度值），Host 内部不读系统时钟；回放测试可构造任意序列，不依赖真实墙钟。
6. 并桶口径边界：包 A 年档按约 30 天并一桶（共 12 桶），越界序号收进末桶；规格原文「年按 3 天并桶」与 12 桶口径存在表述歧义，本实现取与周 / 月「每日一桶」同构的月并桶语义，验收时若要求别的并桶粒度，只改 `bucketOf` 一处。
7. 等号与哈希边界：包 B 同号条目必须两侧哈希都在且不同才判冲突；仅单侧在场时按修订号大小走上传 / 下载，不会误判冲突。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Chart* / Sync* / Filter*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 invalid / padded / guard / merged，包 B 记 skipped / clamped / resolved / noop，包 C 记 normalized / authorOnly；其余字段位恒 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 B 的 `bytes` 为 `Upload / Download` 的可选第二参（默认 0L），单参调用仍满足契约签名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：40 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ReadingStatsChartHost` / `BackupSyncHost` / `ShelfSearchFilterHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为阅读统计图表域、备份同步域、书架搜索过滤域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.host.annotlist.AnnotEvent.FilterKind`（嵌套 data class）与本包顶层 `enum class FilterKind` 同名简单类型，后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 待核对口径：包 A 年档并桶粒度（30 天 / 桶）与规格「年按 3 天并桶」的表述歧义，验收单请对照产品口径确认；若需调整，落点仅 `ReadingStatsChartHost.bucketOf`。

## 8. 回执

域: core/host/{readingstatschart,backupsync,shelfsearchfilter}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W403 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
