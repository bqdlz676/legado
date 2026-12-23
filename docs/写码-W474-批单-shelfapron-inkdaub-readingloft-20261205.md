# 写码-W474-批单-shelfapron-inkdaub-readingloft-20261205

## §范围
一次性写码单 W-474：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfapron/`：ShelfapronModel.kt / ShelfapronHost.kt / ShelfapronStats.kt
2. `inkdaub/`：InkdaubModel.kt / InkdaubHost.kt / InkdaubStats.kt
3. `readingloft/`：ReadingloftModel.kt / ReadingloftHost.kt / ReadingloftStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfapron/ShelfapronHostTest.kt`（17 条 @Test）
2. `inkdaub/InkdaubHostTest.kt`（17 条 @Test）
3. `readingloft/ReadingloftHostTest.kt`（17 条 @Test）

合计 12 文件，物理行 1671；@Test 共 51 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfapron（书架裙板）
- ① apronHeightMm 钳到 [0, 200]，越界计 clamped：`ShelfapronHost.kt:139`（clamped 判定）、`:140`（coerceIn）。
- ② floorClearanceMm 钳到 [0, 100]，越界计 clamped：`ShelfapronHost.kt:185`、`:186`。
- ③ dustGuard = min(1, apronHeightMm/200 × 0.7 + floorClearanceMm/100 × 0.3)，钳到 [0,1]：`ShelfapronHost.kt:226`（recomputeGuard）、`:230`（min + coerceIn）。
- ④ floorClearanceMm < 20 时 toeStub=true，计 toeStub：`ShelfapronHost.kt:144`（高维路径）、`:190`（隙维路径），闸门 `:57` TOE_GATE，`publish()` 状态落盘 `:261`。
- ⑤ 同高同隙幂等，计 idempotent：`ShelfapronHost.kt:132`、`:178`。
- ⑥ Ready/Degraded(有 clamped/toeStub)/Empty(未设裙板高)/Failed：`ShelfapronHost.kt:233-240`（`:238` Empty）。

### 包 B inkdaub（墨皴）
- ① strokeLayers 钳到 [1, 12]，越界计 clamped：`InkdaubHost.kt:129`、`:130`。
- ② inkBuildup 钳到 [0, 1]，越界计 clamped：`InkdaubHost.kt:174`、`:175`。
- ③ texture = min(1, strokeLayers/12 × 0.6 + inkBuildup × 0.4)，钳到 [0,1]：`InkdaubHost.kt:214`（recomputeTexture）、`:218`（min + coerceIn）。
- ④ texture < 0.25 时 rigid=true，计 rigid：`InkdaubHost.kt:134`、`:179`，闸门 `:54` RIGID_GATE，`publish()` 状态落盘 `:249`。
- ⑤ 同层同墨积幂等，计 idempotent：`InkdaubHost.kt:122`、`:167`。
- ⑥ Ready/Degraded(clamped/rigid)/Empty(未设层数)/Failed：`InkdaubHost.kt:221-228`（`:226` Empty）。

### 包 C readingloft（阅读阁楼）
- ① clearHeightMm 钳到 [1200, 2600]，越界计 clamped：`ReadingloftHost.kt:133`、`:134`。
- ② slopeDeg 钳到 [0, 60]，越界计 clamped：`ReadingloftHost.kt:178`、`:179`。
- ③ headroom = min(1, (clearHeightMm-1200)/1400 × 0.7 + (1 − slopeDeg/60) × 0.3)，钳到 [0,1]：`ReadingloftHost.kt:218`（recomputeHeadroom）、`:222`（min + coerceIn）。
- ④ headroom < 0.25 时 knocksHead=true，计 knocksHead：`ReadingloftHost.kt:138`、`:183`，闸门 `:54` KNOCK_GATE，`publish()` 状态落盘 `:253`。
- ⑤ 同高同角幂等，计 idempotent：`ReadingloftHost.kt:126`、`:171`。
- ⑥ Ready/Degraded(clamped/knocksHead)/Empty(未设净高)/Failed：`ReadingloftHost.kt:225-232`（`:230` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfapron|inkdaub|readingloft'` → `inkdaub` / `readingloft` / `shelfapron`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfapron|inkdaub|readingloft'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfapron|Inkdaub|Readingloft|DaubSpec|DaubState|LoftSpec|LoftState'`，12 个生产/测试基名各计数 = 1（Shelfapron/Inkdaub/Readingloft 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfapron|ShelfapronSpec|ShelfapronState|Inkdaub|DaubSpec|DaubState|Readingloft|LoftSpec|LoftState' core --include=*.kt | grep -vE '/(shelfapron|inkdaub|readingloft)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfapron|inkdaub|readingloft|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单次与逐文件驱动均 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3241 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（离地隙 / 墨积 / 斜顶角）在第一维（裙板高 / 层数 / 净高）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包离地隙恰 20mm 不判碍脚，B 包质感恰 0.25 不判板滞，C 包余量恰 0.25 不判碰头，三条闸门均为严格比较（严格小于），等号用例已入单测，越线一侧（隙 19mm / 层 4 / 高 1600mm）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成碍脚 / 板滞 / 碰头；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负防尘度 / 负质感 / 负余量；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 51 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin 等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 51 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfapron`，类名前缀 `Shelfapron*`（Spec/State 同前缀）；B 包 `inkdaub` → `Inkdaub*`（Spec/State 取 `Daub*`）；C 包 `readingloft` → `Readingloft*`（Spec/State 取 `Loft*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfapronHost/InkdaubHost/ReadingloftHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架裙板防尘、墨皴山石质感、阁楼起身余量对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包离地隙未设前默认 0mm 不触发碍脚（`clearanceKnown` 守卫，首维就绪前不出负向标记）；B 包默认墨积 0 不增质感、C 包默认坡角 0 不压余量，第二维默认值均不触发对应负向标记，无需同类额外守卫。
- 待裁：本单 grep 已确认 `ShelfapronSpec/ShelfapronState/DaubSpec/DaubState/LoftSpec/LoftState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：B 包层数为 Int，折算路径 `layers.toFloat() / LAYER_DIV * LAYER_WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfapron,inkdaub,readingloft}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W474 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
