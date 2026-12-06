# 写码-W353-批单-bitset2-ruleidx2-timer2-20261205

## §件头结论

`core/src/main/java/io/legado/app/core/a2/` 下新建三个互不 import 的纯算包：`bitset2/`（分段位图内核）、`ruleidx2/`（规则索引内核）、`timer2/`（时间轮内核）。三包共 12 个生产件 + 3 个同名 Test，测试 45 条（每包 15 条，正例 / 边界 / 非法均有覆盖），纯 Kotlin 标准库与 JUnit，零平台依赖、不引兄弟包；无 IO、无线程、无可变全局，时间轮只算落位与出轮、不做调度触发。本单未改既有 .kt，未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`；未跑本地编译（gradlew/gradle/javac/kotlinc 一次未跑），未做 git 写，未联网。判废恒 0。

生产件清单（物理行数）：

- `bitset2/Model.kt`（80）：三态枚举 `BitMark2`、形态枚举 `BitForm2`、交并差 / rank / select / 密度回执 data class。
- `bitset2/BitSeg2.kt`（26，辅助件）：下标 ↔ 词位分解、词内掩码、64 位一词分段口径。
- `bitset2/SegBitSet2.kt`（165，核心件）：分段位图；置位 / 清位 / 取值；AND 交 / OR 并 / DIFF 差；前缀 rank；第 k 置位 select；稀疏 / 稠密形态按阈值推定。
- `bitset2/Bitset2Stats2.kt`（109，统计画像件）：`Bitset2Stats2` 含 `companion object { val Empty }` 与 `snapshot()`；`Bitset2Stats2Recorder` 累加器。
- `ruleidx2/Model.kt`（83）：三态枚举 `RuleMark2`、`RuleEntry2` / `RuleMatch2` / `RuleVerdict2` / `RuleBuild2`。
- `ruleidx2/RuleField2.kt`（30，辅助件）：字段取值归一、合法性判定、优先级 [0,100] 钳制。
- `ruleidx2/RuleIndex2.kt`（125，核心件）：按字段建倒排；跨字段等值交集；优先级降序 + 次序升序稳定仲裁；胜者组与平局组对账。
- `ruleidx2/RuleIdx2Stats2.kt`（83，统计画像件）：`RuleIdx2Stats2` 含 `companion object { val Empty }` 与 `snapshot()`；`RuleIdx2Stats2Recorder` 累加器。
- `timer2/Model.kt`（66）：三态枚举 `WheelMark2`、`TimerTask2` / `Drain2` / `WheelShape2`。
- `timer2/SlotCursor2.kt`（26，辅助件）：负数安全取模、游标推进、整轮回绕口径。
- `timer2/TimerWheel2.kt`（111，核心件）：分槽落位；到期批量取出；存活任务跨轮迁移（轮次减 1）；空槽跳过计数；游标回绕轮次 +1。
- `timer2/Timer2Stats2.kt`（91，统计画像件）：`Timer2Stats2` 含 `companion object { val Empty }` 与 `snapshot()`；`Timer2Stats2Recorder` 累加器。

测试件：

- `core/src/test/java/io/legado/app/core/a2/bitset2/Bitset2Test.kt`（171，15 条 `@Test`）
- `core/src/test/java/io/legado/app/core/a2/ruleidx2/RuleIdx2Test.kt`（219，15 条 `@Test`）
- `core/src/test/java/io/legado/app/core/a2/timer2/Timer2Test.kt`（188，15 条 `@Test`）

## §查重记录

开写前跑完四条查重命令，原文如下（命中同域语义的既有件全部列为对照组，未判废、未删、未跳过）：

命令① `find core app -type d | grep -iE 'bitset|bitmap|ruleidx|rule|timer|wheel|schedule'`，输出：

```
core/src/main/java/io/legado/app/core/a2/schedule2
core/src/main/java/io/legado/app/core/a2/srcrule2
core/src/main/java/io/legado/app/core/rule
core/src/main/java/io/legado/app/core/schedule
core/src/test/java/io/legado/app/core/a2/schedule2
core/src/test/java/io/legado/app/core/a2/srcrule2
core/src/test/java/io/legado/app/core/rule
core/src/test/java/io/legado/app/core/schedule
app/src/main/java/io/legado/app/data/entities/rule
app/src/main/java/io/legado/app/model/analyzeRule
app/src/main/java/io/legado/app/ui/book/toc/rule
app/src/main/java/io/legado/app/ui/dict/rule
app/src/test/java/io/legado/app/data/entities/rule
app/src/test/java/io/legado/app/model/analyzeRule
app/src/test/java/io/legado/app/ui/book/toc/rule
app/src/test/java/io/legado/app/ui/dict/rule
```

命令② `grep -rn --include=*.kt -iE 'class .*(BitSet|Roaring|RuleIndex|RuleTable|TimerWheel|TimeWheel)' core app`，输出：

```
core/src/main/java/io/legado/app/core/rule/CleanRuleMatcher.kt:187:        data class MalformedRule(val ruleIndex: Int, val reason: String) : CleanDecision()
```

（仅为 `MalformedRule` 的 `ruleIndex` 字段名，非 `RuleIndex` 类；无位集 / 位图 / 时间轮同名类。）

命令③ `git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|srcrule|schedule|stats)/'`：HEAD 树内既有 `a2/srcrule2`、`a2/schedule2`、`core/rule`、`core/schedule`、`core/stats` 各包；无 `bitset2` / `ruleidx2` / `timer2` 域。

