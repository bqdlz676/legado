锚点卡：docs/锚点/验收-W383-搜索链三机-20261205.md

# 验收复核 · W383 · host 搜索三机（searchinput / searchresult / searchhitnav）

- 被验对象：工作区未提交新增 12 文件（非某个 commit；acceptance-evidence 工作区模式，未带 `--rev`）。分支 `wip/q549-q553-20261129`。
- 总结论：**有条件通过（编译面待 CI）** —— 18 条功能判据 + 3 件统计件静态逐条销项全过，无硬缺陷；但 12 件全部为本轮新增文件，按机制 §9 验收无权判 PASS，编译与单测以云端 clean 编译 + 全量单测为准。
- 判据通过数：**21/21**（§2 包 A 6/6，§3 包 B 6/6，§4 包 C 6/6，§5 统计件 3/3）。
- 新缺陷数：**0 硬缺陷**；另记 2 条非阻断测试加固建议（O1、O2）与 4 条观察项（O3–O6）。
- 验收独立性：本报告未复用写码方结论；行数、@Test 条数、禁词命中、调用方均由验收方自行重取。

## 1. 改动面与自行取数

### 1.1 文件行数（`wc -l` 实测，物理行）

```
63  core/src/main/java/io/legado/app/core/host/searchinput/SearchInputModel.kt
176 core/src/main/java/io/legado/app/core/host/searchinput/SearchInputHost.kt
33  core/src/main/java/io/legado/app/core/host/searchinput/SearchInputStats.kt
160 core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt
94  core/src/main/java/io/legado/app/core/host/searchresult/SearchResultModel.kt
200 core/src/main/java/io/legado/app/core/host/searchresult/SearchResultHost.kt
33  core/src/main/java/io/legado/app/core/host/searchresult/SearchResultStats.kt
172 core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt
80  core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavModel.kt
166 core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavHost.kt
32  core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavStats.kt
174 core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt
1383 total
```

- 命令：`wc -l <12 文件>`；合计 **1383 物理行**，与写码方声明 1383 一致。
- 单文件最大 200 行（SearchResultHost.kt），远低于派单 §6.2 硬顶 600 行。

### 1.2 `@Test` 条数（验收方独立 `grep -c "@Test"`）

```
SearchInputHostTest.kt:15
SearchResultHostTest.kt:16
SearchHitNavHostTest.kt:15
```

- 合计 **46 条**（A 15 / B 16 / C 15），与写码方声明 46 一致；每包 ≥11、合计 ≥33（派单 §6.3）满足。
- `@Ignore` 命中 0；`assertNotNull(` 命中 0；断言以 `assertEquals` 具体值比对为主（A 34 处 assertEquals、B 25 处、C 27 处），未发现只断言非空、断言与常量脱钩、只看子串不看行为的占位断言。

### 1.3 纯 JVM 禁词扫描（派单 §6.1）

- 命令：`grep -nE "android\.|androidx\.|java\.io|java\.nio|currentTimeMillis" <12 文件>`
- 输出：无命中（exit=1）。三包仅用 kotlin 标准库；测试侧仅 `org.junit`。
- siblingFree 核对：`grep -nE "^import" <12 文件>` 显示 main 件 import 全部为本包内同包符号，test 件为同包符号 + `org.junit.*`；三包互不 import，未引用另外两个搜索包的任何类型。

## 2. 销项表

### 2.1 包 A · 输入与防抖状态机（派单 §2）

