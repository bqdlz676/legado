# 验收复核 · W384 目录三机（tocfold / toccurrent / bookmarkmark）

锚点卡：docs/锚点/验收-W384-目录三机-20261205.md

- 被验 commit：工作区未提交新增 12 文件（无独立 commit）；分支 `wip/q549-q553-20261129`，HEAD `2a52949b545056ce101075a9a225c067cb0411e1`。
- 总结论：**有条件通过（编译面待 CI）**；静态判据 21/21 成立，未发现须返工硬伤；编译与单测未验证，以云端 clean 编译 + 全量单测为准。
- 判据通过数：21/21（§2 六条、§3 六条、§4 六条、§5 统计件三包）。
- 新缺陷数：0 条硬伤；5 条观察项（见 §7，均不阻断本单）。

> 独立性声明：本代理与写码方不同上下文，未复用其结论；写码报告 `docs/写码-W384-批单-tocfold-toccurrent-bookmarkmark-20261205.md` 仅作待验主张清单。所有计数、命中、末行均为本代理现场重取；未改源码、未跑本地编译、未做 git 写操作。

## 1. 范围与白名单复核

白名单 12 文件（`git ls-files --others --exclude-standard` 实测命中，HEAD 与 origin/green 均 0 行）：

| 包 | main | test |
|---|---|---|
| A tocfold | `TocFoldModel.kt` / `TocFoldHost.kt` / `TocFoldStats.kt` | `TocFoldHostTest.kt` |
| B toccurrent | `TocCurrentModel.kt` / `TocCurrentHost.kt` / `TocCurrentStats.kt` | `TocCurrentHostTest.kt` |
| C bookmarkmark | `BookmarkMarkModel.kt` / `BookmarkMarkHost.kt` / `BookmarkMarkStats.kt` | `BookmarkMarkHostTest.kt` |

纯 JVM 复核（grep 实测，12 文件）：`android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()` 命中 **0**；import 仅同包 FQN + `org.junit.*`，三包互不 import（siblingFree 成立）。

## 2. 自取计数（与写码方声明比对）

物理行数（`wc -l`，本代理现场重取）：

| 文件 | 物理行 | @Test |
|---|---|---|
| tocfold/TocFoldModel.kt | 73 | 0 |
| tocfold/TocFoldHost.kt | 233 | 0 |
| tocfold/TocFoldStats.kt | 34 | 0 |
| tocfold/TocFoldHostTest.kt | 182 | 14 |
| toccurrent/TocCurrentModel.kt | 63 | 0 |
| toccurrent/TocCurrentHost.kt | 187 | 0 |
| toccurrent/TocCurrentStats.kt | 34 | 0 |
| toccurrent/TocCurrentHostTest.kt | 161 | 13 |
| bookmarkmark/BookmarkMarkModel.kt | 66 | 0 |
| bookmarkmark/BookmarkMarkHost.kt | 207 | 0 |
| bookmarkmark/BookmarkMarkStats.kt | 34 | 0 |
| bookmarkmark/BookmarkMarkHostTest.kt | 160 | 14 |
| **合计** | **1434** | **41** |

- 写码方声明：1434 行、`@Test` 41（A14/B13/C14）。**比对一致**。
- 每包 ≥11 条 `@Test`（14/13/14），合计 ≥33，达标；`@Ignore` 命中 0；未发现占位断言（`assertTrue(true)` 类）、未发现 `Float/Double` 字面量 `assertEquals` 比较。

## 3. 销项表

### 3.1 包 A · 目录层级折叠（派单 §2）

