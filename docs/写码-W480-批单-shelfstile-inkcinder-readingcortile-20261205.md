# 写码-W480-批单-shelfstile-inkcinder-readingcortile-20261205

## §范围
一次性写码单 W-480：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfstile/`：ShelfstileModel.kt / ShelfstileHost.kt / ShelfstileStats.kt
2. `inkcinder/`：InkcinderModel.kt / InkcinderHost.kt / InkcinderStats.kt
3. `readingcortile/`：ReadingcortileModel.kt / ReadingcortileHost.kt / ReadingcortileStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfstile/ShelfstileHostTest.kt`（16 条 @Test）
2. `inkcinder/InkcinderHostTest.kt`（16 条 @Test）
3. `readingcortile/ReadingcortileHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1604；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfstile（书架槛阶）
- ① thresholdHeightMm 钳到 [0, 120]，越界计 clamped：`ShelfstileHost.kt:139`（clamped 判定）、`:140`（coerceIn）。
- ② treadDepthMm 钳到 [80, 400]，越界计 clamped：`ShelfstileHost.kt:181`、`:182`。
- ③ ease = min(1, (1 − thresholdHeightMm/120)×0.6 + treadDepthMm/400×0.4)，钳到 [0,1]：`ShelfstileHost.kt:201`（recomputeEase）、`:205`（min + coerceIn）。
- ④ thresholdHeightMm > 80 时 stubbed=true，计 stubbed：`ShelfstileHost.kt:144`（门槛高维度计数路径）、`:187`（踏面维度只读回读），闸门 `:57` STUB_GATE，`publish()` 状态落盘 `:252`。
- ⑤ 同高同深幂等，计 idempotent：`ShelfstileHost.kt:132`、`:174`。
- ⑥ Ready/Degraded(有 clamped/stubbed)/Empty(未设门槛)/Failed：`ShelfstileHost.kt:228-231`（`:229` Empty）。

### 包 B inkcinder（墨烬）
- ① emberCount 钳到 [0, 40]，越界计 clamped：`InkcinderHost.kt:135`、`:136`。
- ② inkAshRatio 钳到 [0, 1]，越界计 clamped：`InkcinderHost.kt:181`、`:182`。
- ③ warmth = min(1, emberCount/40×0.6 + (1 − inkAshRatio)×0.4)，钳到 [0,1]：`InkcinderHost.kt:204`（recomputeWarmth）、`:208`（min + coerceIn）。
- ④ warmth < 0.15 时 exhausted=true，计 exhausted：`InkcinderHost.kt:140`/`:147`/`:149`（烬粒路径转入计数）、`:186`/`:191`/`:193`（灰比路径转入计数），闸门 `:54` EXHAUST_GATE，标记落盘 `:210`，`publish()` 状态落盘 `:258`。
- ⑤ 同粒数同灰比幂等，计 idempotent：`InkcinderHost.kt:128`、`:174`。
- ⑥ Ready/Degraded(clamped/exhausted)/Empty(未设烬粒)/Failed：`InkcinderHost.kt:234-237`（`:235` Empty）。

### 包 C readingcortile（阅读内院）
- ① openSkyRatio 钳到 [0, 1]，越界计 clamped：`ReadingcortileHost.kt:136`、`:137`。
- ② arcadeDepthDp 钳到 [200, 1200]，越界计 clamped：`ReadingcortileHost.kt:182`、`:183`。
- ③ suitability = min(1, openSkyRatio×0.6 + (1 − arcadeDepthDp/1200)×0.4)，钳到 [0,1]：`ReadingcortileHost.kt:202`（recomputeSuitability）、`:206`（min + coerceIn）。
- ④ openSkyRatio < 0.15 时 damp=true，计 damp：`ReadingcortileHost.kt:141`（露天比维度计数路径）、`:188`（回廊维度只读回读），闸门 `:54` DAMP_GATE，`publish()` 状态落盘 `:253`。
- ⑤ 同比同深幂等，计 idempotent：`ReadingcortileHost.kt:129`、`:175`。
- ⑥ Ready/Degraded(clamped/damp)/Empty(未设露天比)/Failed：`ReadingcortileHost.kt:229-232`（`:230` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfstile|inkcinder|readingcortile'` → `inkcinder` / `readingcortile` / `shelfstile`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfstile|inkcinder|readingcortile'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfstile|Inkcinder|Readingcortile|StileSpec|StileState|CinderSpec|CinderState|CortileSpec|CortileState'`，12 个生产/测试基名各计数 = 1（Shelfstile/Inkcinder/Readingcortile 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfstile|StileSpec|StileState|Inkcinder|CinderSpec|CinderState|Readingcortile|CortileSpec|CortileState' core --include=*.kt | grep -vE '/(shelfstile|inkcinder|readingcortile)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfstile|inkcinder|readingcortile|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，一次性传入 12 件与逐文件驱动均 RC=124 超时（单文件 30s 即被熔断，属阻塞式扫描而非语法报错；未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3337 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：A 包 stubbed、C 包 damp 分别归属门槛高 / 露天比维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；B 包 exhausted 由折算余温决定，两维事件均可触发转入，转入散尽只记一次（`wasExhausted` 守卫），连续落在散尽态不再重复计数。
- 三阶·乱序投递门槛：次维事件（踏面深 / 灰比 / 回廊深）在首维（门槛高 / 烬粒 / 露天比）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包门槛恰 80mm 不判磕碰，B 包余温恰 0.15 不判散尽，C 包露天比恰 0.15 不判阴湿，三条闸门均为严格比较（严格大于 / 严格小于），等号用例已入单测，越线一侧（门槛 90mm / 余温 0.12 / 露天比 0.14）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成磕碰 / 散尽 / 阴湿；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负省力度 / 负余温 / 负适宜度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。Int 维度（烬粒数）无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，折算路径显式 `emberCount.toFloat()/EMBER_BASE × EMBER_WEIGHT`，基准常量取 Float，避免 Int/Float 混算歧义；其余入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfstile`，类名前缀 `Shelfstile*`，Spec/State 取 `Stile*`；B 包 `inkcinder` → `Inkcinder*`，Spec/State 取 `Cinder*`；C 包 `readingcortile` → `Readingcortile*`，Spec/State 取 `Cortile*`，与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfstileHost/InkcinderHost/ReadingcortileHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架槛阶跨越省力磕碰、墨烬余温散尽、内院院读适宜阴湿对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包踏面深未设前默认 80mm、B 包墨灰比未设前默认 0、C 包回廊深未设前默认 200dp；次维默认值均不触发对应负向标记（stubbed/exhausted/damp 读取均有 known 守卫），空数据不误报。
- 待裁：本单 grep 已确认 `StileSpec/StileState/CinderSpec/CinderState/CortileSpec/CortileState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：B 包烬粒数为 Int，折算路径 `emberCount.toFloat()/EMBER_BASE × EMBER_WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢，单文件 user 时间低即阻塞），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：B 包散尽判定挂在折算余温而非原始维度上，与 A/C 包挂原始维度不同；已用 `wasExhausted` 转入守卫避免两维事件同态双计，后续若新增「余温回升再散尽」场景，需复核转入计数口径。

---
域: core/host/{shelfstile,inkcinder,readingcortile}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W480 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