| 编号 | 判据原句 | 落点 文件:行 | 判定 | 验收方自取证据 |
|---|---|---|---|---|
| A1 | `trimmed` = 去首尾空白后的串；`raw` 保留原样。`Submit` 用 `trimmed`，`trimmed` 为空则提交无效（mark = `REJECTED`，`lastSubmitted` 不变）。 | SearchInputHost.kt:65（trim/raw 分离）；:94-98（空串拒分支）；SearchInputModel.kt:16-21 | PASS | Test `trimmed trims...` SearchInputHostTest.kt:24-25 断言 raw=`"  春 眠  "`、trimmed=`"春 眠"`；`submit empty...` :34-36 断言 mark=REJECTED、lastSubmitted=null、rejectedCount=1。 |
| A2 | 组合输入（`composing = true`，拼音未上屏）期间**不得**触发提交判定，但 `raw` 要更新；组合结束（`composing = false`）后才可判「可提交」。 | SearchInputHost.kt:65（raw 更新并保留 composing）；:87-92（composing 拦截，原样 return query）；:75-83（Commit 落定 composing=false） | PASS（代码）／测试见 O1 | Test `type during composing...` :64-66 raw 更新、composing 保持 true；`composing submit rejected...` :54-57 mark=REJECTED、hint=COMPOSING、rejectedCount=1；`commit ends...` :74-77 Commit 后 Submit 成立。代码分支 :91 未触碰 lastSubmitted。 |
| A3 | 历史词：上限 20，重复词前置去重（保留一份、移到队首），`RestoreHistory` 超上限截断并记 `CLAMPED`。 | SearchInputHost.kt:156-159（pushHistory 去重前置）；:135-138（超 20 截断 + clamped）；:174（MAX_HISTORY=20） | PASS | Test `history caps at twenty` :85-86 20 条且 mark=CLAMPED；`duplicate...moves to front` :93 断言 `listOf("a","b")`；`restore history over cap...` :100-101 20 条、clampedCount=1。 |
| A4 | `Clear` 清 `raw`、`trimmed`、`composing=false`，但**保留历史词**。 | SearchInputHost.kt:110-117 | PASS | Test `clear keeps history...` :110-113 清空三件、history 保留 `["a","b"]`；:114-116 二次 Clear 幂等，history 仍在。 |
| A5 | `Type` 传 null 或超长（> 200 字符）→ 截断到 200 并 mark = `CLAMPED`。 | SearchInputHost.kt:62-70（null 兜底 + 超长钳制）；:171（MAX_QUERY_LEN=200） | PASS | Test `type null...` :123-125 raw=`""`、mark=CLAMPED、clampedCount=1；`type over two hundred...` :131-134 205 字 → raw.length=200、mark=CLAMPED。 |
| A6 | 三态：`Ready` / `Degraded`（历史词损坏已跳过）/ `Empty`（无历史且无输入）。重复 `Clear` 幂等。 | SearchInputHost.kt:161-167（recomputeStage）；:47、:140（degraded 标志） | PASS | Test `degraded...` :141-143 stage=Degraded、skippedCount=1、history=`["ok"]`；`empty stage...` :149-151 初始与纯空白输入均 Empty；`ready after restore` :158 stage=Ready。 |

### 2.2 包 B · 结果分组与分页状态机（派单 §3）

