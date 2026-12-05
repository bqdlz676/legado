# 写码-W459-批单-shelfledgebeam-inkrock-readingbower-20261205

## §范围
一次性写码单 W-459：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfledgebeam/`：ShelfledgebeamModel.kt / ShelfledgebeamHost.kt / ShelfledgebeamStats.kt
2. `inkrock/`：InkrockModel.kt / InkrockHost.kt / InkrockStats.kt
3. `readingbower/`：ReadingbowerModel.kt / ReadingbowerHost.kt / ReadingbowerStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfledgebeam/ShelfledgebeamHostTest.kt`（13 条 @Test）
2. `inkrock/InkrockHostTest.kt`（13 条 @Test）
3. `readingbower/ReadingbowerHostTest.kt`（14 条 @Test）

合计 12 文件，物理行 1494；@Test 共 40 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfledgebeam（书架搁梁）
- ① beamDepthMm 钳到 [12, 60]，越界计 clamped：`ShelfledgebeamHost.kt:106`（clamped 判定）、`:107`（coerceIn）。
- ② spanMm 钳到 [300, 1800]，越界计 clamped：`ShelfledgebeamHost.kt:149`、`:150`。
- ③ deflection = min(1, spanMm/1800 × 0.6 + (1 − beamDepthMm/60) × 0.4)，钳到 [0,1]：`ShelfledgebeamHost.kt:226`（computeDeflection）、`:229`（min + coerceIn）。
- ④ deflection > 0.5 时 needsProp=true，计 needsProp：`ShelfledgebeamHost.kt:120`（NEEDS_PROP 分支）、`:220`（状态落盘）。
- ⑤ 同 depth+span 幂等，计 idempotent：`ShelfledgebeamHost.kt:109`、`:151`。
- ⑥ Ready/Degraded(有 clamped/needsProp)/Empty(未设梁厚)/Failed：`ShelfledgebeamHost.kt:191-197`（refreshStage，`:196` Empty）。

### 包 B inkrock（墨石）
- ① edgeCount 钳到 [3, 15]，越界计 clamped：`InkrockHost.kt:102`、`:103`。
- ② inkAccumulation 钳到 [0, 1]，越界计 clamped：`InkrockHost.kt:145`、`:146`。
- ③ bone = min(1, 棱数/15 × 0.6 + (1 − 墨积) × 0.4)，钳到 [0,1]：`InkrockHost.kt:222`（computeBone）、`:225`。
- ④ bone < 0.3 时 blob=true，计 blob：`InkrockHost.kt:116`（BLOB 分支）、`:216`（状态落盘）。
- ⑤ 同 edges+accumulation 幂等，计 idempotent：`InkrockHost.kt:105`、`:147`。
- ⑥ Ready/Degraded(clamped/blob)/Empty(未设石棱)/Failed：`InkrockHost.kt:187-192`。

### 包 C readingbower（阅读凉棚）
- ① frameHeightDp 钳到 [300, 1200]，越界计 clamped：`ReadingbowerHost.kt:119`、`:120`。
- ② shadeRatio 钳到 [0, 1]，越界计 clamped：`ReadingbowerHost.kt:162`、`:163`。
- ③ shadow = min(1, 遮度×0.7 + (1 − |棚高−700|/700)×0.3)，钳到 [0,1]：`ReadingbowerHost.kt:242`（computeShadow）、`:245`。
- ④ 遮度 > 0.9 且棚高 < 500 时 stuffy=true，计 stuffy：`ReadingbowerHost.kt:239`（isStuffy 双条件）、`:133`/`:175`（STUFFY 分支）、`:233`（状态落盘）。
- ⑤ 同 frame+shade 幂等，计 idempotent：`ReadingbowerHost.kt:122`、`:164`。
- ⑥ Ready/Degraded(clamped/stuffy)/Empty(未设棚高)/Failed：`ReadingbowerHost.kt:204-210`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'ledgebeam|inkrock|bower'` → `inkrock` / `readingbower` / `shelfledgebeam`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'ledgebeam|inkrock|bower'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfledgebeam|Inkrock|Readingbower|LedgeBeam|RockSpec|RockState|BowerSpec|BowerState'`，12 个生产/测试基名各计数 = 1（InkrockHost/Model/Stats/HostTest、ReadingbowerHost/Model/Stats/HostTest、ShelfledgebeamHost/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'LedgeBeamSpec|LedgeBeamState|Shelfledgebeam|RockSpec|RockState|Inkrock|BowerSpec|BowerState|Readingbower' core --include=*.kt | grep -vE '/(shelfledgebeam|inkrock|readingbower)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfledgebeam|inkrock|readingbower|org.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
  - 注：两条测试文件期望值自检改正后单独复跑，`KOTLIN-LINT: PASS（2 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3061 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（跨距/墨积/遮度）在第一维未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/无限值进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：A 包 depth=12、span=1800，挠度 = 0.6 + 0.32 = 0.92，必判 needsProp；即便高挠度区间线性压不到阈值以下，封顶值仍正确落加撑，不会漏判。
- 反例边界 2：B 包 edges=3、ink=1，骨力 0.12 判 blob；edges=3、ink=0.55，骨力恰 0.3，严格小于不成立，不判 blob——阈值临界用例已入单测。
- 反例边界 3：C 包 shade=0.95、frame=600，棚高未过 500 闸门，不闷；shade=0.9、frame=400，遮度未过 0.9 严格大于闸门，不闷；双条件缺一不可。
- 反例边界 4：各维负值一律钳到下限，不会产生负挠度/负骨力/负荫蔽率；NaN 与 ±∞ 不进钳制区间，直接落 Failed。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 40 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 40 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfledgebeam`，类名前缀 `Shelfledgebeam*`；B 包 `inkrock` → `Inkrock*`；C 包 `readingbower` → `Readingbower*`，与仓内 reading* 目录 → Reading* 约定一致。

## §新发现问题
- 已入队：三个 Host（ShelfledgebeamHost/InkrockHost/ReadingbowerHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架搁梁承重、墨石骨力、凉棚闷热对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：写码自检中发现两条测试在「仅设首维」场景把指标期望值误写为 0（A 包挠度应为 0.3、B 包骨力应为 0.76，publish 会按公式当场计算而非留零），已按公式改正并复跑 kotlin-syntax-lint PASS；同类首维场景在 C 包测试中期望值 0.3 本就正确，未改。
- 已处置：层 5 import 扫描残留两条 `kotlin.math.abs` / `kotlin.math.min`，已核为 Kotlin 标准库（派单白名单「kotlin 标准库 + org.junit」允许），非平台依赖。

---
域: core/host/{shelfledgebeam,inkrock,readingbower}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W459 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