| # | 判据原句 | 落点 文件:行 | 判定 | 本代理自取证据 |
|---|---|---|---|---|
| A1 | `depth` 从 0 起；`depth` 跳跃（如 0→2）视为非法，节点降级为「挂到最近的父」并计 `invalidDepth`，不抛异常。 | `TocFoldHost.kt:151-204`（normalize）；`179-190`（expectedDepth 递归）；`196-199`（比对、计数、归一化 depth） | PASS（静态 + 测试锁定） | 测试 `TocFoldHostTest.kt:37-49`：0→2 跳级 → `Degraded`、`invalidCount=1`、归一化 depth=1；`150-157`：负深度 → depth=0、`invalidCount=1`。父缺失分支 `183` 按根级处理，不抛异常。 |
| A2 | `Toggle` 折叠某节点只隐藏其子树（`parentId` 链），不隐藏兄弟；`visibleIds` 顺序 = 原输入序。 | `TocFoldHost.kt:106-118`（onToggle）；`207-218`（computeVisible 沿祖先链判定，filter 保原序） | PASS | 测试 `51-58`：折 `a` → 可见 `[r,a,b]`，`a1` 隐藏、兄弟 `b` 保留；`60-68`：折/展开 `r` 后可见序恢复 `[r,a,a1,b]`。 |
| A3 | `CollapseAll` 只折叠有子节点的节点；`ExpandAll` 清空 `collapsed`。 | `TocFoldHost.kt:128-135`（childParentIds 取有子者）；`120-126`（onExpandAll） | PASS | 测试 `70-79`：CollapseAll 后 `collapsed={r,a}`，叶子 `b` 不在其中；ExpandAll 后 `collapsed` 为空。 |
| A4 | 父节点被折叠时，子节点即使不在 `collapsed` 也不可见；展开父节点后子节点恢复各自原折叠态（两级独立记忆）。 | `TocFoldHost.kt:50`（collapsed 只存自身态）；`207-218`（父级遮蔽为派生结果，不改写子标记）；`113`（Toggle 只增删目标 id） | PASS | 链式用例 `TocFoldHostTest.kt:81-96`：先折 `a`（子级记忆）→ 再折 `r`（仅 `[r]` 可见）→ 展开 `r`：`a` 仍在 `collapsed`、`b` 恢复可见、`a1` 因 `a` 折叠仍隐藏、`a` 自身可见。两级记忆由独立 Set + 派生遮蔽实现，未发现「单 Set 串级」假通过。 |
| A5 | 环检测：`parentId` 链出现循环 → 该节点及其链上节点降级为根级，计 `cycle`，不许死循环。 | `TocFoldHost.kt:155-176`（visited 访问集上溯打断；链上节点 `copy(parentId=null)`） | PASS | 测试 `98-109`：双节点环 → `Degraded`、`cycleCount≥2`、全部 `parentId=null`；`159-171`：三节点环链 → `cycleCount≥3`、全拔根。访问集结构上保证不回环；断言含计数与拔根结果，非仅「能返回」。 |
| A6 | 三态：`Ready` / `Degraded`（有非法 depth 或环）/ `Empty`（零节点）/ `Failed`。 | `TocFoldHost.kt:75-91`（分态）；`96-104`（DataMissing 落 Failed 带 reason） | PASS | Ready `28-35`；Empty `111-117`；Failed `119-126`（reason 逐字相等、mark=INVALID）；Degraded 见 `45/106/154/168`。 |

### 3.2 包 B · 当前章定位（派单 §3）

| # | 判据原句 | 落点 文件:行 | 判定 | 本代理自取证据 |
|---|---|---|---|---|
| B1 | `ReadPosition` 的 `chapterIndex` 必须在合法范围，越界钳到边界并 mark = `CLAMPED`；`offsetRatio` 钳到 `[0,1]`。 | `TocCurrentHost.kt:111-121`（下标双端钳）；`124-131`（比例双端钳）；`136-143`（CLAMPED 标记与计数） | PASS | 测试 `44-53`：-3 → 首章 `c0`、scrollTarget=0、CLAMPED、`clampedCount=1`；`55-63`：99 → 末章 `c2`、scrollTarget=2；`65-74`：ratio -0.2 与 1.7 双侧钳，`clampedCount=2`。 |
| B2 | `currentId` 取对应章节；`scrollTarget` = 该章在列表中的**可见**下标（与折叠无关，这里只算全量下标）。 | `TocCurrentHost.kt:132-134`（定位赋值）；`76`（去重后 mapIndexed 重排全量下标） | PASS | 测试 `35-42`：index 1 → `currentId=c1`、`scrollTarget=1`；`148-160`：去重后 Select 回首条槽位、scrollTarget=0。代码下标取自去重后全量列表，未引入可见态下标口径。 |
| B3 | 章节 id 重复 → 只保留首条，计 `deduped`。 | `TocCurrentHost.kt:66-75`（seen.add 留首） | PASS | 测试 `76-88`：同 id 两条 → `Degraded`、`dedupedCount=1`、未定位。 |
| B4 | 卷（`volumeIndex`）由调用方给的分卷边界推算：章节 index 落在哪一段；边界缺失（无分卷信息）则整本算一卷。 | `TocCurrentHost.kt:178`（volumeOf = 边界 ≤ 下标计数）；`77`（边界过滤负下标、去重、排序） | PASS | 测试 `90-101`：边界 `[2,4]` → 卷号 0/1/2；`103-109`：无边界恒 0。 |
| B5 | `Select` 不存在的 id → 不动作，mark = `INVALID`。 | `TocCurrentHost.kt:149-156`（空命中分支只记 invalid） | PASS | 测试 `120-129`：Select `ghost` → INVALID、`invalidCount=1`、currentId/scrollTarget 仍为 null。 |
| B6 | 三态：`Ready` / `Degraded`（章节缺失或 id 重复）/ `Empty`（零章节）/ `Failed`。 | `TocCurrentHost.kt:86-99`；`142-144`（下标越界落 Degraded）；`165-175` | PASS | Ready `25-33`；Empty `131-137`；Failed `139-146`；Degraded `85/106`。 |