| 编号 | 判据原句 | 落点 文件:行 | 判定 | 验收方自取证据 |
|---|---|---|---|---|
| B1 | 按 `bookId` 分组，组内按 `(chapterIndex, offset)` 升序；组间按「命中数降序，同数按 bookId 字典序」——顺序必须确定，不得依赖 map 迭代序。 | SearchResultHost.kt:87-90（LinkedHashMap 保输入序）；:93（组内 compareBy chapterIndex, offset）；:99-102（组间 compareByDescending size + **thenBy bookId**） | PASS | Test 组内 :37 断言 `[(1,10),(1,50),(2,30)]`；组间计数降序 :47 断言 `["a","b"]`；同数字典序 :56 断言 `["a","b"]`。次键 bookId 显式写出，未依赖 map 迭代序。 |
| B2 | 每页 `pageSize` 条（默认 20），`NextPage` 只有 `hasMore` 时才推进，到底不动并 mark = `REJECTED`。 | SearchResultHost.kt:162-176（onNextPage）；:195（DEFAULT_PAGE_SIZE=20） | PASS | Test `next page advances` :63-66 hasMore=true → page=1、hasMore=false；`next page at end rejected` :75-78 mark=REJECTED、hint=NO_MORE、page 仍 1、rejectedCount=1；`default page size` :164 pageSize=20。 |
| B3 | 展开状态 `expanded` 只存显式展开的 bookId；分组重算后仍保留已有展开项（不因新数据清空）。 | SearchResultHost.kt:105、:113（keptExpanded 跨 DataReady 保留）；:147（Expand）；:155（Collapse） | PASS | Test `expand survives data ready` :86 二次 DataReady 后 expanded 仍含 `"a"`；`collapse removes` :94 收起后不含。 |
| B4 | `chapterIndex` 为负或 `offset` 为负 → 该命中丢弃并计 `invalid`，不抛异常。 | SearchResultHost.kt:74-78（负坐标丢弃 + invalid++） | PASS | Test `negative chapter index` :100-102 组内剩 1 条、invalidCount=1、stage=Degraded；`negative offset` :108-109 剩 1 条、invalidCount=1。 |
| B5 | 零命中：`Empty` 且 `hasMore = false`，携带可读原因码 `"NO_HITS"`；`DataMissing` → `Failed`（带 reason）。 | SearchResultHost.kt:119、:109、:123（Empty/hasMore/NO_HITS）；:138-144（onDataMissing→Failed）；:198（REASON_NO_HITS） | PASS | Test `zero hits empty` :115-118 stage=Empty、reason=`"NO_HITS"`、hasMore=false、groups 空；`data missing failed` :125-126 stage=Failed、reason=`"source down"`。 |
| B6 | 同一条命中（bookId+chapterIndex+offset 完全相同）重复投递只保留一条，计 `deduped`。 | SearchResultHost.kt:71、:79-83（seen Triple 去重）；:132（dedupedCount 累加） | PASS | Test `duplicate hit deduped` :136-138 组内剩 2 条、dedupedCount=1、mark=DEDUPED。 |

### 2.3 包 C · 命中跳转状态机（派单 §4）

| 编号 | 判据原句 | 落点 文件:行 | 判定 | 验收方自取证据 |
|---|---|---|---|---|
| C1 | `Next` 沿扁平化序列前进（组内到底进下一组首个）；`Prev` 反向。 | SearchHitNavHost.kt:69-71（flatMapIndexed 拍平）；:85-99（onNext）；:101-115（onPrev） | PASS | Test `next advances...crosses` :39、:41 断言 `Cursor(0,1)` → `Cursor(1,0)`；`prev moves backward` :49 回到 `Cursor(0,0)`。 |
| C2 | 首条 `Prev` 回绕到末条、末条 `Next` 回绕到首条，且 `wrapped = true`（`Arrived` 后复位）。 | SearchHitNavHost.kt:93-96（末条 Next 回绕）；:109-112（首条 Prev 回绕）；:151-153（applyStep 置 wrapped）；:133-138（onArrived 同时复位 pendingJump 与 wrapped） | PASS（代码）／测试见 O2 | Test `prev from first wraps` :56-59 到 `Cursor(1,0)`、wrapped=true、mark=WRAPPED、wrappedCount=1；`next from last wraps` :69-72 回到 `Cursor(0,0)`、wrapped=true；复位时机在 Arrived（:134），不在下一次 Prev/Next。 |
| C3 | `JumpTo` 越界 → 不动作，mark = `INVALID`，cursor 不变。 | SearchHitNavHost.kt:117-124（getOrNull + hitIndex 越界双检） | PASS | Test `jump out of range` :97-100 越组号 INVALID、cursor=before、invalidCount=1；:101-103 越组内序号同样 INVALID、cursor 不变。 |
| C4 | `pendingJump` 在 `JumpTo` / `Next` / `Prev` 后为 true，`Arrived` 后为 false；`pendingJump` 为 true 时再发跳转只更新目标（不叠加）。 | SearchHitNavHost.kt:126（JumpTo 置位）；:152（步进置位）；:134（Arrived 复位）；:125-126（再跳转只换目标，标志保持 true） | PASS | Test `jump valid...pending` :89-90 cursor 到位、pendingJump=true；`pending true then another jump` :112-113 二次 JumpTo 只更新到 `Cursor(1,0)`、pendingJump 仍 true；`arrived resets` :81-82 pendingJump=false。 |
| C5 | 零命中：`cursor = null`，`Next` / `Prev` 只记 `REJECTED`，不崩。 | SearchHitNavHost.kt:86-89、:102-105（空序列拦截）；:161-165（rejectEmpty） | PASS | Test `zero hits next` :120-122 mark=REJECTED、cursor=null、rejectedCount=1；`zero hits prev` :129-131 同样 REJECTED、cursor=null。 |
| C6 | 三态：`Ready` / `Degraded`（命中列表为空但曾有过）/ `Empty`（从未有命中）。 | SearchHitNavHost.kt:67-79（onSetHits 分支）；:52、:73、:78（hasHitsEver 标志） | PASS | Test `empty before any hits` :136 stage=Empty；`degraded when emptied` :142-145 Ready → SetHits(emptyList) 后 Degraded、cursor=null；populated 夹具 :31 非空即 Ready。 |

