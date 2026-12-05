# 验收复核 · W-382 批单三包（书架分组 / 排序 / 下拉浮层状态机）

> 独立验收代理，只判不改。写码方报告仅作待验主张清单，结论不采信其自评；所有计数、行号、命中均由本代理在工作区重新取数。
> 被验对象：工作区未提交新增 12 文件（分支 `wip/q549-q553-20261129`，`git status` 六个新目录 `??`，非某个落库 commit）；证据包走工作区模式（不带 `--rev`），静态参考，编译面以云端 CI 为准。
> 锚点卡：`docs/锚点/S-10-书架页.md`（仓内无 W382 专属锚点卡，挂最近书架域既有锚点；专属锚点缺口见「未验证项」）。
> 验收日期：2026-12-05。

## 0. 机器头

- 被验 commit/快照：工作区未跟踪文件（`git status --porcelain` 六个 `??` 目录，12 个新文件），无 HEAD 落库版本可比。
- 总结论：**FAIL**（1 条砍功能硬伤：阅读状态分组键位并入兜底桶；1 条 CI 高概率红硬伤：进度钳制未回写记录、测试断言与实现脱钩；1 条测试方向覆盖缺口；1 条统计口径缺陷。编译与单测面未验证，待云端 CI）。
- 判据通过数：**15 / 18** 功能判据完全 PASS；部分 PASS 1（§3.2 测试方向覆盖不足）；FAIL 2（§2.1、§3.4）；统计件 1 项有条件通过。
- 新缺陷数：4（D1 硬伤必返工；D2 硬伤必返工；D3 测试加固；D4 统计口径返工/加固）。

## 1. 总结论（一句话）

分组包把规格明令的「阅读状态」第四键位直接折进「未标注」兜底单桶（`ShelfGroupHost.kt:194/203/210`），等于砍了一个键位，违反「不允许降级、不允许砍功能」；排序包的越界进度只在比较器里钳制、原始记录未回写，而测试 `ShelfSortHostTest.kt:149` 断言记录级 `0f`，实现与断言脱钩，云端 CI 单测高概率红；其余四键比较、缺失末尾、稳定排序、浮层上限/禁用/全选/幂等与三包统计件结构静态成立。

## 2. 自算基数（与写码方主张逐项比对）

命令：`wc -l <12 文件>`；`grep -c '@Test' <12 文件>`。

| 文件 | 物理行数（自算） | @Test（自算） | 写码方主张 | 比对 |
|---|---|---|---|---|
| shelfgroup/ShelfGroupModel.kt | 100 | — | — | 一致 |
| shelfgroup/ShelfGroupHost.kt | 258 | — | — | 一致 |
| shelfgroup/ShelfGroupStats.kt | 75 | — | — | 一致 |
| shelfgroup/ShelfGroupHostTest.kt | 254 | 16 | 16 | 一致 |
| shelfsort/ShelfSortModel.kt | 71 | — | — | 一致 |
| shelfsort/ShelfSortHost.kt | 233 | — | — | 一致 |
| shelfsort/ShelfSortStats.kt | 72 | — | — | 一致 |
| shelfsort/ShelfSortHostTest.kt | 214 | 15 | 15 | 一致 |
| shelfdrop/ShelfDropModel.kt | 65 | — | — | 一致 |
| shelfdrop/ShelfDropHost.kt | 184 | — | — | 一致 |
| shelfdrop/ShelfDropStats.kt | 72 | — | — | 一致 |
| shelfdrop/ShelfDropHostTest.kt | 199 | 14 | 14 | 一致 |
| **合计** | **1797** | **45** | 新建 12 / 测试 45 | 行数与测试数一致；每包 ≥11（16/15/14），合计 ≥33，满足派单 §6.3。 |

### 2.1 siblingFree 与纯净闸自核

- 跨包 import 自核：三包互查 `import io.legado.app.core.host.(shelfsort|shelfdrop)` / `(shelfgroup|shelfdrop)` / `(shelfgroup|shelfsort)` 三组 grep 均 rc=1（0 命中）；三包各自只 import 本包符号 + `org.junit.Assert` / `org.junit.Test`。
- 平台依赖自核：`grep -nE 'android\.|androidx\.|java\.io|java\.nio|System\.currentTimeMillis' <12 文件>` → `NO FORBIDDEN HIT`。
- 占位断言自核：`@Ignore` / `assertNotNull` / `assertTrue(true)` 0 命中；唯一一处 Float 字面量断言见 D1。

## 3. 销项表（逐条：判据原句 / 落点 文件:行 / 判定 / 自取证据）