命令④ `git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(bitset|ruleidx|timer)'`：无命中（exit=1）。

对照组（8 个，语义邻近，并存不覆盖）：

1. `core/src/main/java/io/legado/app/core/a2/srcrule2`（规则表达式邻近）
2. `core/src/main/java/io/legado/app/core/a2/schedule2`（调度 / 轮次邻近）
3. `core/src/main/java/io/legado/app/core/rule`（既有规则匹配域）
4. `core/src/main/java/io/legado/app/core/schedule`（既有调度引擎域）
5. `core/src/main/java/io/legado/app/core/a2/inverted2`（倒排表邻近）
6. `core/src/main/java/io/legado/app/core/a2/searchidx2`（检索索引邻近）
7. `core/src/main/java/io/legado/app/core/a2/bloom2`（位图 / 布隆邻近）
8. `app/src/main/java/io/legado/app/model/analyzeRule`（既有规则解析域，本包不反向依赖）

判废：0。三个目标包名在 HEAD、origin/green、磁盘上均无同域件；新包一律以 `2` 后缀落 `a2/` 下，与对照组物理并存。

## §三包契约

### bitset2（分段位图）

- 分段口径：64 位一 `Long`，词序号 = 下标 ushr 6，词内位 = 1L shl (下标 and 63)；辅助件 `BitSeg2` 收口移位与掩码，`maskUpTo` 在 bit=63 时返回全 1，避开 `1L shl 64` 回绕。
- 运算：`and` 按短词表逐词 AND；`or` 按长词表逐词 OR，缺词按 0；`diff` 本集减去另一集置位；结果为新实例，不改入参。
- rank：统计 [0, index] 内置位数；负下标 INVALID；越出词表容量夹回末位标 CLAMPED。
- select：0 起第 k 个置位；k<0 或 k≥基数回 -1 标 INVALID。
- 形态推定：密度 = 基数 /（最大置位下标 +1）；空集无跨度标 ASSUMED 落 SPARSE；阈值越界 [0,1] 夹回端点标 CLAMPED；密度 ≥ 阈值落 DENSE，否则 SPARSE。

### ruleidx2（规则索引）

- 建表：条目 id<0、字段空白、取值空白一律剔除；优先级越出 [0,100] 夹回端点并留钳制痕迹；字段 / 取值 trim 归一；同编号去重只留首条。
- 命中：每个条件字段等值匹配，跨字段取交集；条件表为空判 INVALID；字段缺席回空命中，PLAIN 基线。
- 仲裁：排序键 = 优先级降序 → 入表次序升序 → 编号升序（稳定）；胜者为最高优先级组；胜者组内同优先级同次序的 ≥2 人为不可破平平局组，记 `tieGroups`。
- 总态优先级：INVALID > CLAMPED > ASSUMED > PLAIN。

### timer2（时间轮）