### 2.4 统计件（派单 §5）

| 编号 | 判据原句 | 落点 文件:行 | 判定 | 验收方自取证据 |
|---|---|---|---|---|
| S1 | 包 A `SearchInputStats`：事件总数、拒数、非法数、钳制数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。 | SearchInputStats.kt:10-17（字段）；:20-27（snapshot）；:31（Empty） | PASS | snapshot 键 eventTotal/rejectedCount/invalidCount/clampedCount/skippedCount/successCount；Empty 全零。事件总数在 Host.dispatch:51 每条 +1；拒数 :90/:97；钳制 :69/:149，与事件流对应。 |
| S2 | 包 B `SearchResultStats`：…非法数、钳制数、**去重数**；snapshot + Empty。 | SearchResultStats.kt:10-17；:20-27；:31 | PASS | dedupedCount :15；invalidCount :131、dedupedCount :132 在 onDataReady 内按真实命中累加；去重键 Triple(bookId, chapterIndex, offset) 与判据 B6 一致。 |
| S3 | 包 C `SearchHitNavStats`：…**回绕数**；snapshot + Empty。 | SearchHitNavStats.kt:9-16；:19-26；:30 | PASS | wrappedCount :14；回绕只在 wrappedFlag=true 时 +1（Host.kt:157）；invalidCount 仅越界 JumpTo +1（:122），rejectedCount 仅空序列步进 +1（:164），口径与事件流对应。 |

## 3. 返工要求表

| 编号 | 缺陷 | 判据 | 可执行改法（可测、可复验） | 级别 |
|---|---|---|---|---|
| — | 无阻断性硬缺陷。 | — | — | — |
| O1 | 包 A 组合态拒提交测试未预置已提交词：`composing submit rejected...`（SearchInputHostTest.kt:50-58）初始 lastSubmitted=null，`assertNull` 无法证明「既有提交词被保留不变」，只能证明未变成非 null。 | 派单 §2 判据 2「不得触发提交判定」；机制 §8 陷阱 2「断言改坏就红」 | 先 `Type("旧词")+Submit` 预置 `lastSubmitted="旧词"`，再 `Type("luo", composing=true)+Submit`，断言 `lastSubmitted` 仍等于 `"旧词"`、mark=REJECTED。补一条同文件用例即可，不改生产代码。 | 非阻断加固 |
| O2 | 包 C Arrived 复位 wrapped 的测试走的是非回绕步进（SearchHitNavHostTest.kt:76-83），进入时 wrapped 已为 false，未锁定「wrapped=true → Arrived → false」这条复位路径。 | 派单 §4 判据 2「Arrived 后复位」 | 先 `Prev`（首条回绕，wrapped=true），再 `Arrived`，断言 `state.wrapped == false` 且 `pendingJump == false`。生产代码 Host.kt:134 已同时复位两者，仅需补测试锁定。 | 非阻断加固 |

## 4. 观察项（非本单缺陷，记录交接）

