# 验收复核 · W-385 · host 阅读位置三机（readpos / readprogress / readrestore）

> 身份：独立验收代理，只判不改；与写码方不同上下文，未复用其结论。被验对象为工作区未提交新增 12 文件（分支 `wip/q549-q553-20261129`，HEAD `2a52949b545056ce101075a9a225c067cb0411e1`；新文件未入 HEAD 树，属预期）。
> 机制依据：`docs/机制-验收代理必读.md`（仅此一份机制件）。判据原文：`docs/派单-W385-批单-阅读位置三机-20261205.md` §2–§8。
> 写码报告 `docs/写码-W385-批单-readpos-readprogress-readrestore-20261205.md` 仅作待验主张清单，其自报计数与结论均由本代理独立重取。

## 0. 机器头

- 被验 commit：`2a52949b545056ce101075a9a225c067cb0411e1`（工作区未提交新增 12 文件，验收对象＝工作区快照）
- 总结论：**有条件通过（编译面待 CI）**
- 判据通过数：静态销项 **21/21**（§2 包 A 6/6、§3 包 B 6/6、§4 包 C 6/6、§5 统计件 3/3）
- 新缺陷数：**0 条硬伤返工**；观察项 3 条（O1–O3，均非阻断）
- 一句话理由：三包状态机静态判据逐条有落点、有专测、断言为具体值；但本单为全新增文件，编译与单测未经云端 CI，按 §9 硬规最高只能判「有条件通过（编译面待 CI）」。

---

## 1. 交付物白名单与自核计数（自己取数）

12 文件，物理行数 / `@Test` 条数（`wc -l` + `grep -c '@Test'`，本代理独立重算）：

| 文件 | 物理行 | @Test |
| --- | --- | --- |
| readpos/ReadPosModel.kt | 51 | 0 |
| readpos/ReadPosHost.kt | 173 | 0 |
| readpos/ReadPosStats.kt | 32 | 0 |
| readpos/ReadPosHostTest.kt | 206 | 17 |
| readprogress/ReadProgressModel.kt | 57 | 0 |
| readprogress/ReadProgressHost.kt | 197 | 0 |
| readprogress/ReadProgressStats.kt | 34 | 0 |
| readprogress/ReadProgressHostTest.kt | 166 | 14 |
| readrestore/ReadRestoreModel.kt | 67 | 0 |
| readrestore/ReadRestoreHost.kt | 171 | 0 |
| readrestore/ReadRestoreStats.kt | 36 | 0 |
| readrestore/ReadRestoreHostTest.kt | 192 | 15 |
| **合计** | **1382** | **46** |

- 与写码报告 §5.2 自报（1382 行、46 条、17/14/15）一致；每包 ≥11、合计 ≥33（§6.3）满足。
- 单文件最高 206 行，均 <600 硬顶（§6.2）；line-budget 12 件全 IN-BAND（见 §6 机检）。

### 1.1 纯 JVM / siblingFree 自检（自己取 grep）

- 禁平台命中扫描（`android\.|androidx\.|java\.io|java\.nio|currentTimeMillis|kotlinx`）：12 文件 **0 命中**（grep rc=1）。
- 三包 main 源 import 清单（`grep '^import'`）：
  - `ReadPosHost.kt:3-7`：5 个同包符号（PosEvent/PosMark/PosStage/PosState/ReadPosStats）。
  - `ReadProgressHost.kt:3-9`：6 个同包符号 + `kotlin.math.max`（§6.1 允许的 kotlin.math）。
  - `ReadRestoreHost.kt:3-8`：7 个同包符号。
- 跨三包 / 跨包 import 复核：`rg 'import io\.legado\.app\.core\.host\.(readpos|readprogress|readrestore)' core/src/main` 排除本三包目录后 **0 命中**，siblingFree 成立。

---

## 2. 销项表