### 3.1 包 A · shelfgroup（派单 §2）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 自取证据 |
|---|---|---|---|---|
| §2.1 | 四种分组键：分类 / 作者 / 阅读状态 / 自定义；`SwitchKind` 后重算分组，组序按组名字典序，`CUSTOM` 按 groupId 输入序。 | `ShelfGroupHost.kt:118` onSwitchKind；`:191-196` fallback；`:198-205` keyOf；`:233-257` buildSnapshot；测试 `ShelfGroupHostTest.kt:48/66/80/91` | **FAIL** | 分类（`:199`）、作者（`:200`）、自定义（`:204`）三键成桶；阅读状态分支 `:203 GroupKind.READ_STATE -> fallback().id`，`:194` 兜底桶 id `__group__unlabeled_state`（标题「未标注」），`:210 isMissing(READ_STATE) -> false`。即 READ_STATE 不产生独立桶，全部书并入未标注单桶。测试 `:80-88 read state grouping falls into single labeled bucket` 断言「只有 1 个组、标题未标注、两本书同桶」，锁定的是降级行为而非规格要求的多桶。分类字典序（`:59` 历史/武侠/科幻）、作者分桶（`:75-77`）、自定义输入序（`:103` g-b/g-a）静态成立。 |
| §2.2 | 字段缺失（`category` 或 `author` 为 null）落「未分类 / 佚名」兜底组，**不丢书、不抛异常**。 | `ShelfGroupHost.kt:199-200`；`:207-212` isMissing；测试 `:109-121`、`:124-131` | PASS | `keyOf` null 走 fallback id；`:120` 断言三本书全部分配到组（`sumOf = 3`），无丢书；`:118-119` 未分类桶含 b2/b3，`:129-130` 佚名桶含 b2/b3。 |
| §2.3 | 空组默认隐藏；正被折叠的组也计为隐藏，`collapsed` 只存显式折叠的 id。 | `ShelfGroupHost.kt:239-256` buildSnapshot（仅非空桶入快照）；`:125-135` onCollapse；`:137-142` onExpand；测试 `:134-141`、`:144-154` | PASS | `:246` CUSTOM 分支 `filter { buckets.containsKey(it.id) }`，派生分支只遍历 `buckets.keys`，空桶不入 `groupList`；`:255 collapsedNow = collapsed.intersect(orderedIds)`；`:149` 折叠后 collapsed={武侠}，`:153` 展开后为空；`:151` 重复折叠不膨胀。 |
| §2.4 | `MoveBook` 到不存在组 → 不动作，mark = `INVALID`；到自定义组成功则原组与新组两个列表都要更新（不许只加不删）。 | `ShelfGroupHost.kt:144-159` onMoveBook；测试 `:157-169`、`:172-186` | PASS | `:146-150` 书不存在 → INVALID；`:151-155` 目标组不存在 → INVALID，状态不动；`:156` overrides 记录归属，`:157 rebuild` 重算。`:164 mark=INVALID`、`:167 before/after booksByGroup 全等`；`:182 mark=OK`，`:184` 原组 g1 已不在快照，`:185` 新组 g2=[b2,b1]，原组移除、新组加入。 |
| §2.5 | 三态显式：`Ready` / `Degraded`（有书落兜底组） / `Empty`（零书）/ `Failed`（DataMissing 的 reason）。不许用 null 或空 map 代替状态。 | `ShelfGroupHost.kt:16-38` GroupHostState 四态；`:177-189` rebuild；测试 `:189-195`、`:198-204`、`:207-213` | PASS | 四态均为 sealed interface 具名 data class；`:181` 零书 Empty，`:182` 有兜底 Degraded，`:183` 齐备 Ready；`:113-116` DataMissing → Failed(reason)。`:192 Empty`、`:202 Failed`、`:210 Degraded`、`:212 Ready` 类型断言齐全。 |
| §2.6 | `Reset` 回到「分类分组、无折叠」。同一事件重复投递幂等。 | `ShelfGroupHost.kt:161-167` onReset；测试 `:216-227`、`:230-238` | PASS | `:162 kind=CATEGORY`，`:163 collapsed=emptySet()`，`:164 overrides=emptyMap()`；`:224 Reset 后 kind=CATEGORY`，`:225 collapsed 为空`，`:226` 书籍保留；`:236-237` 重复 Collapse 回执快照一致、集合 size=1。 |

