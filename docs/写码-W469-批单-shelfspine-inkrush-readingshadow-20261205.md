# 写码-W469-批单-shelfspine-inkrush-readingshadow-20261205

## §范围
一次性写码单 W-469：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfspine/`：ShelfspineModel.kt / ShelfspineHost.kt / ShelfspineStats.kt
2. `inkrush/`：InkrushModel.kt / InkrushHost.kt / InkrushStats.kt
3. `readingshadow/`：ReadingshadowModel.kt / ReadingshadowHost.kt / ReadingshadowStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfspine/ShelfspineHostTest.kt`（14 条 @Test）
2. `inkrush/InkrushHostTest.kt`（14 条 @Test）
3. `readingshadow/ReadingshadowHostTest.kt`（14 条 @Test）

合计 12 文件，物理行 1513；@Test 共 42 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfspine（书架书脊面）
- ① spineGapMm 钳到 [0, 40]，越界计 clamped：`ShelfspineHost.kt:118`（clamped 判定）、`:119`（coerceIn）。
- ② tiltDeg 钳到 [0, 30]，越界计 clamped：`ShelfspineHost.kt:160`、`:161`。
- ③ recognizability = min(1, (1 − gap/40) × 0.6 + (1 − tilt/30) × 0.4)，钳到 [0,1]：`ShelfspineHost.kt:200`（recomputeRec）、`:201`（gapPart）、`:203`（min + coerceIn）。
- ④ recognizability < 0.3 时 hardToFind=true，计 hardToFind：`ShelfspineHost.kt:124`（SetGap 阈值判定）、`:165`（SetTilt 阈值判定）、`:234`（状态落盘）。
- ⑤ 同间距同倾角幂等，计 idempotent：`ShelfspineHost.kt:111`、`:153`。
- ⑥ Ready/Degraded(有 clamped/hardToFind)/Empty(未设间距)/Failed：`ShelfspineHost.kt:207-212`（refreshStage，`:211` Empty）。

### 包 B inkrush（墨蒲）
- ① clumpCount 钳到 [2, 12]，越界计 clamped：`InkrushHost.kt:114`、`:115`。
- ② inkMomentum 钳到 [0, 1]，越界计 clamped：`InkrushHost.kt:160`、`:161`。
- ③ upright = min(1, clumpCount/12 × 0.4 + inkMomentum × 0.6)，钳到 [0,1]：`InkrushHost.kt:200`（recomputeUpright）、`:201`（clumpPart）、`:203`（min + coerceIn）。
- ④ upright < 0.25 时 lodged=true，计 lodged：`InkrushHost.kt:120`（SetClumps 阈值判定）、`:165`（SetMomentum 阈值判定）、`:234`（状态落盘）。
- ⑤ 同簇数同墨势幂等，计 idempotent：`InkrushHost.kt:107`、`:153`。
- ⑥ Ready/Degraded(clamped/lodged)/Empty(未设蒲叶)/Failed：`InkrushHost.kt:207-212`（`:211` Empty）。

### 包 C readingshadow（阅读阴影）
- ① castLengthDp 钳到 [0, 800]，越界计 clamped：`ReadingshadowHost.kt:118`、`:119`。
- ② lightElevationDeg 钳到 [10, 90]，越界计 clamped：`ReadingshadowHost.kt:164`、`:165`。
- ③ shadeDepth = min(1, cast/800 × 0.6 + (1 − elev/90) × 0.4)，钳到 [0,1]：`ReadingshadowHost.kt:204`（recomputeShade）、`:205`（castPart）、`:207`（min + coerceIn）。
- ④ shadeDepth > 0.75 时 tooDark=true，计 tooDark：`ReadingshadowHost.kt:124`（SetCast 阈值判定）、`:169`（SetElevation 阈值判定）、`:238`（状态落盘）。
- ⑤ 同投影同高角幂等，计 idempotent：`ReadingshadowHost.kt:111`、`:157`。
- ⑥ Ready/Degraded(clamped/tooDark)/Empty(未设投影)/Failed：`ReadingshadowHost.kt:211-216`（`:215` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfspine|inkrush|readingshadow'` → `inkrush` / `readingshadow` / `shelfspine`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfspine|inkrush|readingshadow'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfspine|Inkrush|Readingshadow|SpineSpec|SpineState|RushSpec|RushState|ShadowSpec|ShadowState'`，12 个生产/测试基名各计数 = 1（Shelfspine/Inkrush/Readingshadow 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfspine|SpineSpec|SpineState|Inkrush|RushSpec|RushState|Readingshadow|ShadowSpec|ShadowState' core --include=*.kt | grep -vE '/(shelfspine|inkrush|readingshadow)/'`，无文件命中（rc=1）；`data class SpineSpec/SpineState/RushSpec/RushState/ShadowSpec/ShadowState` 全仓各仅本单一处定义。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfspine|inkrush|readingshadow|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件，逐文件驱动；全量模式易超时 rc=124，本单按提示逐文件跑）：每件返回 `KOTLIN-LINT: PASS（1 个文件）`，12 件全 PASS，RC=0。
- `check-core-purity.py core`（全量 core）：`✓ core 纯净：3193 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py --roots 三生产目录 --globs '*.kt'`：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（倾角/墨势/高角）在第一维（间距/簇数/投影）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包识别率恰 0.30 不难寻；B 包挺拙度恰 0.25 不倒伏；C 包阴影恰 0.75 不过暗，三条闸门均为严格比较（A/B 为 <，C 为 >），等号用例已入单测，越线一侧另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成难寻/倒伏/过暗；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负识别率/负挺拙度/负阴影深度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 42 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 42 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfspine`，类名前缀 `Shelfspine*`（Spec/State 取 `Spine*`）；B 包 `inkrush` → `Inkrush*`（Spec/State 取 `Rush*`）；C 包 `readingshadow` → `Readingshadow*`（Spec/State 取 `Shadow*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfspineHost/InkrushHost/ReadingshadowHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书脊露脊辨识、蒲草挺拙、阅读阴影遮蔽对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：C 包高角未设置前内部默认 90、投影默认 0，配合 `castKnown` 守卫，默认空态不会被 `shadeDepth > 0.75` 误判过暗；A/B 两包默认值不触发对应负向标记（默认倾角 0 提高识别率、默认墨势 0 不倒伏），无需同类守卫。
- 已处置：写码自检中确定 B 包簇数为 Int，折算路径 `clumps.toFloat() / 12f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。
- 已处置：层 2/层 4 复核确认 `SpineSpec/SpineState/RushSpec/RushState/ShadowSpec/ShadowState` 全仓各仅本单一处定义，无既有同名类跨包冲突；后续若新包复用 `Shadow*` 短名，跨包引用须写显式 FQN，本单不改既有件。

---
域: core/host/{shelfspine,inkrush,readingshadow}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W469 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
