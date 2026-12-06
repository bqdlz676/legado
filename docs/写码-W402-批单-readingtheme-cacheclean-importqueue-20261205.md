# 写码报告 W-402 · 批单一单三包（阅读主题 / 缓存清理 / 导入队列）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{readingtheme,cacheclean,importqueue}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1816：
  - 包 A `core/src/main/java/io/legado/app/core/host/readingtheme/`：`ReadingThemeModel.kt`、`ReadingThemeHost.kt`、`ReadingThemeStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readingtheme/ReadingThemeHostTest.kt`（16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/cacheclean/`：`CacheCleanModel.kt`、`CacheCleanHost.kt`、`CacheCleanStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/cacheclean/CacheCleanHostTest.kt`（15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/importqueue/`：`ImportQueueModel.kt`、`ImportQueueHost.kt`、`ImportQueueStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/importqueue/ImportQueueHostTest.kt`（17 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（光感 lux 由事件入参携带，Host 不取系统时钟）。
- 单文件物理行 ≤239（硬顶 600）；每包 `@Test` ≥11，合计 48 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有 `core/host/` 子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改；未执行任何 git 写操作。

## 2. 三包契约

### 2.1 包 A · 阅读主题状态机（readingtheme）

公开签名：
- `enum class ThemeKind { DAY, NIGHT, PAPER, EYE_CARE, AMOLED }`（Model.kt:8）
- `data class ThemePalette(bg: Int, fg: Int, accent: Int, contrast: Float)`（Model.kt:33）
- `data class ThemeState(kind, palette, autoNight: Boolean)`（Model.kt:47）
- `sealed interface ReadingThemeEvent`：`SetKind(kind)` / `AutoNight(on)` / `LightLevel(lux)` / `Override(palette)` / `Reset`（Model.kt:57）
- `enum class ThemeMark { PLAIN, INVALID, HYSTERESIS, LOW_CONTRAST, IGNORED, IDEMPOTENT, REJECTED }`（Model.kt:76）
- `enum class ThemeStage { Ready, Degraded, Empty, Failed }`（Model.kt:106）
- `object ReadingThemeModel`：内置调色板表 `Builtin`、`paletteFor(kind)`、`hasBuiltin(kind)`、阈值常量（Model.kt:116、168、177、180）
- `class ReadingThemeHost`：`dispatch(event): ThemeState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:28、36、40、44、48）
- `data class ReadingThemeStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:50、63）

判据编号 ↔ 落点 `文件:行`：
- 判据①（五种主题内置调色板写死；表外防御性回落 DAY 计 invalid）：Model.kt:168 `Builtin` 查表；Model.kt:177 `paletteFor` 回落；Model.kt:180 `hasBuiltin`；Host.kt:84 表外分支回落 `ThemeKind.DAY` 并 `invalidCount+1`、`hasInvalid=true`。
- 判据②（自动夜间滞回：lux < 20 切 NIGHT，lux > 120 切 DAY，中间区间不切换计 hysteresis）：Host.kt:116 `onLightLevel`；Host.kt:128 阈值分支（`< NIGHT_LUX` / `> DAY_LUX` / 中间 null）；Host.kt:141 中间区间 `hysteresisCount+1`；边界 20 / 120 落中间区间（Test 边界用例覆盖）。
- 判据③（Override 只改颜色不改 kind；contrast < 4.5 计 lowContrast）：Host.kt:162 `onOverride`；Host.kt:171 `copy(palette = ...)` 不带 kind；Host.kt:174 `lowContrastCount+1`、`hasLowContrast=true`；门槛 Model.kt:119 `MIN_CONTRAST = 4.5f`。
- 判据④（同 kind 重复 SetKind 幂等不计切换）：Host.kt:77 `onSetKind`；Host.kt:79 同种类分支 `idempotentCount+1`、`switchCount` 不动。
- 判据⑤（AutoNight(false) 后 LightLevel 一律被忽略计 ignored）：Host.kt:119 关闭分支 `ignoredCount+1`、状态不改。
- 判据⑥（Ready / Degraded(有 invalid 或 lowContrast) / Empty(未取光) / Failed）：Host.kt:204 `refreshStage`（Degraded 优先于 Empty；Failed 落定不被覆盖）；Model.kt:109 `ThemeStage`；Failed 支路：负 lux（Host.kt:126）、NaN 对比度（Host.kt:163）。