### 3.2 包 B · shelfsort（派单 §3）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 自取证据 |
|---|---|---|---|---|
| §3.1 | 四键位：书名（按 code point 逐字比较，不分词）/ 最近阅读（时间戳降序为默认）/ 进度（0..1）/ 体积（字节）。 | `ShelfSortHost.kt:195-202` comparatorFor；`:213-232` compareCodePoints/codePoints；测试 `:53-59`、`:62-68`、`:83-92`、`:95-100` | PASS | NAME 走 `compareCodePoints`（码点逐位比，短串补长度差）；RECENT_READ `:126` 默认 DESC；PROGRESS/SIZE 升序。`:58` 丁/乙/甲码点序 b3,b1,b2；`:66` 300/200/100 → b2,b3,b1 且 `:67 order=DESC`；`:91` 进度 0.2/0.5/0.7 → b1,b3,b2；`:99` 体积 1/5/12 → b3,b1,b2。 |
| §3.2 | 缺失字段（`lastReadAt`/`progress`/`sizeBytes` 为 null）一律排在末尾，**不论升降序**，不参与比较；这类条数计入 `missing`。 | `ShelfSortHost.kt:178-183` hasValue；`:185-193` sortBooks（先分区再排序）；测试 `:103-108`、`:111-122`、`:193-201` | **部分 PASS** | 实现结构成立：`:187 present` / `:188 absent` 分区，`:192 absent 整体追加在 ordered 之后，与 `:190` 方向翻转无关，两方向都排末尾；`:163 missing` 按当前键位计数。覆盖缺口：DESC 方向只测了 RECENT_READ 缺失（`:104-107`）；PROGRESS（`:112-121`）、SIZE（`:195-198`）缺失只在 ASC 下断言末尾，DESC 下缺失仍末尾无专测。实现无需改，测试需补方向对拍（见 D3）。 |
| §3.3 | **稳定排序**：等值元素保持输入序（用 index 作次序键，不许依赖 sortBy 的不稳定行为）。 | `ShelfSortHost.kt:186 mapIndexed 取原始下标`；`:191 thenBy { it.index }`；测试 `:125-134` | PASS | `Indexed(index, book)` 下标来自 `mapIndexed` 原始输入序；`:191 compareBy(comparator).thenBy { it.index }`，等值按下标兜底，未依赖 sortBy 稳定性；`:133` 三本同名 → b1,b2,b3 输入序保持。 |
| §3.4 | `progress` 越界（<0 或 >1）钳到 `[0,1]` 并 mark = `CLAMPED`，不滤掉。 | `ShelfSortHost.kt:204-211` clampedProgress；`:164` clamped 计数；`:154-158` mark；测试 `:137-150` | **FAIL** | 钳制只发生在比较器取值：`:199 comparator 调 clampedProgress`，`:204-211` 返回局部钳制值；进入 `state.sorted` 的仍是原始 `book`（`:192 ordered.map { it.book }`），越界记录的 `progress` 字段未回写。测试 `:149 assertEquals(0f, sortedOf(result).first { it.id == "b2" }.progress)` 断言 b2 记录级为 0f，但实现里 b2 原始值仍是 `-0.2f`，断言与实现脱钩，云端 CI 该用例高概率红（expected 0.0f / was -0.2f）。`:145 mark=CLAMPED`、`:148 clamped=2`、记录未滤除这三点静态成立；问题在钳制结果未落到对外记录。 |
| §3.5 | `ToggleOrder` 只翻转 order，不改 key；`Reset` 回 `NAME + ASC`。 | `ShelfSortHost.kt:132-138` onToggleOrder；`:140-144` onReset；测试 `:71-80`、`:153-162` | PASS | `:134-135` 只 `copy(order=flipped)`，key 不动；`:141 Reset = SortState(NAME, ASC)`。`:77 key 仍 RECENT_READ`，`:78 order=ASC`；`:159 key=NAME`，`:160 order=ASC`，`:161` 书籍保留。 |
| §3.6 | 三态：`Ready` / `Degraded`（有缺失字段） / `Empty`（零书）/ `Failed`。 | `ShelfSortHost.kt:15-45` SortHostState 四态；`:162-176` rebuild；测试 `:165-170`、`:173-179`、`:182-190`、`:204-213` | PASS | 四态具名；`:168 Empty`，`:169-171 Degraded`，`:173 Ready`；`:118-121 DataMissing → Failed(reason)`；`:186 Degraded`、`:189 Ready` 分流；`:209 Failed 态后续事件 mark=INVALID`。 |

### 3.3 包 C · shelfdrop（派单 §4）

| 编号 | 判据原句（逐字） | 落点 文件:行 | 判定 | 自取证据 |
|---|---|---|---|---|
| §4.1 | `Open` 设 `expanded = true` 并记录 `anchorY`；`Close` 只清 `expanded`，保留 `selected`（下次打开恢复上次勾选）。 | `ShelfDropHost.kt:95-109` onOpen；`:111-115` onClose；测试 `:33-41`、`:44-53` | PASS | `:103 anchorY=入参`，`:104 expanded=true`；`:112 expanded=false`，未触碰 `selected`。`:38 expanded=true`，`:39 anchorY=120`；`:51 expanded=false`，`:52 selected={a}` 保留。 |
| §4.2 | 多选上限 8：超限拒绝该次勾选，`selected` 不变，mark = `REJECTED`；上限用于「批量操作」防误选。 | `ShelfDropHost.kt:67 maxSelection=8`；`:130-138` 超限分支；测试 `:108-121` | PASS | `:130 selected.size >= 8` → `:131 recordRejected`，`:132` 状态原样，`:133-137 mark=REJECTED`，未执行 `:139 selected + id`。`:117` 第 9 次勾选 `:118 mark=REJECTED`，`:119 size=8`，`:120` 集合仍为 i1..i8，未回滚成空。 |
| §4.3 | `SelectAll` 只选 `enabled = true` 的项，禁选的不进集合；`Clear` 清空。 | `ShelfDropHost.kt:157-162` onSelectAll；`:164-169` onClear；测试 `:79-85`、`:88-95` | PASS | `:159 filter { it.enabled }.map { it.id }.toSet()`；`:166 selected=emptySet()`。`:84` 全选={a,b}，禁选项 off 不入集合；`:94` Clear 后 selected 为空。 |
| §4.4 | `ToggleItem` 命中禁用项 → 不动作，mark = `INVALID`。 | `ShelfDropHost.kt:119-124`；测试 `:67-76` | PASS | `:120 item==null || !item.enabled` → `:121 recordInvalid`，`:123 mark=INVALID`，不改 selected。`:73 mark=INVALID`，`:75 selected 仍={a}`。 |
| §4.5 | 零项时 `Open` 直接进 `Empty`（`expanded = false`），并携带可读原因码 `"NO_ITEMS"`；`DataMissing` 进 `Failed`。 | `ShelfDropHost.kt:9 REASON_NO_ITEMS="NO_ITEMS"`；`:96-101` 零项分支；`:171-174` onDataMissing；测试 `:124-131`、`:134-140` | PASS | `:97 expanded=false`，`:99 Empty(REASON_NO_ITEMS)`；`:128 state is Empty`，`:129 reason=NO_ITEMS`，`:130 expanded=false`；`:138 Failed`，`:139 reason 原样带回`。 |
| §4.6 | 重复 `Close` 幂等；`Close` 后再 `Open` 必须恢复 `selected` 与新的 `anchorY`。 | `ShelfDropHost.kt:111-115` onClose；`:95-109` onOpen；测试 `:143-153`、`:156-167`、`:170-177` | PASS | `:112` 重复 Close 只翻 expanded；`:106 selected.intersect(新条目 id 集合)` 恢复仍存在的勾选。`:150-152` 两次 Close 后 expanded=false、selected={a}；`:164 expanded=true`，`:165 anchorY=200`（新值），`:166 selected={a}`；`:176` 旧集合已不存在的勾选随新条目集合失效。 |

### 3.4 统计件（派单 §5）

| 编号 | 判据原句（逐字） | 落点 | 判定 | 自取证据 |
|---|---|---|---|---|
| §5 | `ShelfGroupStats` / `ShelfSortStats` / `ShelfDropStats`：事件总数、拒数、非法数、钳制数、降级数，`snapshot(): Map<String, Int>`，`companion object { val Empty = ... }`。只读累计，不参与判定。 | `ShelfGroupStats.kt:15-37`；`ShelfSortStats.kt:12-34`；`ShelfDropStats.kt:12-34`；Recorder 各 `:40-75 / :37-72 / :37-72` | **有条件通过** | 三包结构一致：五字段 `events/rejected/invalid/clamped/degraded`，`snapshot(): Map<String,Int>` 五键齐全，`companion object Empty` 全 0；Recorder 私有可变、`snapshot()` 复制对外，外部改不动内部。缺陷见 D4：排序包累加器在每次 rebuild 重复累加 clamped/degraded，与状态内记录数口径不一致，且缺与事件流逐条对账的专测。分组/浮层 clamped、degraded 恒 0 为预留口径，与派单 §5 一致。 |

## 4. 返工要求表

| 编号 | 缺陷 | 对应判据 | 可执行改法（可测、可复验） |
|---|---|---|---|
| D1 | **阅读状态键位被砍**：`GroupKind.READ_STATE` 直接映射兜底桶 `__group__unlabeled_state`（`ShelfGroupHost.kt:194/203/210`），四键只剩三键成桶；现有测试 `ShelfGroupHostTest.kt:80-88` 把降级行为锁成了规格行为。 | §2.1 | 1. 在 `ShelfBook` 增加阅读状态语义字段（如 `readState: String?`，取值在读/未读/读完；或由上层按进度传入状态标签），不允许再用「模型无字段」作为降级理由。2. 在 `keyOf` 的 READ_STATE 分支按该字段拆出独立桶（在读 / 未读 / 读完，缺失落兜底），`isMissing` 同步判定。3. 改 `:80-88` 用例：构造三种状态各至少一本，断言三个独立桶标题与成员；补「状态字段缺失落兜底且不丢书」用例。4. 复验：SwitchKind(READ_STATE) 后快照组数 ≥2，各桶成员与入参状态一一对应。 |
| D2 | **钳制未回写记录、测试断言脱钩**：越界 progress 只在比较器 `clampedProgress` 局部钳制，对外 `state.sorted` 仍是原始值；`ShelfSortHostTest.kt:149` 断言记录级 `0f`，实现给 `-0.2f`，CI 单测高概率红。 | §3.4 | 二选一并保持口径一致：A. 在归一化阶段把越界值钳后回写记录（或在状态内输出钳制后的不可变副本），使比较口径与快照记录口径一致；B. 若规格只要求比较时钳制、记录保留原值，则把 `:149` 断言改为校验排序位置与 `state.clamped` 计数，不断言记录字段被改。推荐 A：补 b2(-0.2→0)、b1(1.5→1) 两条记录级钳制断言，断言 `clamped` 条数与越界记录数相等。复验：`SetKey(PROGRESS)` 后 sorted 中越界记录的有效进度 ∈ [0,1]，mark=CLAMPED，记录不滤除。 |
| D3 | **缺失字段 DESC 方向测试覆盖缺口**：PROGRESS / SIZE 键缺失只在 ASC 下断言末尾，DESC 下缺失仍末尾无对拍用例（实现分区追加结构本身成立）。 | §3.2 | 补两条用例：PROGRESS 键下一本有进度、一本 `progress=null`，先 `SetKey(PROGRESS)` 再 `ToggleOrder` 翻 DESC，断言 null 记录仍在末尾；SIZE 键同法对拍 DESC。复验：两方向下缺失记录位置均在所有有值记录之后，`missing` 计数不变。 |
| D4 | **排序统计累加口径**：`ShelfSortHost.kt:165` 每次 rebuild 只要 `clamped>0` 就 `recordClamped()`，`:170` 每次 rebuild 只要 `missing>0` 就 `recordDegraded()`；重复 SetKey/ToggleOrder/Reset 会重复累加，与状态内 `clamped`（记录数）口径不一致；三包中分组包 `:185` 有进入降级态的跃迁守卫，排序包没有，双包口径不统一。 | §5 / §3.4 / §3.6 | 明确口径并二选一：钳制数按「越界记录条数」累计（在 DataReady 归一化时一次性登记，rebuild 不重复加），降级数按「进入降级态的跃迁次数」累计（仿分组包 `:185` 的前后态守卫）；补对账专测：连续两次 ToggleOrder 后 `stats.clamped` 不二次增长、`stats.degraded` 跃迁计数与实际进出降级态次数一致。 |

### 4.1 观察项（不单独判 FAIL，交接后续接线单）

- O1 三包公开符号当前外部 0 调用方：`ShelfGroupHost` / `ShelfSortHost` / `ShelfDropHost` 及各 Model/状态/枚举在 `core/src`、`app/src` 除本三包目录外 0 命中（`SortKey` 子串命中的 `SortKeyValue2`/`SortKeySpec2`/`ShelfSortKey`/`SortKeys` 均为异包异名类型，非引用）。本单里程碑只产状态机、视觉侧未接线，符合派单 §0；后续接线单需把三个 Host 接入宿主装配/描述层并补可达性验证。
- O2 对账断言用了下界放宽：`ShelfGroupHostTest.kt:247`、`ShelfSortHostTest.kt:211-212`、`ShelfDropHostTest.kt:187` 用 `>= N` 而非精确值；事件流单调递增时下界不会假红，但建议改精确值以锁死计数口径。
- O3 `SelectAll` 未受 8 条上限约束（`ShelfDropHost.kt:159` 全量收 enabled）；派单 §4.3 未要求全选走上限，记录为口径观察，若产品要求全选也封顶需后续单补。

## 5. 未验证项（显式逐条）

- **编译：未验证，待云端 CI**。本地按禁令未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；类型推断、重载解析（含 `assertEquals(0f, Float?)` 的重载绑定）、sealed `when` 穷尽性、泛型与可空性全部以云端 clean 编译为准。
- **单测：未验证，待云端 CI**。45 条 `@Test` 的红/绿未在本地执行；D2 脱钩断言、D3 缺口用例需 CI 实跑确认。
- **真机 / 视觉层联调：未验证**。本单不产渲染件；锚点纵坐标、展开/折叠观感、粒子与辉光等不在本单范围。
- **专属锚点卡缺失**：`docs/锚点/` 下无 W382 条目，本报告挂既有 `S-10-书架页.md`；是否需补专属锚点由总控定。
- **跨包可达性未验**：三包 Host 尚未被任何装配/描述层引用（O1），L3 组装咬合留待接线单。

## 6. 脚本与真实输出（可复跑）

### 6.1 证据包（工作区模式，不带 `--rev`）

命令：

```
python3 data_scripts/acceptance-evidence.py --paths \
  core/src/main/java/io/legado/app/core/host/shelfgroup/ShelfGroupModel.kt \
  core/src/main/java/io/legado/app/core/host/shelfgroup/ShelfGroupHost.kt \
  core/src/main/java/io/legado/app/core/host/shelfgroup/ShelfGroupStats.kt \
  core/src/test/java/io/legado/app/core/host/shelfgroup/ShelfGroupHostTest.kt \
  core/src/main/java/io/legado/app/core/host/shelfsort/ShelfSortModel.kt \
  core/src/main/java/io/legado/app/core/host/shelfsort/ShelfSortHost.kt \
  core/src/main/java/io/legado/app/core/host/shelfsort/ShelfSortStats.kt \
  core/src/test/java/io/legado/app/core/host/shelfsort/ShelfSortHostTest.kt \
  core/src/main/java/io/legado/app/core/host/shelfdrop/ShelfDropModel.kt \
  core/src/main/java/io/legado/app/core/host/shelfdrop/ShelfDropHost.kt \
  core/src/main/java/io/legado/app/core/host/shelfdrop/ShelfDropStats.kt \
  core/src/test/java/io/legado/app/core/host/shelfdrop/ShelfDropHostTest.kt