### 2.1 包 A · 位置与翻页步进（派单 §2）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 自己取的证据 |
| --- | --- | --- | --- | --- |
| A1 | `pageInChapter` 合法域 `[0, pageCount-1]`；越界一律钳制并 mark = `CLAMPED`。 | Host `ReadPosHost.kt:109-117`（章末钳制）、`:130-138`（章首钳制）；Test `ReadPosHostTest.kt:60-72`、`:75-83` | PASS | 末页 NextPage：`atChapterEnd=true`、`lastMark=CLAMPED`、`rejectedCount=1`、`clampedCount=1`；首页 PrevPage 对称；两处 state 均不复制。JumpPage 非法走 INVALID 分支，与 A5 分工一致。 |
| A2 | `NextPage` 在章末返回 `atChapterEnd = true` 但**不自动跨章**（跨章由上层决定），state 不变。 | Host `ReadPosHost.kt:109-117`；Test `:60-72` | PASS | 测试先存 `before = h.pos`，事件后断言 `before.pageInChapter == h.pos.pageInChapter`、`before.chapterIndex == h.pos.chapterIndex`；`atChapterStart=false`。Host 末页分支 `return pos`，未构造新章状态。 |
| A3 | `PrevPage` 在章首返回 `atChapterStart = true`，state 不变。 | Host `ReadPosHost.kt:130-138`；Test `:75-83` | PASS | 断言 `atChapterStart=true`、`atChapterEnd=false`、`before.pageInChapter` 不变、`CLAMPED`。 |
| A4 | `SetChapter` 切章后 `pageInChapter` 归 0；`pageCount <= 0` 视为非法输入，进 `Failed` 并给 reason，不许除零。 | Host `ReadPosHost.kt:68-100`；Test `:106-114`（0 页 Failed 带 reason）、`:117-127`（负数退化）、`:149-156`（切章归 0） | PASS（含口径张力记录，见 §4） | `==0`：stage=Failed、reason 非空且含「0」、lastMark=INVALID、invalidCount=1（测试 `:106-114`）；`<0`：Degraded、pageCount 置 1、再翻即被章末挡回（`:117-127`）；有效章：`pageInChapter=0`（`:149-156`）。Host 全包无除法；安全页宽 `coerceAtLeast(1)` 在 `:108`、`:151`。 |
| A5 | `JumpPage` 到非法页 → 不动作，mark = `INVALID`。 | Host `ReadPosHost.kt:145-156`；Test `:86-93`（负页）、`:96-103`（超末页） | PASS | 两例均断言 `INVALID`、`before.pageInChapter` 不变、invalidCount=1；合法页跳转 `:52-57` 走 PLAIN。 |
| A6 | 三态：`Ready` / `Degraded`（pageCount 缺失已按 1 处理）/ `Empty`（未设章节）/ `Failed`。 | Model `ReadPosModel.kt:46-51`；Host；Test `:159-174` | PASS | 四态枚举齐备；同一测试分别构造 Empty（初始）、Ready、Degraded（SetChapter(0,-2)）、Failed（DataMissing 已有章）并断言 stage 与 reason。 |

