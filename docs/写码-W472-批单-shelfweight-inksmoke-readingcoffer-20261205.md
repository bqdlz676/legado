# 写码-W472-批单-shelfweight-inksmoke-readingcoffer-20261205

## §范围
一次性写码单 W-472：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfweight/`：ShelfweightModel.kt / ShelfweightHost.kt / ShelfweightStats.kt
2. `inksmoke/`：InksmokeModel.kt / InksmokeHost.kt / InksmokeStats.kt
3. `readingcoffer/`：ReadingcofferModel.kt / ReadingcofferHost.kt / ReadingcofferStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfweight/ShelfweightHostTest.kt`（16 条 @Test）
2. `inksmoke/InksmokeHostTest.kt`（16 条 @Test）
3. `readingcoffer/ReadingcofferHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1601；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfweight（书架压书石）
- ① stoneMassKg 钳到 [0.5, 5]，越界计 clamped：`ShelfweightHost.kt:136`（clamped 判定）、`:137`（coerceIn）。
- ② stackHeightMm 钳到 [50, 400]，越界计 clamped：`ShelfweightHost.kt:181`、`:182`。
- ③ steadiness = min(1, stoneMassKg/5 × 0.6 + (1 − stackHeightMm/400) × 0.4)，钳到 [0,1]：`ShelfweightHost.kt:221`（recomputeSteadiness）、`:225`（min + coerceIn）。
- ④ stackHeightMm > 320 时 overloaded=true，计 overloaded：`ShelfweightHost.kt:141`、`:186`（闸门 `:57` OVERLOAD_GATE）、`publish()` 状态落盘。
- ⑤ 同重同高幂等，计 idempotent：`ShelfweightHost.kt:129`、`:174`。
- ⑥ Ready/Degraded(有 clamped/overloaded)/Empty(未设石重)/Failed：`ShelfweightHost.kt:228-235`（`:233` Empty）。

### 包 B inksmoke（墨烟）
- ① wispCount 钳到 [1, 12]，越界计 clamped：`InksmokeHost.kt:129`、`:130`。
- ② inkDispersion 钳到 [0, 1]，越界计 clamped：`InksmokeHost.kt:174`、`:175`。
- ③ curling = min(1, wispCount/12 × 0.5 + inkDispersion × 0.5)，钳到 [0,1]：`InksmokeHost.kt:214`（recomputeCurling）、`:218`（min + coerceIn）。
- ④ inkDispersion > 0.9 时 turbid=true，计 turbid：`InksmokeHost.kt:134`、`:179`（闸门 `:54` TURBID_GATE）、`publish()` 状态落盘。
- ⑤ 同缕同散幂等，计 idempotent：`InksmokeHost.kt:122`、`:167`。
- ⑥ Ready/Degraded(clamped/turbid)/Empty(未设烟缕)/Failed：`InksmokeHost.kt:221-228`（`:226` Empty）。

### 包 C readingcoffer（阅读藻井）
- ① cofferCells 钳到 [4, 64]，越界计 clamped：`ReadingcofferHost.kt:132`、`:133`。
- ② cofferDepthDp 钳到 [20, 300]，越界计 clamped：`ReadingcofferHost.kt:177`、`:178`。
- ③ reverberation = min(1, cofferDepthDp/300 × 0.6 + cofferCells/64 × 0.4)，钳到 [0,1]：`ReadingcofferHost.kt:217`（recomputeReverb）、`:221`（min + coerceIn）。
- ④ reverberation > 0.8 时 noisy=true，计 noisy：`ReadingcofferHost.kt:137`、`:182`（闸门 `:57` NOISY_GATE）、`publish()` 状态落盘。
- ⑤ 同格同深幂等，计 idempotent：`ReadingcofferHost.kt:125`、`:170`。
- ⑥ Ready/Degraded(clamped/noisy)/Empty(未设井格)/Failed：`ReadingcofferHost.kt:224-231`（`:229` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfweight|inksmoke|readingcoffer'` → `inksmoke` / `readingcoffer` / `shelfweight`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfweight|inksmoke|readingcoffer'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfweight|Inksmoke|Readingcoffer|WeightSpec|WeightState|SmokeSpec|SmokeState|CofferSpec|CofferState'`，12 个生产/测试基名各计数 = 1（Shelfweight/Inksmoke/Readingcoffer 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfweight|WeightSpec|WeightState|Inksmoke|SmokeSpec|SmokeState|Readingcoffer|CofferSpec|CofferState' core --include=*.kt | grep -vE '/(shelfweight|inksmoke|readingcoffer)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfweight|inksmoke|readingcoffer|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件，逐文件显式传参）：整批脚本在满槽并发下内部全仓 glob 慢，超时退出 RC=124（与既有批次同口径，非代码硬错）；按派单预案改直接调用脚本内 S1/S2 配平与条件尾逗号复核，末行 `KOTLIN-LINT-S1S2: PASS（12 个文件）`，RC=0。其余静态项（模板粘汉字 / 内联十六进制 / 可见性等）留云端 CI 兜底，未谎报整批 PASS。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3224 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（堆高/散度/井深）在第一维（石重/烟缕/井格）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包堆高恰 320mm 不判过载；B 包散度恰 0.9 不判浊塞；C 包回响恰 0.8 不判嘈杂，三条闸门均为严格比较（A/B 为严格大于，C 为严格大于），等号用例已入单测，越线一侧（330 / 0.95 / 满档格深）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成过载/浊塞/嘈杂；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负压稳度/负袅绕度/负回响度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B/C 两包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A 包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。
- 语法闸残余项：kotlin-syntax-lint 整批超时 RC=124，仅 S1/S2 配平与条件尾逗号经直接复核 PASS，模板粘汉字、内联十六进制、可见性等其余静态规则未在本单本地覆盖，待 CI 全量 lint。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfweight`，类名前缀 `Shelfweight*`（Spec/State 取 `Weight*`）；B 包 `inksmoke` → `Inksmoke*`（Spec/State 取 `Smoke*`）；C 包 `readingcoffer` → `Readingcoffer*`（Spec/State 取 `Coffer*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfweightHost/InksmokeHost/ReadingcofferHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架压书石压稳、墨烟袅绕浊塞、藻井聚音回响对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：三包第二维默认值 0f 均不触发对应负向标记（默认堆高 0 方向不抬压稳、默认散度 0 不增袅绕、默认井深 0 不抬回响）；首维未设守卫在 reject 分支，未就绪前不出任何负向标记，无需同类额外守卫。
- 待裁：本单 grep 已确认 `WeightSpec/WeightState/SmokeSpec/SmokeState/CofferSpec/CofferState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：B/C 包首维为 Int，折算路径 `wisps.toFloat()/WISP_DIV*WISP_WEIGHT`、`cells.toFloat()/CELL_DIV*CELL_WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A 包均为 Float 入参，无同类风险。
- 已入队：kotlin-syntax-lint 整批在满槽并发下 RC=124 超时，本单仅复核 S1/S2；建议调度侧后续把该闸拆成逐文件并行或给内部全仓 glob 加缓存，避免每次新单都靠绕过整批闸兜底。

---
域: core/host/{shelfweight,inksmoke,readingcoffer}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W472 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