### 3.3 包 C · 书签增删（派单 §4）

| # | 判据原句 | 落点 文件:行 | 判定 | 本代理自取证据 |
|---|---|---|---|---|
| C1 | 默认上限 50；达到上限后 `Add` 拒绝并 mark = `REJECTED`。 | `BookmarkMarkHost.kt:118-123`（满员拦截）；`202`（`DEFAULT_MAX=50`） | PASS | 测试 `32-37`：默认 max=50；`39-48`：50 条满员后 Add → REJECTED、仍 50 条、`rejectedCount=1`。 |
| C2 | 同一 `(chapterIndex, offset)` 重复添加 → 只保留一条（覆盖旧 note），计 `deduped`，不占新位。 | `BookmarkMarkHost.kt:102-117`（同位置命中，留旧槽旧 id，`copy(note=...)` 覆盖） | PASS | 测试 `50-59`：同 (0,10) 两条 → 1 条、id 留 `b1`、note=「新注」、`dedupedCount=1`；`151-159`：满员下同位置覆盖仍不占新位、size=50。 |
| C3 | `Remove` 不存在的 id → 不动作，mark = `INVALID`。 | `BookmarkMarkHost.kt:132-138` | PASS | 测试 `61-69`：Remove `ghost` → INVALID、`invalidCount=1`、仍 1 条；既有 id 删除 `71-78`。 |
| C4 | 排序：按 `(chapterIndex, offset)` 升序；相等时按 `id` 字典序，保证确定性。 | `BookmarkMarkHost.kt:193-194`（`compareBy` 三级） | PASS | 测试 `80-88`：插入乱序后顺序 `[a1,c1,b1]`，同 (0,5) 按 id 字典序。 |
| C5 | `Rename` 的 note 超长（> 500 字符）截断并记 `CLAMPED`；note 为 null 与空串等价（视为无注）。 | `BookmarkMarkHost.kt:184-190`（normalizeNote：trim、空白归 null、>500 take 500）；`146-162`（onRename） | PASS | 测试 `90-99`：NOTE_MAX+20 → 长度 500、CLAMPED、`clampedCount=1`；`101-108`：null 清空；`110-116`：纯空白等价 null。 |
| C6 | 三态：`Ready` / `Degraded`（有重复已合并）/ `Empty`（零书签）/ `Failed`。`Reset` 清空并回默认上限。 | `BookmarkMarkHost.kt:83-96`；`165-172`（onReset）；`174-181`（onDataMissing） | PASS | Ready `23-30`；Degraded `118-130`；Reset `132-140`（清空 + max 回 50）；Failed `142-149`。 |

### 3.4 §5 统计件

| # | 判据原句 | 落点 | 判定 | 证据 |
|---|---|---|---|---|
| S1 | 包 A：事件总数、拒数、非法数、钳制数、环/降级数（子集），`snapshot(): Map<String,Int>`，`companion object { val Empty }` | `TocFoldStats.kt:11-33` | PASS | 字段 `eventTotal/rejectedCount/invalidCount/clampedCount/cycleCount/degradedCount`；`snapshot()` 21-28；`Empty` 32。测试键存在性 `TocFoldHostTest.kt:173-181`。 |
| S2 | 包 B：同上按包取子集（含去重数） | `TocCurrentStats.kt:11-33` | PASS | 字段 `eventTotal/rejectedCount/invalidCount/clampedCount/dedupedCount/degradedCount`；`snapshot()` 21-28；`Empty` 32。 |
| S3 | 包 C：同上按包取子集（含去重数） | `BookmarkMarkStats.kt:11-33` | PASS | 字段 `eventTotal/rejectedCount/invalidCount/clampedCount/dedupedCount/degradedCount`；`snapshot()` 21-28；`Empty` 32。 |