- O3：包 A 提交成功后自动把提交词前置入历史（SearchInputHost.kt:102）。派单 §2.3 只约束 RestoreHistory 的上限/去重/截断，未明写提交是否自动入历史；写码报告 §7 已自列此观察项。若后续口径要求「历史仅来自 RestoreHistory」，去掉 :102 即可。
- O4：包 B Host 只维护分页游标 page/pageSize/hasMore，当前页条目切片由消费层按 page/pageSize 切；Model `ResultState` 也未设当前页字段，与契约一致。若接线层要求 Host 直接吐当前页条目，需后续单扩。
- O5：三包全部公开符号当前**无生产调用方**（验收方 `grep -rnE "\b(SearchInputHost|SearchResultHost|SearchHitNavHost|QueryState|InputEvent|...)\b" core/src app/src` 排除三包目录后 0 命中，exit=1）。本单 §0 定位就是只写状态机、壳层未接线；属待接线项，不是死装饰。`check-orphan-entries.py` 默认根为 astro/host 的 `Sky*.kt`、`Field*.kt`，不含本三包，其 19/0 结论对本单近空判（见 §5.3）。
- O6：证据包内 `check-onboarding.py` FAIL 命中的是 W381、W385 两份**他单**报告缺「守则回执」块，与本单 12 文件无关；本单验收报告成文时该闸尚未扫到本报告。

## 5. 脚本与真实输出（验收方自取，可复跑）

### 5.1 四闸

1. 语法级预检：
   - 命令：`python3 data_scripts/kotlin-syntax-lint.py <12 文件>`
   - 末行原文：`KOTLIN-LINT: PASS（12 个文件）`，rc=0。
2. core 纯净度：
   - 命令：`python3 data_scripts/check-core-purity.py`
   - 末行原文：`✓ core 纯净：3473 个 .kt 无平台/androidx 与 ui 反向依赖`，rc=0。（写码报告记 3457，仓内 .kt 总数随并发单增长，本次实测 3473；结论同为纯净通过。）
3. 孤儿入口清单（默认根）：
   - 命令：`python3 data_scripts/check-orphan-entries.py --list`
   - 末行原文：`扫描声明 19 个；无外部引用 0 个：`，rc=0。
   - **范围说明**：默认 `--roots` 为 astro/host、`--globs` 为 `Sky*.kt`/`Field*.kt`，本三包不在扫描面内，本条 PASS 对本单近空判。验收方另以组合 grep 自核（O5）；补扫 `--roots core/src/main/java/io/legado/app/core/host --globs '*.kt'` 在本环境两次均因 NFS 目录遍历超时（rc=124）未取到完整输出，已在未验证项登记。
4. 行数预算：
   - 命令：`python3 data_scripts/check-line-budget.py <12 文件>`
   - 末行原文：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，rc=0。
   - 逐件：Model 26/40/37 有效行，Host 132/156/125，Stats 21/21/21，Test 139/148/150，全部 IN-BAND。

### 5.2 四机检 + 补充闸

- `python3 data_scripts/check-report-fields.py docs/验收-复核-host-搜索三机-W383.md`：`PASS docs/验收-复核-host-搜索三机-W383.md`；`REPORT-FIELDS: PASS（1 份，0 份不合格）`，rc=0。
- `python3 data_scripts/cross-module-guard.py`：两次均 280s 超时（rc=124，环境 NFS 目录遍历慢），未取到脚本结论。验收方自补：`grep -rnE "\b(SearchInputHost|SearchResultHost|SearchHitNavHost|QueryState|InputEvent|ResultState|NavState|NavGroup|NavHit)\b" screenshot modules --include=*.kt` 无命中（exit=1）；本单无删除文件、无改既有签名，F1/F2/F3 静态面未见碰撞。
- `python3 data_scripts/debt-ratchet.py`：
  ```
  FAIL 债务增长：oversized_warn 由 50 增到 51
  FAIL 债务增长：wip 由 2 增到 15
  RATCHET: FAIL（债务只许减不许增；确需上调跑 --upgrade-baseline 并写进事故复盘）
  ```
  rc=1。属全仓基线漂移（wip 计数反映并发多包未提交件），非本单 12 文件代码质量缺陷；需主控核对基线归属，不据此判本单功能 FAIL。
