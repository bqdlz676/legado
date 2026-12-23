# 写码-W465-批单-shelfcolophon-inkapricot-readingpavement-20261205

## §范围
一次性写码单 W-465：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfcolophon/`：ShelfcolophonModel.kt / ShelfcolophonHost.kt / ShelfcolophonStats.kt
2. `inkapricot/`：InkapricotModel.kt / InkapricotHost.kt / InkapricotStats.kt
3. `readingpavement/`：ReadingpavementModel.kt / ReadingpavementHost.kt / ReadingpavementStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfcolophon/ShelfcolophonHostTest.kt`（14 条 @Test）
2. `inkapricot/InkapricotHostTest.kt`（15 条 @Test）
3. `readingpavement/ReadingpavementHostTest.kt`（15 条 @Test）

合计 12 文件，物理行 1608；@Test 共 44 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfcolophon（书架题签）
- ① labelWidthMm 钳到 [20, 120]，越界计 clamped：`ShelfcolophonHost.kt:134`（clamped 判定）、`:135`（coerceIn）。
- ② glyphDensity 钳到 [0, 1]，越界计 clamped：`ShelfcolophonHost.kt:180`、`:181`。
- ③ legibility = min(1, labelWidthMm/120 × 0.5 + (1 − glyphDensity) × 0.5)，钳到 [0,1]：`ShelfcolophonHost.kt:220`（recomputeLegibility）、`:224`（min + coerceIn）。
- ④ legibility < 0.3 时 crowded=true，计 crowded：`ShelfcolophonHost.kt:140`、`:185`（阈值判定）、`:255`（状态落盘）。
- ⑤ 同宽同密幂等，计 idempotent：`ShelfcolophonHost.kt:126`、`:173`。
- ⑥ Ready/Degraded(有 clamped/crowded)/Empty(未设签宽)/Failed：`ShelfcolophonHost.kt:230-236`（refreshStage，`:232` Empty）。

### 包 B inkapricot（墨杏）
- ① fruitCount 钳到 [1, 12]，越界计 clamped：`InkapricotHost.kt:134`、`:135`。
- ② dotDensity 钳到 [0, 1]，越界计 clamped：`InkapricotHost.kt:180`、`:181`。
- ③ balance = min(1, (1 − |fruitCount−5|/7) × 0.6 + (1 − dotDensity) × 0.4)，钳到 [0,1]：`InkapricotHost.kt:220`（recomputeBalance）、`:225`（min + coerceIn）。
- ④ dotDensity > 0.85 时 piled=true，计 piled：`InkapricotHost.kt:140`、`:185`（阈值判定）、`:256`（状态落盘）。
- ⑤ 同果数同墨密幂等，计 idempotent：`InkapricotHost.kt:126`、`:173`。
- ⑥ Ready/Degraded(clamped/piled)/Empty(未设杏果)/Failed：`InkapricotHost.kt:230-236`（`:233` Empty）。

### 包 C readingpavement（阅读铺地）
- ① jointWidthMm 钳到 [0, 20]，越界计 clamped：`ReadingpavementHost.kt:137`、`:138`。
- ② frictionCoef 钳到 [0.1, 1]，越界计 clamped：`ReadingpavementHost.kt:183`、`:184`。
- ③ steadiness = min(1, frictionCoef × 0.8 + (1 − jointWidthMm/20) × 0.2)，钳到 [0,1]：`ReadingpavementHost.kt:225`（recomputeSteadiness）、`:229`（min + coerceIn）。
- ④ frictionCoef < 0.35 时 slippery=true，计 slippery：`ReadingpavementHost.kt:143`、`:189`（阈值判定）、`:260`（状态落盘）。
- ⑤ 同缝宽同摩擦幂等，计 idempotent：`ReadingpavementHost.kt:129`、`:176`。
- ⑥ Ready/Degraded(clamped/slippery)/Empty(未设缝宽)/Failed：`ReadingpavementHost.kt:234-240`（`:237` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfcolophon|inkapricot|readingpavement'` → `inkapricot` / `readingpavement` / `shelfcolophon`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfcolophon|inkapricot|readingpavement'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfcolophon|Inkapricot|Readingpavement|ColophonSpec|ColophonState|ApricotSpec|ApricotState|PavementSpec|PavementState'`，12 个生产/测试基名各计数 = 1（Inkapricot/Readingpavement/Shelfcolophon 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfcolophon|ColophonState|Inkapricot|ApricotSpec|ApricotState|Readingpavement|PavementSpec|PavementState' core --include=*.kt | grep -vE '/(shelfcolophon|inkapricot|readingpavement)/'`，无文件命中（rc=1）；旧 `core/text/layout/colophon/` 目录仅路径含子串 colophon，其自身 `ColophonSpec` 属另一包，未引用本单任何新符号。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfcolophon|inkapricot|readingpavement|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3133 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（墨密/墨点/摩擦）在第一维（签宽/果数/缝宽）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包辨识度恰 0.30 不拥挤；B 包墨点恰 0.85 不堆叠；C 包摩擦恰 0.35 不打滑，三条闸门均为严格比较，等号用例已入单测，越线一侧（0.2917 / 0.86 / 0.34）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成拥挤/堆叠/打滑；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负辨识度/负得宜度/负安稳度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 44 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 44 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfcolophon`，类名前缀 `Shelfcolophon*`（Spec/State 取 `Colophon*`）；B 包 `inkapricot` → `Inkapricot*`（Spec/State 取 `Apricot*`）；C 包 `readingpavement` → `Readingpavement*`（Spec/State 取 `Pavement*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfcolophonHost/InkapricotHost/ReadingpavementHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架题签辨识、墨杏疏密、铺地安稳对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：C 包摩擦系数未设置前内部默认 0f，若不加守卫会被 `friction < 0.35` 误判为打滑；本单已加 `frictionKnown` 守卫，摩擦未设前不出打滑标记。A/B 两包默认值不触发对应负向标记（默认墨密 0 提高辨识度、默认墨点 0 不堆叠），无需同类守卫。
- 待裁：既有 `core/text/layout/colophon/` 已存在同名 `data class ColophonSpec`；本包 `ColophonSpec`/`ColophonState` 处于不同包，本单测试均显式 import 本包符号，无编译歧义；后续若出现跨包引用须写显式 FQN，两个同名类是否统一命名留待后续批次裁决，本单不改既有件。
- 已处置：写码自检中确定 B 包果数为 Int，离差路径 `abs(fruitCount − 5).toFloat() / 7f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。

---
域: core/host/{shelfcolophon,inkapricot,readingpavement}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W465 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