- 落位：延时 = deadline − now；槽号 = 延时安全取模轮宽，轮次 = 延时整除轮宽；轮宽 ≤0 夹回默认 16 槽并标 CLAMPED。
- 出轮：当前槽内轮次 ≤ 当前轮次的任务批量取出；其余跨轮迁移，轮次减 1 留槽；空槽记一次跳过并直接推进；游标推进满一轮回绕到 0，轮次 +1。
- 边界：截止早于当前时刻（逾期）标 ASSUMED，落当前槽、轮次 -1，下次出轮即取；编号 <0 或截止时刻 <0 标 INVALID，不入轮。
- 本层只算不调度：无线程、无回调、不读系统时钟，`now` 全部由调用方显式带入。

## §45 条测试清单

### bitset2（15 条）

1. `setAndGet`（正例）：置位 3 命中，未置位 4 为 false，基数 1。
2. `union`（正例）：{1,3} ∪ {3,5} = {1,3,5}，基数 3。
3. `intersection`（正例）：{1,3,5} ∩ {3,5,7} = {3,5}。
4. `difference`（正例）：{1,3,5} − {3} = {1,5}。
5. `rankPrefix`（正例）：rank(3)=2、rank(5)=3、rank(0)=0。
6. `selectKth`（正例）：第 0/1/2 个置位依次为 1、3、5。
7. `densityDense`（正例）：连续低位密度 1.0，阈值 0.5 落 DENSE，跨度 4。
8. `indicesSorted`（正例）：乱序置位枚举为升序 [2,7,9]。
9. `rankBeyondCapacityClamped`（边界）：rank(200) 越容量夹回，标 CLAMPED，计数 1。
10. `selectBeyondCardinalityInvalid`（边界）：select(1) 越基数回 -1 标 INVALID。
11. `emptySetBaseline`（边界）：空集基数 0、序号空；密度 ASSUMED 落 SPARSE。
12. `densityThresholdBoundary`（边界）：密度恰等于阈值仍 DENSE（≥ 口径）；低于阈值 SPARSE。
13. `clearAbsentBitPlain`（边界）：清不存在的位不扩词表，PLAIN，基数不变。
14. `negativeSetInvalid`（非法）：负下标置位 INVALID，取值 false。
15. `negativeRankAndSelectInvalid`（非法）：负 rank / 负 select INVALID；统计快照三态分桶对账（rounds 9、set 2、op 1、rank 2、select 2、density 2、assumed 1、clamped 1、invalid 3）。

### ruleidx2（15 条）

1. `buildAndLookup`（正例）：单字段等值命中，胜者即该条目，PLAIN。
2. `multiFieldAnd`（正例）：同编号分挂两字段，双条件交集仍命中。
3. `priorityRanking`（正例）：高优先级居首并入选胜者。
4. `stableTieBreak`（正例）：同优先级按次序升序，order 0 居前。
5. `winnersTopGroup`（正例）：最高优先级组两条并列，低优先级落选。
6. `distinctValuesNoCross`（正例）：同字段不同取值不交叉；缺取值回空命中。
7. `missingFieldEmpty`（边界）：字段缺席，命中胜者皆空，PLAIN 基线。
8. `duplicateIdDedup`（边界）：同编号重复挂表，命中去重只留一条。
9. `priorityClampedHigh`（边界）：优先级 150 夹回 100，CLAMPED。
10. `priorityClampedLow`（边界）：优先级 -5 夹回 0，CLAMPED。
11. `tieGroupCount`（边界）：胜者组同优先级同次序记 1 个平局组，ASSUMED。
12. `emptyConditionsInvalid`（非法）：空条件表 INVALID，命中胜者皆空。
13. `invalidNegativeIdExcluded`（非法）：id<0 不入表，建表回执记 1 条剔除。
14. `blankFieldAndValueExcluded`（非法）：空白字段与空取值剔除，记 2 条非法。
15. `statsSnapshotBuckets`（统计）：建表剔除数 / 钳制数与查询命中胜者照计（rounds 2、entry 3、query 2、match 2、winner 1、assumed 0、clamped 2、invalid 2）。

### timer2（15 条）

