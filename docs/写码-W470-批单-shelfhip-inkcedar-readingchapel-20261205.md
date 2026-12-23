# 写码-W470-批单-shelfhip-inkcedar-readingchapel-20261205

## §范围
一次性写码单 W-470：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfhip/`：ShelfhipModel.kt / ShelfhipHost.kt / ShelfhipStats.kt
2. `inkcedar/`：InkcedarModel.kt / InkcedarHost.kt / InkcedarStats.kt
3. `readingchapel/`：ReadingchapelModel.kt / ReadingchapelHost.kt / ReadingchapelStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfhip/ShelfhipHostTest.kt`（18 条 @Test）
2. `inkcedar/InkcedarHostTest.kt`（17 条 @Test）
3. `readingchapel/ReadingchapelHostTest.kt`（17 条 @Test）

合计 12 文件，物理行 1662；@Test 共 52 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfhip（书架脊木）
- ① hipThicknessMm 钳到 [8, 50]，越界计 clamped：`ShelfhipHost.kt:136`（clamped 判定）、`:137`（coerceIn）。
- ② totalLengthMm 钳到 [600, 3600]，越界计 clamped：`ShelfhipHost.kt:181`、`:182`。
- ③ bendResist = min(1, hipThicknessMm/50 × 0.6 + (1 − totalLengthMm/3600) × 0.4)，钳到 [0,1]：`ShelfhipHost.kt:221`（recomputeResist）、`:225`（min + coerceIn）。
- ④ bendResist < 0.35 时 needsSegment=true，计 needsSegment：`ShelfhipHost.kt:141`、`:186`（闸门 `:57` SEGMENT_GATE）、`publish()` 状态落盘。
- ⑤ 同厚同长幂等，计 idempotent：`ShelfhipHost.kt:129`、`:174`。
- ⑥ Ready/Degraded(有 clamped/needsSegment)/Empty(未设脊木厚)/Failed：`ShelfhipHost.kt:228-235`（`:233` Empty）。

### 包 B inkcedar（墨柏）
- ① trunkTwist 钳到 [1, 10]，越界计 clamped：`InkcedarHost.kt:129`、`:130`。
- ② inkAccumulation 钳到 [0, 1]，越界计 clamped：`InkcedarHost.kt:174`、`:175`。
- ③ antiquity = min(1, trunkTwist/10 × 0.5 + inkAccumulation × 0.5)，钳到 [0,1]：`InkcedarHost.kt:214`（recomputeAntiquity）、`:218`（min + coerceIn）。
- ④ antiquity < 0.25 时 rigid=true，计 rigid：`InkcedarHost.kt:134`、`:179`（闸门 `:54` RIGID_GATE）、`publish()` 状态落盘。
- ⑤ 同扭势同墨积幂等，计 idempotent：`InkcedarHost.kt:122`、`:167`。
- ⑥ Ready/Degraded(clamped/rigid)/Empty(未设扭势)/Failed：`InkcedarHost.kt:221-228`（`:226` Empty）。

### 包 C readingchapel（阅读小堂）
- ① naveHeightDp 钳到 [600, 2400]，越界计 clamped：`ReadingchapelHost.kt:133`、`:134`。
- ② glassRatio 钳到 [0, 1]，越界计 clamped：`ReadingchapelHost.kt:178`、`:179`。
- ③ solemnity = min(1, naveHeightDp/2400 × 0.7 + (1 − glassRatio) × 0.3)，钳到 [0,1]：`ReadingchapelHost.kt:218`（recomputeSolemnity）、`:222`（min + coerceIn）。
- ④ glassRatio > 0.85 时 dazzled=true，计 dazzled：`ReadingchapelHost.kt:138`、`:183`（闸门 `:54` DAZZLE_GATE）、`publish()` 状态落盘。
- ⑤ 同高同窗幂等，计 idempotent：`ReadingchapelHost.kt:126`、`:171`。
- ⑥ Ready/Degraded(clamped/dazzled)/Empty(未设堂高)/Failed：`ReadingchapelHost.kt:225-232`（`:230` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfhip|inkcedar|readingchapel'` → `inkcedar` / `readingchapel` / `shelfhip`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfhip|inkcedar|readingchapel'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfhip|Inkcedar|Readingchapel|HipSpec|HipState|CedarSpec|CedarState|ChapelSpec|ChapelState'`，12 个生产/测试基名各计数 = 1（Shelfhip/Inkcedar/Readingchapel 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfhip|HipSpec|HipState|Inkcedar|CedarSpec|CedarState|Readingchapel|ChapelSpec|ChapelState' core --include=*.kt | grep -vE '/(shelfhip|inkcedar|readingchapel)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfhip|inkcedar|readingchapel|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件，单次调用全量）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3193 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（全长/墨积/窗比）在第一维（脊木厚/扭势/堂高）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包抗弯度恰 0.35 不判分段；B 包苍古度恰 0.25 不判僵硬；C 包窗比恰 0.85 不判炫光，三条闸门均为严格比较（A/B 为严格小于，C 为严格大于），等号用例已入单测，越线一侧（29.16 厚度 / 扭势 4 / 窗比 0.86）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成分段/僵硬/炫光；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负抗弯度/负苍古度/负静穆度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 52 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 52 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfhip`，类名前缀 `Shelfhip*`（Spec/State 取 `Hip*`）；B 包 `inkcedar` → `Inkcedar*`（Spec/State 取 `Cedar*`）；C 包 `readingchapel` → `Readingchapel*`（Spec/State 取 `Chapel*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfhipHost/InkcedarHost/ReadingchapelHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架脊木分段、墨柏苍古、小堂静穆对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：三包第二维默认值 0f 均不触发对应负向标记（默认全长 3600 方向不抬抗弯、默认墨积 0 不增苍古、默认窗比 0 不炫光）；首维未设守卫在 reject 分支，未就绪前不出任何负向标记，无需同类额外守卫。
- 待裁：本单 grep 已确认 `HipSpec/HipState/CedarSpec/CedarState/ChapelSpec/ChapelState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：B 包扭势为 Int，折算路径 `twist.toFloat() / TWIST_DIV * TWIST_WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。

---
域: core/host/{shelfhip,inkcedar,readingchapel}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W470 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0
