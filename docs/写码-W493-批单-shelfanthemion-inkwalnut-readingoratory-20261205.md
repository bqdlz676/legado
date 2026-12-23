# 写码-W493-批单-shelfanthemion-inkwalnut-readingoratory-20261205

## §范围
一次性写码单 W-493：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfanthemion/`：ShelfanthemionModel.kt（72 行）/ ShelfanthemionHost.kt（250 行）/ ShelfanthemionStats.kt（35 行）
2. `inkwalnut/`：InkwalnutModel.kt（72 行）/ InkwalnutHost.kt（254 行）/ InkwalnutStats.kt（35 行）
3. `readingoratory/`：ReadingoratoryModel.kt（72 行）/ ReadingoratoryHost.kt（254 行）/ ReadingoratoryStats.kt（35 行）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfanthemion/ShelfanthemionHostTest.kt`（189 行，17 条 @Test）
2. `inkwalnut/InkwalnutHostTest.kt`（195 行，18 条 @Test）
3. `readingoratory/ReadingoratoryHostTest.kt`（195 行，18 条 @Test）

合计 12 文件，物理行 1658；@Test 共 53 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfanthemion（书架花饰带）
- ① unitCount 钳到 [1, 48]，越界计 clamped：`ShelfanthemionHost.kt:129`（clamped 判定）、`:130`（coerceIn）。
- ② strokeWidthMm 钳到 [0.5, 6]，越界计 clamped：`ShelfanthemionHost.kt:170`、`:171`。
- ③ density = min(1, 单元数/48×0.6 + 线宽/6×0.4)，钳到 [0,1]：`ShelfanthemionHost.kt:195`（recomputeDensity）、`:199`（min + coerceIn）。
- ④ density > 0.85 时 cluttered=true，计 cluttered：`ShelfanthemionHost.kt:135`（单元维度只读回读）、`:175`（线宽维度计数路径），闸门 `:51` CLUTTER_GATE，`publish()` 状态落盘 `:246`。
- ⑤ 同单元同线宽幂等，计 idempotent：`ShelfanthemionHost.kt:122`、`:163`。
- ⑥ Ready/Degraded(有 clamped/cluttered)/Empty(未设单元)/Failed：`ShelfanthemionHost.kt:223`（Empty）、`:224`（Degraded），refreshStage `:218-224`。

### 包 B inkwalnut（胡桃墨皮）
- ① hullWeightG 钳到 [0, 200]，越界计 clamped：`InkwalnutHost.kt:133`、`:134`。
- ② pressForceN 钳到 [0, 500]，越界计 clamped：`InkwalnutHost.kt:174`、`:175`。
- ③ mellowness = min(1, 果壳/200×0.6 + 压榨力/500×0.4)，钳到 [0,1]：`InkwalnutHost.kt:199`（recomputeMellowness）、`:203`（min + coerceIn）。
- ④ pressForceN > 420 时 scorched=true，计 scorched：`InkwalnutHost.kt:139`（果壳维度只读回读）、`:179`（压榨力维度计数路径），闸门 `:51` SCORCH_GATE，`publish()` 状态落盘 `:250`。
- ⑤ 同壳同力幂等，计 idempotent：`InkwalnutHost.kt:126`、`:167`。
- ⑥ Ready/Degraded(clamped/scorched)/Empty(未设果壳)/Failed：`InkwalnutHost.kt:227`（Empty）、`:228`（Degraded），refreshStage `:222-228`。

