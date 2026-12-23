# 写码报告 W-387 · 批单一单三包（设置行卡 / 分享卡流程 / 发现页卡流）

## 1. 范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{settingsrows,sharecardflow,discoverfeed}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；Model 与 Mark 各自声明（siblingFree）。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/settingsrows/`：`SettingsRowsModel.kt`、`SettingsRowsHost.kt`、`SettingsRowsStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/settingsrows/SettingsRowsHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/sharecardflow/`：`ShareCardFlowModel.kt`、`ShareCardFlowHost.kt`、`ShareCardFlowStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/sharecardflow/ShareCardFlowHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/discoverfeed/`：`DiscoverFeedModel.kt`、`DiscoverFeedHost.kt`、`DiscoverFeedStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/discoverfeed/DiscoverFeedHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`。
- 本单只写状态机：不写 Compose 渲染、不写持久化实现；未读 `docs/机制-*.md`、总纲、派单队列、任何 `验收-*.md`、其他 `docs/派单-W38*.md`；未碰避让清单目录（layertoggle / dynastyslider / volumetristate / shelf* / search* / toc* / bookmark* / read* / sfxqueue / overlaystack / hapticplan）、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt` 与既有 `docs/*`。
- 规模：12 文件合计 1834 物理行；`@Test` 合计 40 条（A 15 / B 13 / C 12），无 `@Ignore`。

## 2. 三包契约

### 2.1 包 A · 设置行卡

公开签名：
- `enum class RowKind { SWITCH, TRI_STATE, SLIDER, CHOICE, ACTION, HEADER }`（Model.kt:12）
- `data class SettingRow(id, groupId, title, subtitle, kind, enabled)`（Model.kt:32）
- `data class RowsState(groups, rows, collapsed, query)`（Model.kt:48）
- `sealed interface RowsEvent`：`DataReady(groups, rows)` / `DataMissing(reason)` / `Search(q)` / `ClearSearch` / `Collapse(groupId)` / `Expand(groupId)` / `Click(rowId)` / `Reset`（Model.kt:56-93）
- `sealed interface RowsHostState`：`Ready` / `Degraded` / `Empty` / `Failed`（Host.kt:16-38）
- `enum class RowsMark { PLAIN, CONSUMED, REJECTED, INVALID }`（Host.kt:42）
- `data class RowsResult(state, mark, consumed, reason)`（Host.kt:55）
- `class SettingsRowsHost`：`accept(event): RowsResult`；`stats(): SettingsRowsStats`；`valueOf(rowId): Int?`（Host.kt:86、99、103）
- `data class SettingsRowsStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（HEADER 只是分组标题，不可点击；点击 `consumed=false` 计 `rejected`）：Host.kt:177-180 HEADER 驳回分支；Test.kt:51 `header row click is rejected and not consumed`。
- 判据 2（空分组——只有 HEADER 或零行——自动隐藏，计 `hiddenGroups`）：Host.kt:117-120 空组计数；Host.kt:228-230 可见组要求组内有非 HEADER 行；Test.kt:68 `group with only header row is hidden and counted`。
- 判据 3（Search 按 title+subtitle 子串、大小写不敏感；命中行保留所属分组，组内无命中整组隐藏；空串等同清空）：Host.kt:138-150 搜索 / 清空；Host.kt:222-233 过滤与组派生；Host.kt:246-248 匹配口径；Test.kt:86 title 匹配、Test.kt:98 subtitle 匹配、Test.kt:109 无命中藏组与清空恢复。
- 判据 4（Click 分派：SWITCH 翻转布尔；TRI_STATE 三态循环 0→1→2→0；SLIDER 在此不改值，`consumed=true` 值不变；CHOICE / ACTION 只报事件不改值）：Host.kt:185-198 分派 when；Test.kt:123 SWITCH 翻转、Test.kt:135 三态循环、Test.kt:150 SLIDER 不改值、Test.kt:162 CHOICE/ACTION 不改值。
- 判据 5（`enabled=false` 任何点击 `consumed=false` 且值不变，计 `rejected`）：Host.kt:181-184 禁用驳回；Test.kt:180 `disabled row click rejected and value unchanged`。
- 判据 6（折叠后组内行不可见但各自状态真的保留，展开原样恢复；分组折叠与行值两级独立）：Host.kt:69 行值留内部 `values` 映射；Host.kt:152-168 折叠 / 展开只改 `collapsed` 集合，不触碰 `values`；Test.kt:194 `collapse preserves row values and expand restores`。
- 判据 7（id 重复只保留首条，计 `deduped`）：Host.kt:109-117 `seen.add` 留首；Test.kt:218 `duplicate id keeps first and counts deduped`。
- 判据 8（三态 + Failed：Ready / Degraded（有重复合并或空组隐藏）/ Empty（过滤后零可见行）/ Failed）：Host.kt:235-243 分态；Test.kt:233 `states ready degraded empty failed`。

### 2.2 包 B · 分享卡流程

公开签名：
- `enum class ShareTemplate { PAPER, SILK, INK, GOLD }`（Model.kt:12）
- `enum class ExportStage { IDLE, RENDERING, SAVING, DONE, FAILED }`（Model.kt:21）
- `data class ShareState(template, stage, excerptCount)`（Model.kt:37）
- `sealed interface ShareEvent`：`PickTemplate(t)` / `SetExcerptCount(n)` / `Start` / `Rendered` / `Saved` / `Fail(reason)` / `Retry` / `Reset`（Model.kt:44-74）
- `sealed interface ShareHostState`：`Ready` / `Empty` / `Failed`（Host.kt:16-33）
- `enum class ShareMark { PLAIN, CONSUMED, REJECTED, ILLEGAL, RETRIED }`（Host.kt:37）
- `data class ShareResult(state, mark, consumed, reason)`（Host.kt:51）
- `class ShareCardFlowHost`：`accept(event): ShareResult`；`stats(): ShareCardFlowStats`（Host.kt:78、93）
- `data class ShareCardFlowStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（切模板不清空 `excerptCount`；越界（负）钳 0 计 `clamped`）：Host.kt:95-98 切模板只改 template；Host.kt:100-109 负值钳 0；Test.kt:40 切模板保值、Test.kt:50 负值钳零计数。
- 判据 2（阶段只允许 IDLE→RENDERING→SAVING→DONE；跳步如 IDLE 收到 Saved，`consumed=false` 计 `illegal`，stage 不变）：Host.kt:132-149 Rendered / Saved 阶段校验；Test.kt:59 合法推进、Test.kt:71 Saved 跳步驳回、Test.kt:82 Rendered 跳步驳回。
- 判据 3（Fail 只能从 RENDERING / SAVING 进 FAILED；其余阶段收到 Fail 计 `illegal` 且不变）：Host.kt:150-159 阶段白名单；Test.kt:92 `fail from idle is illegal and stage unchanged`。
- 判据 4（Retry 只能从 FAILED 回上一阶段：RENDERING 失败回 RENDERING，SAVING 失败回 SAVING，计 `retried`；非 FAILED 发 Retry 计 `illegal`）：Host.kt:161-171 `failedFrom` 回退；Test.kt:102 RENDERING 失败回 RENDERING、Test.kt:115 SAVING 失败回 SAVING、Test.kt:126 非 FAILED Retry 非法。
- 判据 5（Start 在 `excerptCount==0` 时拒绝并进 Empty，原因码 `"NO_EXCERPT"`）：Host.kt:120-125 零摘录分支；Test.kt:137 `start with zero excerpts enters empty with no excerpt reason`。
- 判据 6（导出中 RENDERING / SAVING 重复 Start 计 `rejected`，stage 不变）：Host.kt:114-118 导出中驳回；Test.kt:148 `repeated start while exporting is rejected and stage unchanged`。
- 判据 7（三态 Ready / Empty（无摘录）/ Failed（可带 reason、可重试）；Reset 回 IDLE 且保留模板）：Host.kt:16-33 三态；Host.kt:173-179 Reset 保模板；Test.kt:160 复位保模板、Test.kt:172 Failed 带原因与基线对账。

### 2.3 包 C · 发现页卡流

公开签名：
- `enum class CardKind { HISTORY, RELIC, PERSON, MAP, QUOTE, COLLECTION }`（Model.kt:12）
- `data class FeedCard(id, kind, heightPx)`（Model.kt:29）
- `data class FeedState(cards, page, hasMore, loading)`（Model.kt:43）
- `sealed interface FeedEvent`：`DataReady(cards)` / `DataMissing(reason)` / `LoadMore` / `PageLoaded(cards)` / `Reset`（Model.kt:51-72）
- `sealed interface FeedHostState`：`Ready` / `Degraded` / `Empty` / `Failed`（Host.kt:15-38）
- `enum class FeedMark { PLAIN, CONSUMED, REJECTED, ILLEGAL }`（Host.kt:42）
- `data class FeedResult(state, mark, consumed, reason)`（Host.kt:55）
- `class DiscoverFeedHost`：`accept(event): FeedResult`；`stats(): DiscoverFeedStats`；常量 `PAGE_SIZE=8`、`HEIGHT_BUDGET=4000`（Host.kt:84、96、245、248）
- `data class DiscoverFeedStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（同 id 只保留首次出现，计 `deduped`）：Host.kt:163-170 `known` 命中即跳过；Test.kt:44 `dedup keeps first occurrence and counts deduped`。
- 判据 2（同 kind 连续不超过 2 张；违反时第 3 张与后续第一张异类卡换位，计 `reordered`；序列确定，无随机）：Host.kt:177-195 单遍确定性换位；Test.kt:61 三连换位顺序、Test.kt:77 无异类可换原样保留。
- 判据 3（每页 8 张；LoadMore 仅 `hasMore && !loading` 生效，否则计 `rejected`；PageLoaded 后 `page+1`；空页 `hasMore=false`）：Host.kt:121-130 翻页条件；Host.kt:132-146 回流与空页；Host.kt:245 页容量；Test.kt:92 翻页拦截、Test.kt:109 页码递增与空页到底、Test.kt:199 每页 8 张上限。
- 判据 4（高度预算每页合计 ≤4000；超预算从尾部截断，被截卡留到下一页不丢弃，计 `clipped`）：Host.kt:197-215 预算截断与待续；Host.kt:248 预算常量；Test.kt:123 尾部截断计数、Test.kt:133 被截卡下一页补回不丢弃。
- 判据 5（加载失败 DataMissing 保留已有卡、`loading=false`，进 Failed 带 reason；不许清空已有卡）：Host.kt:114-119 失败不动 `known/order/visibleCount`；Host.kt:229 Failed 携带保留快照；Test.kt:147 `data missing keeps existing cards and clears loading`。
- 判据 6（四态 Ready / Degraded（有截断或换位）/ Empty（零卡且已加载完）/ Failed）：Host.kt:226-238 分态；Test.kt:162 `states ready degraded empty failed`。
- 判据 7（Reset 回初始：page 0、hasMore true、cards 空）：Host.kt:148-159 复位；Test.kt:187 `reset returns to initial page zero hasMore true empty cards`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'settingsrows|sharecardflow|discoverfeed'
```
输出：
```
core/src/main/java/io/legado/app/core/host/discoverfeed
core/src/main/java/io/legado/app/core/host/settingsrows
core/src/main/java/io/legado/app/core/host/sharecardflow
core/src/test/java/io/legado/app/core/host/discoverfeed
core/src/test/java/io/legado/app/core/host/settingsrows
core/src/test/java/io/legado/app/core/host/sharecardflow
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
git grep -n 'class SettingsRowsHost\|class ShareCardFlowHost\|class DiscoverFeedHost' -- core/src app/src
```
输出 0 行（exit=1）：三个 Host 类名在已跟踪源码中零命中（本单文件尚未入索引，git grep 不可见）。

### 3.3 符号层

命令（30 个新公开符号逐词 `git grep -nw <符号> -- core/src app/src`，词边界匹配），命中统计：
- 零撞名（0 命中）：`RowKind`、`RowsState`、`RowsEvent`、`RowsHostState`、`RowsMark`、`RowsResult`、`SettingsRowsHost`、`SettingsRowsStats`、`SettingsRowsStatsRecorder`、`ShareTemplate`、`ShareState`、`ShareEvent`、`ShareHostState`、`ShareMark`、`ShareResult`、`ShareCardFlowHost`、`ShareCardFlowStats`、`ShareCardFlowStatsRecorder`、`CardKind`、`FeedCard`、`FeedState`、`FeedEvent`、`FeedHostState`、`FeedMark`、`FeedResult`、`DiscoverFeedHost`、`DiscoverFeedStats`、`DiscoverFeedStatsRecorder`。
- 同名短名 2 个（FQN 不同，本单未 import、未触碰）：
  - `SettingRow`（8 命中）：均在 `app/src/main/java/io/legado/app/ui/config/settings/SettingModels.kt` 等 UI 层，是 ui 包内 `sealed interface SettingRow` 及其卡片组件 `SettingRowCard` / `SettingRowShell`；本单类型为 `core.host.settingsrows.SettingRow` 数据类，包隔离，无引用冲突。
  - `ExportStage`（3 命中）：`app/src/main/java/io/legado/app/ui/book/source/manage/BookSourceActivity.kt:55/155/278`，是该 Activity 内 `private data class ExportStage(file, name, isJs)` 私有嵌套类；本单为 `core.host.sharecardflow.ExportStage` 枚举，私有嵌套 + 不同包，无冲突。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'settingsrows|sharecardflow|discoverfeed'
```
输出 0 行（exit=1）：本单三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'settingsrows|sharecardflow|discoverfeed'
```
输出 0 行（exit=1；`origin/green` 校验为 `a9e6ef930c57a001b617018aa03ba7d9f11caf20`）：本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行，避免 lint 条目捕获正则漏判；未为过闸拆类或复制类。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3569 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根为 globe astro/ 与 host/Sky*，不含本单三个新子目录；本单公开符号暂无生产调用方，待壳层接线（见 §7 交接）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件有效行均落 IN-BAND：Model 46/35/33，Host 194/143/189，Stats 43/43/43，Test 233/147/181。

## 5. 二阶三阶影响 + 反例边界

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`RowsState` / `ShareState` / `FeedState`）与事件封闭集合，Host 是纯迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：设置页分组过滤 / 折叠 / 行分派接包 A，分享卡模板选择与导出阶段机接包 B，发现页六类卡流分页接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：新增 `Mark / HostState / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类；命名前缀（Rows* / Share* / Feed*）需在接线单里与既有 ui 层 `SettingRow`、`BookSourceActivity.ExportStage` 等同名短名按全限定名显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 设置行搜索词为空白 / 空串：`Search("")` 与 `ClearSearch` 同口径，过滤清空，不把空白当子串匹配出全空列表；`subtitle` 为 null 时只匹配 title，不抛 NPE（Host.kt:246-248）。
2. 设置行引用了不存在的行 id / 分组 id：Click 不存在行记 INVALID、consumed=false，快照不动；Collapse 不存在组记 INVALID；Failed 态下除数据事件外一律驳回，不崩（Host.kt:170-176、152-160、215-220）。
3. 分享卡阶段乱序回调（IDLE 收到 Rendered/Saved、非导出态收到 Fail、非 FAILED 收到 Retry）：一律 consumed=false、计 illegal、stage 原样不动，不静默跳步；`failedFrom` 只在合法 Fail 时记录，Retry 后清空，不会把回退阶段串味（Host.kt:132-171）。
4. 分享卡摘录条数上界：规格只约束负值钳 0，未设上界；本单不设上限，超大条数不截断。若接线层后续要加上限，改 `onSetExcerptCount` 一处即可。
5. 发现页同类跑到底、后续没有异类卡可换：换位扫描找不到异类则原样保留，不强行挪动、不抛异常（Host.kt:185-190）；单张卡高度本身就超 4000 预算：窗口为空时放行该张，避免超大卡永久卡在待续队列出不来（Host.kt:204 `windowHeight > 0` 守卫）。
6. 发现页加载失败：已有卡、页码、折叠态全部保留，只把 `loading` 置 false 并进 Failed；下一次 `DataReady` / 非空 `PageLoaded` 清 reason 恢复，不清空列表制造空白态（Host.kt:114-119、132-145、229）。
7. 发现页回流重复 id：与首屏及已有流交叉去重，只留首次出现，后续同 id 计 deduped 不重复占位（Host.kt:163-170）。
8. 统计累计口径：Stats 为只读累计快照，`Reset` 清状态不清累计计数；`Empty` 基线与实测快照不同对象，测试按 `===` 防别名通过。

### 5.3 认知成本

- 本单延续既有 HostState / Mark / Stats 三件套口径；三包枚举各自独立声明，前缀区分（Rows* / Share* / Feed*）。
- 命名澄清：包 A 无钳制 / 换位支路、包 B 无去重支路、包 C 无非法 / 钳制支路，Stats 只按本包取子集；未设对齐 §5 全量字段，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；上手只需理解「事件进、快照出」这一条主线。行值在包 A 内部以 id→Int 映射保管，折叠 / 搜索都不重建默认值，`valueOf` 是唯一读值口。

## 6. 未验证项

- 编译：未验证，待云端 CI。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：40 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据与 `@Test` 数。
- 壳层接线：三包公开状态机暂无生产调用方，设置行卡 / 分享卡流程 / 发现页卡流尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`SettingsRowsHost` / `ShareCardFlowHost` / `DiscoverFeedHost` 及各自 State/Stats 公开符号暂无外部引用；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。
- 同名类型口径：既有 ui 层 `SettingRow` 密封接口与 `SettingRowCard` / `SettingRowShell`、`BookSourceActivity` 私有嵌套 `ExportStage` 与本单简单类型同名；后续两路口径若需合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：包 A 的 SLIDER 行值不在状态机内改，滑杆数值由上层持有后回写 `Click` 之外的事件；本单预留 `consumed=true` 占位。包 C 的同类换位为单遍确定性扫描，若后续产品要求「全局打散同类」，需另立排序规则件，本单只做三连局部换位。
- 观察项：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{settingsrows,sharecardflow,discoverfeed}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W387 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
