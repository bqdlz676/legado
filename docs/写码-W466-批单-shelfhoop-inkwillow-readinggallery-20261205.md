# 写码-W466-批单-shelfhoop-inkwillow-readinggallery-20261205

## §范围
一次性写码单 W-466：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfhoop/`：ShelfhoopModel.kt / ShelfhoopHost.kt / ShelfhoopStats.kt
2. `inkwillow/`：InkwillowModel.kt / InkwillowHost.kt / InkwillowStats.kt
3. `readinggallery/`：ReadinggalleryModel.kt / ReadinggalleryHost.kt / ReadinggalleryStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfhoop/ShelfhoopHostTest.kt`（14 条 @Test）
2. `inkwillow/InkwillowHostTest.kt`（14 条 @Test）
3. `readinggallery/ReadinggalleryHostTest.kt`（14 条 @Test）

合计 12 文件，物理行 1563；@Test 共 42 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfhoop（书架箍带）
- ① bandWidthMm 钳到 [5, 40]，越界计 clamped：`core/src/main/java/io/legado/app/core/host/shelfhoop/ShelfhoopHost.kt:137`（clamped 判定）、`:138`（coerceIn）。
- ② tensionN 钳到 [0, 80]，越界计 clamped：`ShelfhoopHost.kt:183`、`:184`。
- ③ binding = min(1, bandWidthMm/40 × 0.5 + tensionN/80 × 0.5)，钳到 [0,1]：`ShelfhoopHost.kt:223`（recomputeBinding）、`:227`（min + coerceIn）。
- ④ tensionN > 60 时 overCompressed=true，计 overCompressed：`ShelfhoopHost.kt:143`、`:188`（阈值判定），状态落盘见 `:254`（publish）。
- ⑤ 同宽同紧幂等，计 idempotent：`ShelfhoopHost.kt:129-130`、`:176`。
- ⑥ Ready/Degraded(有 clamped/overCompressed)/Empty(未设带宽)/Failed：`ShelfhoopHost.kt:231-237`（`:235` Empty）。

### 包 B inkwillow（墨柳）
- ① threadCount 钳到 [5, 30]，越界计 clamped：`core/src/main/java/io/legado/app/core/host/inkwillow/InkwillowHost.kt:130`、`:131`。
- ② inkDroop 钳到 [0, 1]，越界计 clamped：`InkwillowHost.kt:176`、`:177`。
- ③ sway = min(1, threadCount/30 × 0.5 + inkDroop × 0.5)，钳到 [0,1]：`InkwillowHost.kt:216`（recomputeSway）、`:220`（min + coerceIn）。
- ④ inkDroop > 0.85 时 tangled=true，计 tangled：`InkwillowHost.kt:136`、`:181`（阈值判定），状态落盘见 `:247`（publish）。
- ⑤ 同丝数同垂度幂等，计 idempotent：`InkwillowHost.kt:122-123`、`:169`。
- ⑥ Ready/Degraded(clamped/tangled)/Empty(未设柳丝)/Failed：`InkwillowHost.kt:225-231`（`:228` Empty）。

### 包 C readinggallery（阅读画廊）
- ① paintingGapDp 钳到 [100, 800]，越界计 clamped：`core/src/main/java/io/legado/app/core/host/readinggallery/ReadinggalleryHost.kt:138`、`:139`。
- ② viewDistanceDp 钳到 [300, 1600]，越界计 clamped：`ReadinggalleryHost.kt:184`、`:185`。
- ③ comfort = min(1, (1 − |视距−间距×2|/1600) × 0.7 + 间距/800 × 0.3)，钳到 [0,1]：`ReadinggalleryHost.kt:224`（recomputeComfort）、`:229`（min + coerceIn）。
- ④ comfort < 0.25 时 cramped=true，计 cramped：`ReadinggalleryHost.kt:144`、`:189`（阈值判定），状态落盘见 `:256`（publish）。
- ⑤ 同间距同视距幂等，计 idempotent：`ReadinggalleryHost.kt:130-131`、`:177`。
- ⑥ Ready/Degraded(clamped/cramped)/Empty(未设间距)/Failed：`ReadinggalleryHost.kt:234-240`（`:237` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfhoop|inkwillow|readinggallery'` → `inkwillow` / `readinggallery` / `shelfhoop`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfhoop|inkwillow|readinggallery'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfhoop|Inkwillow|Readinggallery|HoopSpec|HoopState|WillowSpec|WillowState|GallerySpec|GalleryState'`，12 个生产/测试基名各计数 = 1（Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfhoop|HoopSpec|HoopState|Inkwillow|WillowSpec|WillowState|Readinggallery|GallerySpec|GalleryState' core app --include=*.kt | grep -vE '/(shelfhoop|inkwillow|readinggallery)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfhoop|inkwillow|readinggallery|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：整体驱动与逐文件驱动均 RC=124 超时（闸口内部 `check_symbol_origin → pkg_decls → _kt_files` 对仓内做递归 glob，本环境该全仓扫描路径基建慢，非本单文件触发）；已隔离调用脚本自带 S1/S2 检查（括号配平 + 条件尾逗号）对 12 文件单独跑，末行 `S1/S2 括号配平+条件尾逗号: 12 文件, bad=0`。S8 符号起源等其余子检查未在本环境跑成，如实标注。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3193 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（紧力/垂度/视距）在第一维（带宽/丝数/间距）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包紧力恰 60.0 不压伤；B 包垂度恰 0.85 不垂乱；C 包舒适度恰 0.25 不局促，三条闸门均为严格比较，等号用例已入单测，越线一侧（70 / 0.9 / 0.125）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成压伤/垂乱/局促；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负束固率/负风摆/负舒适度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 42 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 42 条后基线抬升由调度侧同提交处理。
- lint 全量子检查：S8 符号起源、S9 内部引用等子检查因闸口全仓 glob 超时未跑成，仅 S1/S2 在隔离路径验证；其余子检查结论待 CI 或闸口提速后补验。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfhoop`，类名前缀 `Shelfhoop*`（Spec/State 取 `Hoop*`）；B 包 `inkwillow` → `Inkwillow*`（Spec/State 取 `Willow*`）；C 包 `readinggallery` → `Readinggallery*`（Spec/State 取 `Gallery*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfhoopHost/InkwillowHost/ReadinggalleryHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架箍带束固、墨柳风摆、画廊舒适对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：B 包丝数为 Int，折算路径 `threads.toFloat() / THREAD_BASE * THREAD_WEIGHT` 显式转 Float，基准常量取 Int、权重取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。
- 已处置：C 包舒适度公式内 `abs(distance - gap * 2f) / DISTANCE_SPAN` 先算视距与间距两倍的离差再配权重，任何负向余量由末尾 `coerceIn(0, 1)` 兜底，不会产出负舒适度或超 1 舒适度。
- 待裁：层 4 已扫本包短名（Hoop/Willow/Gallery）在仓内无跨包引用；后续若出现跨包引用须写显式 FQN，两个同名类是否统一命名留待后续批次裁决，本单不改既有件。
- 已入队：`kotlin-syntax-lint.py` 在本环境仓内递归 glob 超时（rc=124），其 S8 符号起源检查依赖全仓 `_kt_files()` 扫描；建议后续把该闸拆成「单文件 S1/S2 快检 + 增量符号起源」两段，避免每次派单都卡在全仓遍历，本单未改动闸口脚本。

---
域: core/host/{shelfhoop,inkwillow,readinggallery}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W466 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