### 包 C readingoratory（阅读祈祷室）
- ① nicheWidthMm 钳到 [400, 1600]，越界计 clamped：`ReadingoratoryHost.kt:133`、`:134`。
- ② candleLux 钳到 [10, 400]，越界计 clamped：`ReadingoratoryHost.kt:174`、`:175`。
- ③ solitude = min(1, 龛位/1600×0.4 + 烛光/400×0.6)，钳到 [0,1]：`ReadingoratoryHost.kt:199`（recomputeSolitude）、`:203`（min + coerceIn）。
- ④ candleLux < 60 时 dim=true，计 dim：`ReadingoratoryHost.kt:139`（龛位维度只读回读）、`:179`（烛光维度计数路径），闸门 `:51` DIM_GATE，`publish()` 状态落盘 `:250`。
- ⑤ 同龛同烛幂等，计 idempotent：`ReadingoratoryHost.kt:126`、`:167`。
- ⑥ Ready/Degraded(clamped/dim)/Empty(未设龛位)/Failed：`ReadingoratoryHost.kt:227`（Empty）、`:228`（Degraded），refreshStage `:222-228`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在 main 与 test 下均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'anthemion|walnut|oratory'` → `inkwalnut` / `readingoratory` / `shelfanthemion`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'anthemion|walnut|oratory'` 同样三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfanthemion|Inkwalnut|Readingoratory|AnthemionSpec|AnthemionState|WalnutSpec|WalnutState|OratorySpec|OratoryState'`，12 个生产/测试基名各计数 = 1（Shelfanthemion/Inkwalnut/Readingoratory 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfanthemion|AnthemionSpec|AnthemionState|Inkwalnut|WalnutSpec|WalnutState|Readingoratory|OratorySpec|OratoryState' core --include=*.kt | grep -vE '/(shelfanthemion|inkwalnut|readingoratory)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfanthemion|inkwalnut|readingoratory|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单文件直喂 60s 即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S3 样式参数 / S4 模板粘汉字 / S5 裸色值 / S6 internal import / S8b 扩展属性无出处七个纯函数逐文件复核（驱动脚本在 `/tmp/w493_fallback_lint.py`，未留仓库），末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3469 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：cluttered/scorched/dim 分别归属线宽 / 压榨力 / 烛光维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（线宽 / 压榨力 / 烛光）在第一维（单元数 / 果壳 / 龛位）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包密度恰 0.85 不判壅塞，B 包压榨力恰 420N 不判焦糊，C 包烛光恰 60lx 不判昏暗，三条闸门均为严格比较（严格大于 / 严格小于），等号用例已入单测，越线一侧（密度 0.9 / 压榨力 421N / 烛光 59lx）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成壅塞 / 焦糊 / 昏暗；反之单维极端只触发自身标记，不产生复合误报。同一事件上 clamped 优先于负向标记计数，负向布尔仍回读快照，但负向计数不重复落账。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负密度 / 负醇厚 / 负专注；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A 包首维为 Int、次维为 Float，折算路径 Int 一律 `.toFloat()` 显式转 Float 再除基准，无 Int×Long、Int/Float 混算隐患；B/C 包两维均为 Float。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。三包折算均只用到 `min`，折算基准与权重集中在 Host 私有伴生常量，禁散落魔法数。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 53 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S3/S4/S5/S6/S8b 回退复核通过；SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 53 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfanthemion`，类名前缀 `Shelfanthemion*`，Spec/State 取 `Anthemion*`；B 包 `inkwalnut` → `Inkwalnut*`，Spec/State 取 `Walnut*`；C 包 `readingoratory` → `Readingoratory*`，Spec/State 取 `Oratory*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfanthemion` ≠ 既有近名目录，无撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfanthemionHost/InkwalnutHost/ReadingoratoryHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架花饰带韵律壅塞、胡桃墨皮醇厚焦糊、祈祷室专注昏暗对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：第二维未设前默认值（线宽 0.5mm / 压榨力 0N / 烛光 10lx）均不触发对应负向标记（cluttered/scorched/dim 读取均有 known 守卫），空数据不误报。
- 已处置：A 包首维 Int、次维 Float，统计计数为 Int 自增，折算路径 Int 显式 `.toFloat()`；B/C 包两维 Float；三包 `min` 均显式导入标准库，未引用不存在的顶层函数。
- 待裁：本单 grep 已确认 `AnthemionSpec/AnthemionState/WalnutSpec/WalnutState/OratorySpec/OratoryState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已修：派单事件名 `SetUnits/SetStroke/SetHull/SetForce/SetNiche/SetLux` 与 Host 分发分支逐字对齐，测试内 `XxxEvent.Reset` 均为不带括号的 data object 引用，无 `Reset()` 构造误用。

---
域: core/host/{shelfanthemion,inkwalnut,readingoratory}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W493 | 新建 12 | 测试 53 条 | 判废 0 | 对照组 0