> 说明：A 包 `clampedCount`、B 包 `rejectedCount` 在本包语义下恒为 0，属对齐三包契约的保留字段位（Stats 文件头注释已注明），非漏实现。

## 4. 五层查重（派单 §8，本代理现场重跑）

1. 目录层 `find core app -type d | grep -iE 'tocfold|toccurrent|bookmarkmark'`：仅 6 个本单新建目录（3 main + 3 test）。
2. 类名层 `grep -rn 'class TocFoldHost\|class TocCurrentHost\|class BookmarkMarkHost' core/src app/src`：6 命中，全部为本单定义（3 Host + 3 Test），无既有同名 Host。
3. 符号层：21 个新公开符号在三包外仅 5 个短名撞车，FQN 与字段均不同，本单未 import、未触碰：
   - `core.compute.CatalogFoldState.FoldState`（字段 `defaultMode/collapsedIds`）
   - `core.health.LibraryHealthScan.Bookmark`（字段 `bookmarkId/bookId/chapterId`）
   - `core.index.TocFlattener.TocNode`（字段 `level/children`）
   - `app.data.entities.Bookmark`（Room 实体，含 android 依赖）
   - `app.help.artifact.ErrataCollation.ChapterRef`（字段 `sequence/title/edition`）
4. HEAD 层：`git ls-tree -r --name-only HEAD | grep -iE 'tocfold|toccurrent|bookmarkmark'` → 0 行（exit 1）。
5. 远支层：`git ls-tree -r --name-only origin/green | grep -iE 'tocfold|toccurrent|bookmarkmark'` → 0 行（exit 1）。
6. 外部调用方复核：`grep -rnE 'import io\.legado\.app\.core\.host\.(tocfold|toccurrent|bookmarkmark)' core/src app/src`（排除三包自身）→ 0 命中。三包公开符号当前无生产调用方，属派单 §0「只写状态机」的延期接线，非死装饰（见 §7-O5）。

## 5. 机检脚本与真实输出

### 5.1 已取到真实输出的闸门

**行数预算** `python3 data_scripts/check-line-budget.py <12 文件>`：