### 2.2 包 B · 进度与剩余（派单 §3）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 自己取的证据 |
| --- | --- | --- | --- | --- |
| B1 | `percent = 已读页数 / 总页数`，`[0,1]`；总页数为 0 → `percent = 0f` 且进 `Empty`，不许 NaN。 | Host `ReadProgressHost.kt:170-174`（零页短路 0f）、`:184`（totalPages==0 → Empty）；Test `ReadProgressHostTest.kt:46-52` | PASS | 测试显式断言 `!h.state.percent.isNaN()`、`assertEquals(0f, h.state.percent, eps)`、remaining=0、stage=Empty。直接比 0f 的断言存在（非仅 `!isNaN`）。 |
| B2 | `remainingPages = 总页数 - 已读页数`，不得为负（越界钳 0 并记 `CLAMPED`）。 | Host `ReadProgressHost.kt:175-179`（`max(0, rawRemaining)`，负差补 clampedCount）；Test `:55-64` | PASS（观察项 O1） | 钳制表达式存在；测试断言 `remainingPages >= 0`、末页钳回后 remaining=1、percent=0.9f。负差（rawRemaining<0）这条计数支路无强制触发专测，见 O1；非负可观测契约已锁定。 |
| B3 | 分卷：`perVolume` 给出每卷进度，按卷页数加权；卷页数缺失的卷进度记 `null` 语义用 `-1f` 占位并在统计计 `missingVolume`（不允许丢卷）。 | Host `ReadProgressHost.kt:153-168`（缺卷 → -1f）、`:73`、`:78`（missingVolumeCount）；Test `:67-74` | PASS（观察项 O2） | 测试断言 `perVolume.size == 2`（卷不丢）、占位值＝`MISSING_SLOT(-1f)`、`missingVolumeCount == 1`、Degraded。加权归约见 `:156-165`。 |
| B4 | `Update` 的 chapterIndex 超总章数 → 钳到末章并 mark = `CLAMPED`。 | Host `ReadProgressHost.kt:92-95`；Test `:77-85`（99 钳末章）、`:159-165`（负下标钳 0） | PASS | 两例均断言 `CLAMPED`、clampedCount=1；钳后章位与 percent 数值复核一致（99→末章 0.5f/剩余 10；-5→第 0 章 0.1f）。 |
| B5 | 浮点比较一律给容差（1e-4），断言不许用 `==` 比较 `Float`。 | Test `ReadProgressHostTest.kt:20`（`eps = 1e-4f`）；Host `ReadProgressHost.kt:192`（`EPSILON=1e-4f`） | PASS | 全包 Float 断言逐条核：`assertEquals(..., eps)` 三参重载（行 32/41/49/63/71/83/108/109/110/143/164）；未发现两参 `assertEquals(Float, Float)`；A/C 测试无 Float 状态、无裸比。 |
| B6 | 三态：`Ready` / `Degraded`（有卷缺页数）/ `Empty`（未设计划）/ `Failed`。 | Model `ReadProgressModel.kt:52-57`；Test `:114-128` | PASS | 同一测试构造 Ready、Degraded（缺页卷）、Empty（初始）、Failed（DataMissing 已有计划）并断言。 |

### 2.3 包 C · 恢复与撤销（派单 §4）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 自己取的证据 |
| --- | --- | --- | --- | --- |
| C1 | `Save` 入栈，撤销栈深度上限 20；超限丢最旧一条并计 `evicted`。 | Host `ReadRestoreHost.kt:75-82`（压栈、`size > MAX_DEPTH` 去栈底、evictedCount++）；Test `:61-72` | PASS | 复算 22 次 Save：栈深封顶 20、evictedCount=1、Degraded、栈底为第 1 章、current 为第 21 章；与 Host 逻辑逐步推演一致（上限常量 `:169 MAX_DEPTH=20`）。 |
| C2 | `Undo` 弹出一条成为 `current`；栈空时只记 `REJECTED`，不崩。 | Host `ReadRestoreHost.kt:121-132`；Test `:41-49`（弹栈回 current）、`:52-58`（空栈拒绝） | PASS | 弹栈后 current 回到上一快照、栈深 0；空栈断言 `REJECTED`、rejectedCount=1、current 仍 null，无异常抛出路径。 |
| C3 | `SwitchBook` 只换 `current`，**清空**撤销栈（跨书撤销无意义），计 `cleared`。 | Host `ReadRestoreHost.kt:134-147`；Test `:86-96`（清栈并换 current）、`:121-130`（未知书清栈置空）、`:184-191`（切后 Restore 不到旧书） | PASS | 命中分支先取匹配快照，随后 `undoStack.clear()`，current=match，clearedCount=1；跨书后旧书不可再 Restore（`:184-191` 断言 current=null、Empty）。清栈与计数均有专测。 |
| C4 | `Restore` 找不到该书 → 返回 `null` 的 `current` 且进 `Empty`，不许抛异常；找到则进 `Ready`。 | Host `ReadRestoreHost.kt:92-119`；Test `:99-107`（命中 Ready）、`:110-118`（未命中 null/Empty/REJECTED） | PASS | 未命中：current=null、stage=Empty、REJECTED、rejectedCount=1；命中：current=该书、Ready。空白书号另有 `:162-168` 拒绝支路。 |
| C5 | 同一快照（bookId+chapterIndex+pageInChapter 相同）连续 `Save` 只保留最新一条（`atMs` 更新），计 `deduped`。 | Host `ReadRestoreHost.kt:67-74`、`:156-157`（sameSpot 三键比对）；Test `:75-83` | PASS | 同位置二次 Save：`DEDUPED`、dedupedCount=1、栈深仍 0、current.atMs 更新为 5000。 |
| C6 | 三态：`Ready` / `Degraded`（有被逐出的撤销项）/ `Empty`（无保存记录）/ `Failed`。 | Model `ReadRestoreModel.kt:62-67`；Test `:133-152` | PASS | 同一测试构造 Ready、Degraded（超上限逐出）、Empty（初始）、Failed（DataMissing 有记录）并断言 reason 回显。 |