```

取证说明：该脚本内部对 12 文件逐文件起子进程跑 lint，每个子进程重建仓内声明表；本仓满槽并发下取证脚本在验收窗口内未返回完整 Markdown 证据块（已跑到第 9/12 文件仍在运行）。下述四闸由本代理用派单 §7 的一次性命令独立复跑，末行为真实输出；证据包的改动面 / 编译面风险口径以本报告 §2、§7 为准。

### 6.2 四闸（派单 §7）

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3483 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. `python3 data_scripts/check-orphan-entries.py --list`

```
扫描声明 19 个；无外部引用 0 个：
ORPHAN_RC=0
```

口径点明：该脚本默认只扫 `Sky*.kt` / `Field*.kt`，本三包不在其扫描范围，此 PASS 近乎空判；新公开符号有无调用方已由本代理自核（见 O1，外部 0 命中，属未接线里程碑状态）。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

```
ShelfGroupModel.kt      standard R=7  有效=47  物理=100  注释密度=85% 溢出=0.09×  IN-BAND
ShelfGroupHost.kt       standard R=6  有效=194 物理=258  注释密度=17% 溢出=0.37×  IN-BAND
ShelfGroupStats.kt      standard R=7  有效=42  物理=75   注释密度=50% 溢出=0.08×  IN-BAND
ShelfGroupHostTest.kt   test     R=1  有效=209 物理=254  注释密度=11% 溢出=0.50×  IN-BAND
ShelfSortModel.kt       standard R=5  有效=35  物理=71   注释密度=69% 溢出=0.07×  IN-BAND
ShelfSortHost.kt        standard R=6  有效=175 物理=233  注释密度=17% 溢出=0.34×  IN-BAND
ShelfSortStats.kt       standard R=7  有效=42  物理=72   注释密度=43% 溢出=0.08×  IN-BAND
ShelfSortHostTest.kt    test     R=1  有效=171 物理=214  注释密度=13% 溢出=0.41×  IN-BAND
ShelfDropModel.kt       standard R=7  有效=30  物理=65   注释密度=83% 溢出=0.06×  IN-BAND
ShelfDropHost.kt        standard R=5  有效=131 物理=184  注释密度=23% 溢出=0.25×  IN-BAND
ShelfDropStats.kt       standard R=7  有效=42  物理=72   注释密度=43% 溢出=0.08×  IN-BAND
ShelfDropHostTest.kt    test     R=1  有效=160 物理=199  注释密度=12% 溢出=0.38×  IN-BAND
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

