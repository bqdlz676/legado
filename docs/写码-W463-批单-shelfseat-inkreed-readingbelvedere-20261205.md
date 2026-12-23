# 写码-W463-批单-shelfseat-inkreed-readingbelvedere-20261205

## §范围
一次性写码单 W-463：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfseat/`：ShelfseatModel.kt / ShelfseatHost.kt / ShelfseatStats.kt
2. `inkreed/`：InkreedModel.kt / InkreedHost.kt / InkreedStats.kt
3. `readingbelvedere/`：ReadingbelvedereModel.kt / ReadingbelvedereHost.kt / ReadingbelvedereStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfseat/ShelfseatHostTest.kt`（15 条 @Test）
2. `inkreed/InkreedHostTest.kt`（15 条 @Test）
3. `readingbelvedere/ReadingbelvedereHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1549；@Test 共 46 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfseat（书架座凳）
- ① seatHeightMm 钳到 [350, 520]，越界计 clamped：`ShelfseatHost.kt:119`（clamped 判定）、`:120`（coerceIn）。
- ② seatWidthMm 钳到 [280, 600]，越界计 clamped：`ShelfseatHost.kt:162`、`:163`。
- ③ comfort = min(1, (1 − |座高−430|/90)×0.6 + 凳宽/600×0.4)，钳到 [0,1]：`ShelfseatHost.kt:239`（computeComfort）、`:242`（min + coerceIn）。
- ④ comfort < 0.3 时 needsBack=true，计 needsBack：`ShelfseatHost.kt:133`（NEEDSBACK 分支）、`:233`（状态落盘）。
- ⑤ 同高同宽幂等，计 idempotent：`ShelfseatHost.kt:122`、`:164`。
- ⑥ Ready/Degraded(有 clamped/needsBack)/Empty(未设座面高)/Failed：`ShelfseatHost.kt:204-211`（refreshStage，`:209` Empty）。

### 包 B inkreed（墨苇）
- ① stalkCount 钳到 [3, 20]，越界计 clamped：`InkreedHost.kt:108`、`:109`。
- ② inkWetness 钳到 [0, 1]，越界计 clamped：`InkreedHost.kt:151`、`:152`。
- ③ sparse = min(1, (1 − 苇秆数/20)×0.6 + 墨润×0.4)，钳到 [0,1]：`InkreedHost.kt:228`（computeSparse）、`:231`。
- ④ sparse > 0.85 时 messy=true，计 messy：`InkreedHost.kt:122`（MESSY 分支）、`:222`（状态落盘）。
- ⑤ 同秆同润幂等，计 idempotent：`InkreedHost.kt:111`、`:153`。
- ⑥ Ready/Degraded(clamped/messy)/Empty(未设苇秆)/Failed：`InkreedHost.kt:193-199`（`:198` Empty）。

### 包 C readingbelvedere（阅读望楼）
- ① towerHeightDp 钳到 [600, 2000]，越界计 clamped：`ReadingbelvedereHost.kt:115`、`:116`。
- ② windowRatio 钳到 [0, 1]，越界计 clamped：`ReadingbelvedereHost.kt:158`、`:159`。
- ③ vista = min(1, 楼高/2000×0.5 + 窗比×0.5)，钳到 [0,1]：`ReadingbelvedereHost.kt:238`（computeVista）、`:241`。
- ④ 楼高 > 1600 且窗比 > 0.8 时 dizzy=true，计 dizzy：`ReadingbelvedereHost.kt:235`（isDizzy 双条件）、`:129`/`:171`（DIZZY 分支）、`:229`（状态落盘）。
- ⑤ 同高同窗幂等，计 idempotent：`ReadingbelvedereHost.kt:118`、`:160`。
- ⑥ Ready/Degraded(clamped/dizzy)/Empty(未设楼高)/Failed：`ReadingbelvedereHost.kt:200-206`（`:205` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfseat|inkreed|belvedere'` → `inkreed` / `readingbelvedere` / `shelfseat`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfseat|inkreed|belvedere'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfseat|Inkreed|Readingbelvedere|SeatSpec|SeatState|ReedSpec|ReedState|BelvedereSpec|BelvedereState'`，12 个生产/测试基名各计数 = 1（InkreedHost/Model/Stats/HostTest、ReadingbelvedereHost/Model/Stats/HostTest、ShelfseatHost/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfseat|SeatSpec|SeatState|Inkreed|ReedSpec|ReedState|Readingbelvedere|BelvedereSpec|BelvedereState' core --include=*.kt | grep -vE '/(shelfseat|inkreed|readingbelvedere)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.abs` / `kotlin.math.min`；`grep -vE 'shelfseat|inkreed|readingbelvedere|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：`KOTLIN-LINT: PASS（12 个文件）`，RC=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3109 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（凳宽/墨润/窗比）在第一维未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/无限值进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：A 包 comfort 恰为 0.3（h=520、w=450），严格小于不成立，不加靠背；h=520、w=280 时 comfort≈0.1867，才判 needsBack。阈值临界用例已入单测。
- 反例边界 2：B 包 sparse 恰为 0.85（n=3、w=0.85），严格大于不成立，不杂乱；n=3、w=1 时 sparse=0.91，才判 messy。
- 反例边界 3：C 包 dizzy 双条件缺一不可：h=1600（未过 1600 严格大于闸门）或 r=0.8（未过 0.8 严格大于闸门）均不眩晕；只有 h>1600 且 r>0.8 才判 dizzy。
- 反例边界 4：各维负值一律钳到下限，不会产生负舒适度/负萧疏度/负开阔度；NaN 与 ±∞ 不进钳制区间，直接落 Failed。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 46 条断言期望值待 CI 测试轮验。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 46 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfseat`，类名前缀 `Shelfseat*`；B 包 `inkreed` → `Inkreed*`；C 包 `readingbelvedere` → `Readingbelvedere*`，与仓内 reading* 目录 → Reading* 约定一致。

## §新发现问题
- 已入队：三个 Host（ShelfseatHost/InkreedHost/ReadingbelvedereHost）及三包公开符号均无生产调用方，需后续接线单把三包接入座凳舒适度、墨苇萧疏度、望楼视野对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：写码自检中发现 C 包末条测试初版混入一条自洽恒真断言（`assertFalse(dizzy == dizzy && false)`），属占位断言红线，已删除改为具体的 `assertTrue(h.state.dizzy)`；改后复跑 kotlin-syntax-lint 12 件 PASS。
- 待裁：三包 Event 封闭集合未被 orphan 闸计入（闸只收 fun/class/object 声明），接线后需人工确认事件类型随 Host 一并挂接，避免只接 Host 漏发事件。

---
域: core/host/{shelfseat,inkreed,readingbelvedere}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W463 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
