# 写码-W464-批单-shelfrail-inkfern-readinglantern-20261205

## §范围
一次性写码单 W-464：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfrail/`：ShelfrailModel.kt / ShelfrailHost.kt / ShelfrailStats.kt
2. `inkfern/`：InkfernModel.kt / InkfernHost.kt / InkfernStats.kt
3. `readinglantern/`：ReadinglanternModel.kt / ReadinglanternHost.kt / ReadinglanternStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfrail/ShelfrailHostTest.kt`（14 条 @Test）
2. `inkfern/InkfernHostTest.kt`（14 条 @Test）
3. `readinglantern/ReadinglanternHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1483；@Test 共 44 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfrail（书架挡条）
- ① railHeightMm 钳到 [10, 60]，越界计 clamped：`ShelfrailHost.kt:101`（clamped 判定）、`:102`（coerceIn）。
- ② tiltDeg 钳到 [0, 45]，越界计 clamped：`ShelfrailHost.kt:143`、`:144`。
- ③ antiFall = min(1, 挡条高/60 × 0.7 + 倾角/45 × 0.3)，钳到 [0,1]：`ShelfrailHost.kt:221`（computeAntiFall）、`:223`（coerceIn）。
- ④ tiltDeg > 30 时 blocksRetrieval=true，计 blocks：`ShelfrailHost.kt:227`（blocksNow 判定）、`:117`/`:158`（BLOCKS 分支）、`:212`（状态落盘）。
- ⑤ 同高同倾角幂等，计 idempotent：`ShelfrailHost.kt:104-105`、`:145-146`。
- ⑥ Ready/Degraded(有 clamped/blocks)/Empty(未设挡条高)/Failed：`ShelfrailHost.kt:186-191`（refreshStage，`:190` Empty）。

### 包 B inkfern（墨蕨）
- ① frondCount 钳到 [3, 15]，越界计 clamped：`InkfernHost.kt:98`、`:99`。
- ② inkDepth 钳到 [0, 1]，越界计 clamped：`InkfernHost.kt:140`、`:141`。
- ③ spread = min(1, 羽片数/15 × 0.6 + (1 − 墨绿浓淡) × 0.4)，钳到 [0,1]：`InkfernHost.kt:218`（computeSpread）、`:220`（coerceIn）。
- ④ spread < 0.3 时 curled=true，计 curled：`InkfernHost.kt:224`（curledNow 判定）、`:114`/`:155`（CURLED 分支）、`:209`（状态落盘）。
- ⑤ 同羽片同浓淡幂等，计 idempotent：`InkfernHost.kt:101-102`、`:142-143`。
- ⑥ Ready/Degraded(clamped/curled)/Empty(未设羽片)/Failed：`InkfernHost.kt:183-188`（`:187` Empty）。

### 包 C readinglantern（阅读灯笼）
- ① wickLumen 钳到 [0, 500]，越界计 clamped：`ReadinglanternHost.kt:104`、`:105`。
- ② shadeTransmittance 钳到 [0, 1]，越界计 clamped：`ReadinglanternHost.kt:146`、`:147`。
- ③ illuminance = min(1, 灯芯亮度/500 × 灯罩透光率)，钳到 [0,1]：`ReadinglanternHost.kt:224`（computeIlluminance）、`:226`（coerceIn）。
- ④ illuminance > 0.8 且 shadeTransmittance > 0.7 时 glaring=true，计 glaring：`ReadinglanternHost.kt:230-231`（glaringNow 双条件）、`:120`/`:161`（GLARING 分支）、`:215`（状态落盘）。
- ⑤ 同亮度同透光率幂等，计 idempotent：`ReadinglanternHost.kt:107-108`、`:148-149`。
- ⑥ Ready/Degraded(clamped/glaring)/Empty(未设灯芯)/Failed：`ReadinglanternHost.kt:189-194`（`:193` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfrail|inkfern|readinglantern'` → `inkfern` / `readinglantern` / `shelfrail`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfrail|inkfern|readinglantern'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfrail|Inkfern|Readinglantern|RailSpec|RailState|FernSpec|FernState|LanternSpec|LanternState'`，12 个生产/测试基名各计数 = 1（ShelfrailHost/Model/Stats/HostTest、InkfernHost/Model/Stats/HostTest、ReadinglanternHost/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfrail|RailSpec|RailState|Inkfern|FernSpec|FernState|Readinglantern|LanternSpec|LanternState' core --include=*.kt | grep -vE '/(shelfrail|inkfern|readinglantern)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test`；`grep -vE 'shelfrail|inkfern|readinglantern|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3133 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（倾角/浓淡/透光率）在第一维未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/无限值进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：A 包倾角恰为 30°，严格大于不成立，不挡取书；只有倾角 >30° 才记 blocks。倾角 30 与 45 两端钳制均已入单测。
- 反例边界 2：B 包舒展度恰为 0.3，严格小于不成立，不团蹙；只有 spread <0.3 才记 curled。羽片 3、墨浓 1.0 时 spread=0.12，才判 curled。
- 反例边界 3：C 包刺目双条件缺一不可：illuminance=0.8（未严格大于闸门）或 shadeTransmittance=0.7（未严格大于闸门）均不刺目；测试已分别覆盖「透光率恰 0.7」与「照度恰 0.8」两条临界。
- 反例边界 4：各维负值一律钳到下限，不会产生负防倒率/负舒展度/负照度；NaN 与 ±∞ 不进钳制区间，直接落 Failed。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 44 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 44 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfrail`，类名前缀 `Shelfrail*`；B 包 `inkfern` → `Inkfern*`；C 包 `readinglantern` → `Readinglantern*`，与仓内 reading* 目录 → Reading* 约定一致。

## §新发现问题
- 已入队：三个 Host（ShelfrailHost/InkfernHost/ReadinglanternHost）及三包公开符号均无生产调用方，需后续接线单把三包接入挡条防倒、墨蕨舒展、灯笼照度对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：三包 Event 封闭集合未被 orphan 闸计入（闸只收 fun/class/object 声明），接线后需人工确认事件类型随 Host 一并挂接，避免只接 Host 漏发事件。
- 已处置：写码自检逐条比对红线，未发现占位断言/恒真断言，未发现手写 copy/equals/hashCode/toString；12 件行数预算全部 IN-BAND，无越界件。
- 判废：无（本单判废 0、对照组 0）。

---
域: core/host/{shelfrail,inkfern,readinglantern}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W464 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