1. `placeNearFuture`（正例）：延时 5 落槽 5、轮次 0，PLAIN，在轮 1 条。
2. `roundComputation`（正例）：延时 35，槽 3、轮次 2。
3. `drainExpiredTaken`（正例）：延时 0 落槽 0 轮次 0，出轮即取出。
4. `nonExpiredMigrated`（边界）：轮次 1 任务不到期迁移留下，轮次减到 0。
5. `emptyBucketSkipped`（边界）：空轮出轮记 1 次空槽跳过，取出迁移皆空。
6. `cursorWrapRoundIncrements`（边界）：游标推进满一轮回绕 0，轮次 +1。
7. `batchDrainSameSlot`（正例）：同槽两条到期任务批量取出，保入轮次序。
8. `delayExactlySpan`（边界）：延时恰等于轮宽 16，落槽 0、轮次 1。
9. `overdueAssumed`（推定）：逾期任务 ASSUMED、轮次 -1，下次出轮即取，回执 ASSUMED。
10. `spanClamped`（钳制）：轮宽 0 夹回 16 槽，形态 clamped，入轮回执 CLAMPED。
11. `overdueSlotNonNegative`（边界）：逾期任务落当前游标槽，不出现负槽号。
12. `negativeIdInvalid`（非法）：id<0 标 INVALID，不入轮。
13. `negativeDeadlineInvalid`（非法）：截止时刻 <0 标 INVALID，不入轮。
14. `migratedRoundDecrement`（跨轮）：轮次 2 迁移后减到 1，再经一轮回绕到期取出。
15. `statsSnapshotBuckets`（统计）：入轮 PLAIN / ASSUMED / INVALID / CLAMPED 与出轮照计（rounds 6、place 4、drain 2、taken 2、migrated 0、skippedEmpty 1、assumed 1、clamped 3、invalid 1）。

## §四闸末行原文

- `kotlin-syntax-lint.py`（15 件）：`KOTLIN-LINT: PASS（15 个文件）`
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3074 个 .kt 无平台/androidx 与 ui 反向依赖`
- `check-orphan-entries.py`（默认根）：`ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）`
- `check-line-budget.py`（15 件）：`LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）`，15 件全部 IN-BAND。

## §三态说明

三包各自在包内自声明枚举，不跨包引用；口径统一为 PLAIN 基线 + 三类兜底态：

- bitset2 `BitMark2`：ASSUMED 空集无跨度可估密度，按稀疏占位推定；CLAMPED rank 下标越出词表容量夹回末位、密度阈值越界 [0,1] 夹回端点；INVALID 负下标、select 位次 <0 或越出基数。
- ruleidx2 `RuleMark2`：ASSUMED 同优先级同次序并列平局，按入表先后推定保留；CLAMPED 优先级越出 [0,100] 夹回端点；INVALID 条件表为空、条目 id<0、字段或取值为空。
- timer2 `WheelMark2`：ASSUMED 截止早于当前时刻，按即刻到期推定入轮；CLAMPED 轮宽 ≤0 夹回默认 16 槽；INVALID 编号 <0、截止时刻 <0。

三态均以枚举收口，上层按态分支可在编译期穷尽检查；非法回执不进正式统计口径。

## §二三阶影响

- bitset2 二阶：上层若用 rank/select 做章节或命中定位，越界 clamp 口径必须与显示层一致，否则末页 / 末位会出现多取一位或漏取；三阶：稀疏 / 稠密切换阈值若被多处复算，阈值口径需统一，避免同一集合在两处落出两种形态。本层不做持久化，位图序列化与压缩归上层。
- ruleidx2 二阶：并列平局 ASSUMED 的次序若被上层当成确定胜负，同优先级条目在重复查询间会抖动；上层须把 ASSUMED 组视为平权候选。三阶：倒排表构造后只读，规则热更新须新建实例重建，不能原地改表；优先级区间 [0,100] 与既有规则体系的区间口径需在接线层核对对齐。
- timer2 二阶：本层只算不调度，到期取出后的真正回调归上层；轮次减一口径若与上层心跳步频不符，会出现误取或漏取。三阶：空槽跳过计数只服务性能画像，不能当作任务积压数；逾期 ASSUMED 任务即刻取出，上层须自行兜底重复到期与幂等。
- 跨包边界：三包互不 import，亦不依赖既有 a2 包；后续接线层可分别组合（如规则索引命中结果喂给位集去重、位集席位喂给时间轮编号），组合口径归接线单。

## §未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 45 条断言期望值待 CI 测试轮验。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 45 条后基线抬升由调度侧同提交处理。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 `core/a2/bitset2|ruleidx2|timer2`，接线后回扫静态引用。
- 并发与内存画像：位集规模上限、倒排表条目体量、时间轮任务存量均未压测；当前为纯算口径，容量档位归上层配置。

域: core/a2/bitset2,core/a2/ruleidx2,core/a2/timer2
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W353 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 8