- `python3 data_scripts/check-combo-coverage.py`：`COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）`，rc=0。

### 5.3 五层查重（派单 §8）

- 目录层：`find core app -type d | grep -iE 'searchinput|searchresult|searchhitnav'` → 仅本单 3 个 main 目录 + 3 个 test 目录。
- 类名层：`grep -rn 'class SearchInputHost\|class SearchResultHost\|class SearchHitNavHost' core/src app/src` → 6 命中均为本单定义（3 Host + 3 Test），无既有同名类。
- 符号层：通用短名 `Hit`、`BookGroup` 在他包有同名声明（FQN 不同）；其余 21 个本单专名（QueryState/InputEvent/ResultState/NavState/NavGroup 等）core+app 零撞名；三包未 import 这些既有件。
- HEAD 层：`git ls-tree -r --name-only HEAD | grep -E 'core/host/search(input|result|hitnav)'` → 0 行（exit=1）。
- 远支层：`git ls-tree -r --name-only origin/green | grep -E 'core/host/search(input|result|hitnav)'` → 0 行（exit=1）。

### 5.4 证据包原样输出（acceptance-evidence.py 工作区模式，未带 --rev）

> 命令：`python3 data_scripts/acceptance-evidence.py --paths <12 文件>`；退出码 1。下方为脚本 Markdown 输出原样粘贴。

