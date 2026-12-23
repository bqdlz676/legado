# 写码报告 W-383 · 批单一单三包（搜索链状态机）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{searchinput,searchresult,searchhitnav}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；Model 与 Mark 各自声明。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/searchinput/`：`SearchInputModel.kt`、`SearchInputHost.kt`、`SearchInputStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/searchresult/`：`SearchResultModel.kt`、`SearchResultHost.kt`、`SearchResultStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/searchhitnav/`：`SearchHitNavModel.kt`、`SearchHitNavHost.kt`、`SearchHitNavStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`。
- 本单只写状态机：不写渲染、不写数据库查询；未读 `docs/机制-*.md`、总纲、派单队列、任何 `验收-*.md`、其他 `docs/派单-W38*.md`；未碰避让清单目录与工作区其他未提交改动。
- 规模：12 文件合计 1383 物理行；`@Test` 合计 46 条（A 15 / B 16 / C 15）。

## 2. 三包契约

### 2.1 包 A · 输入与防抖状态机

公开签名：
- `data class QueryState(raw: String, trimmed: String, composing: Boolean, lastSubmitted: String?)`（Model.kt:16）
- `sealed interface InputEvent`：`Type(text, composing)` / `Commit(raw)` / `Submit` / `Clear` / `RestoreHistory(list)`（Model.kt:25-45）
- `enum class InputMark { PLAIN, SUBMITTED, REJECTED, CLAMPED, SKIPPED }`（Model.kt:55）
- `enum class InputStage { Ready, Degraded, Empty }`（Model.kt:63）
- `class SearchInputHost`：`dispatch(event): QueryState`；可读字段 `query / history / stage / lastMark / lastHint / stats`（Host.kt:23、61）
- `data class SearchInputStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（`trimmed` 去首尾空白、`raw` 保留原样；Submit 用 trimmed，空串提交无效 mark=REJECTED、lastSubmitted 不变）：Host.kt:61-65 `onType`；Host.kt:94-100 空串拒分支。
- 判据 2（组合态 composing=true 拼音未上屏不得触发提交判定，raw 仍更新；composing=false 后才可判可提交）：Host.kt:65 raw 更新；Host.kt:87-93 组合态拦截；Host.kt:75-81 `onCommit` 结束组合态。
- 判据 3（历史词上限 20，重复词前置去重保留一份移队首；RestoreHistory 超上限截断记 CLAMPED）：Host.kt:156-158 `pushHistory`；Host.kt:119-151 `onRestoreHistory`；Host.kt:174 `MAX_HISTORY`。
- 判据 4（Clear 清 raw/trimmed/composing=false，保留历史；重复 Clear 幂等）：Host.kt:110-115 `onClear`。
- 判据 5（Type 传 null 或 >200 字符 → 截断到 200，mark=CLAMPED）：Host.kt:63-66；Host.kt:171 `MAX_QUERY_LEN`。
- 判据 6（三态 Ready / Degraded（历史损坏已跳过）/ Empty（无历史且无输入）；重复 Clear 幂等）：Host.kt:161-165 `recomputeStage`；Host.kt:137 degraded 标志。

### 2.2 包 B · 结果分组与分页状态机

公开签名：
- `data class Hit(bookId: String, chapterIndex: Int, offset: Int, snippet: String)`（Model.kt:16）
- `data class BookGroup(bookId: String, title: String, hits: List<Hit>)`（Model.kt:30）
- `data class ResultState(groups: List<BookGroup>, expanded: Set<String>, page: Int, pageSize: Int, hasMore: Boolean)`（Model.kt:44）
- `sealed interface ResultEvent`：`DataReady(hits, titles)` / `DataMissing(reason)` / `Expand(bookId)` / `Collapse(bookId)` / `NextPage` / `Reset`（Model.kt:52-71）
- `enum class ResultMark { PLAIN, REJECTED, INVALID, DEDUPED, FILLED }`（Model.kt:79）
- `enum class ResultStage { Ready, Degraded, Empty, Failed }`（Model.kt:87）
- `class SearchResultHost`：`dispatch(event): ResultState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:25、61）
- `data class SearchResultStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（按 bookId 分组；组内 (chapterIndex, offset) 升序；组间命中数降序、同数按 bookId 字典序；顺序确定，不依赖 map 迭代序）：Host.kt:93 组内 `compareBy`；Host.kt:99-101 组间 `compareByDescending` + `thenBy`；分组用 `LinkedHashMap`（Host.kt:86）保输入序后显式排序。
- 判据 2（每页 pageSize 默认 20；NextPage 仅 hasMore 推进，到底不动并 mark=REJECTED）：Host.kt:162-176 `onNextPage`；Host.kt:195 `DEFAULT_PAGE_SIZE`。
- 判据 3（expanded 只存显式展开 bookId；分组重算后保留已有展开项，不因新数据清空）：Host.kt:113 `keptExpanded`；Host.kt:146 `onExpand`；Host.kt:154 `onCollapse`。
- 判据 4（chapterIndex 负或 offset 负 → 该命中丢弃计 invalid，不抛异常）：Host.kt:74-77。
- 判据 5（零命中 Empty、hasMore=false、原因码 `NO_HITS`；DataMissing → Failed 带 reason）：Host.kt:120-123；Host.kt:138-143 `onDataMissing`；Host.kt:198 `REASON_NO_HITS`。
- 判据 6（bookId+chapterIndex+offset 全同的重复投递只留一条，计 deduped）：Host.kt:79-82 `seen` 集合去重。

### 2.3 包 C · 命中跳转状态机

公开签名：
- `data class Cursor(groupIndex: Int, hitIndex: Int)`（Model.kt:13）
- `data class NavState(cursor: Cursor?, pendingJump: Boolean, wrapped: Boolean)`（Model.kt:23）
- `data class NavHit(chapterIndex: Int, offset: Int)` / `data class NavGroup(bookId: String, hits: List<NavHit>)`（Model.kt:31、39）
- `sealed interface NavEvent`：`SetHits(groups)` / `Prev` / `Next` / `JumpTo(groupIndex, hitIndex)` / `Arrived` / `Reset`（Model.kt:47-64）
- `enum class NavMark { PLAIN, REJECTED, INVALID, WRAPPED }`（Model.kt:74）
- `enum class NavStage { Ready, Degraded, Empty }`（Model.kt:82）
- `class SearchHitNavHost`：`dispatch(event): NavState`；可读字段 `state / stage / lastMark / lastHint / stats`（Host.kt:26、57）
- `data class SearchHitNavStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（Next 沿扁平化序列前进，组内到底进下一组首个；Prev 反向）：Host.kt:69-70 拍平 `flatMapIndexed`；Host.kt:85-98 `onNext`；Host.kt:101-114 `onPrev`。
- 判据 2（首条 Prev 回绕末条、末条 Next 回绕首条，wrapped=true；Arrived 后复位）：Host.kt:93-96 末条 Next 回绕；Host.kt:109-112 首条 Prev 回绕；Host.kt:133-136 `onArrived` 复位 wrapped。
- 判据 3（JumpTo 越界 → 不动作，mark=INVALID，cursor 不变）：Host.kt:117-124 `onJumpTo` 越界分支。
- 判据 4（pendingJump 在 JumpTo / Next / Prev 后 true，Arrived 后 false；pendingJump 为 true 时再发跳转只更新目标，不叠加）：Host.kt:126 JumpTo 置位；Host.kt:152 `applyStep` 步进置位；Host.kt:134 Arrived 复位；Host.kt:125 注释「不叠加」。
- 判据 5（零命中 cursor=null，Next / Prev 只记 REJECTED，不崩）：Host.kt:86-87、102-103 空序列拦截；Host.kt:161-164 `rejectEmpty`。
- 判据 6（三态 Ready / Degraded（命中列表为空但曾有过）/ Empty（从未有命中））：Host.kt:72-79 `onSetHits`；`hasHitsEver` 标志 Host.kt:53。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'searchinput|searchresult|searchhitnav'
```
输出：
```
core/src/main/java/io/legado/app/core/host/searchhitnav
core/src/main/java/io/legado/app/core/host/searchinput
core/src/main/java/io/legado/app/core/host/searchresult
core/src/test/java/io/legado/app/core/host/searchhitnav
core/src/test/java/io/legado/app/core/host/searchinput
core/src/test/java/io/legado/app/core/host/searchresult
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class SearchInputHost\|class SearchResultHost\|class SearchHitNavHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavHost.kt:23:class SearchHitNavHost {
core/src/main/java/io/legado/app/core/host/searchinput/SearchInputHost.kt:20:class SearchInputHost {
core/src/main/java/io/legado/app/core/host/searchresult/SearchResultHost.kt:23:class SearchResultHost {
core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt:19:class SearchHitNavHostTest {
core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt:16:class SearchInputHostTest {
core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt:16:class SearchResultHostTest {
```
全部为本单自定义定义，无既有同名 Host 类。

### 3.3 符号层

命令（23 个新公开符号并集，core/src + app/src，排除本单三包目录）：
```
grep -rnE "(data class|sealed interface|enum class|class|interface|object) (QueryState|InputEvent|InputMark|InputStage|SearchInputHost|SearchInputStats|Hit|BookGroup|ResultState|ResultEvent|ResultMark|ResultStage|SearchResultHost|SearchResultStats|Cursor|NavState|NavHit|NavGroup|NavEvent|NavMark|NavStage|SearchHitNavHost|SearchHitNavStats)\b" core/src app/src | grep -vE "host/(searchinput|searchresult|searchhitnav)/"
```
输出（命中均为其他包内的同名短名，FQN 不同，本单未 import、未触碰）：
```
core/src/main/java/io/legado/app/core/a2/highlight2/Scan.kt:11:data class Hit(
core/src/main/java/io/legado/app/core/a2/layers2/Hit.kt:30:object Hit {
core/src/main/java/io/legado/app/core/a2/tapzone2/Hit.kt:14:    data class Hit(val zone: TapZone, val overlap: Boolean) : HitOutcome
core/src/main/java/io/legado/app/core/a2/tapzone2/Hit.kt:29:object Hit {
core/src/main/java/io/legado/app/core/anomaly/AnomalyLexicon.kt:136:        data class Hit(
core/src/main/java/io/legado/app/core/chronicle/DeitySeedIndex.kt:93:        data class Hit(val entry: DeityEntry) : DeityLookupResult
core/src/main/java/io/legado/app/core/compute/LayoutCacheContract.kt:337:    data class Hit(
core/src/main/java/io/legado/app/core/provider/entity/EntityIndex.kt:28:    data class Hit(
core/src/main/java/io/legado/app/core/search/AhoCorasick.kt:7:data class Hit(val patternId: Int, val start: Int, val end: Int)
core/src/main/java/io/legado/app/core/search/AhoCorasick2.kt:29:    data class Hit(val patternId: Int, val start: Int, val end: Int)
core/src/main/java/io/legado/app/core/sky/StarCatalogIndex.kt:155:        data class Hit(val result: QueryResult) : QueryVerdict
core/src/main/java/io/legado/app/core/text/layout/hitarea/Arbitrate.kt:4:data class Hit(
core/src/main/java/io/legado/app/core/text/layout/searchhit/Hit.kt:14:data class Hit(
core/src/main/java/io/legado/app/core/text/layout/tapzone/Hit.kt:11:object Hit {
core/src/main/java/io/legado/app/core/text/match/AhoCorasick.kt:26:    data class Hit(val start: Int, val end: Int, val termId: Int)
app/src/main/java/io/legado/app/data/entities/BookGroup.kt:15:data class BookGroup(
app/src/main/java/io/legado/app/help/AllusionDict.kt:26:    class Hit(val start: Int, val end: Int, val entry: Entry)
app/src/main/java/io/legado/app/help/NameResolver.kt:15:    data class Hit(
app/src/main/java/io/legado/app/help/artifact/ArtifactTaxonomy.kt:438:    data class Hit(
app/src/main/java/io/legado/app/help/bubble/AppearIndexProvider.kt:203:    data class Hit(
app/src/main/java/io/legado/app/help/bubble/CoPresenceProvider.kt:197:    data class Hit(val person: PersonProfile, val others: List<CoPresenceProvider>) : CoPresenceResult()
```
除 `Hit`、`BookGroup` 两个通用短名外，其余 21 个符号（QueryState / InputEvent / ResultState / Cursor / NavGroup 等）全仓零撞名。既有 `Hit` / `BookGroup` 均在其他包，Kotlin 按全限定名解析，与本三包 FQN 不同；本三包互不 import，也未 import 这些既有件。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'searchinput|searchresult|searchhitnav'
```
输出：
```
app/src/main/java/io/legado/app/ui/book/searchContent/SearchResult.kt
app/src/main/java/io/legado/app/ui/card/SearchResultCard.kt
app/src/main/java/io/legado/app/ui/main/search/SearchInputBar.kt
app/src/main/java/io/legado/app/ui/main/search/SearchResultList.kt
app/src/test/java/io/legado/app/ui/book/search/SearchResultLayoutTest.kt
```
5 行均为既有 ui 层历史文件，不在本单白名单、未读未改。限定本单路径的对照命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/search(input|result|hitnav)'
```
输出 0 行（exit=1）：本单三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'searchinput|searchresult|searchhitnav'
```
输出：与 3.4 相同的 5 件既有 ui 层文件；对照命令 `git ls-tree -r --name-only origin/green | grep -E 'core/host/search(input|result|hitnav)'` 输出 0 行（exit=1），本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行，避免 lint 条目捕获正则漏判；未为过闸拆类或复制类。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3457 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件有效行均落 IN-BAND：Model 26/40/37，Host 132/156/125，Stats 21/21/21，Test 139/148/150。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`QueryState` / `ResultState` / `NavState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：搜索框接包 A，结果列表分组分页接包 B，命中上/下一条跳转接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：新增 `Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类；命名前缀（Input*/Result*/Nav*）需在接线单里与既有 `core/search`、`core/a2`、`app/data/entities` 的同名短名显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 分页重算后旧页码越界：DataReady 新数据条数比当前页少时，Host 按 `maxPage` 把 page 钳回 0（Host.kt:107-108），不落到空页；hasMore 按新 total 重算。
2. expanded 幽灵 id：新数据不再含某 bookId 时，expanded 仍保留该 id（判据 3 要求重算不清空）；渲染层按组查找，找不到即不展开，不崩；幽灵 id 的回收留接线层决定，本单不擅自清。
3. 组合态中途提交：Type(composing=true) 后 Submit 被拦（REJECTED/COMPOSING），lastSubmitted 不动；必须 Commit 落定 composing=false 后再 Submit 才成立。
4. 重复投递同键：`seen` 集合保首条，后续同 bookId+chapterIndex+offset 命中计 deduped，不留副本；非法负坐标命中先行剔除，不参与去重与分组。
5. 越界 JumpTo 不污染跳转态：invalid 分支整体不改 state，cursor 与 pendingJump 保持进入前值；零命中序列上 Next/Prev 只记 REJECTED，cursor 恒 null，不崩。
6. 历史词脏数据：null / 纯空白条目跳过计 skipped，不进历史；超长条目钳到 200；候选超 20 截断并记 CLAMPED；损坏发生过即落 Degraded。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中 `invalidCount / clampedCount` 在包 A、包 C 语义下部分恒为 0，是对齐三包统计契约的保留字段位，不是漏实现；后续接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：46 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据与 `@Test` 数。
- 壳层接线：三包公开状态机暂无生产调用方，搜索框 / 结果列表 / 命中跳转尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`SearchInputHost` / `SearchResultHost` / `SearchHitNavHost` 及各自 State/Stats 公开符号暂无外部引用；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。
- 同名类型口径：既有 `core/search`、`core/a2/*`、`core/text/layout/*`、`app/data/entities/BookGroup.kt` 内的 `Hit` / `BookGroup` 与本单简单类型同名，后续两路口径若需合并，应按全限定名核对；本单未改既有件。
- 观察项（非本单缺陷）：包 B 当前只维护分页游标与 hasMore，当前页条目切片由消费层按 page/pageSize 切；若接线层要求 Host 直接吐当前页条目，需后续单扩。包 A 在 Submit 成功后把提交词前置入历史（实现取舍，派单 §2.3 未明写）；若验收口径要求「历史仅来自 RestoreHistory」，改 `SearchInputHost.kt:102` 去掉自动入历史即可。
- 观察项：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{searchinput,searchresult,searchhitnav}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W383 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