### 2.2 包 B · 缓存清理状态机（cacheclean）

公开签名：
- `enum class CleanPhase { IDLE, SCANNING, CLEANING, DONE, FAILED }`（Model.kt:6）
- `data class CacheItem(category: String, sizeBytes: Long, `protected`: Boolean)`（Model.kt:30）
- `data class CleanState(phase, items, freedBytes: Long, progress: Float)`（Model.kt:44）
- `sealed interface CacheCleanEvent`：`ScanResult(items)` / `StartClean(categories)` / `ItemCleaned(bytes)` / `Fail(reason)` / `Reset`（Model.kt:55）
- `enum class CleanMark { PLAIN, SKIPPED_PROTECTED, CLAMPED, REJECTED, EMPTY_CLEAN, INVALID, FAILED }`（Model.kt:74）
- `enum class CleanStage { Ready, Degraded, Empty, Failed }`（Model.kt:104）
- `class CacheCleanHost`：`dispatch(event): CleanState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:25、34、38、42、46）
- `data class CacheCleanStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:42、53）

判据编号 ↔ 落点 `文件:行`：
- 判据①（protected 类目即使被点选也不清，计 skippedProtected）：Host.kt:101 保护分支跳过累加；Host.kt:110 `skippedProtectedCount+skipped`、`hasSkipped=true`。
- 判据②（freedBytes 累加且不超过可清总和，超出计 clamped）：Host.kt:131 `onItemCleaned`；Host.kt:142 `raw = freedBytes + bytes`；Host.kt:146 超限 `clampedCount+1`、钳到 `cleanableTarget`。
- 判据③（progress = freedBytes / 可清总和；总和为 0 直接 DONE 且 progress=1.0 计 emptyClean）：Host.kt:113 总和为 0 分支；Host.kt:117 `emptyCleanCount+1`、`progress = 1f`；Host.kt:156–161 进度比值（目标 > 0 才相除，否则 1f）。
- 判据④（StartClean 在非 SCANNING 态被拒计 rejected）：Host.kt:92 相位守卫 `rejectedCount+1`、状态不改。
- 判据⑤（Fail 保留已 freedBytes 进 FAILED；Reset 清零）：Host.kt:170 `onFail`（只改 phase，`freedBytes` 保留）；Host.kt:180 `onReset`（items / freedBytes / progress 全清零，累计统计不清零）。
- 判据⑥（五态 phase 如上；Degraded = 有跳过或钳制）：Host.kt:198 `refreshStage`（Failed 优先；Degraded 看 `hasSkipped || hasClamped`；空清单落 Empty）；Model.kt:7 `CleanPhase`。

### 2.3 包 C · 导入队列状态机（importqueue）

公开签名：
- `enum class ImportStatus { QUEUED, RUNNING, DONE, FAILED, DUPLICATE }`（Model.kt:6）
- `data class ImportTask(id: String, path: String, name: String)`（Model.kt:30）
- `data class ImportState(tasks, runningId: String?, doneCount: Int, failCount: Int, dupCount: Int)`（Model.kt:45）
- `sealed interface ImportQueueEvent`：`Enqueue(tasks)` / `Start(id)` / `Finish(id)` / `Fail(id, reason)` / `MarkDuplicate(id)` / `Reset`（Model.kt:57）
- `enum class ImportMark { PLAIN, DUPLICATE, PREEMPTED, REJECTED, INVALID, FINISHED }`（Model.kt:79）
- `enum class ImportStage { Ready, Degraded, Empty, Failed }`（Model.kt:106）
- `class ImportQueueHost`：`dispatch(event): ImportState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:31、41、45、49、53）
- `data class ImportQueueStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:38、48）

