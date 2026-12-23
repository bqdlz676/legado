# 写码报告 W-409 · 批单一单三包（搜索历史 / 搜索建议 / 搜索引擎列表）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{searchhistory,searchsuggest,searchenginelist}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1736：
  - 包 A `core/src/main/java/io/legado/app/core/host/searchhistory/`：`SearchHistoryModel.kt`（64）、`SearchHistoryHost.kt`（234）、`SearchHistoryStats.kt`（76）；测试 `core/src/test/java/io/legado/app/core/host/searchhistory/SearchHistoryHostTest.kt`（237，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/searchsuggest/`：`SearchSuggestModel.kt`（55）、`SearchSuggestHost.kt`（194）、`SearchSuggestStats.kt`（76）；测试 `core/src/test/java/io/legado/app/core/host/searchsuggest/SearchSuggestHostTest.kt`（228，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/searchenginelist/`：`SearchEngineListModel.kt`（61）、`SearchEngineListHost.kt`（218）、`SearchEngineListStats.kt`（76）；测试 `core/src/test/java/io/legado/app/core/host/searchenginelist/SearchEngineListHostTest.kt`（217，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包时间量均由外部事件注入，Host 不取系统时钟；本单未使用 `kotlin.math`）。
- 单文件物理行 ≤237（硬顶 600）；每包 `@Test` ≥11，合计 43 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 搜索历史状态机（searchhistory）

公开签名：
- `data class HistoryEntry(keyword, usedAtMs: Long, hits: Int)`（Model.kt:10）
- `data class HistoryState(entries: List<HistoryEntry>, capacity: Int)`（Model.kt:25）
- `sealed interface HistoryEvent`：`DataReady(list)` / `Record(keyword, nowMs)` / `Remove(keyword)` / `Clear` / `SetCapacity(n)` / `Reset`（Model.kt:36）
- `sealed interface HistoryHostState`：`Ready / Degraded / Empty / Failed`（Host.kt:17）
- `enum class HistoryMark { OK, INVALID }`（Host.kt:44）
- `data class HistoryResult(state, mark, reason: String?)`（Host.kt:56）
- `enum class HistoryStage { Ready, Degraded, Empty, Failed }`（Host.kt:66）
- `class SearchHistoryHost`：`accept(event): HistoryResult`；可读 `state() / stage() / stats()`（Host.kt:75、107、111、115）
- `data class SearchHistoryStats(events, rejected, merged, evicted, invalid)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、23、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（trim + 连续空白折叠 + 小写归一后去重；重复记录只刷新 usedAtMs、hits+1 计 merged）：Host.kt:214 `normalize`（trim + `Regex("\\s+")` 折叠 + `lowercase()`）；Host.kt:153 `recordMerged()`；Host.kt:121 `onDataReady` 同键归并（时刻取较晚、hits 累加）。
- 判据②（空 keyword 被拒计 rejected）：Host.kt:143 `onRecord`；Host.kt:146 归一后为空 → `recordRejected()`、状态不动。
- 判据③（超容量按 usedAtMs 早者逐出计 evicted）：Host.kt:203 `evictOverflow`；Host.kt:209 `recordEvicted()`；逐出键为 `Pair(usedAtMs, keyword)`，同时刻取字典序最前。
- 判据④（capacity 最小 5，小于 5 回落 5 计 invalid）：Host.kt:82 `MIN_CAPACITY = 5`；Host.kt:181 `onSetCapacity`；Host.kt:184 越界 → 回落 5 + `recordInvalid()`。
- 判据⑤（输出 usedAtMs 降序，同时刻按 keyword 字典序）：Host.kt:217 `rebuild`；Host.kt:219 `compareByDescending { usedAtMs }.thenBy { keyword }`。
- 判据⑥（Ready / Degraded(有 invalid) / Empty(无历史) / Failed）：Host.kt:217 `rebuild`（Empty → Degraded → Ready 分流）；Host.kt:17 状态封闭集合。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.2 包 B · 搜索建议状态机（searchsuggest）

公开签名：
- `data class SuggestItem(text, source, weight: Int)`（Model.kt:10）
- `data class SuggestState(keyword, items: List<SuggestItem>, pending: Boolean)`（Model.kt:23）
- `sealed interface SuggestEvent`：`Input(keyword)` / `Result(items)` / `Timeout` / `Clear` / `Reset`（Model.kt:35）
- `sealed interface SuggestHostState`：`Ready / Degraded / Empty / Failed`（Host.kt:17）
- `enum class SuggestMark { OK, INVALID }`（Host.kt:44）
- `data class SuggestResult(state, mark, reason: String?)`（Host.kt:56）
- `enum class SuggestStage { Ready, Degraded, Empty, Failed }`（Host.kt:66）
- `class SearchSuggestHost`：`accept(event): SuggestResult`；可读 `state() / stage() / stats()`（Host.kt:75、107、111、115）
- `data class SearchSuggestStats(events, rejected, ordered, deprioritized, timedOut)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、23、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（Input 只改 keyword 并置 pending=true，不自行生成结果）：Host.kt:115 `onInput`；清空旧条目与兜底留痕，不构造任何建议项。
- 判据②（Result 按 weight 降序，同 weight 按 text 字典序，确定性计 ordered）：Host.kt:130 `recordOrdered()`；Host.kt:132 `compareByDescending { weight }.thenBy { text }`。
- 判据③（非当前 keyword 前缀条目保留但排最后计 deprioritized）：Host.kt:138 `startsWith(currentKeyword)` 分流；Host.kt:145 逐条 `recordDeprioritized()`。
- 判据④（Timeout 保持 pending=true、items 清空计 timedOut）：Host.kt:155 `onTimeout`；Host.kt:159 `recordTimedOut()`。
- 判据⑤（同一 keyword 重复 Input 幂等不计）：Host.kt:118 同词短路返回，状态不发生迁移。
- 判据⑥（Ready / Degraded(有 deprioritized) / Empty(无关键词) / Failed）：Host.kt:182 `rebuild`（空关键词优先落 Empty，其次 Degraded）；Host.kt:17 状态封闭集合。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 搜索引擎列表状态机（searchenginelist）