### 6.3 四机检补充（机制 §8）

- `python3 data_scripts/check-report-fields.py`

```
FAIL docs/修复-W381-验收返工-20261205.md
    A 首行缺锚点卡
FAIL docs/验收-复核-host-三状态机-W381.md
    A 首行缺锚点卡
FAIL docs/验收-复核-host-阅读位置三机-W385.md
    A 首行缺锚点卡
REPORT-FIELDS: FAIL（3 份，3 份不合格）
RF_RC=1
```

归属说明：3 份不合格均为在飞他单（W381 / W385）的既有/并行文档，非本单 12 文件；本报告成文后纳入下一轮该闸扫描。

- `python3 data_scripts/cross-module-guard.py`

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
CM_RC=0
```

归属说明：WARN 全部指向他单在飞文件 `ForceLayout.kt` / `ForceLayoutTest.kt`；本三包 0 WARN。

- `python3 data_scripts/debt-ratchet.py`

```
FAIL 债务增长：oversized_warn 由 50 增到 51
FAIL 债务增长：wip 由 2 增到 15
RATCHET: FAIL（债务只许减不许增；确需上调跑 --upgrade-baseline 并写进事故复盘）
DR_RC=1
```

归属说明：两项为仓内文档/分支口径的全仓基线漂移；本单 12 文件 line-budget 全 IN-BAND、无 oversized_warn，`wip` 计数来自全仓在飞分支与文档，非本单代码引入。

- `python3 data_scripts/check-combo-coverage.py`

```
COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）
CC_RC=0
```

### 6.4 五层查重（派单 §8，命令原文 + 输出）

1. `find core app -type d | grep -iE 'shelfgroup|shelfsort|shelfdrop'`

```
core/src/main/java/io/legado/app/core/host/shelfdrop
core/src/main/java/io/legado/app/core/host/shelfgroup
core/src/main/java/io/legado/app/core/host/shelfsort
core/src/test/java/io/legado/app/core/host/shelfdrop
core/src/test/java/io/legado/app/core/host/shelfgroup
core/src/test/java/io/legado/app/core/host/shelfsort
```

2. `grep -rn 'class ShelfGroupHost\|class ShelfSortHost\|class ShelfDropHost' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/shelfdrop/ShelfDropHost.kt:64:class ShelfDropHost {
core/src/main/java/io/legado/app/core/host/shelfgroup/ShelfGroupHost.kt:75:class ShelfGroupHost {
core/src/main/java/io/legado/app/core/host/shelfsort/ShelfSortHost.kt:83:class ShelfSortHost {
core/src/test/java/io/legado/app/core/host/shelfdrop/ShelfDropHostTest.kt:22:class ShelfDropHostTest {
core/src/test/java/io/legado/app/core/host/shelfgroup/ShelfGroupHostTest.kt:25:class ShelfGroupHostTest {
core/src/test/java/io/legado/app/core/host/shelfsort/ShelfSortHostTest.kt:22:class ShelfSortHostTest {
```

3. 逐公开符号 `grep -rn '<符号>' core/src app/src`（排除本三包目录）：`ShelfGroupHost` / `ShelfSortHost` / `ShelfDropHost` / `GroupKind` / `DropItem` / `GroupSnapshot` / `SortState` / `DropState` / `REASON_NO_ITEMS` 外部 0 命中；`SortKey` 子串命中均为异包异名类型（`SortKeyValue2` / `SortKeySpec2` / `ShelfSortKey` / `SortKeys`），`SortOrder` 子串命中为他包测试函数名 `mixedListSortOrder`，均非本单类型引用。

4. `git ls-tree -r --name-only HEAD | grep -iE 'shelfgroup|shelfsort|shelfdrop'`

```
app/src/test/java/io/legado/app/ui/association/ImportBookshelfGroupContractTest.kt
core/src/main/java/io/legado/app/core/shelf/ShelfGroupPolicy.kt
core/src/main/java/io/legado/app/core/sort/ShelfSortPlanner.kt
core/src/test/java/io/legado/app/core/shelf/ShelfGroupPolicyTest.kt
core/src/test/java/io/legado/app/core/sort/ShelfSortPlannerTest.kt
```

精确口径 `grep -iE 'host/shelfgroup|host/shelfsort|host/shelfdrop|ShelfGroupHost|ShelfSortHost|ShelfDropHost'` → 0 行（rc=1）；上述 5 条为 HEAD 既有异包文件。

5. `git ls-tree -r --name-only origin/green | grep -iE 'host/shelfgroup|host/shelfsort|host/shelfdrop|ShelfGroupHost|ShelfSortHost|ShelfDropHost'` → 0 行（rc=1）。

## 7. 编译面风险清单（机制 §9；本单为新增文件，结论最高「有条件通过（编译面待 CI）」，本单因功能硬伤降为 FAIL）

- **新增文件**：12 个全新 `.kt`（9 main + 3 test），均为工作区未跟踪 `??`；无搬迁、无私有改 public、无签名改动既有文件。
- **import 面**：main 文件仅 import 本包类型 + 本包 `Recorder`；test 文件 import 本包类型 + `org.junit.Assert.*` / `org.junit.Test`；三包互不 import；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`。
- **public 暴露面**：三个 Host、sealed 状态接口、Model data class、Mark 枚举、Stats + Recorder、`REASON_NO_ITEMS` 顶层 const；`Indexed`（排序包）为 `private data class`，未外露 internal 类型。
- **若这里错了 CI 会怎么红**：
  1. `ShelfSortHostTest.kt:149` 断言失败（非编译错）：expected `0.0f` / was `-0.2f`，D2 脱钩；同类风险在 b1 `1.5f` 未被回写。
  2. `assertEquals(0f, Float?)` 重载绑定：第二实参为可空 `Float?`，JUnit 既有 `assertEquals(float,float)` 与 `assertEquals(Object,Object)` 两个重载，Kotlin 编译器可能报重载歧义或拆箱 NPE 路径，需 CI 确认。
  3. sealed `when` 穷尽性：`accept()` 对 `GroupEvent`（7 子类）/ `SortEvent`（5 子类）/ `DropEvent`（7 子类）分支已全覆盖；若后续 Event 子类漏加分支，编译器在对应 `when` 报 `sealed class/interface exhaustive` 错误。
  4. 同包符号靠文件头显式 import 解析（lint 口径）；若某 import 行漏写，CI 报 `unresolved reference`，位置在对应 Host/Test 文件头部 import 区。
- **静态启发式覆盖不到**：真类型推断、可空性断言、泛型约束、JUnit 运行期红绿，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。

## 8. 交接

1. D1、D2 为必返工硬伤，返工后需换项目 AI 重做、再交验收 AI 独立复核，禁止自评代验收。
2. 同名异包 4 组（写码方报告 §3 L3）：`ShelfBook`（core.compute）、`ShelfGroup`（core.shelf）、`GroupResult`（core.a2.dedupe2 等）、`SortResult`（core.a2.sortx2）；本单未改既有文件，命名统一需跨包评估。
3. 三包 Host 尚未接线（O1）；后续视觉层/装配单接入时，需分别订阅三个 Host，并核对 Stats 口径与 O3 全选上限口径。
4. 本单未碰避让清单：`layertoggle` / `dynastyslider` / `volumetristate` / `search*` / `toc*` / `bookmark*` / `read*` 及工作区既有未提交改动。

域: core.host.shelfgroup / core.host.shelfsort / core.host.shelfdrop（纯 JVM 状态机，无渲染）
未验证: 编译与单测未验证，待云端 CI
state: 待验

## 8. 新发现问题（本次验收过程中当场查出的）

1. **`GroupKind.READ_STATE` 是声明了但没实现的键位**：`ShelfGroupHost.kt:194` 把它直接映射到 fallback 桶 `__group__unlabeled_state`，`:203`/`:210` 同样走 fallback。「阅读状态分组」在模型里存在、在行为里等于「未标注」，属于枚举先于实现落地的形态。｜处置：已入队
2. **模型字段不足会诱导写码方用兜底桶冒充功能**：`ShelfBook` 没有阅读状态字段，写码方于是把该键位并进未标注桶并自报「待字段接入后拆分」。这说明派单判据列了键位、模型契约却没给对应字段，是派单侧的缺口。｜处置：待裁
3. **多单并发时验收代理的机检会因环境排队跑不完**：本批 W383/W384/W385 的验收都记录了 `acceptance-evidence.py` 超时或 `git status` 阻塞，静态闸结论因此不完整。｜处置：待裁
