# 写码-W467-批单-shelfkerf-inkchar-readingapron-20261205

## §范围
一次性写码单 W-467：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfkerf/`：ShelfkerfModel.kt / ShelfkerfHost.kt / ShelfkerfStats.kt
2. `inkchar/`：InkcharModel.kt / InkcharHost.kt / InkcharStats.kt
3. `readingapron/`：ReadingapronModel.kt / ReadingapronHost.kt / ReadingapronStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfkerf/ShelfkerfHostTest.kt`（15 条 @Test）
2. `inkchar/InkcharHostTest.kt`（16 条 @Test）
3. `readingapron/ReadingapronHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1545；@Test 共 47 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfkerf（书架锯缝）
- ① gapWidthMm 钳到 [0, 20]，越界计 clamped：`ShelfkerfHost.kt:109`（clamped 判定）、`:110`（coerceIn）。
- ② bookThicknessDeltaMm 钳到 [-10, 30]，越界计 clamped：`ShelfkerfHost.kt:151`、`:152`。
- ③ fit = min(1, 1 − |gapWidthMm − bookThicknessDeltaMm| / 30)，钳到 [0,1]：`ShelfkerfHost.kt:229`（computeFit）、`:231`（min + coerceIn）。
- ④ fit < 0.2 时 pinching=true，计 pinching：`ShelfkerfHost.kt:123`、`:164`（标记分支）、`:235`（阈值判定）、`:223`（状态落盘）。
- ⑤ 同缝宽同厚差幂等，计 idempotent：`ShelfkerfHost.kt:112`、`:153`。
- ⑥ Ready/Degraded(有 clamped/pinching)/Empty(未设锯缝)/Failed：`ShelfkerfHost.kt:198-200`（refreshStage，`:198` Empty）。

### 包 B inkchar（墨焦）
- ① scorchAreaRatio 钳到 [0, 1]，越界计 clamped：`InkcharHost.kt:114`、`:115`。
- ② inkScorch 钳到 [0, 1]，越界计 clamped：`InkcharHost.kt:156`、`:157`。
- ③ remnant = min(1, area × 0.6 + scorch × 0.4)，钳到 [0,1]：`InkcharHost.kt:234`（computeRemnant）、`:236`（min + coerceIn）。
- ④ area > 0.75 且 scorch > 0.75 时 smudged=true，计 smudged：`InkcharHost.kt:128`、`:169`（标记分支）、`:240`（阈值判定）、`:228`（状态落盘）。
- ⑤ 同面积同墨焦度幂等，计 idempotent：`InkcharHost.kt:117`、`:158`。
- ⑥ Ready/Degraded(clamped/smudged)/Empty(未设面积)/Failed：`InkcharHost.kt:203-205`（`:203` Empty）。

### 包 C readingapron（阅读围裙台）
- ① counterDepthMm 钳到 [300, 900]，越界计 clamped：`ReadingapronHost.kt:120`、`:121`。
- ② apronHeightMm 钳到 [0, 200]，越界计 clamped：`ReadingapronHost.kt:162`、`:163`。
- ③ support = min(1, depth/900 × 0.6 + height/200 × 0.4)，钳到 [0,1]：`ReadingapronHost.kt:242`（computeSupport）、`:244`（min + coerceIn）。
- ④ support < 0.3 时 stooping=true，计 stooping：`ReadingapronHost.kt:134`、`:176`（标记分支）、`:248`（阈值判定 + heightKnown 守卫）、`:236`（状态落盘）。
- ⑤ 同台深同台沿高幂等，计 idempotent：`ReadingapronHost.kt:123`、`:165`。
- ⑥ Ready/Degraded(clamped/stooping)/Empty(未设台深)/Failed：`ReadingapronHost.kt:211-213`（`:211` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfkerf|inkchar|readingapron'` → `inkchar` / `readingapron` / `shelfkerf`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfkerf|inkchar|readingapron'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfkerf|Inkchar|Readingapron|KerfSpec|KerfState|CharSpec|CharState|ApronSpec|ApronState'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfkerf|KerfState|KerfSpec|Inkchar|CharSpec|CharState|Readingapron|ApronSpec|ApronState' core --include=*.kt | grep -vE '/(shelfkerf|inkchar|readingapron)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfkerf|inkchar|readingapron|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件整体驱动）：RC=124（超时）。说明：并发争用下脚本每次调用重建全仓符号索引，整体驱动在 110s 内未返回，与派单预判一致；未改脚本。逐文件复用其 `strip_noise` + `check_balance` + `check_cond_trailing_comma` 本地复核：`CHECK files=12 bad=0`（配平与条件尾逗号无硬错）。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3193 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（厚差/墨焦度/台沿高）在第一维（缝宽/面积/台深）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包贴合度恰 0.20 不夹书；B 包面积或墨焦度恰 0.75 不脏污；C 包支撑恰 0.30 不屈背，三条闸门均为严格比较，等号用例已入单测，越线一侧（0.1667 / 0.9 双高 / 0.2）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成夹书/脏污/屈背；反之单维极端只触发自身标记，不产生复合误报。B 包脏污需面积与墨焦度双高，单维偏高不误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负贴合度/负残意/负支撑；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。三包入参均为 Float，除权除常数取 Float 字面量，无 Int/Float 混算风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 47 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 47 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfkerf`，类名前缀 `Shelfkerf*`（Spec/State 取 `Kerf*`）；B 包 `inkchar` → `Inkchar*`（Spec/State 取 `Char*`）；C 包 `readingapron` → `Readingapron*`（Spec/State 取 `Apron*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 时 `reason` 携带原始非有限值描述，该动作同时计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfkerfHost/InkcharHost/ReadingapronHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架锯缝贴合、墨焦残意、围裙台支撑对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：C 包台沿高未设置前内部默认 0f，若不加守卫，浅台面（台深 300）会被 `support < 0.3` 误判为屈背；本单已加 `heightKnown` 守卫，台沿高就绪前不出 stooping 标记。A/B 两包默认值不触发对应负向标记（默认厚差 0 时贴合度 ≥0.333、默认墨焦度 0 不脏污），无需同类守卫。
- 已处置：并发环境下 `kotlin-syntax-lint.py` 整体驱动因重建全仓符号索引超时（rc=124）；本单未改脚本，改为逐文件复用其配平与条件尾逗号判定函数复核，12 件 bad=0；CI 轮次仍以云端编译 + 单测为准。
- 待裁：`CharSpec`/`CharState` 命名与仓内其他 char* 包是否存在跨包同名类——本次全仓 grep 无同名符号，测试均显式 import 本包符号，无编译歧义；后续若出现跨包引用须写显式 FQN，是否统一命名留待后续批次裁决，本单不改既有件。
- 判废：本单无判废件、无对照组件。

---
域: core/host/{shelfkerf,inkchar,readingapron}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W467 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