公开签名：
- `data class EngineItem(id, name, enabled: Boolean, order: Int)`（Model.kt:11）
- `data class EngineState(engines: List<EngineItem>, currentId: String?)`（Model.kt:24）
- `sealed interface EngineEvent`：`DataReady(list)` / `SetEnabled(id, on)` / `Reorder(id, newOrder)` / `Select(id)` / `Reset`（Model.kt:35）
- `sealed interface EngineHostState`：`Ready / Degraded / Empty / Failed`（Host.kt:17）
- `enum class EngineMark { OK, INVALID }`（Host.kt:44）
- `data class EngineResult(state, mark, reason: String?)`（Host.kt:56）
- `enum class EngineStage { Ready, Degraded, Empty, Failed }`（Host.kt:66）
- `class SearchEngineListHost`：`accept(event): EngineResult`；可读 `state() / stage() / stats()`（Host.kt:75、107、111、115）
- `data class SearchEngineListStats(events, rejected, invalid, stabled, fallback)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、23、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（全部 engine 禁用时 Select 被拒计 rejected）：Host.kt:162 `onSelect`；Host.kt:174 全禁用分支 `recordRejected()`。
- 判据②（order 冲突按 id 字典序稳定排序计 stabled）：Host.kt:192 `sortAndDetectTie`；Host.kt:194 `compareBy { order }.thenBy { id }`；Host.kt:201 检测到相邻同序 → `recordStabled()`。
- 判据③（Reorder 到不存在 id 被拒计 rejected）：Host.kt:149 `onReorder`；Host.kt:152-153 `recordInvalid()` + `recordRejected()`。
- 判据④（Select 只接受 enabled 引擎，禁用态被拒计 rejected）：Host.kt:170 禁用分支 `recordRejected()`；Host.kt:165-166 不存在 id 另计 invalid。
- 判据⑤（name 空用 id 占位计 fallback）：Host.kt:116 `onDataReady`；Host.kt:119 `isBlank()`；Host.kt:120 `recordFallback()`，条目名回写为 id。
- 判据⑥（Ready / Degraded(有 stabled/fallback) / Empty(无引擎) / Failed）：Host.kt:205 `rebuild`；Host.kt:17 状态封闭集合。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'searchhistory|searchsuggest|searchenginelist'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/searchenginelist
core/src/main/java/io/legado/app/core/host/searchhistory
core/src/main/java/io/legado/app/core/host/searchsuggest
core/src/test/java/io/legado/app/core/host/searchenginelist
core/src/test/java/io/legado/app/core/host/searchhistory
core/src/test/java/io/legado/app/core/host/searchsuggest
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(HistoryEntry|HistoryState|HistoryEvent|HistoryHostState|HistoryMark|HistoryResult|HistoryStage|SearchHistoryHost|SearchHistoryStats|SearchHistoryStatsRecorder|SuggestItem|SuggestState|SuggestEvent|SuggestHostState|SuggestMark|SuggestResult|SuggestStage|SearchSuggestHost|SearchSuggestStats|SearchSuggestStatsRecorder|EngineItem|EngineState|EngineEvent|EngineHostState|EngineMark|EngineResult|EngineStage|SearchEngineListHost|SearchEngineListStats|SearchEngineListStatsRecorder)\b" core/src app/src | grep -vE '/host/(searchhistory|searchsuggest|searchenginelist)/'
```
输出仅一处简单名撞车：
- `core/src/main/java/io/legado/app/core/search/SearchHistoryPlanner.kt:391`：`data class HistoryEntry(query, normalizedKey, frequency, lastUsedAtMillis, hitCount, openedResult, sourcePage, group)`（包 `core.search`，八字段规划条目）；本包为 `data class HistoryEntry(keyword, usedAtMs, hits)`（包 `core.host.searchhistory`，三字段历史条目）。全限定名、字段集合、职责均不同；本三包未 import 对方包。