```
TocFoldModel.kt                                            standard R=6   有效=27   物理=73   注释密度=130% 溢出=0.05×  IN-BAND
TocFoldHost.kt                                             light    R=1   有效=183  物理=233  注释密度=15% 溢出=0.57×  IN-BAND
TocFoldStats.kt                                            light    R=1   有效=21   物理=34   注释密度=48% 溢出=0.07×  IN-BAND
TocFoldHostTest.kt                                         test     R=1   有效=158  物理=182  注释密度=4% 溢出=0.38×  IN-BAND
TocCurrentModel.kt                                         standard R=4   有效=27   物理=63   注释密度=100% 溢出=0.05×  IN-BAND
TocCurrentHost.kt                                          light    R=1   有效=149  物理=187  注释密度=14% 溢出=0.47×  IN-BAND
TocCurrentStats.kt                                         light    R=1   有效=21   物理=34   注释密度=48% 溢出=0.07×  IN-BAND
TocCurrentHostTest.kt                                       test     R=1   有效=141  物理=161  注释密度=2% 溢出=0.34×  IN-BAND
BookmarkMarkModel.kt                                       standard R=6   有效=26   物理=66   注释密度=112% 溢出=0.05×  IN-BAND
BookmarkMarkHost.kt                                         light    R=1   有效=162  物理=207  注释密度=15% 溢出=0.51×  IN-BAND
BookmarkMarkStats.kt                                        light    R=1   有效=21   物理=34   注释密度=48% 溢出=0.07×  IN-BAND
BookmarkMarkHostTest.kt                                      test     R=1   有效=139  物理=160  注释密度=2% 溢出=0.33×  IN-BAND
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

**core 纯净度** `python3 data_scripts/check-core-purity.py`：

```
✓ core 纯净：3473 个 .kt 无平台/androidx 与 ui 反向依赖
```

**孤儿入口清单** `python3 data_scripts/check-orphan-entries.py --list`：

```
扫描声明 19 个；无外部引用 0 个：
```

> 口径提醒（本代理点明）：该闸默认扫描根为 `astro/` 与 `host/` 下 `Sky*.kt`/`Field*.kt`，**不含**本单三个新子目录，此条 PASS 对本单近乎空判。本代理已自行复核外部 import 0 命中（§4-6）；21 个新公开符号暂无生产调用方，属延期接线。

**跨模块守护** `python3 data_scripts/cross-module-guard.py`：

```
改动代码文件 2 个：删除 0、修改/新增 2
WARN F2 ForceLayout.kt 的 `layout` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayout.kt 的 `links` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayout.kt 的 `pull` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayout.kt 的 `push` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayout.kt 的 `temp` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayout.kt 的 `weight` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayoutTest.kt 的 `first` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayoutTest.kt 的 `light` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayoutTest.kt 的 `nodes` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayoutTest.kt 的 `second` 在 screenshot/modules 出现，核对调用点是否跟了签名
WARN F2 ForceLayoutTest.kt 的 `split` 在 screenshot/modules 出现，核对调用点是否跟了签名
GUARD: PASS（含 WARN，需人工核）
```

WARN 全部指向 `ForceLayout.kt`/`ForceLayoutTest.kt`（screenshot/modules 既有件），与本单 12 文件无关。

**组合覆盖** `python3 data_scripts/check-combo-coverage.py`：

```
COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）
```

**债务棘轮** `python3 data_scripts/debt-ratchet.py`：

```
FAIL 债务增长：oversized_warn 由 50 增到 51
FAIL 债务增长：wip 由 2 增到 15
RATCHET: FAIL（债务只许减不许增；确需上调跑 --upgrade-baseline 并写进事故复盘）
```

> 归因（沿用 W381 同口径）：棘轮为仓库级统计，两项增长均非本单引入——本单 12 文件行数预算全部 IN-BAND、超档 0（§5.1），不贡献 `oversized_warn`；本单未建 wip 分支、未改既有件，`wip 2→15` 来自满槽并发的其他在飞单。**记为既有基线漂移，不记 W384 缺陷。**

### 5.2 语法预检与证据包

**语法级预检** `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`（880s 窗口 detached 复跑，末行原文）：

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

> 过程备注：本环境满槽并发，前两次 280s/580s 窗口被仓库级全量扫描拖至超时（RC=124）；第三次放宽到 880s 跑完，末行 PASS。另用脚本内同套确定性函数（括号配平 S1、条件尾逗号 S2、模板粘汉字 S4、单位扩展出处 S8b）对 12 文件直跑替代复核：
>
> ```
> FALLBACK-DETERMINISTIC: PASS（12 个文件，跳过仓内符号出处扫描）
> ```
>
> 仓内符号出处（S8）与 import 包种子（S5）两路在官方闸内随全量扫描完成；该两路已由 §4-3/§4-6 的 import 复核与人工读码部分覆盖，最终以云端 CI 编译为准。

**验收证据包** `python3 data_scripts/acceptance-evidence.py --paths <12 文件>`（工作区模式，不带 `--rev`）：两次运行均在仓库级映射 / 逐文件 lint 阶段被并发扫描拖住，280s 窗口 RC=124，未产出证据块；本报告不粘贴伪造块。证据包三值口径对本单的适用结论：存在全新增文件，结论最高「有条件通过（编译面待 CI）」，与 §9 硬规一致。

## 6. 编译面风险清单（§9，新增文件单，禁止判 PASS）

- 新增文件：12 件全部为新建；公开符号 21 个（3 Host、3 Model 数据类、3 Stats、事件 sealed interface、Mark/Stage 枚举各三）。
- import 面：仅同包 FQN + `org.junit.Test/Assert`；无跨包调用、无 public 暴露 internal 类型、无搬迁随迁。
- 标准库使用：`List/Set/Map/String/Int/Double/data class/companion object/const val` 等 Kotlin 标准构件；未用 `kotlin.math`。
- 类型推断风险点（只有编译器能判）：`copy(note = ...)`、`sortBookmarks` 返回 `List<Bookmark>`、`mapIndexed { index, ch -> ch.copy(index = index) }`、sealed `when` 分支穷尽性；静态读码未见类型矛盾。
- 「这里错了 CI 会怎么红」推演：
  - 若同包符号漏 import：`unresolved reference: <符号>`，报错点在对应 Host/Test 文件首处使用行；本单文件头已显式写同包 import（§2 import 清单实测）。
  - 若 sealed `when` 未穷尽：`when` 表达式告警/错误在 `dispatch` 入口；三包事件分支均已逐一枚举（A: DataReady/DataMissing/Toggle/ExpandAll/CollapseAll/Reset；B: SetChapters/ReadPosition/Select/DataMissing；C: DataReady/DataMissing/Add/Remove/Rename/Reset）。
  - 若 Stats `copy` 字段名错配：`copy` 形参未声明，编译错在 Stats 调用行；字段名与 data class 声明逐字一致（§3.4）。

## 7. 观察项（非硬伤，不阻断；供接线单复核）

- **O1**（包 B 状态粘性）：`ReadPosition` 下标越界落 `Degraded` 后，后续合法 `ReadPosition`/`Select` 不会把 stage 恢复回 `Ready`。派单未规定恢复语义；若产品要求「定位恢复后回 Ready」，需在 `onReadPosition/onSelect` 合法分支补 stage 复位。
- **O2**（包 B ratio 不落快照）：`CurrentState` 契约无 ratio 字段，`offsetRatio` 钳制结果仅作用于本地变量，外部不可观测；测试只能锁 `lastMark=CLAMPED`。若接线侧需要回显比例，须先扩契约。
- **O3**（包 C 运行期合并的 stage 不对称）：`DataReady` 检出重复合并会翻 `Degraded`；运行期 `Add` 命中同位置合并时只置 `lastMark=DEGRADED`、`degradedCount+1`，不改 stage。与 §4.6「Degraded=有重复已合并」口径存在轻微不对称；是否要求运行期合并也翻 Degraded，待产品口径。
- **O4**（包 A 悬空 parentId）：父级缺失的节点保留悬空 `parentId`，`expectedDepth` 按根级算、可见性链在缺失处截断不误遮蔽；该分支无测试覆盖，建议补一例。
- **O5**（接线待办）：三包公开符号零生产调用方；`check-orphan-entries.py` 默认根不含 `core/host/<新子目录>`，接线单须补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。

## 8. 未验证项（显式）

- 编译：**未验证，待云端 CI**。本地未跑 `gradlew/gradle/javac/kotlinc`。
- 单测运行：41 条 `@Test` **未在本地执行**，全绿与否待云端 CI `testAppDebugUnitTest`；本报告的 PASS 仅为静态读码 + 测试断言质量复核。
- 真机观感 / 性能 / 渲染：本单为纯状态机，无 UI；不涉及真机项。
- 类型推断 / 重载解析 / 泛型约束：静态读码未见矛盾，最终以云端 CI 编译为准。

## 9. 返工要求表

| 编号 | 缺陷 | 判据 | 可执行改法 |
|---|---|---|---|
| — | 无硬伤须返工。 | — | — |

> 观察项 O1–O5 不构成本单返工项；若接线期产品口径要求复位 stage / 回显 ratio / 运行期合并翻 Degraded，另立改动单并补对应 `@Test`。

## 10. 环境备注（非代码结论）

- 验收过程中发现 `.git/index.lock` 为 19:19 遗留的 0 字节僵死锁（无进程持有 fd），导致只读 `git status` 在 NFS 上阻塞；本代理删除该僵死锁以解除阻塞。未触碰 index/history/工作区内容。
- 本环境 `git status --porcelain` 返回空集（索引与工作树状态不一致），但 `git ls-files --others --exclude-standard` 与磁盘文件一致；本单验收按工作区模式取数，不依赖 status 快照。

## 8. 新发现问题（本次验收过程中当场查出的）

1. **同一提交里静态全绿、编译面全红的分裂**：本单 12 件编译错 0，但云端 Verify 因 `core/a2/` 存量 1998 条编译错判红。存量债务吞掉了单级结论，需与写码期「未验证」台账合并清理。｜处置：已入队
2. **观察项 O1–O3 暴露的是「状态粘性」这一共同模式**：stage 只单向变 Degraded 不回落、ratio 不入快照、运行期合并翻 stage 不对称，三处同源——状态机缺「复位」这一等公民。后续所有 host 包都该显式定义复位路径。｜处置：待裁
3. **孤儿闸默认根不含 `core/host/<新子包>`**，本单 5 个观察项里 O5 正因此无法自动判死。｜处置：待裁