判据编号 ↔ 落点 `文件:行`：
- 判据①（同 path 重复入队判 DUPLICATE 并计 dup，不新增任务）：Host.kt:84 路径命中判定；Host.kt:88 `duplicateCount+1`、不 `rows.add`。
- 判据②（同一时刻只有一个 RUNNING；Start 别的任务先将当前置回 QUEUED 计 preempted）：Host.kt:124 取当前运行行；Host.kt:127 抢占分支 `preemptedCount+1`、当前行回 `QUEUED`。
- 判据③（Finish / Fail / MarkDuplicate 只能作用于 runningId，否则 rejected）：Host.kt:143 `onFinish` 守卫；Host.kt:166 `onFail` 守卫；Host.kt:188 `onMarkDuplicate` 守卫；守卫不通过一律 `rejectedCount+1`、状态不改。
- 判据④（doneCount / failCount / dupCount 严格等于对应状态条数，不重复累加，改状态只迁移一次）：Host.kt:222 `snapshot`；Host.kt:225–227 计数由当前状态 `count { ... }` 实时推导，收口事件只做一次状态迁移。
- 判据⑤（队列全完成时 runningId = null）：Host.kt:156 / 179 / 203 三条收口支路均 `runningId = null`。
- 判据⑥（Ready / Degraded(有 preempted) / Empty(队列空) / Failed）：Host.kt:231 `refreshStage`（Degraded 看 `preemptedCount > 0`；空表落 Empty；Failed 预留收口）；Model.kt:113 `ImportStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'readingtheme|cacheclean|importqueue'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/cacheclean
core/src/main/java/io/legado/app/core/host/importqueue
core/src/main/java/io/legado/app/core/host/readingtheme
core/src/test/java/io/legado/app/core/host/cacheclean
core/src/test/java/io/legado/app/core/host/importqueue
core/src/test/java/io/legado/app/core/host/readingtheme
```
本单三包路径在 `core/host/` 下此前不存在（`ls -d` 实测 0）；无同名既有目录。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(ReadingThemeHost|ReadingThemeStats|ReadingThemeModel|ThemeKind|ThemePalette|ThemeState|ThemeMark|ThemeStage|CacheCleanHost|CacheCleanStats|CleanPhase|CacheItem|CleanState|CleanMark|CleanStage|ImportQueueHost|ImportQueueStats|ImportStatus|ImportTask|ImportState|ImportMark|ImportStage)\b' core/src app/src | grep -vE '/host/(readingtheme|cacheclean|importqueue)/'
```
输出 1 条同名简单类型：
- `core/src/main/java/io/legado/app/core/cache/ChapterCacheEvictor.kt:53`：既有嵌套 `data class CacheItem`（章缓存淘汰，参数 `chapterIndex/bytes/lastAccessSeq`，包 `core.cache`）；本包为顶层 `data class CacheItem`（参数 `category/sizeBytes/protected`，包 `core.host.cacheclean`）。包名、层级、字段均不同，本单未 import 对方包，无解析冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(ReadingThemeHost|ReadingThemeStats|ReadingThemeModel|ThemeKind|ThemePalette|ThemeState|ThemeMark|ThemeStage|ReadingThemeEvent|CacheCleanHost|CacheCleanStats|CleanPhase|CacheItem|CleanState|CleanMark|CleanStage|CacheCleanEvent|ImportQueueHost|ImportQueueStats|ImportStatus|ImportTask|ImportState|ImportMark|ImportStage|ImportQueueEvent)\b' core/src app/src | grep -vE '/host/(readingtheme|cacheclean|importqueue)/'
```
输出 6 行，全部归属既有 `core.cache.ChapterCacheEvictor.CacheItem`（嵌套类 + 其测试引用，见 §3.2）；本包其余符号在三包目录之外无同名声明。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(readingtheme|cacheclean|importqueue)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(readingtheme|cacheclean|importqueue)'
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
补充：以本单三包 main 目录为根、`--globs ReadingTheme CacheClean ImportQueue` 复扫，扫描声明 22 个、无外部引用 22 个——22 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 32–85、Host 有效行 163–193、Test 有效行 162–185。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ThemeState` / `CleanState` / `ImportState`）与事件封闭集合，Host 是纯函数迁移器；视觉 / 调度侧只消费快照、把外部信号翻译成事件，不能就地改状态。
- 谁将来消费：阅读页主题皮肤接包 A，缓存清理面板接包 B，导入任务调度接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名（`CacheItem`）与 `core.cache.ChapterCacheEvictor.CacheItem` 重名，接线单须按全限定名区分，避免裸 import 串包。
- 二阶段推演：包 A 的滞回阈值（20 / 120 lux）与对比度门槛（4.5）写在 `ReadingThemeModel` 伴生对象，后续若要做用户可调，应只扩伴生对象常量入口，不改 Host 迁移分支；包 B 的可清总和在 `StartClean` 一次性算定，中途新增条目不回溯进本轮目标，接线侧若需要增量扫描应重新发 `ScanResult`；包 C 的判重键是 path 而非 id，同路径不同 id 一律判重，同名不同路径视为两条任务。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无清单：包 A 未取光前落 Empty，`LightLevel` 关闭自动夜间也不崩；包 B `ScanResult(emptyList())` 落 Empty，`StartClean` 可清总和为 0 直接 DONE 且 progress=1.0，不留空白进度条；包 C 空队列落 Empty，收口事件对空队列拒收。
2. 越界与非法输入：包 A 负 lux 落 Failed，NaN 对比度落 Failed，未知种类防御性回落 DAY；包 B 负字节回报计 invalid 不改状态，非清理中回报进度计 rejected；包 C 空标识 / 空路径入队计 invalid，未知 id 启动 / 收口计 rejected。
3. 时序与幂等：包 A 同种类重复 `SetKind` 幂等不落切换，滞回区间读数不翻转当前种类；包 B 清理中重复 `ItemCleaned` 超出目标只钳不溢，`Fail` 后已回收字节不回滚；包 C 重复 `Start` 同一运行任务不二次抢占，收口只能作用于 runningId，状态迁移只走一次。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：所有外部量由事件入参携带（包 A `LightLevel.lux`、包 B `ItemCleaned.bytes`、包 C 任务入队清单），Host 内部不读系统时钟；回放测试可构造任意序列，不依赖真实墙钟。
6. 等分 / 边界值：包 A 边界 lux 20 与 120 归中间滞回区间，不偏向夜间 / 日间；包 B 体积为 0 的条目不计入可清总和；包 C 同路径已收口（DONE / FAILED / DUPLICATE）再次入队仍判重，避免重复导入。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Theme* / Clean* / Import*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 switch / idempotent / lowContrast / ignored / hysteresis，包 B 记 skippedProtected / clamped / emptyClean，包 C 记 duplicate / preempted；其余字段位恒 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。包 B 的 `protected` 是 Kotlin 关键字，构造与访问均带反引号转义；包 C 内部 `Row` 是私有嵌套类型，不外露，对外只见 `ImportTask` 清单。
- 历史包袱核对：本单未复用既有 `core.cache.ChapterCacheEvictor.CacheItem`，两者语义不同（章缓存淘汰 vs 类目清理清单），保留各自独立；若后续合并，应派给对应域核对全限定名与判重口径。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：48 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ReadingThemeHost` / `CacheCleanHost` / `ImportQueueHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为阅读主题皮肤域、缓存清理面板域、导入任务调度域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈零调用三绿事故。
- 同名类型口径：既有 `core.cache.ChapterCacheEvictor.CacheItem`（嵌套 data class）与本包 `core.host.cacheclean.CacheItem`（顶层 data class）同名简单类型，后续若两路口径需要合并，应核对全限定名、字段与判重键；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 预留支路：包 C `ImportStage.Failed` 当前无常规事件落定，仅作不变量破坏预留；包 A `REJECTED` 标记位为契约对齐预留，常规事件不产生拒收。

## 8. 回执

域: core/host/{readingtheme,cacheclean,importqueue}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W402 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