### 3.3 符号层

命令：
```
grep -rnE "\b(HistoryEntry|HistoryState|HistoryEvent|HistoryHostState|HistoryMark|HistoryResult|HistoryStage|SearchHistoryHost|SearchHistoryStats|SearchHistoryStatsRecorder|SuggestItem|SuggestState|SuggestEvent|SuggestHostState|SuggestMark|SuggestResult|SuggestStage|SearchSuggestHost|SearchSuggestStats|SearchSuggestStatsRecorder|EngineItem|EngineState|EngineEvent|EngineHostState|EngineMark|EngineResult|EngineStage|SearchEngineListHost|SearchEngineListStats|SearchEngineListStatsRecorder)\b" core/src app/src | grep -vE '/host/(searchhistory|searchsuggest|searchenginelist)/'
```
输出结论：
- `HistoryEntry` 外部命中全部归 `core.search.SearchHistoryPlanner`（187、194、351、391 行），为既有规划层内部自引，无跨包引用本包类型。
- 本包其余新符号（Host / Stats / Recorder / Event / Mark / Stage / Result / SuggestItem / SuggestState / EngineItem / EngineState 等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(searchhistory|searchsuggest|searchenginelist)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(searchhistory|searchsuggest|searchenginelist)'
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
补充：以本单三包 main 目录为根、`--globs Search` 复扫：
```
python3 data_scripts/check-orphan-entries.py --roots <三包 main 目录> --globs Search --list
```
末行原文：
```
扫描声明 24 个；无外部引用 24 个：
```
24 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；包内跨文件互引（State 快照被 Host 构造、Recorder 被 Host 持有）不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 22–28、Stats 有效行 43、Host 有效行 136–170、Test 有效行 177–196。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`HistoryState` / `SuggestState` / `EngineState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：搜索历史面板接包 A，搜索框下拉建议接包 B，引擎切换 / 排序面板接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类。简单名 `HistoryEntry` 与 `core.search` 既有规划条目重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无关键词：包 A `DataReady(emptyList())` 落 Empty；包 B 未输入关键词落 Empty，`Result` 在空关键词上不报错；包 C 空列表落 Empty。全程不留空白态、不抛异常。
2. 越界与非法输入：包 A 空白关键词拒绝入库；容量小于 5 回落 5 而非直接夹到默认值；包 C 越界 id（选中 / 排序 / 启用）一律驳回不动快照；禁用态引擎不可被选中，全禁用时拒绝任何选中。
3. 时序与幂等：包 B 同词重复 Input 短路不迁移；超时后重新 Input 不残留旧兜底条目；包 A 重复记录只刷新时刻与计数，不产生第二条同键历史；包 C 排序为稳定排序，同序条目保持 id 字典序确定，重复排序结果一致。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。包 A `Clear` 与 `Reset` 语义区分：前者保留容量，后者容量归默认。
5. 时钟边界：三包状态迁移不依赖任何墙钟；包 A 的时刻由 `Record(nowMs)` 事件显式注入，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 大小写与空白：包 A 入库前两侧归一（trim / 折叠 / 小写），避免「多打一个空格、换大小写」产生重复历史；包 B 前缀匹配为纯 `startsWith`、大小写敏感，与包 A 的小写归一口径不同，接线侧不得混用。
7. 选中态一致性：包 C 禁用当前引擎后 `currentId` 同步清空，不会出现「选中项已禁用仍挂在快照上」的悬空引用。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（SearchHistory* / SearchSuggest* / SearchEngineList*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 merged / evicted / invalid，包 B 记 ordered / deprioritized / timedOut，包 C 记 stabled / fallback / invalid；`rejected` 在包 B 恒为 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。
- 预留分支说明：三包 `Failed` 态在当前事件集合内不可达，是与既有宿主状态机对齐的契约对称位；接线单若引入离线 / 数据缺失事件，再在对应 Host 接入 Failed 迁移。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`SearchHistoryHost` / `SearchSuggestHost` / `SearchEngineListHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为搜索历史域、搜索建议域、引擎列表域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.search.SearchHistoryPlanner.HistoryEntry`（八字段规划条目）与本包 `core.host.searchhistory.HistoryEntry`（三字段历史条目）同名简单类型，后续若两路口径需要合并，应派给对应域核对全限定名与字段语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认 glob 只收 `Sky*.kt / Field*.kt`、默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录与 `Search*` glob。

## 8. 回执

域: core/host/{searchhistory,searchsuggest,searchenginelist}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W409 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