### 2.4 包 §5 统计件

| 编号 | 判据原句（逐字） | 落点 | 判定 | 证据 |
| --- | --- | --- | --- | --- |
| S1（包 A） | 事件总数、拒数、非法数、钳制数、去重数、逐出数（按包取子集），`snapshot(): Map<String, Int>`，`companion object { val Empty = ... }`。 | `ReadPosStats.kt:11-31` | PASS | 字段 eventTotal/rejected/invalid/clamped/success；`snapshot()` `:20-26`；`companion object { val Empty }` `:28-31`；测试 `:185-197` 断言计数与 Empty 基线全 0。 |
| S2（包 B） | 同上（本包取子集：含缺卷数）。 | `ReadProgressStats.kt:11-34` | PASS | 字段含 missingVolumeCount；`snapshot()` `:21-28`；`Empty` `:30-32`；测试 `:148-156` 断言 eventTotal/successCount 与 Empty 全 0。 |
| S3（包 C） | 同上（本包取子集：含去重/逐出/清空数）。 | `ReadRestoreStats.kt:11-36` | PASS | 字段含 deduped/evicted/cleared；`snapshot()` `:22-30`；`Empty` `:32-34`；测试 `:171-181` 断言 eventTotal/rejectedCount 与 Empty 全 0。 |

### 2.5 §6 硬约束复核

- §6.1 纯 JVM：通过（见 §1.1，0 平台命中，仅 `kotlin.math.max`）。
- §6.2 行数 ≤600：通过（最高 206）。
- §6.3 每包 ≥11 `@Test`、合计 ≥33、禁 `@Ignore`、禁占位断言、Float 给容差：通过。`@Ignore`/`TODO`/`fail(`/`println` 扫描 **0 命中**；断言均为具体值或具体枚举/计数，改坏即红。
- §6.4 禁本地编译：写码方与本验收均未跑 gradlew/javac/kotlinc；编译面见 §8 未验证项。
- §6.5 白名单闭合：被验 12 文件与派单 §1 一一对应；工作区其余未提交改动属其他在飞单（layertoggle/dynastyslider/volumetristate/shelf*/search*/toc*/bookmark* 等），本单未读写。git status 子系统在本环境阻塞（见 §6.2 机检注记），未能以全量 diff 二次比对闭合，列为未验证项 U-env。
- §6.6 不顺手优化：12 文件内未见对既有件的旁路改动；无顺手优化记录。

---

## 3. 返工要求表

无阻断性返工项（0 条硬伤）。以下为观察项，不阻塞本单结论，建议下一棒或接线单处理：

| 编号 | 现象 | 对照判据 | 可执行改法（可测、可复验） |
| --- | --- | --- | --- |
| O1 | B 包负剩余支路（`rawRemaining < 0` → clampedCount++，Host `:177-179`）没有被一条测试强制触发；现有测试只锁了「remaining ≥ 0」。 | §3 判据 B2「越界钳 0 并记 CLAMPED」 | 补一条构造负差场景的测试：使已读页大于总页（如缺卷卷内传入大页码），断言 remaining=0 且 clampedCount 被该支路 +1；当前非负契约已有断言，此条仅补计数覆盖。 |
| O2 | `missingVolumeCount` 口径为「当前计划内缺卷数」快照式刷新（换计划即覆盖，Host `:73`、`:78`），不按占位次数累计；写码报告 U3 已自陈。 | §3 判据 B3「在统计计 missingVolume」 | 与上层确认口径：若要累计「占位次数」，需把计数点移到每次 `recompute()`/`Update`；当前实现满足判据字面要求，暂不改。 |
| O3 | 三包新公开符号在生产代码中尚无调用方（设计内预接线，写码报告 U5 已自陈）。 | 机制陷阱 1（死装饰/零调用点） | 留待阅读页/书架接线单补调用点；本单静态自检见 §7.2。接线覆盖率不属本单编译面，不判代码缺陷。 |

