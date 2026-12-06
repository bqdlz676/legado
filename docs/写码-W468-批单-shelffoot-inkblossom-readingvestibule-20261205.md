# 写码-W468-批单-shelffoot-inkblossom-readingvestibule-20261205

## §范围
一次性写码单 W-468：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelffoot/`：ShelffootModel.kt / ShelffootHost.kt / ShelffootStats.kt
2. `inkblossom/`：InkblossomModel.kt / InkblossomHost.kt / InkblossomStats.kt
3. `readingvestibule/`：ReadingvestibuleModel.kt / ReadingvestibuleHost.kt / ReadingvestibuleStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelffoot/ShelffootHostTest.kt`（16 条 @Test）
2. `inkblossom/InkblossomHostTest.kt`（15 条 @Test）
3. `readingvestibule/ReadingvestibuleHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1580；@Test 共 47 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelffoot（书架地脚）
- ① padThicknessMm 钳到 [0, 30]，越界计 clamped：`ShelffootHost.kt:128`（clamped 判定）、`:129`（coerceIn）。
- ② floorSlopeDeg 钳到 [0, 5]，越界计 clamped：`ShelffootHost.kt:173`、`:174`。
- ③ levelMargin = min(1, padThicknessMm/30 × 0.5 + (1 − floorSlopeDeg/5) × 0.5)，钳到 [0,1]：`ShelffootHost.kt:213`（recomputeMargin）、`:215`（min + coerceIn）。
- ④ levelMargin < 0.3 时 needsLeveling=true，计 needsLeveling：`ShelffootHost.kt:133`、`:178`（阈值判定）。
- ⑤ 同厚度同坡度幂等，计 idempotent：`ShelffootHost.kt:121`、`:166`。
- ⑥ Ready/Degraded(有 clamped/needsLeveling)/Empty(未设脚垫)/Failed：`ShelffootHost.kt:218-225`（refreshStage，`:223` Empty）。

### 包 B inkblossom（墨花）
- ① petalCount 钳到 [3, 20]，越界计 clamped：`InkblossomHost.kt:121`、`:122`。
- ② inkBleed 钳到 [0, 1]，越界计 clamped：`InkblossomHost.kt:166`、`:167`。
- ③ bloom = min(1, petalCount/20 × 0.5 + (1 − inkBleed) × 0.5)，钳到 [0,1]：`InkblossomHost.kt:206`（recomputeBloom）、`:208`（min + coerceIn）。
- ④ inkBleed > 0.85 时 smeared=true，计 smeared：`InkblossomHost.kt:126`、`:171`（阈值判定）。
- ⑤ 同瓣数同墨晕幂等，计 idempotent：`InkblossomHost.kt:114`、`:159`。
- ⑥ Ready/Degraded(clamped/smeared)/Empty(未设花瓣)/Failed：`InkblossomHost.kt:211-219`（`:216` Empty）。

### 包 C readingvestibule（阅读门厅）
- ① depthDp 钳到 [300, 1500]，越界计 clamped：`ReadingvestibuleHost.kt:131`、`:132`。
- ② airChangePerHour 钳到 [0, 12]，越界计 clamped：`ReadingvestibuleHost.kt:176`、`:177`。
- ③ transition = min(1, depthDp/1500 × 0.5 + airChangePerHour/12 × 0.5)，钳到 [0,1]：`ReadingvestibuleHost.kt:218`（recomputeTransition）、`:220`（min + coerceIn）。
- ④ airChangePerHour < 2 时 stagnant=true，计 stagnant：`ReadingvestibuleHost.kt:136`、`:182`（阈值判定）。
- ⑤ 同进深同换气幂等，计 idempotent：`ReadingvestibuleHost.kt:124`、`:169`。
- ⑥ Ready/Degraded(clamped/stagnant)/Empty(未设进深)/Failed：`ReadingvestibuleHost.kt:223-231`（`:228` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelffoot|inkblossom|readingvestibule'` → `inkblossom` / `readingvestibule` / `shelffoot`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelffoot|inkblossom|readingvestibule'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelffoot|Inkblossom|Readingvestibule|FootSpec|FootState|BlossomSpec|BlossomState|VestibuleSpec|VestibuleState'`，12 个生产/测试基名各计数 = 1（Shelffoot/Inkblossom/Readingvestibule 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelffoot|FootState|Inkblossom|BlossomSpec|BlossomState|Readingvestibule|VestibuleSpec|VestibuleState' core --include=*.kt | grep -vE '/(shelffoot|inkblossom|readingvestibule)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelffoot|inkblossom|readingvestibule|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。三包互引扫描 `grep -hE '^import io\.legado\.app\.core\.host\.' <新12文件> | grep -vE 'io\.legado\.app\.core\.host\.(shelffoot|inkblossom|readingvestibule)\.'` 同样无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件，一次性驱动）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3193 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（坡度/墨晕/换气）在第一维（脚垫/花瓣/进深）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包裕度恰 0.30 不调平；B 包墨晕恰 0.85 不漶漫；C 包换气恰 2 不闷滞，三条闸门均为严格比较，等号用例已入单测，越线一侧（0.2833 / 0.86 / 1.9）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成调平/漶漫/闷滞；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负裕度/负绽势/负过渡；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，绽势折算显式 `petalCount.toFloat() / 20f`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 47 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 47 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelffoot`，类名前缀 `Shelffoot*`（Spec/State 取 `Foot*`）；B 包 `inkblossom` → `Inkblossom*`（Spec/State 取 `Blossom*`）；C 包 `readingvestibule` → `Readingvestibule*`（Spec/State 取 `Vestibule*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelffootHost/InkblossomHost/ReadingvestibuleHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架地脚调平、墨花漶漫、门厅闷滞对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：C 包换气次数未设置前内部默认 0f，若不加守卫会被 `airChangePerHour < 2` 误判为闷滞；本单已加 `airKnown` 守卫（`ReadingvestibuleHost.kt:136` 仅在换气已知后置位），单测 `depth alone does not flag stagnant before air is set` 锁定该口径。A/B 两包默认值不触发对应负向标记（默认坡度 0 抬高裕度、默认墨晕 0 不漶漫），无需同类守卫。
- 已修：自检确认 B 包首维花瓣数为 Int，绽势路径 `petalCount.toFloat() / 20f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。
- 待裁：层 4 已确认 `FootSpec`/`FootState`/`BlossomSpec`/`BlossomState`/`VestibuleSpec`/`VestibuleState` 在仓内无跨包同名冲突；后续若出现跨包引用须写显式 FQN，三包符号是否与既有命名进一步归并留待后续批次裁决，本单不改既有件。
- 已处置：并发争用下 lint 脚本递归 glob 全仓 5533 个 .kt 首轮耗时超 240s（实测 glob 130.98s、文件读取 6.05s，瓶颈在目录遍历而非正则）；本单一次性拉长超时驱动最终 PASS，超时风险属环境争用非代码缺陷；后续批次若再遇 rc=124，可错峰跑或提高单进程超时。

---
域: core/host/{shelffoot,inkblossom,readingvestibule}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W468 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