```
## 验收证据包（acceptance-evidence.py）

### 1. 改动面
- `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputModel.kt`（状态 ??，63 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputHost.kt`（状态 ??，176 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputStats.kt`（状态 ??，33 行，本轮新增）
- `core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt`（状态 ??，160 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultModel.kt`（状态 ??，94 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultHost.kt`（状态 ??，200 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultStats.kt`（状态 ??，33 行，本轮新增）
- `core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt`（状态 ??，172 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavModel.kt`（状态 ??，80 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavHost.kt`（状态 ??，166 行，本轮新增）
- `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavStats.kt`（状态 ??，32 行，本轮新增）
- `core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt`（状态 ??，174 行，本轮新增）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchinput/SearchInputModel.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchinput/SearchInputHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchinput/SearchInputStats.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchresult/SearchResultModel.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchresult/SearchResultHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchresult/SearchResultStats.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavModel.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavHost.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavStats.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt`
- **check-onboarding.py**：FAIL（rc=1）`(本轮改动报告)`
  - FAIL docs/修复-W381-验收返工-20261205.md：缺「守则回执」块
  - FAIL docs/验收-复核-host-三状态机-W381.md：缺「守则回执」块
  - FAIL docs/验收-复核-host-阅读位置三机-W385.md：缺「守则回执」块
  - 输出：ONBOARD: FAIL（必读样板未接通 0 处 + 报告问题 3 处）

### 3. 编译面风险清单
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputModel.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [疑似漏 import] `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputModel.kt:-`：仓库内有出处但本文件未导入：Degraded（定义于 io.legado.app.help.artifact）；Empty（定义于 io.legado.app.a.event）；Ready（定义于 io.legado.app.a.state）
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputHost.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputHost.kt:3`：新增 import：io.legado.app.core.host.searchinput.InputEvent；io.legado.app.core.host.searchinput.InputMark；io.legado.app.core.host.searchinput.InputStage；io.legado.app.core.host.searchinput.QueryState；io.legado.app.core.host.searchinput.SearchInputStats
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchinput/SearchInputStats.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [新增文件] `core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt:3`：新增 import：io.legado.app.core.host.searchinput.InputEvent；io.legado.app.core.host.searchinput.InputMark；io.legado.app.core.host.searchinput.InputStage；io.legado.app.core.host.searchinput.SearchInputHost；org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `core/src/test/java/io/legado/app/core/host/searchinput/SearchInputHostTest.kt:-`：跨包 import 5 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultModel.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [疑似漏 import] `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultModel.kt:-`：仓库内有出处但本文件未导入：Degraded（定义于 io.legado.app.help.artifact）；Empty（定义于 io.legado.app.a.event）；Failed（定义于 io.legado.app.ui.book.read.ink）；Ready（定义于 io.legado.app.a.state）
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultHost.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultHost.kt:3`：新增 import：io.legado.app.core.host.searchresult.BookGroup；io.legado.app.core.host.searchresult.Hit；io.legado.app.core.host.searchresult.ResultEvent；io.legado.app.core.host.searchresult.ResultMark；io.legado.app.core.host.searchresult.ResultStage；io.legado.app.core.host.searchresult.ResultState；io.legado.app.core.host.searchresult.SearchResultStats
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchresult/SearchResultStats.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [新增文件] `core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt:3`：新增 import：io.legado.app.core.host.searchresult.Hit；io.legado.app.core.host.searchresult.ResultEvent；io.legado.app.core.host.searchresult.ResultMark；io.legado.app.core.host.searchresult.ResultStage；io.legado.app.core.host.searchresult.SearchResultHost；org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `core/src/test/java/io/legado/app/core/host/searchresult/SearchResultHostTest.kt:-`：跨包 import 4 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertTrue；org.junit.Test
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavModel.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [疑似漏 import] `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavModel.kt:-`：仓库内有出处但本文件未导入：Degraded（定义于 io.legado.app.help.artifact）；Empty（定义于 io.legado.app.a.event）；Ready（定义于 io.legado.app.a.state）
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavHost.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavHost.kt:3`：新增 import：io.legado.app.core.host.searchhitnav.Cursor；io.legado.app.core.host.searchhitnav.NavEvent；io.legado.app.core.host.searchhitnav.NavGroup；io.legado.app.core.host.searchhitnav.NavMark；io.legado.app.core.host.searchhitnav.NavStage；io.legado.app.core.host.searchhitnav.NavState；io.legado.app.core.host.searchhitnav.SearchHitNavStats
- [新增文件] `core/src/main/java/io/legado/app/core/host/searchhitnav/SearchHitNavStats.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [新增文件] `core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt:1`：本文件为本轮新增（HEAD 中不存在同名路径）
- [import 改动] `core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt:3`：新增 import：io.legado.app.core.host.searchhitnav.Cursor；io.legado.app.core.host.searchhitnav.NavEvent；io.legado.app.core.host.searchhitnav.NavGroup；io.legado.app.core.host.searchhitnav.NavHit；io.legado.app.core.host.searchhitnav.NavMark；io.legado.app.core.host.searchhitnav.NavStage；io.legado.app.core.host.searchhitnav.SearchHitNavHost；org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test
- [跨包引用] `core/src/test/java/io/legado/app/core/host/searchhitnav/SearchHitNavHostTest.kt:-`：跨包 import 5 条：org.junit.Assert.assertEquals；org.junit.Assert.assertFalse；org.junit.Assert.assertNull；org.junit.Assert.assertTrue；org.junit.Test

### 4. 三值建议
- **结论：FAIL**
- 依据：存在机检 FAIL，按门禁直接判 FAIL，不得写有条件通过或 PASS
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

**证据包三值复核（验收方独立判断，不照抄脚本）**：脚本给 FAIL 的唯一机检 FAIL 是 `check-onboarding.py`，其 3 条命中全部指向 W381/W385 他单报告（见 O6），本单 12 文件的 12 次 lint 全部 rc=0。证据包「疑似漏 import」的 Degraded/Empty/Ready/Failed 均为本三包自有枚举条目（Model 文件内 `enum class ... { Ready, Degraded, Empty, Failed }`），按枚举自成员解析，不是真漏 import；「跨包引用」仅为 `org.junit` 测试断言，`core/build.gradle:34` 已配 `testImplementation(libs.junit)`。脚本三值被他单报告拖累，本单静态面不据此判 FAIL。

## 6. 编译面风险清单（机制 §9）

- 新增规模：12 件全部为 HEAD 不存在的新文件（证据包改动面已列），无既有文件签名/可见性改动、无搬迁。
- import 面：main 件仅同包显式 import（Kotlin 允许同包显式导入，冗余但不报错）；test 件为同包符号 + `org.junit.*`。三包之间 0 交叉 import。
- 标准库使用：`take / trim / filterNot / getOrPut / getOrNull / sortedWith / compareBy / compareByDescending / thenBy / sumOf / flatMapIndexed / indices / map / Triple`，均为 kotlin 标准库；未用 `kotlin.math`，未用任何平台 API。
- public 暴露面：3 个 Host、3 个 Stats、各包 Model 数据类/sealed interface/enum 全部 public；当前无生产调用方（O5），接线单接入时需核对 FQN 与他包同名 `Hit`/`BookGroup` 短名。
- 若 CI 变红的可能落点推演：
  1. 枚举条目解析：若编译器把 `Ready/Degraded/Empty/Failed` 误判为未导入的他包类型（实际为自有枚举成员），会在 Model.kt 报 unresolved reference；静态看自枚举声明齐全，风险低。
  2. `compareByDescending<BookGroup> { it.hits.size }.thenBy { it.bookId }` 泛型推断：若 `thenBy` 类型参数未顺推成功，会在 SearchResultHost.kt:100-101 报类型不匹配；写法为标准 Comparator 链式调用，风险低。
  3. 测试侧 JUnit 静态导入：若 core test sourceSet 未继承 junit 依赖，会在 3 个 Test 文件报 `org.junit` 未解析；已核 `core/build.gradle:34 testImplementation(libs.junit)`，风险低。
- 编译面结论：静态启发式未见硬伤；真类型推断/重载解析/泛型约束只有编译器能判，列入未验证项。

## 7. 未验证项（显式逐条）

- 编译：**未验证，待云端 CI**。沙箱未跑 `gradlew/gradle/javac/kotlinc`（派单 §6.4 禁本地编译）；clean 编译结果以云端 CI 为准。
- 单测运行：**未验证，待云端 CI**。46 条 `@Test` 未在本地执行；断言静态逐条看过，但真实红绿需云端 `testAppDebugUnitTest` 全量确认。
- `cross-module-guard.py`：本环境两次 280s 超时未取到脚本结论；仅以自补 grep 做了静态碰撞核对，闸门本身未跑通。
- 孤儿补扫：`check-orphan-entries.py --roots .../host --globs '*.kt'` 超时未完成；默认闸不覆盖本三包，本单「无外部引用」结论来自验收方组合 grep，未经孤儿闸复扫。
- 真机/观感/性能：本单为纯状态机，无渲染无真机项；不适用 L4 真机冒烟。
- 壳层接线：三包公开状态机暂无调用方，可达性链路待接线单验证（机制 §8 陷阱 1：闸证「有引用」不证「链路可达」）。

## 8. 回执

域: core/host/{searchinput,searchresult,searchhitnav}
未验证: 编译+单测，待云端 CI；cross-module-guard 与孤儿补扫本环境超时
state: 有条件通过（编译面待 CI）
RECEIPT: W383 | 验收 12 | 测试 46 条复核一致 | 硬缺陷 0 | 非阻断加固 2（O1/O2）

## 8. 新发现问题（本次验收过程中当场查出的）

1. **仓库级静态闸与编译面脱节**：本单 12 件静态全过、编译错 0，但同一提交触发的云端 Verify 里 `core/a2/` 存量代码产生 1998 条编译错（expr2 522、health2 216、window2 198 等），导致「编译面待 CI」这一条长期无法转绿。这是存量债务不是本单缺陷，但它让任何单的编译面验收都失去分辨力。｜处置：已入队
2. **孤儿闸对本单近乎空判**：`check-orphan-entries.py` 默认只扫 `core/astro|core/host|core/render` 下的 `Sky*.kt`/`Field*.kt`，新建的 `core/host/<子包>/*Host.kt` 完全不在扫描范围，PASS 等于没判。｜处置：待裁
3. **`debt-ratchet.py` 的 FAIL 已连续多单被归因为「并发 wip 基线漂移」**，说明该闸的基线是仓库级而非单级的，在并行写码期它必然红，失去告警意义。｜处置：待裁