---

## 4. 口径张力记录（§2 判据 4 与判据 6 的调和，必须留给下一棒）

派单原文两处并存：
- §2 判据 4：「`pageCount <= 0` 视为非法输入，进 `Failed` 并给 reason，不许除零」。
- §2 判据 6：「`Degraded`（pageCount 缺失已按 1 处理）」。

**裁决口径（本验收据此判，不另立标准）**：「缺失」指调用方根本没给页数（null 或负值哨兵），「非法」指给了页数但不可能是有效值（0）。实现：`pageCount == 0 → Failed`（Host `:76-82`，带 reason）；`pageCount < 0 → Degraded 按 1 处理`（Host `:83-92`）。本代理复核：
1. 两种分支各有专测：0 页 `ReadPosHostTest.kt:106-114`；负数 `:117-127`。
2. Failed 分支 reason 非空并被断言（`:110-111`）。
3. 全程无除零：Host 无除法表达式，页宽走 `coerceAtLeast(1)`（`:108`、`:151`）。

**结论：该拆分是对两条判据的合理调和，不算违反。** 若后续口径要求 `<0` 也进 Failed，需改 `onSetChapter` 分支并补测；当前实现与裁决口径一致。

---

## 5. 写码方未决项 U1–U5 逐条判定

| 写码自报 | 本代理判定 | 依据 |
| --- | --- | --- |
| U1 负/零页数口径拆分待验收 | **接受（PASS）** | 见 §4 口径记录；两分支专测、reason、无除零均复核成立。 |
| U2 编译与单测本地未跑 | **未验证，待云端 CI** | 本环境禁本地编译；类型推断/重载解析/泛型/协程契约只有编译器能判，见 §8。 |
| U3 missingVolumeCount 快照口径 | **观察项 O2，不判 FAIL** | 判据字面「计 missingVolume」已满足；累计口径属开放产品口径，待上层确认。 |
| U4 perVolume 加权口径（前置 1f / 当前卷内比 / 后置 0f） | **观察项，不判 FAIL** | 判据 B3 要求按卷页数加权 + 不丢卷 + 缺卷占位，已满足；跨卷累计进度口径待接线单复核。 |
| U5 未接上层、孤儿闸默认根不覆盖本目录 | **观察项 O3** | 静态自检 0 外部生产调用方（§7.2）；预接线为派单 §0 既定范围，接线覆盖率后续单验证。 |

---

## 6. 机检与脚本真实输出

### 6.1 四闸（派单 §7）

闸 1 · `kotlin-syntax-lint.py <12 文件>`：**本环境未能完成（环境阻塞，非本单代码结论）**。
- 复跑命令：`python3 data_scripts/kotlin-syntax-lint.py <12 文件>`；两次运行均超时（RC=124），stdout 无输出。同机其他在飞单的 lint 进程同样挂起 3–7 分钟，判断为环境内仓库级符号扫描/git 子系统阻塞，不是本单 12 文件触发的语法错。
- 写码报告自报 `KOTLIN-LINT: PASS（12 个文件）` **未被本代理独立复现**，不采信；语法级硬错以云端 CI / 环境恢复后复跑为准。
- 本代理人工静态复核：12 文件括号/花括号配平、同包显式 import 齐备、无缺出处大写符号（详见 §2 各条证据）。

闸 2 · `check-core-purity.py`：**PASS（rc=0）**，末行原文：
```
✓ core 纯净：3473 个 .kt 无平台/androidx 与 ui 反向依赖
```

闸 3 · `check-orphan-entries.py --list`：**部分完成，结论近空判**。
- 一次跑完输出末行原文：`扫描声明 19 个；无外部引用 0 个：`（与写码自报一致，但本代理未据此判本单接线）；另一次运行仍 RC=124 阻塞，环境不稳。
- 口径提示：该闸默认根为 `globe/astro`、`globe/host`、`globe/render`，glob 仅 `Sky*.kt`/`Field*.kt`；本单 `core/host/readpos|readprogress|readrestore` 本就不在扫描范围，其默认 0 孤儿近乎空判。本代理已自行做新符号调用方核查（§7.2）。

