# 写码报告 W-415 · 批单一单三包（封面马赛克 / 阅读 HUD / 目录搜索）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{bookcovermosaic,readinghud,tocsearch}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1376：
  - 包 A `core/src/main/java/io/legado/app/core/host/bookcovermosaic/`：`BookCoverMosaicModel.kt`（75）、`BookCoverMosaicHost.kt`（182）、`BookCoverMosaicStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/bookcovermosaic/BookCoverMosaicHostTest.kt`（163，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readinghud/`：`ReadingHudModel.kt`（84）、`ReadingHudHost.kt`（202）、`ReadingHudStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/readinghud/ReadingHudHostTest.kt`（150，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/tocsearch/`：`TocSearchModel.kt`（77）、`TocSearchHost.kt`（161）、`TocSearchStats.kt`（31）；测试 `core/src/test/java/io/legado/app/core/host/tocsearch/TocSearchHostTest.kt`（185，16 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包时间量均由外部事件注入，Host 不取系统时钟；本单未使用 `kotlin.math`）。
- 单文件物理行 ≤202（硬顶 600）；每包 `@Test` ≥11，合计 46 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 封面马赛克状态机（bookcovermosaic）

公开签名：
- `data class CoverCell(id: String, coverPath: String?, weight: Float)`（Model.kt:18）
- `data class MosaicState(cells: List<CoverCell>, columns: Int, gapDp: Float)`（Model.kt:31）
- `sealed interface MosaicEvent`：`DataReady(cells)` / `DataMissing(reason)` / `SetColumns(n)` / `SetGap(g)` / `Reset`（Model.kt:40）
- `enum class MosaicMark { PLAIN, INVALID, CLAMPED, PLACEHOLDER, FAILED }`（Model.kt:62）
- `enum class MosaicStage { Ready, Degraded, Empty, Failed }`（Model.kt:73）
- `class BookCoverMosaicHost`：`dispatch(event): MosaicState`；可读 `state / stage / lastMark / lastHint / stats`（Host.kt:31、35、39、42、45）
- `data class BookCoverMosaicStats(eventTotal, rejectedCount, invalidCount, clampedCount, placeholderCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、20、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（columns 只允许 2..6，其他回落 3 计 invalid）：Host.kt:107 `val valid = n in MIN_COLUMNS..MAX_COLUMNS`；Host.kt:108 回落 `DEFAULT_COLUMNS`；Host.kt:112-114 记 invalid + degraded；常量 Host.kt:165/168/171。
- 判据②（gapDp 钳到 [0,16]，越界计 clamped）：Host.kt:125 `outOfRange`；Host.kt:126-129 夹回上下限；Host.kt:132-135 记 clamped + degraded。
- 判据③（weight ≤0 按 1.0 计并计 invalid）：Host.kt:61-64 `fixedWeight` 归一为 1.0f；Host.kt:77-79 累计 invalid。
- 判据④（缺封面格子占位不塌陷，计 placeholder）：Host.kt:67 `missing = coverPath == null || isBlank()`；Host.kt:68-70 累计 placeholder；格子本身保留在 `normalized` 序列中。
- 判据⑤（稳定排序：weight 降序、同 weight 按 id 字典序）：Host.kt:74 `compareByDescending<CoverCell> { it.weight }.thenBy { it.id }`。
- 判据⑥（Ready / Degraded(有 invalid/clamped/placeholder) / Empty / Failed）：Host.kt:154-160 `recomputeStage()`；Failed 由 Host.kt:97-101 `onDataMissing` 直接落定，后续 DataReady / Reset 可恢复普通三态。

### 2.2 包 B · 阅读 HUD 状态机（readinghud）

公开签名：
- `data class HudInfo(page: Int, totalPages: Int, percent: Float, clockText: String, battery: Int)`（Model.kt:18）
- `data class HudState(info: HudInfo, visible: Boolean, style: String)`（Model.kt:31）
- `sealed interface HudEvent`：`Update(page, totalPages)` / `Clock(text)` / `Battery(pct)` / `Toggle` / `SetStyle(s)` / `Reset`（Model.kt:40）
- `enum class HudMark { PLAIN, CLAMPED, AUTO_LOW, INVALID, IGNORED, EMPTY }`（Model.kt:62）
- `enum class HudStage { Ready, Degraded, Empty, Failed }`（Model.kt:75）
- `class ReadingHudHost`：`dispatch(event): HudState`；可读 `state / stage / lastMark / lastHint / stats`（Host.kt:24、31、35、39、42）
- `data class ReadingHudStats(eventTotal, rejectedCount, invalidCount, clampedCount, autoLowCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、20、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（page 钳到 [1, totalPages]；totalPages ≤0 进 Empty）：Host.kt:64-72 totalPages ≤0 分支落 Empty 并记 rejected；Host.kt:74 `clampedPage = page.coerceIn(1, totalPages)`；Host.kt:75 越界标记。
- 判据②（percent = page/totalPages 保留 2 位，`(x*100).toInt()/100.0f` 口径）：Host.kt:76 `((clampedPage.toFloat() / totalPages.toFloat()) * 100f).toInt() / 100.0f`。
- 判据③（battery 钳 [0,100]，≤15 自动切 LOW_BATTERY 计 autoLow）：Host.kt:100 `effective = pct.coerceIn(0, 100)`；Host.kt:109-114 低电自动切样式 + 记 autoLow + degraded。
- 判据④（style 只接受 MINIMAL/FULL/LOW_BATTERY，其余回落 MINIMAL 计 invalid）：Host.kt:144 `s in ALLOWED_STYLES`；Host.kt:148-151 非法回落 MINIMAL + 记 invalid + degraded；白名单 Host.kt:191。
- 判据⑤（LOW_BATTERY 态 Toggle 被忽略，HUD 常显，计 ignored）：Host.kt:131-136 样式为 LOW_BATTERY 时不改 visible，记 ignored + rejected。
- 判据⑥（Ready / Degraded(有 clamped/autoLow/invalid) / Empty / Failed）：Host.kt:172-177 `recomputeStage()`；本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 目录搜索状态机（tocsearch）

公开签名：
- `data class TocRow(index: Int, title: String)`（Model.kt:21）
- `data class TocSearchState(rows: List<TocRow>, keyword: String, matched: List<Int>, cursor: Int)`（Model.kt:34）
- `sealed interface TocSearchEvent`：`DataReady(rows)` / `Search(kw)` / `Next` / `Prev` / `Clear` / `Reset`（Model.kt:46）
- `enum class TocSearchMark { PLAIN, WRAPPED, REJECTED }`（Model.kt:64）
- `enum class TocSearchStage { Ready, Degraded, Empty, Failed }`（Model.kt:75）
- `class TocSearchHost`：`dispatch(event): TocSearchState`；可读 `state / stage / lastMark / lastHint / stats`（Host.kt:24、31、35、39、42）
- `data class TocSearchStats(eventTotal, rejectedCount, wrappedCount, hitCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、20、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（keyword trim + 大小写不敏感包含匹配；空 keyword 清空 matched）：Host.kt:67 `keyword = kw.trim()`；Host.kt:143 `needle = state.keyword.lowercase()`；Host.kt:146 `contains(needle)`；Host.kt:144-146 空 needle 直接空列表。
- 判据②（matched 为命中 index 升序列表）：Host.kt:149 `.map { it.index }.sorted()`。
- 判据③（Next 到末尾回绕 0、Prev 到 0 回绕末尾，计 wrapped）：Host.kt:86-92 Next 末尾回绕；Host.kt:109-115 Prev 零位回绕；两处均记 wrapped + degraded。
- 判据④（空 matched 时 Next/Prev 被拒计 rejected）：Host.kt:79-83 Next 空命中分支；Host.kt:102-106 Prev 空命中分支。
- 判据⑤（命中后 cursor 初始为 0）：Host.kt:150 `cursor = if (hits.isEmpty()) -1 else 0`。
- 判据⑥（Ready / Degraded(有 wrapped) / Empty(无目录) / Failed）：Host.kt:154-159 `recomputeStage()`；本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'bookcovermosaic|readinghud|tocsearch'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookcovermosaic
core/src/main/java/io/legado/app/core/host/readinghud
core/src/main/java/io/legado/app/core/host/tocsearch
core/src/test/java/io/legado/app/core/host/bookcovermosaic
core/src/test/java/io/legado/app/core/host/readinghud
core/src/test/java/io/legado/app/core/host/tocsearch
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(CoverCell|MosaicState|MosaicEvent|MosaicMark|MosaicStage|BookCoverMosaicHost|BookCoverMosaicStats|HudInfo|HudState|HudEvent|HudMark|HudStage|ReadingHudHost|ReadingHudStats|TocRow|TocSearchState|TocSearchEvent|TocSearchMark|TocSearchStage|TocSearchHost|TocSearchStats)\b" core/src app/src | grep -vE '/host/(bookcovermosaic|readinghud|tocsearch)/'
```
输出仅一处简单名撞车：
- `core/src/main/java/io/legado/app/core/index/TocFlattener.kt:63`：`data class TocRow(id, title, level, indent, ordinal, canExpand, expanded, sourceOffset, foldedDescendantCount, isLastSibling, isLastChapter)`（包 `core.index`，十一项树形展平行）；本包为 `data class TocRow(index, title)`（包 `core.host.tocsearch`，两项搜索行）。全限定名、字段集合、职责均不同；两包互不 import。

### 3.3 符号层

命令：
```
grep -rnE "\b(CoverCell|MosaicState|MosaicEvent|MosaicMark|MosaicStage|BookCoverMosaicHost|BookCoverMosaicStats|HudInfo|HudState|HudEvent|HudMark|HudStage|ReadingHudHost|ReadingHudStats|TocRow|TocSearchState|TocSearchEvent|TocSearchMark|TocSearchStage|TocSearchHost|TocSearchStats)\b" core/src app/src | grep -vE '/host/(bookcovermosaic|readinghud|tocsearch)/'
```
输出结论：
- `TocRow` 外部命中全部归 `core.index.TocFlattener`（63、87、160、183 行），为既有展平层内部自引，无跨包引用本包类型。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / State 等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(bookcovermosaic|readinghud|tocsearch)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(bookcovermosaic|readinghud|tocsearch)'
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
补充：以本单三包 main 目录为根、`--globs BookCoverMosaic ReadingHud TocSearch` 复扫：
```
python3 data_scripts/check-orphan-entries.py --roots <三包 main 目录> --globs BookCoverMosaic ReadingHud TocSearch --list
```
末行原文：
```
扫描声明 18 个；无外部引用 18 个：
```
18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；包内跨文件互引（State 快照被 Host 构造、Stats 被 Host 持有）不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 30–35、Stats 有效行 19–21、Host 有效行 126–153、Test 有效行 129–162。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`MosaicState` / `HudState` / `TocSearchState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书架封面流接包 A，阅读页角标接包 B，目录面板搜索框接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类。简单名 `TocRow` 与 `core.index` 既有展平行重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A `DataReady(emptyList())` 落 Empty；包 B `Update(page, totalPages ≤0)` 落 Empty 不抛异常；包 C `DataReady(emptyList())` 落 Empty。三包初始快照均为 Empty，无事件时不出现空白态崩溃。
2. 越界与非法输入：包 A 列数越界回落 3 而非夹到边界值，间距越界双向夹回 [0,16]，非正权重归一 1.0；包 B 页码双向钳制、电量双向钳制、非法样式回落 MINIMAL；包 C 空命中时 Next/Prev 直接拒动，游标保持 -1 不漂移。
3. 时序与幂等：包 A 重复 DataReady 重算排序，权重同值按 id 字典序确定，重复结果一致；包 B 低电切样式后再次 SetStyle 非法值仍回落 MINIMAL，Toggle 在低电态反复触发只累计 rejected、不改 visible；包 C DataReady 下发后保留当前关键词重新过滤，不会因换目录清空搜索意图；Clear 只清命中与关键词，目录条目保留。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。包 C `Clear` 与 `Reset` 语义区分：前者保留目录，后者全量归初。
5. 时钟边界：三包状态迁移不依赖任何墙钟；包 B 的时钟文案由 `Clock(text)` 事件外部注入，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 匹配口径边界：包 C 匹配为 trim + 小写包含，与包 A 既有搜索历史的归一折叠口径不同；接线侧不得把两套匹配规则混用。标题含全角 / 半角空格不做折叠，只去首尾空白。
7. 低电量一致性：包 B 电量恢复到 15 以上不会自动回退样式，样式归属交给后续手动 `SetStyle`；该取舍在 KDoc 已注明，接线侧若需要「恢复后自动升回」须另派单。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Mosaic* / Hud* / TocSearch*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 invalid/clamped/placeholder，包 B 记 clamped/autoLow/invalid，包 C 记 wrapped/rejected；`rejectedCount` 在包 A 恒为 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。
- 预留分支说明：包 B / 包 C 的 `Failed` 态在当前事件集合内不可达，是与既有宿主状态机对齐的契约对称位；接线单若引入离线 / 数据缺失事件，再在对应 Host 接入 Failed 迁移。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：46 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`BookCoverMosaicHost` / `ReadingHudHost` / `TocSearchHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为封面马赛克域、阅读 HUD 域、目录搜索域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.index.TocFlattener.TocRow`（十一项树形展平行）与本包 `core.host.tocsearch.TocRow`（两项搜索行）同名简单类型，后续若两路口径需要合并，应派给对应域核对全限定名与字段语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认 glob 只收 `Sky*.kt / Field*.kt`、默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录与新前缀 glob。

## 8. 回执

域: core/host/{bookcovermosaic,readinghud,tocsearch}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W415 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
