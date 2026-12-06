# 写码-W484-批单-shelfalure-inkfresco-readingglebe-20261205

## §范围
一次性写码单 W-484：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfalure/`：ShelfalureModel.kt / ShelfalureHost.kt / ShelfalureStats.kt
2. `inkfresco/`：InkfrescoModel.kt / InkfrescoHost.kt / InkfrescoStats.kt
3. `readingglebe/`：ReadingglebeModel.kt / ReadingglebeHost.kt / ReadingglebeStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfalure/ShelfalureHostTest.kt`（13 条 @Test）
2. `inkfresco/InkfrescoHostTest.kt`（13 条 @Test）
3. `readingglebe/ReadingglebeHostTest.kt`（13 条 @Test）

合计 12 文件，物理行 1521；@Test 共 39 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfalure（书架廊道）
- ① aileWidthCm 钳到 [60, 200]，越界计 clamped：`ShelfalureHost.kt:127`（clamped 判定）、`:128`（coerceIn）。
- ② trafficDensity 钳到 [0, 1]，越界计 clamped：`ShelfalureHost.kt:168`、`:169`。
- ③ flow = min(1, 廊宽/200×0.6 + (1 − 密度)×0.4)，钳到 [0,1]：`ShelfalureHost.kt:193`（recomputeFlow）、`:197`（min + coerceIn）。
- ④ flow < 0.3 时 congested=true，计 congested：`ShelfalureHost.kt:133`（廊宽维度只读回写）、`:173`（密度维度计数路径），闸门 `:45` CONGEST_GATE，`publish()` 状态落盘 `:244`。
- ⑤ 同 width+density 幂等，计 idempotent：`ShelfalureHost.kt:120`、`:161`。
- ⑥ Ready/Degraded(有 clamped/congested)/Empty(未设廊宽)/Failed：`ShelfalureHost.kt:220-224`（`:221` Empty）。

### 包 B inkfresco（墨壁画）
- ① panelCount 钳到 [1, 12]，越界计 clamped：`InkfrescoHost.kt:123`、`:124`。
- ② pigmentDepthMm 钳到 [0.1, 3.0]，越界计 clamped：`InkfrescoHost.kt:164`、`:165`。
- ③ layering = min(1, 画面数/12×0.5 + 厚度/3.0×0.5)，钳到 [0,1]：`InkfrescoHost.kt:189`（recomputeLayering）、`:193`（min + coerceIn）。
- ④ pigmentDepthMm < 0.5 时 peeling=true，计 peeling：`InkfrescoHost.kt:129`（画面数维度只读回写）、`:169`（厚度维度计数路径），闸门 `:45` PEEL_GATE，`publish()` 状态落盘 `:240`。
- ⑤ 同 panels+pigment 幂等，计 idempotent：`InkfrescoHost.kt:116`、`:157`。
- ⑥ Ready/Degraded(clamped/peeling)/Empty(未设画面数)/Failed：`InkfrescoHost.kt:216-220`（`:217` Empty）。

### 包 C readingglebe（阅读园地）
- ① plotCount 钳到 [1, 16]，越界计 clamped：`ReadingglebeHost.kt:123`、`:124`。
- ② sunHours 钳到 [0, 12]，越界计 clamped：`ReadingglebeHost.kt:164`、`:165`。
- ③ ambience = min(1, 地块数/16×0.4 + 日照/12×0.6)，钳到 [0,1]：`ReadingglebeHost.kt:189`（recomputeAmbience）、`:193`（min + coerceIn）。
- ④ ambience < 0.25 时 barren=true，计 barren：`ReadingglebeHost.kt:129`（地块维度只读回写）、`:169`（日照维度计数路径），闸门 `:45` BARREN_GATE，`publish()` 状态落盘 `:240`。
- ⑤ 同 plots+sun 幂等，计 idempotent：`ReadingglebeHost.kt:116`、`:157`。
- ⑥ Ready/Degraded(clamped/barren)/Empty(未设地块数)/Failed：`ReadingglebeHost.kt:216-220`（`:217` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfalure|inkfresco|readingglebe'` → `inkfresco` / `readingglebe` / `shelfalure`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfalure|inkfresco|readingglebe'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfalure|Inkfresco|Readingglebe|Alure|Fresco|Glebe'`，12 个生产/测试基名各计数 = 1（Shelfalure/Inkfresco/Readingglebe 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfalure|AlureSpec|AlureState|Inkfresco|FrescoSpec|FrescoState|Readingglebe|GlebeSpec|GlebeState' core --include=*.kt | grep -vE '/(shelfalure|inkfresco|readingglebe)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfalure|inkfresco|readingglebe|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，一次性传入 12 件 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3395 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：congested/peeling/barren 分别归属密度 / 厚度 / 日照维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（密度 / 厚度 / 日照）在第一维（廊宽 / 画面数 / 地块数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包顺畅度恰 0.3 不判壅塞，B 包厚度恰 0.5mm 不判剥落，C 包氛围恰 0.25 不判贫瘠，三条闸门均为严格比较（严格小于），等号用例已入单测，越线一侧（密度 1.0 / 厚度 0.1 / 日照 0）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成壅塞 / 剥落 / 贫瘠；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负顺畅度 / 负层次感 / 负氛围；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（画面数 / 地块数）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B/C 包整数维度折算路径显式 `toFloat()`，基准常量取 Float，避免 Int/Float 混算歧义；Float 入参维度无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 39 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 39 条后基线抬升由调度侧同提交处理。
- 三包负向分支在钳制合法域内均可达（见 §新发现问题），无不可达分支待补测。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfalure`，类名前缀 `Shelfalure*`，Spec/State 取 `Alure*`；B 包 `inkfresco` → `Inkfresco*`，Spec/State 取 `Fresco*`；C 包 `readingglebe` → `Readingglebe*`，Spec/State 取 `Glebe*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfalure` ≠ 既有 `shelfcorridor`/`readingalcove`，无撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfalureHost/InkfrescoHost/ReadingglebeHost）及三包公开符号均无生产调用方，需后续接线单把三包接入廊道通行顺畅、壁画层次剥落、园地静读氛围对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：B 包厚度未设前默认 0.1mm、C 包日照未设前默认 0、A 包密度未设前默认 0；第二维默认值均不触发对应负向标记（peeling/congested/barren 读取均有 known 守卫），空数据不误报。
- 已处置：B/C 包整数维度为 Int，折算路径 `panels.toFloat()/PANEL_MAX × 0.5f`、`plots.toFloat()/PLOT_MAX × 0.4f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `AlureSpec/AlureState/FrescoSpec/FrescoState/GlebeSpec/GlebeState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：与 W482 C 包不同，本三包负向闸门在合法输入域内均可达——A 包廊宽 60/密度 1.0 时 flow=0.18、B 包厚度 0.1mm 判剥落、C 包地块 1/日照 0 时 ambience=0.025，三条负向计数均有正向落账路径，无不可达分支。

---
域: core/host/{shelfalure,inkfresco,readingglebe}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W484 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0