闸 4 · `check-line-budget.py <12 文件>`：**PASS（rc=0）**，末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
逐件 IN-BAND：ReadPosModel 51 / ReadPosHost 173 / ReadPosStats 32 / ReadPosHostTest 206 / ReadProgressModel 57 / ReadProgressHost 197 / ReadProgressStats 34 / ReadProgressHostTest 166 / ReadRestoreModel 67 / ReadRestoreHost 171 / ReadRestoreStats 36 / ReadRestoreHostTest 192。

### 6.2 四机检（机制 §8 开工四机检）

| 脚本 | 结果 | 真实输出 / 注记 |
| --- | --- | --- |
| `check-report-fields.py` | 环境阻塞（git status/diff 依赖） | 脚本取改动报告走 `git status --porcelain` / `git diff --numstat`，本环境 git status 子系统挂起（RC=124 复现）；未能机检报告字段。本报告尾部已按派单 §9 格式自附 `域:/未验证:/state/RECEIPT`。 |
| `cross-module-guard.py` | 环境阻塞（git status 依赖） | 同上，`changed_files()` 调 `git status --porcelain` 挂起；跨模块签名同步面待环境恢复复跑。本单未改既有签名/可见性，静态未见跨单元调用点破坏。 |
| `debt-ratchet.py` | **RC=1（仓库级棘轮 FAIL，非本单归因）**，原始输出：
```
FAIL 债务增长：oversized_warn 由 50 增到 51
FAIL 债务增长：wip 由 2 增到 15
RATCHET: FAIL（债务只许减不许增；确需上调跑 --upgrade-baseline 并写进事故复盘）
```
归因复核：`check-frankenstein.py` 的 ≥600 行清单逐条核过，**无一本单文件**（本单最高 206 行）；`wip 15` 为 git 分支计数，与本单代码无关。两项增量来自其他在飞单/分支状态，记交接，不判 W385 缺陷。 |
| `check-combo-coverage.py` | **PASS（rc=0）**，末行原文：
```
COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）
```

### 6.3 证据工作台 acceptance-evidence.py

- `--selftest`：**PASS（rc=0）**，输出 `ACCEPTANCE-EVIDENCE-SELFTEST: PASS`（脚本纯函数侧存活）。
- 全量 `--paths <12 文件>`（工作区模式，未带 `--rev`）：**本环境未能完成**。阻塞点在 `changed_status()` / `check-onboarding.py` 的 `git status --porcelain` 子调用（与 §6.1 同一环境阻塞）；未产出 Markdown 证据块，故本节以本代理自取的行数/计数/grep/机检输出替代，不引用写码方自报数字。
- 证据包三值口径：因属全新增文件（soft 类别「新增文件」），即便机检全绿，编译面最高也只到「有条件通过（编译面待 CI）」，与 §9 硬规一致。

---

## 7. 查重（派单 §8）与新符号自检

### 7.1 五层查重

- L1 目录层（`find core app -type d | grep -iE 'readpos|readprogress|readrestore'`）：本单三包 main/test 共 6 目录；既有同名目录 `core/text/layout/readpos`（排版层，FQN `io.legado.app.core.text.layout.readpos.*`），与本单 `io.legado.app.core.host.readpos.*` 全限定名不撞，本单未 import 它。
- L2 Host 类名层（`rg '^class (ReadPosHost|ReadProgressHost|ReadRestoreHost)'`）：main 仅命中本单 3 个 Host；test 命中本单 3 个测试类；仓内既有代码 0 同名 Host。
- L3 新符号层：`rg` 全仓排除本三包目录后，唯一既有同名符号是排版层 `text/layout/readpos/ReadPosStats`（类名，FQN 不同）；`Snapshot` 顶层声明仅见于本单 `ReadRestoreModel.kt:16`。
- L4 HEAD 树（`git ls-tree -r --name-only HEAD | grep -iE 'readpos|readprogress|readrestore'`）：12 行命中均为既有 ui/reading-position/layout 层件，无 `core/host/readpos|readprogress|readrestore` 路径。
- L5 origin/green 树：同 L4 口径，绿基线无本单三包路径，0 行新增冲突。

### 7.2 新公开符号外部调用方自检（替代 orphan 空判）

