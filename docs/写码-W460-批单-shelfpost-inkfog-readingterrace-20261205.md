# 写码-W460-批单-shelfpost-inkfog-readingterrace-20261205

## §范围
一次性写码单 W-460：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfpost/`：ShelfpostModel.kt / ShelfpostHost.kt / ShelfpostStats.kt
2. `inkfog/`：InkfogModel.kt / InkfogHost.kt / InkfogStats.kt
3. `readingterrace/`：ReadingterraceModel.kt / ReadingterraceHost.kt / ReadingterraceStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfpost/ShelfpostHostTest.kt`（16 条 @Test）
2. `inkfog/InkfogHostTest.kt`（15 条 @Test）
3. `readingterrace/ReadingterraceHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1497；@Test 共 47 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfpost（书架侧柱）
- ① postDiameterMm 钳到 [20, 120]，越界计 clamped：`ShelfpostHost.kt:101`（clamped 判定）、`:102`（coerceIn）。
- ② sideDepthMm 钳到 [150, 600]，越界计 clamped：`ShelfpostHost.kt:143`、`:144`。
- ③ stability = min(1, 柱径/120 × 0.5 + (1 − 进深/600) × 0.5)，钳到 [0,1]：`ShelfpostHost.kt:221`（computeStability）、`:223`（coerceIn）。
- ④ stability < 0.35 时 needsBrace=true，计 needsBrace：`ShelfpostHost.kt:115`（NEEDS_BRACE 分支）、`:215`（状态落盘）。
- ⑤ 同 diameter+depth 幂等，计 idempotent：`ShelfpostHost.kt:104`、`:145`。
- ⑥ Ready/Degraded(有 clamped/needsBrace)/Empty(未设柱径)/Failed：`ShelfpostHost.kt:189-190`（refreshStage，`:190` Empty）。

### 包 B inkfog（墨雾）
- ① fogLayers 钳到 [1, 8]，越界计 clamped：`InkfogHost.kt:98`、`:99`。
- ② inkPale 钳到 [0, 1]，越界计 clamped：`InkfogHost.kt:140`、`:141`。
- ③ haze = min(1, 雾层/8 × 0.6 + 墨淡 × 0.4)，钳到 [0,1]：`InkfogHost.kt:218`（computeHaze）、`:220`（coerceIn）。
- ④ haze < 0.25 时 murky=true，计 murky：`InkfogHost.kt:112`（MURKY 分支）、`:212`（状态落盘）。
- ⑤ 同 layers+pale 幂等，计 idempotent：`InkfogHost.kt:101`、`:142`。
- ⑥ Ready/Degraded(clamped/murky)/Empty(未设雾层)/Failed：`InkfogHost.kt:186-187`。

### 包 C readingterrace（阅读露台）
- ① terraceWidthDp 钳到 [400, 2000]，越界计 clamped：`ReadingterraceHost.kt:101`、`:102`。
- ② parapetHeightDp 钳到 [0, 300]，越界计 clamped：`ReadingterraceHost.kt:143`、`:144`。
- ③ privacy = min(1, 围板高/300 × 0.7 + (1 − 露台宽/2000) × 0.3)，钳到 [0,1]：`ReadingterraceHost.kt:221`（computePrivacy）、`:223`（coerceIn）。
- ④ privacy < 0.3 时 exposed=true，计 exposed：`ReadingterraceHost.kt:115`（EXPOSED 分支）、`:215`（状态落盘）。
- ⑤ 同 width+parapet 幂等，计 idempotent：`ReadingterraceHost.kt:104`、`:145`。
- ⑥ Ready/Degraded(clamped/exposed)/Empty(未设露台宽)/Failed：`ReadingterraceHost.kt:189-190`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfpost|inkfog|readingterrace'` → `inkfog` / `readingterrace` / `shelfpost`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfpost|inkfog|readingterrace'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfpost|Inkfog|Readingterrace|PostSpec|PostState|FogSpec|FogState|TerraceSpec|TerraceState'`，12 个生产/测试基名各计数 = 1（ShelfpostHost/Model/Stats/HostTest、InkfogHost/Model/Stats/HostTest、ReadingterraceHost/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfpost|Inkfog|Readingterrace|PostSpec|PostState|FogSpec|FogState|TerraceSpec|TerraceState' core --include=*.kt | grep -vE '/(shelfpost|inkfog|readingterrace)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test`；`grep -vE 'shelfpost|inkfog|readingterrace|org.junit\.'` 无命中（rc=1）。三包未引入 kotlin.math 等任何外部库。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3096 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（进深/墨淡/围板高）在第一维未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/无限值进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：A 包 diameter=20、depth=600，稳定度 0.0833 必判 needsBrace；diameter=85、depth=600，稳定度 0.3542 不判撑；diameter=83、depth=600，稳定度 0.3458 判撑。理论等值 0.35 在 Float32 下偏到 0.349999994（已用 Python float32 模拟核算），故临界单测不取等值，改取阈值两侧安全侧取值。
- 反例边界 2：B 包 layers=1、pale=0，朦胧度 0.075 判 murky；layers=1、pale=0.4375，朦胧度恰 0.25，严格小于不成立，不判 murky；pale=0.4，朦胧度 0.235 判 murky。
- 反例边界 3：C 包 width=2000、parapet=0，私密感 0 判 exposed；width=2000、parapet=128.571428，私密感 0.300000012，不判外露；parapet=100，私密感 0.2333 判 exposed。
- 反例边界 4：各维负值一律钳到下限，不会产生负稳定度/负朦胧度/负私密感；NaN 与 ±∞ 不进钳制区间，直接落 Failed。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 47 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 47 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfpost`，类名前缀 `Shelfpost*`；B 包 `inkfog` → `Inkfog*`；C 包 `readingterrace` → `Readingterrace*`，与仓内 reading* 目录 → Reading* 约定一致。

## §新发现问题
- 已入队：三个 Host（ShelfpostHost/InkfogHost/ReadingterraceHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架侧柱稳定、墨雾浑浊、露台外露对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：写码自检中按 Float32 精度核算三包阈值临界，A 包理论等值 0.35 存在二进制下偏风险，已把临界断言改为阈值两侧安全取值（83 判撑 / 85 不判撑）；B 包 0.25、C 包 0.3 经核算方向安全，保留等值临界用例。
- 待裁：当前磁盘仅剩约 100MB，本单四闸未触发 lint 超时或空间不足（RC=0）；后续批次若 lint 出现 rc=124（超时）或空间类失败，须如实标注并按逐文件驱动方式复跑，不得判 PASS。

---
域: core/host/{shelfpost,inkfog,readingterrace}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W460 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
