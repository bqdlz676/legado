# 写码报告 W-408 · 批单一单三包（书籍详情页签 / 评论面板 / 作者主页）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{bookdetailpane,reviewpanel,authorpage}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1582：
  - 包 A `core/src/main/java/io/legado/app/core/host/bookdetailpane/`：`BookDetailPaneModel.kt`、`BookDetailPaneHost.kt`、`BookDetailPaneStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/bookdetailpane/BookDetailPaneHostTest.kt`（15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/reviewpanel/`：`ReviewPanelModel.kt`、`ReviewPanelHost.kt`、`ReviewPanelStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/reviewpanel/ReviewPanelHostTest.kt`（15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/authorpage/`：`AuthorPageModel.kt`、`AuthorPageHost.kt`、`AuthorPageStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/authorpage/AuthorPageHostTest.kt`（15 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（本单三包均不携带时间量，Host 不取系统时钟，时间由事件显式携带的口径在本单无落点）。
- 单文件物理行 ≤245（硬顶 600）；每包 `@Test` 15 条，合计 45 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书籍详情页签状态机（bookdetailpane）

公开签名：
- `data class DetailField(key: String, value: String?)`（Model.kt:23）
- `data class DetailState(title: String, fields: List<DetailField>, coverPath: String?, collapsed: Boolean)`（Model.kt:36）
- `sealed interface DetailEvent`：`DataReady(title, fields, coverPath)` / `DataMissing(reason)` / `ToggleCollapse` / `CopyField(key)` / `Reset`（Model.kt:44）
- `enum class DetailMark { PLAIN, REJECTED, FALLBACK, OVERWRITE }`（Model.kt:66）
- `enum class DetailStage { Ready, Degraded, Empty, Failed }`（Model.kt:81）
- `class BookDetailPaneHost`：`dispatch(event): DetailState`；可读 `state / stage / reason / lastMark / lastHint / lastCopiedKey / stats`；辅助入口 `visibleFields()`、`displayValue(field)`（Host.kt:64、68）
- `data class BookDetailPaneStats(eventTotal, rejectedCount, clampedCount, fallbackCount, overwriteCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、24、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（value 为 null 或空白显示「未知」占位并计 fallback）：Host.kt:74 `fallback = normalized.count { it.value.isNullOrBlank() }`；Host.kt:68 `displayValue` 落 `UNKNOWN_PLACEHOLDER`（Model.kt:12）；占位串「未知」硬编码在 Model.kt:12。
- 判据②（fields 按 key 去重，重复 key 后写覆盖计 overwrite）：Host.kt:136 `dedupe`（`LinkedHashMap` 保序、后写覆盖）；Host.kt:73 `overwrite = fields.size - normalized.size`。
- 判据③（ToggleCollapse 只切 collapsed，字段内容不丢）：Host.kt:104 `onToggleCollapse`，仅 `state.copy(collapsed = !state.collapsed)`，未触碰 fields。
- 判据④（CopyField 对不存在或值为占位的字段被拒计 rejected）：Host.kt:113-116 `firstOrNull` + `isNullOrBlank()` 双拒，走 `reject()`（Host.kt:144）。
- 判据⑤（折叠 maxVisible=6、展开全部，供界面读不改 fields）：Host.kt:64 `visibleFields()`；`MAX_VISIBLE_COLLAPSED = 6`（Model.kt:15）；fields 本体在 `state.fields` 不动。
- 判据⑥（Ready / Degraded(有 fallback/overwrite) / Empty(无字段) / Failed）：Host.kt:83-87 落态；Model.kt:81 `DetailStage`。

### 2.2 包 B · 评论面板状态机（reviewpanel）

公开签名：
- `enum class Sentiment { POSITIVE, NEUTRAL, NEGATIVE }`（Model.kt:15）
- `data class Review(id: String, user: String, stars: Int, content: String, sentiment: Sentiment)`（Model.kt:30）
- `data class ReviewState(reviews: List<Review>, filter: Sentiment?, sortByStars: Boolean)`（Model.kt:45）
- `sealed interface ReviewEvent`：`DataReady(list)` / `DataMissing(reason)` / `SetFilter(s)` / `SetSortByStars(on)` / `Reset`（Model.kt:52）
- `enum class ReviewMark { PLAIN, REJECTED, CLAMPED, DERIVED, FALLBACK, ORDERED }`（Model.kt:70）
- `enum class ReviewStage { Ready, Degraded, Empty, Failed }`（Model.kt:91）
- `class ReviewPanelHost`：`dispatch(event): ReviewState`；可读 `state / stage / reason / lastMark / lastHint / stats`；辅助入口 `visibleReviews()`（Host.kt:62）
- `data class ReviewPanelStats(eventTotal, rejectedCount, clampedCount, fallbackCount, derivedCount, orderedCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:16、26、37）

判据编号 ↔ 落点 `文件:行`：
- 判据①（stars 钳到 [1,5]，越界计 clamped）：Host.kt:79 `coerceIn(1, 5)`；Host.kt:80 越界 `clamped += 1`。
- 判据②（sentiment 由 stars 推导：≥4 POSITIVE、3 NEUTRAL、≤2 NEGATIVE；外部不一致以推导值为准计 derived）：Host.kt:81-82；推导函数 Host.kt:157-160 `derive`（先钳后推）。
- 判据③（filter 为 null 表示不过滤）：Host.kt:63 `state.filter?.let { … } ?: state.reviews`。
- 判据④（sortByStars 按 stars 降序，同星按 content 长度升序，确定性计 ordered）：Host.kt:65-66 `compareByDescending<Review> { it.stars }.thenBy { it.content.length }`；orderedCount 在 Host.kt:101（装载时已排序）与 Host.kt:139（开启排序）累加。
- 判据⑤（content 为空用「该读者未写内容」占位计 fallback）：Host.kt:83-84；占位串 Model.kt:12。
- 判据⑥（Ready / Degraded(有 clamped/derived/fallback) / Empty / Failed）：Host.kt:107-109 落态；Model.kt:91 `ReviewStage`。

### 2.3 包 C · 作者主页状态机（authorpage）

公开签名：
- `data class AuthorInfo(name: String, bio: String?, bookCount: Int, followState: String)`（Model.kt:28）
- `data class AuthorState(info: AuthorInfo?, books: List<String>, loading: Boolean)`（Model.kt:42）
- `sealed interface AuthorEvent`：`DataReady(info, books)` / `DataMissing(reason)` / `ToggleFollow` / `Retry` / `Reset`（Model.kt:49）
- `enum class AuthorMark { PLAIN, REJECTED, INVALID, RECONCILED, FALLBACK, TOGGLED }`（Model.kt:67）
- `enum class AuthorStage { Ready, Degraded, Empty, Failed }`（Model.kt:88）
- `class AuthorPageHost`：`dispatch(event): AuthorState`；可读 `state / stage / reason / lastMark / lastHint / stats`
- `data class AuthorPageStats(eventTotal, rejectedCount, clampedCount, invalidCount, reconciledCount, toggledCount, fallbackCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:17、28、40）

判据编号 ↔ 落点 `文件:行`：
- 判据①（followState 只允许 NONE / FOLLOWING，其他回落 NONE 计 invalid）：Host.kt:66 `invalid` 判定；Host.kt:67 非法回落 `FOLLOW_NONE`；合法常量 Model.kt:15、18。
- 判据②（ToggleFollow 在 NONE 与 FOLLOWING 间切换并计 toggled）：Host.kt:109-118；Host.kt:117 `toggledCount += 1`；Host.kt:118 标记 `TOGGLED`。
- 判据③（bookCount 与实际 books 数量不一致时以 books.size 为准计 reconciled）：Host.kt:68 `reconciled` 判定；Host.kt:74 归一为 `books.size`；Host.kt:79 累加 reconciledCount。
- 判据④（bio 为 null 用「暂无简介」占位计 fallback）：Host.kt:69-70；Host.kt:73 写入归一 bio；Host.kt:80 累加 fallbackCount；占位串 Model.kt:12。
- 判据⑤（Retry 只在 DataMissing 之后有效，否则 rejected）：Host.kt:124-132；资格位 `retryEligible` 在 Host.kt:99 置位、Host.kt:127 消费一次即清；无效走 `reject()`（Host.kt:147）。
- 判据⑥（Ready / Degraded(有 invalid/reconciled) / Empty(无作者) / Failed）：Host.kt:86-88 落态；Model.kt:88 `AuthorStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'bookdetailpane|reviewpanel|authorpage'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/authorpage
core/src/main/java/io/legado/app/core/host/bookdetailpane
core/src/main/java/io/legado/app/core/host/reviewpanel
core/src/test/java/io/legado/app/core/host/authorpage
core/src/test/java/io/legado/app/core/host/bookdetailpane
core/src/test/java/io/legado/app/core/host/reviewpanel
```
仓内无其他同名目录；`core/host/` 下既有子目录（personpanel、notepanel、card 等）未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|interface|object)\s+(DetailField|DetailState|DetailEvent|DetailMark|DetailStage|BookDetailPaneHost|BookDetailPaneStats|Review|Sentiment|ReviewState|ReviewEvent|ReviewMark|ReviewStage|ReviewPanelHost|ReviewPanelStats|AuthorInfo|AuthorState|AuthorEvent|AuthorMark|AuthorStage|AuthorPageHost|AuthorPageStats)\b' core/src app/src | grep -vE '/host/(bookdetailpane|reviewpanel|authorpage)/'
```
输出：`NO EXTERNAL DECL`。三包目录之外无任何同名单词的 Kotlin 类型声明。

### 3.3 符号层

命令：
```
grep -rnE '\b(DetailField|DetailState|DetailEvent|DetailMark|DetailStage|BookDetailPaneHost|BookDetailPaneStats|ReviewPanelHost|ReviewPanelStats|Sentiment|ReviewState|ReviewEvent|ReviewMark|ReviewStage|AuthorInfo|AuthorState|AuthorEvent|AuthorMark|AuthorStage|AuthorPageHost|AuthorPageStats)\b' core/src app/src | grep -vE '/host/(bookdetailpane|reviewpanel|authorpage)/'
```
输出：`NO EXTERNAL SYMBOL REF`。

补扫 `Review` 单词外部命中（排除本单三包目录）：全部归为四类，均非 Kotlin 类型撞名——
- `app/src/main/assets/*` 词书与书籍英文正文（`en_dict.tsv`、`en_dict.bin`、小说 txt）中的英文普通词 Review；
- `app/src/main/res/values*/strings.xml` 的 `review` 资源字符串（既有规则解析器条目）；
- `app/src/main/java/io/legado/app/model/ReadBook.kt:502` 注释散文「Review counts」；
- 既有 `analyzeRule/ReviewRuleParser*` 测试中的 `bookSourceName = "Review source"` 字符串与规则族命名。
本包 `data class Review` 与上述各处无类型交集；其余新符号（Host / Stats / Event / Mark / Stage / Info / State 等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(bookdetailpane|reviewpanel|authorpage)'
```
输出：0 行（无匹配）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(bookdetailpane|reviewpanel|authorpage)'
```
输出：0 行（无匹配）。本单三包 host 路径在远支中不存在。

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
补充：以本单三包 main 目录为根、`--globs BookDetailPane ReviewPanel AuthorPage` 复扫：
```
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/bookdetailpane core/src/main/java/io/legado/app/core/host/reviewpanel core/src/main/java/io/legado/app/core/host/authorpage --globs BookDetailPane ReviewPanel AuthorPage --list
```
末行原文：
```
扫描声明 19 个；无外部引用 18 个：
```
18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；其余 1 个为包内跨文件互引（State 快照被 Host 构造），不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model / Stats 有效行 19–40、Host 有效行 109–126、Test 有效行 213–223。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`DetailState` / `ReviewState` / `AuthorState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书籍详情页签接包 A（元信息字段、封面、折叠展开、字段复制），作品评论区接包 B（评论流、情感筛选、星级排序），作者主页接包 C（作者简介、作品表、关注 / 取关、重试）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；本包简单名（`Review` / `AuthorInfo` 等）与既有 `ReviewRule` 规则族、assets 词书无类型交集，接线单仍应按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A `DataReady(emptyList())` 落 Empty，折叠 / 复制在空源上被拒不抛异常；包 B 空列表落 Empty，筛选排序在空源上得零命中；包 C 无作者时 ToggleFollow 被拒，Retry 无资格被拒。全程不留空白态、不留崩溃路径。
2. 越界与非法输入：包 B 星级双向钳 [1,5]，负数与超 5 均归位；包 C 非法 followState 回落 NONE，非法字符串（如 `STRANGER`）不会穿透到快照；包 A 空白值（纯空格、制表符）按占位处理，不靠 `null` 单点判断。
3. 时序与幂等：包 C `Retry` 资格一次性——DataMissing 后置位，消费一次即清，重复 Retry 第二次起被拒；包 A 重复 CopyField 同一已接受字段可重复落账（`lastCopiedKey` 覆盖为同值），复制占位字段始终拒绝；包 B 重复 SetSortByStars(true) 每次累加 orderedCount，属事件口径而非结果口径，接线读统计时按「事件次数」理解。
4. 快照回退：三包 `Reset` 均回到初始空快照；累计统计不清零，避免复位后观测打点丢失。包 C `Reset` 同时清掉重试资格位，复位后不会因残留资格位放行一次无效 Retry。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；包 C 的 `loading` 由 DataReady / DataMissing / Retry 事件显式驱动，Host 内部不读取系统时间，回放测试可构造任意事件序列。
6. 排序确定性：包 B 排序为「星级降序 + 正文长度升序」两级比较，同星同长保持源数据稳定顺序；占位正文统一替换为同一占位串，避免空串长度干扰比较结果。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（BookDetailPane* / ReviewPanel* / AuthorPage*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 overwrite，包 B 记 derived / ordered，包 C 记 invalid / reconciled / toggled；`clampedCount` 在包 A / C 恒为 0、`rejectedCount` 在包 B 恒为 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`visibleFields()` / `visibleReviews()` 是事件封闭集合之外的只读辅助入口，不属于对应 Event 集合。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`BookDetailPaneHost` / `ReviewPanelHost` / `AuthorPageHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书籍详情页签域、作品评论面板域、作者主页域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `analyzeRule/ReviewRuleParser*` 规则族与 assets 词书命中英文普通词 Review，与本包 `data class Review`（评论实体）语义不同；后续若两路口径需要合并，应派给对应域核对全限定名与条目语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{bookdetailpane,reviewpanel,authorpage}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W408 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