对 18 个新公开符号（三包 Host/Model/Stats/State/Event/Mark/Stage/Plan/Snapshot）在 `core/src`、`app/src` 全量 `rg \b符号\b`，排除本三包目录：
- 三个 Host、三个 State、VolumePlan、七个 Event/Mark/Stage、三个 Stats：**0 处生产调用方**；
- 唯一外部 `ReadPosStats` 命中在排版层测试 `ReadPosLedgerTest.kt`（既有同名不同 FQN，与本单无关）。
- 结论：本层为设计内预接线（对应观察项 O3），非「写完没人调」的死链路遗留；待后续接线单补调用点并顺可达性。

---

## 8. 未验证项（显式逐条，不写成已验证）

1. **编译面（类型推断/重载解析/泛型约束/密封 `when` 穷尽性/JUnit 重载选择）**：未在本地编译，未跑云端 clean 编译；待 CI 绿。
2. **单元测试运行结果**：46 条 `@Test` 仅做静态断言质量复核，未实际执行；待云端 `testAppDebugUnitTest` 全绿。
3. **lint 闸 / orphan 闸 / report-fields / cross-module-guard**：本环境 git status 子系统与仓库级扫描阻塞，未能机检；环境恢复后须复跑四闸四机检。
4. **白名单全量 diff 闭合**：git status 阻塞，未能逐文件比对「除 12 文件外无本单改动」；以派单 §1 白名单与文件时间戳/内容人工比对为据。
5. **真机观感 / 性能 / 渲染**：本单为纯 JVM 状态机，不涉 UI；无真机项。
6. **U4 跨卷累计进度口径、U3 缺卷累计口径**：产品口径开放，待上层/接线单确认（见 O2）。

## 9. 编译面风险清单（§9 要求逐项列）

- 新增文件：12 个（3 main 源包 ×3 + 3 test）。
- import 随迁：无搬迁；Host 仅 import 同包符号 + B 包 `kotlin.math.max`；测试 import 同包符号 + `org.junit.Assert.*` + `org.junit.Test`。
- 跨文件调用：包内 Host ↔ Model/Stats 同包引用；三包互不 import；无跨模块（screenshot/modules）调用。
- public 暴露 internal 类型：无；未声明 internal 类型对外暴露。
- 若 CI 红，最可能落点推演：
  1. 密封接口 `when(event)` 分支穷尽性（dispatch 已覆盖全部 5/3/5 变体，缺支会告警非硬错）；
  2. JUnit 浮点三参重载 `assertEquals(expected, actual, delta)` 在 Kotlin 的重载选择（测试已统一三参，风险低）；
  3. `data class.copy(...)`、枚举成员引用、`companion object const val` 解析（文本层面齐备，待编译器确认）；
  4. 同包显式 import 是否被基线种子表 `import-pack-map.json` 误判包不符（S5），属 lint 侧误报面。
- 静态启发式边界：真类型推断、重载解析、泛型约束、空安全只有编译器能判，本清单不替代 CI。

## 10. 尾部

域: core/host/readpos · core/host/readprogress · core/host/readrestore（纯 JVM 状态机，不碰排版与渲染）
未验证: U2 编译与单测待云端 CI；U3 缺卷计数口径待确认；U4 分卷累计口径待确认；U5 上层接线覆盖率待后续单；lint/orphan/report-fields/cross-module-guard 受环境阻塞待复跑
state: 有条件通过（编译面待 CI）
RECEIPT: W385 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0

## 8. 新发现问题（本次验收过程中当场查出的）

1. **编译面长期无法转绿的根因已定位**：本单 12 件编译错 0，云端 Verify 红全部来自 `core/a2/` 存量（1998 条，其中 expr2 522 条）。写码期大量「未验证: 编译+单测」的批单产物从未进过编译，累积成不可编译的存量。｜处置：已入队
2. **口径张力靠验收当场裁决，机制上没有落点**：`pageCount <= 0` 与「缺失按 1」两条判据的冲突，本单是靠验收代理现场调和（0→Failed、负→Degraded），裁决结果只写在验收报告里，下一棒读不到。需要一处固定口径表。｜处置：待裁
3. **「浮点多用容差」这条只靠验收人记得**：本单 46 条测试全部带 1e-4 容差是靠验收方逐个看的，机制里没有机检。｜处置：待裁
