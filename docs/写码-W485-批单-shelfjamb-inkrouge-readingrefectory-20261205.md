# 写码-W485-批单-shelfjamb-inkrouge-readingrefectory-20261205

## §范围
一次性写码单 W-485：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfjamb/`：ShelfjambModel.kt / ShelfjambHost.kt / ShelfjambStats.kt
2. `inkrouge/`：InkrougeModel.kt / InkrougeHost.kt / InkrougeStats.kt
3. `readingrefectory/`：ReadingrefectoryModel.kt / ReadingrefectoryHost.kt / ReadingrefectoryStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfjamb/ShelfjambHostTest.kt`（17 条 @Test）
2. `inkrouge/InkrougeHostTest.kt`（17 条 @Test）
3. `readingrefectory/ReadingrefectoryHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1599；@Test 共 50 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfjamb（书架侧柱）
- ① jambWidthMm 钳到 [40, 160]，越界计 clamped：`ShelfjambHost.kt:136`（clamped 判定）、`:137`（coerceIn）。
- ② embedDepthMm 钳到 [20, 120]，越界计 clamped：`ShelfjambHost.kt:182`、`:183`。
- ③ redundancy = min(1, 柱宽/160×0.5 + 嵌入深/120×0.5)，钳到 [0,1]：`ShelfjambHost.kt:201`（recomputeRedundancy）、`:205`（min + coerceIn）。
- ④ jambWidthMm < 60 时 brittle=true，计 brittle：`ShelfjambHost.kt:142`（柱宽维度计数路径）、`:187`（嵌入深维度只读回写），闸门 `:57` BRITTLE_GATE，`publish()` 状态落盘 `:251`。
- ⑤ 同宽同深幂等，计 idempotent：`ShelfjambHost.kt:129`、`:175`。
- ⑥ Ready/Degraded(有 clamped/brittle)/Empty(未设柱宽)/Failed：`ShelfjambHost.kt:227-229`（`:228` Empty）。

### 包 B inkrouge（胭脂墨）
- ① cinnabarRatio 钳到 [0, 1]，越界计 clamped：`InkrougeHost.kt:133`、`:134`。
- ② glueConcentration 钳到 [0, 1]，越界计 clamped：`InkrougeHost.kt:174`、`:175`。
- ③ vividness = min(1, 朱砂×0.7 + (1−胶浓度)×0.3)，钳到 [0,1]：`InkrougeHost.kt:199`（recomputeVividness）、`:203`（min + coerceIn）。
- ④ glueConcentration > 0.8 时 sluggish=true，计 sluggish：`InkrougeHost.kt:139`（朱砂维度只读回写）、`:179`（胶维度计数路径），闸门 `:51` SLUGGISH_GATE，`publish()` 状态落盘 `:250`。
- ⑤ 同比同胶幂等，计 idempotent：`InkrougeHost.kt:126`、`:167`。
- ⑥ Ready/Degraded(clamped/sluggish)/Empty(未设朱砂)/Failed：`InkrougeHost.kt:226-228`（`:227` Empty）。

### 包 C readingrefectory（阅读膳堂）
- ① seatCount 钳到 [4, 60]，越界计 clamped：`ReadingrefectoryHost.kt:135`、`:136`。
- ② tableTurnover 钳到 [1, 8]，越界计 clamped：`ReadingrefectoryHost.kt:171`、`:172`。
- ③ endurance = min(1, 座数/60×0.6 + (8−翻台)/7.0×0.4)，钳到 [0,1]：`ReadingrefectoryHost.kt:197`（recomputeEndurance）、`:201`（min + coerceIn）。
- ④ tableTurnover >= 7 时 pressed=true，计 pressed：`ReadingrefectoryHost.kt:141`（座数维度只读回写）、`:177`（翻台维度计数路径），闸门 `:57` PRESS_GATE，`publish()` 状态落盘 `:241`。
- ⑤ 同座同台幂等，计 idempotent：`ReadingrefectoryHost.kt:128`、`:164`。
- ⑥ Ready/Degraded(clamped/pressed)/Empty(未设座数)/Failed：`ReadingrefectoryHost.kt:224-226`（`:225` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内 main/test 两侧均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfjamb|inkrouge|readingrefectory'` → `inkrouge` / `readingrefectory` / `shelfjamb`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfjamb|inkrouge|readingrefectory'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfjamb|Inkrouge|Readingrefectory|JambSpec|JambState|RougeSpec|RougeState|RefectorySpec|RefectoryState'`，12 个生产/测试基名各计数 = 1（Shelfjamb/Inkrouge/Readingrefectory 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfjamb|JambSpec|JambState|Inkrouge|RougeSpec|RougeState|Readingrefectory|RefectorySpec|RefectoryState' core --include=*.kt | grep -vE '/(shelfjamb|inkrouge|readingrefectory)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfjamb|inkrouge|readingrefectory|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单单文件传入即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 括号配平 / S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3383 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：brittle/sluggish/pressed 分别归属柱宽 / 胶浓度 / 翻台维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（嵌入深 / 胶浓度 / 翻台）在第一维（柱宽 / 朱砂 / 座数）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：A/B 包 NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。C 包双 Int 无非有限形态，见 §新发现问题。
- 反例边界 1：阈值等号不判——A 包柱宽恰 60mm 不判偏薄（严格小于），B 包胶浓度恰 0.8 不判淤滞（严格大于），C 包翻台恰 7 判紧（>= 含等号）；三条闸门口径已入单测，越线一侧（柱宽 50 / 胶 0.9 / 翻台 8）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成偏薄 / 淤滞 / 翻台紧；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负冗余度 / 负艳度 / 负续航度；A/B 包 NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。C 包 Int 维度无 NaN 形态，只做区间钳制。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。C 包座数 / 翻台为 Int，折算路径显式 `toFloat()`，避免 Int/Float 混算歧义；A/B 入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 50 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 50 条后基线抬升由调度侧同提交处理。
- C 包 Failed/INVALID 分支在双 Int 合法域内不可达（见 §新发现问题），无正向落账路径，待规格复核后补测。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfjamb`，类名前缀 `Shelfjamb*`，Spec/State 取 `Jamb*`；B 包 `inkrouge` → `Inkrouge*`，Spec/State 取 `Rouge*`；C 包 `readingrefectory` → `Readingrefectory*`，Spec/State 取 `Refectory*`，与仓内 reading* 目录 → Reading* 约定一致；层 1/层 4 已核三目录与短名均无撞名。
- 口径备注：A/B 包非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 待裁：C 包座数 / 翻台均为 Int，无 NaN / ±∞ 形态，Failed 与 INVALID 收口在合法输入域内不可达；按仓内 bookendshade 样例保留四态契约位（`stage=Failed`、`reason` 字段），未设 INVALID 标记与 fail 路径。是否需要非法哨兵（如负座数直接进 Failed）待规格复核，复核前不擅改阈值。
- 已入队：三个 Host（ShelfjambHost/InkrougeHost/ReadingrefectoryHost）及三包公开符号均无生产调用方，需后续接线单把三包接入侧柱承重冗余、胭脂墨显色淤滞、膳堂久读续航对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：A 包嵌入深未设前默认 0、B 包胶浓度未设前默认 0、C 包翻台未设前默认下限 1；第二维默认值均不触发对应负向标记（brittle/sluggish/pressed 读取均有 known 守卫），空数据不误报。
- 已处置：C 包座数 / 翻台为 Int，折算路径 `seats.toFloat()/SEAT_BASE×WEIGHT`、`(TURN_MAX−turnover).toFloat()/TURN_DIV×WEIGHT` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；Float 入参维度无同类风险。
- 待裁：本单 grep 已确认 `JambSpec/JambState/RougeSpec/RougeState/RefectorySpec/RefectoryState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢，本单单文件复现），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelfjamb,inkrouge,readingrefectory}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W485 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
