# 写码-W461-批单-shelfvalance-inkplum-readingatrium-20261205

## §范围
一次性写码单 W-461：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfvalance/`：ShelfvalanceModel.kt / ShelfvalanceHost.kt / ShelfvalanceStats.kt
2. `inkplum/`：InkplumModel.kt / InkplumHost.kt / InkplumStats.kt
3. `readingatrium/`：ReadingatriumModel.kt / ReadingatriumHost.kt / ReadingatriumStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfvalance/ShelfvalanceHostTest.kt`（14 条 @Test）
2. `inkplum/InkplumHostTest.kt`（14 条 @Test）
3. `readingatrium/ReadingatriumHostTest.kt`（14 条 @Test）

合计 12 文件，物理行 1584；@Test 共 42 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfvalance（书架挡帘）
- ① curtainLengthMm 钳到 [50, 400]，越界计 clamped：`ShelfvalanceHost.kt:139`（clamped 判定）、`:140`（coerceIn）。
- ② curtainWeightG 钳到 [20, 600]，越界计 clamped：`ShelfvalanceHost.kt:185`、`:186`。
- ③ dustShield = min(1, curtainLengthMm/400 × 0.6 + curtainWeightG/600 × 0.4)，钳到 [0,1]：`ShelfvalanceHost.kt:225`（recomputeShield）、`:229`（min + coerceIn）。
- ④ curtainLengthMm > 350 且 curtainWeightG > 400 时 dragging=true，计 dragging：`ShelfvalanceHost.kt:145`、`:190`（双条件）、`:260`（状态落盘）。
- ⑤ 同 length+weight 幂等，计 idempotent：`ShelfvalanceHost.kt:132`、`:178`。
- ⑥ Ready/Degraded(有 clamped/dragging)/Empty(未设帘长)/Failed：`ShelfvalanceHost.kt:232-239`（refreshStage，`:237` Empty）。

### 包 B inkplum（墨梅）
- ① branchZigzag 钳到 [3, 12]，越界计 clamped：`InkplumHost.kt:129`、`:130`。
- ② inkScorch 钳到 [0, 1]，越界计 clamped：`InkplumHost.kt:175`、`:176`。
- ③ crispness = min(1, branchZigzag/12 × 0.5 + (1 − inkScorch) × 0.5)，钳到 [0,1]：`InkplumHost.kt:215`（recomputeCrispness）、`:219`。
- ④ crispness < 0.3 时 clotted=true，计 clotted：`InkplumHost.kt:135`、`:180`（阈值判定）、`:250`（状态落盘）。
- ⑤ 同 zigzag+scorch 幂等，计 idempotent：`InkplumHost.kt:122`、`:168`。
- ⑥ Ready/Degraded(clamped/clotted)/Empty(未设折数)/Failed：`InkplumHost.kt:222-229`（`:227` Empty）。

### 包 C readingatrium（阅读中庭）
- ① atriumAreaDp2 钳到 [10000, 400000]，越界计 clamped：`ReadingatriumHost.kt:133`、`:134`。
- ② skylightRatio 钳到 [0, 1]，越界计 clamped：`ReadingatriumHost.kt:179`、`:180`。
- ③ flux = min(1, skylightRatio × 0.8 + atriumAreaDp2/400000 × 0.2)，钳到 [0,1]：`ReadingatriumHost.kt:219`（recomputeFlux）、`:223`。
- ④ flux < 0.25 时 gloom=true，计 gloom：`ReadingatriumHost.kt:139`、`:184`（阈值判定）、`:254`（状态落盘）。
- ⑤ 同 area+skylight 幂等，计 idempotent：`ReadingatriumHost.kt:126`、`:172`。
- ⑥ Ready/Degraded(clamped/gloom)/Empty(未设面积)/Failed：`ReadingatriumHost.kt:226-233`（`:231` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfvalance|inkplum|readingatrium'` → `inkplum` / `readingatrium` / `shelfvalance`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfvalance|inkplum|readingatrium'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfvalance|Inkplum|Readingatrium|ValanceSpec|ValanceState|PlumSpec|PlumState|AtriumSpec|AtriumState'`，12 个生产/测试基名各计数 = 1（InkplumHost/Model/Stats/HostTest、ReadingatriumHost/Model/Stats/HostTest、ShelfvalanceHost/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfvalance|ValanceSpec|ValanceState|Inkplum|PlumSpec|PlumState|Readingatrium|AtriumSpec|AtriumState' core --include=*.kt | grep -vE '/(shelfvalance|inkplum|readingatrium)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfvalance|inkplum|readingatrium|org.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3109 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（帘重/墨焦/天窗比）在第一维（帘长/折数/面积）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/无限值进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：A 包帘长 350、帘重 400，双条件均为严格大于，等号不成立不拖地；帘长 351、帘重 401 才判拖地，闸门临界用例已入单测。
- 反例边界 2：B 包折数 3、墨焦 0.65，清峭度恰 0.30，严格小于不成立不板结；墨焦 0.66 落到 0.295 判板结；C 包面积满档、天窗比 0.0625，通量恰 0.25，不幽暗，天窗比 0.05 落到 0.24 判幽暗。两条阈值临界均用「等号不判、越线才判」入测。
- 反例边界 3：A 包双条件缺一不可——帘长过长但帘重未过 400，或帘重过重但帘长未过 350，都不拖地；不会因单一维度极端就误报拖地。
- 反例边界 4：各维负值一律钳到下限，不会产生负遮尘率/负清峭度/负通量；NaN 与 ±∞ 不进钳制区间，直接落 Failed。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，折数项折算显式 `toFloat()`，避免 Int/Float 混算歧义。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 42 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 42 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfvalance`，类名前缀 `Shelfvalance*`（Spec/State 取 `Valance*`）；B 包 `inkplum` → `Inkplum*`（Spec/State 取 `Plum*`）；C 包 `readingatrium` → `Readingatrium*`（Spec/State 取 `Atrium*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfvalanceHost/InkplumHost/ReadingatriumHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架挡帘遮尘、墨梅清峭、中庭采光对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：复核既有参考包（inkcrane 及 W459 系列 shelfledgebeam/inkrock/readingbower）时发现，其 `fail()` 把 INVALID 输入也累加进 rejectedCount，而对应「失败后再投一件被拒」的测试期望 rejectedCount=1，存在重复计数差；本单三包已按「INVALID 不并入 rejectedCount」自洽实现，参考包口径是否统一或修其测试，留待后续批次裁决，本单不改既有件。
- 已处置：写码自检中确定 B 包折数为 Int，折算路径显式 `branchZigzag.toFloat()`，基准常量取 Float，消除 Int/Float 混算；同类混算在 A/C 两包均为 Float 入参，无该风险。

---
域: core/host/{shelfvalance,inkplum,readingatrium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W461 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
