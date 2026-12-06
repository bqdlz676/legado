# 写码-W479-批单-shelfbevel-inkblot-readingloggia2-20261205

## §范围
一次性写码单 W-479：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfbevel/`：ShelfbevelModel.kt / ShelfbevelHost.kt / ShelfbevelStats.kt
2. `inkblot/`：InkblotModel.kt / InkblotHost.kt / InkblotStats.kt
3. `readingloggia2/`：Readingloggia2Model.kt / Readingloggia2Host.kt / Readingloggia2Stats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfbevel/ShelfbevelHostTest.kt`（17 条 @Test）
2. `inkblot/InkblotHostTest.kt`（17 条 @Test）
3. `readingloggia2/Readingloggia2HostTest.kt`（17 条 @Test）

合计 12 文件，物理行 1667；@Test 共 51 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfbevel（书架斜边）
- ① bevelWidthMm 钳到 [0, 30]，越界计 clamped：`ShelfbevelHost.kt:142`（clamped 判定）、`:143`（coerceIn）。
- ② bevelAngleDeg 钳到 [10, 80]，越界计 clamped：`ShelfbevelHost.kt:179`、`:180`。
- ③ lightness = min(1, bevelWidthMm/30 × 0.6 + bevelAngleDeg/80 × 0.4)，钳到 [0,1]：`ShelfbevelHost.kt:204`（recomputeLightness）、`:208`（min + coerceIn）。
- ④ bevelAngleDeg < 25 且 bevelWidthMm > 20 时 unbalanced=true，计 unbalanced：`ShelfbevelHost.kt:148`（宽度维度只读回写）、`:184`（角度维度计数路径），闸门 `:57` UNBALANCED_ANGLE_GATE、`:60` UNBALANCED_WIDTH_GATE，`publish()` 状态落盘 `:255`。
- ⑤ 同宽同角幂等，计 idempotent：`ShelfbevelHost.kt:135`、`:172`。
- ⑥ Ready/Degraded(有 clamped/unbalanced)/Empty(未设斜边)/Failed：`ShelfbevelHost.kt:231-233`（`:232` Empty）。

### 包 B inkblot（墨点）
- ① dotRadiusMm 钳到 [0.2, 8]，越界计 clamped：`InkblotHost.kt:143`、`:144`。
- ② inkConcentration 钳到 [0, 1]，越界计 clamped：`InkblotHost.kt:180`、`:181`。
- ③ accent = min(1, (1 − abs(dotRadiusMm − 2)/8) × 0.5 + inkConcentration × 0.5)，钳到 [0,1]：`InkblotHost.kt:205`（recomputeAccent）、`:209`（min + coerceIn）。
- ④ dotRadiusMm > 5 且 inkConcentration > 0.8 时 dirty=true，计 dirty：`InkblotHost.kt:149`（点径维度只读回写）、`:185`（墨浓维度计数路径），闸门 `:58` DIRTY_RADIUS_GATE、`:59` DIRTY_CONC_GATE，`publish()` 状态落盘 `:256`。
- ⑤ 同径同浓幂等，计 idempotent：`InkblotHost.kt:136`、`:173`。
- ⑥ Ready/Degraded(clamped/dirty)/Empty(未设点径)/Failed：`InkblotHost.kt:232-234`（`:233` Empty）。

### 包 C readingloggia2（阅读外廊）
- ① pillarSpacingDp 钳到 [300, 1500]，越界计 clamped：`Readingloggia2Host.kt:139`、`:140`。
- ② corniceHeightDp 钳到 [400, 1800]，越界计 clamped：`Readingloggia2Host.kt:176`、`:177`。
- ③ sunShade = min(1, (1 − pillarSpacingDp/1500) × 0.6 + corniceHeightDp/1800 × 0.4)，钳到 [0,1]：`Readingloggia2Host.kt:201`（recomputeShade）、`:205`（min + coerceIn）。
- ④ sunShade < 0.3 时 exposedToSun=true，计 exposed：`Readingloggia2Host.kt:145`（柱距维度只读回写）、`:181`（檐口维度计数路径），闸门 `:57` EXPOSED_GATE，`publish()` 状态落盘 `:252`。
- ⑤ 同距同高幂等，计 idempotent：`Readingloggia2Host.kt:132`、`:169`。
- ⑥ Ready/Degraded(clamped/exposed)/Empty(未设柱距)/Failed：`Readingloggia2Host.kt:228-230`（`:229` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfbevel|inkblot|readingloggia2'` → `inkblot` / `readingloggia2` / `shelfbevel`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfbevel|inkblot|readingloggia2'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfbevel|Inkblot|Readingloggia2|BevelSpec|BevelState|BlotSpec|BlotState|Loggia2Spec|Loggia2State'`，12 个生产/测试基名各计数 = 1（Shelfbevel/Inkblot/Readingloggia2 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfbevel|BevelSpec|BevelState|Inkblot|BlotSpec|BlotState|Readingloggia2|Loggia2Spec|Loggia2State' core --include=*.kt | grep -vE '/(shelfbevel|inkblot|readingloggia2)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min` / `kotlin.math.abs`；`grep -vE 'shelfbevel|inkblot|readingloggia2|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，一次性传入 12 件 RC=124 超时（无语法报错打印，属阻塞式扫描超时；未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3301 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·复合负向条件归属次维：A 包失衡（角 < 25 且宽 > 20）、B 包脏点（径 > 5 且浓 > 0.8）均为双维复合条件，计数落在次维事件（角度 / 墨浓），首维事件只回读快照布尔、不重复累计，避免同态双计；若首维先满足一半条件，最终标记要等次维事件落账，快照布尔值在次维到达前保持 false。
- 三阶·乱序投递门槛：次维事件（角度 / 墨浓 / 檐口高）在首维（宽度 / 点径 / 柱距）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包斜角恰 25 度、宽恰 20mm 不判失衡；B 包点径恰 5mm、墨浓恰 0.8 不判脏点；C 包遮阳度恰 0.3 不判曝晒，五条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（角 20 度 / 径 6mm / 高 1200dp）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成失衡 / 脏点 / 曝晒；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负轻量 / 负点睛度 / 负遮阳度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。三包入参均为 Float，无 Int 维度 NaN 形态。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。三包入参全为 Float，折算路径无 Int/Float 混算，基准常量取 Float。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 51 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 51 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfbevel`，类名前缀 `Shelfbevel*`，Spec/State 取 `Bevel*`；B 包 `inkblot` → `Inkblot*`，Spec/State 取 `Blot*`；C 包 `readingloggia2` → `Readingloggia2*`，Spec/State 取 `Loggia2*`，与仓内 reading* 目录 → Reading* 约定一致；目录名带 `2` 以避开既有 `readingloggia`，`inkblot` 与既有 `inkspot`/`inkpuddle` 不撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfbevelHost/InkblotHost/Readingloggia2Host）及三包公开符号均无生产调用方，需后续接线单把三包接入书架斜边视觉轻量、墨点点睛脏点、外廊遮阳曝晒对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已处置：三包次维（角度 / 墨浓 / 檐口高）未设前默认下限值，负向标记均有 known 守卫，空数据不误报。
- 待裁：本单 grep 已确认 `BevelSpec/BevelState/BlotSpec/BlotState/Loggia2Spec/Loggia2State` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已修：本单未改动任何既有文件，无回滚项；三包折算公式严格按派单判据①–⑥落地，未做兼容性旧格式残留。

---
域: core/host/{shelfbevel,inkblot,readingloggia2}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W479 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
