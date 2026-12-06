# 写码-W476-批单-shelvespline-inkshade-readingbartizan-20261205

## §范围
一次性写码单 W-476：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelvespline/`：ShelvesplineModel.kt / ShelvesplineHost.kt / ShelvesplineStats.kt
2. `inkshade/`：InkshadeModel.kt / InkshadeHost.kt / InkshadeStats.kt
3. `readingbartizan/`：ReadingbartizanModel.kt / ReadingbartizanHost.kt / ReadingbartizanStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelvespline/ShelvesplineHostTest.kt`（16 条 @Test）
2. `inkshade/InkshadeHostTest.kt`（16 条 @Test）
3. `readingbartizan/ReadingbartizanHostTest.kt`（16 条 @Test）

合计 12 文件，物理行 1633；@Test 共 48 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelvespline（书架花键）
- ① splineCount 钳到 [2, 16]，越界计 clamped：`ShelvesplineHost.kt:132`（clamped 判定）、`:133`（coerceIn）。
- ② keyWidthMm 钳到 [2, 20]，越界计 clamped：`ShelvesplineHost.kt:177`、`:178`。
- ③ smoothness = min(1, splineCount/16 × 0.5 + keyWidthMm/20 × 0.5)，钳到 [0,1]：`ShelvesplineHost.kt:217`（recomputeSmoothness）、`:221`（min + coerceIn）。
- ④ keyWidthMm < 5 时 slipping=true，计 slipping：`ShelvesplineHost.kt:137`（槽数路径）、`:182`（键宽路径），闸门 `:57` SLIP_GATE，`publish()` 状态落盘 `:251-252`。
- ⑤ 同槽数同键宽幂等，计 idempotent：`ShelvesplineHost.kt:125`、`:170`。
- ⑥ Ready/Degraded(有 clamped/slipping)/Empty(未设键槽)/Failed：`ShelvesplineHost.kt:228-230`（`:229` Empty）。

### 包 B inkshade（墨阴）
- ① shadowAreaRatio 钳到 [0, 1]，越界计 clamped：`InkshadeHost.kt:130`、`:131`。
- ② inkGrayness 钳到 [0, 1]，越界计 clamped：`InkshadeHost.kt:175`、`:176`。
- ③ depth = min(1, shadowAreaRatio × 0.6 + inkGrayness × 0.4)，钳到 [0,1]：`InkshadeHost.kt:215`（recomputeDepth）、`:219`（min + coerceIn）。
- ④ inkGrayness > 0.92 时 deadBlack=true，计 deadBlack：`InkshadeHost.kt:135`、`:180`，闸门 `:51` DEAD_GATE，`publish()` 状态落盘 `:249-250`。
- ⑤ 同比同灰度幂等，计 idempotent：`InkshadeHost.kt:123`、`:168`。
- ⑥ Ready/Degraded(clamped/deadBlack)/Empty(未设背光比)/Failed：`InkshadeHost.kt:226-228`（`:227` Empty）。

### 包 C readingbartizan（阅读角楼）
- ① corbelProjectionDp 钳到 [100, 700]，越界计 clamped：`ReadingbartizanHost.kt:139`、`:140`。
- ② embrasureCount 钳到 [0, 8]，越界计 clamped：`ReadingbartizanHost.kt:180`、`:181`。
- ③ lookout = min(1, projection/700 × 0.5 + embrasures/8 × 0.5)，钳到 [0,1]：`ReadingbartizanHost.kt:220`（recomputeLookout）、`:224`（min + coerceIn）。
- ④ projection > 600 且 embrasures < 2 时 precarious=true，计 precarious：`ReadingbartizanHost.kt:144`、`:185`，闸门 `:57` PRECARIOUS_PROJ / `:60` PRECARIOUS_EMB，`publish()` 状态落盘 `:254-255`。
- ⑤ 同悬挑同望孔幂等，计 idempotent：`ReadingbartizanHost.kt:132`、`:173`。
- ⑥ Ready/Degraded(clamped/precarious)/Empty(未设悬挑)/Failed：`ReadingbartizanHost.kt:231-233`（`:232` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelvespline|inkshade|readingbartizan'` → `inkshade` / `readingbartizan` / `shelvespline`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelvespline|inkshade|readingbartizan'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelvespline|Inkshade|Readingbartizan|SplineSpec|SplineState|ShadeSpec|ShadeState|BartizanSpec|BartizanState'`，12 个生产/测试基名各计数 = 1（Shelvespline/Inkshade/Readingbartizan 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelvespline|SplineSpec|SplineState|Inkshade|ShadeSpec|ShadeState|Readingbartizan|BartizanSpec|BartizanState' core --include=*.kt | grep -vE '/(shelvespline|inkshade|readingbartizan)/'`，仅命中既有 `bookendshade/BookendshadeHost.kt`、`bookendshade/BookendshadeModel.kt`（其自有名为 `ShadeSpec`/`ShadeState`，与本包 B 短名撞名但分属不同包、无交叉 import，编译合法；本包新符号未被仓内其他件引用）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelvespline|inkshade|readingbartizan|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单次驱动 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核，末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3277 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 三阶·乱序投递门槛：第二维事件（键宽 / 灰度 / 望孔数）在第一维（槽数 / 背光比 / 悬挑）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包键宽恰 5mm 不判打滑，B 包灰度恰 0.92 不判死黑，C 包悬挑恰 600 或望孔恰 2 不判孤悬，三条闸门均为严格比较（严格小于 / 严格大于），等号用例已入单测，越线一侧（键宽 4.9mm / 灰度 0.93 / 悬挑 601）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成打滑 / 死黑 / 孤悬；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负平稳度 / 负深度 / 负瞭望；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。A/C 两包含 Int 维度，折算路径显式 `toFloat()`，基准常量取 Float，避免 Int/Float 混算歧义；B 包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 48 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin 等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 48 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelvespline`，类名前缀 `Shelvespline*`（Spec/State 取 `Spline*`）；B 包 `inkshade` → `Inkshade*`（Spec/State 取 `Shade*`）；C 包 `readingbartizan` → `Readingbartizan*`（Spec/State 取 `Bartizan*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelvesplineHost/InkshadeHost/ReadingbartizanHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架花键传动、墨阴死黑、角楼孤悬对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：B 包 `ShadeSpec`/`ShadeState` 短名与既有 `bookendshade` 包同名（不同包、无交叉 import，编译合法）；后续若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已处置：A/C 两包 Int 维度折算路径 `count.toFloat() / 16f`、`embrasureCount.toFloat() / 8f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；B 包均为 Float 入参，无同类风险。
- 已处置：三包包内首维未设前第二维直接 reject，不出负向标记；默认值 0 不触发 slipping/deadBlack/precarious，无需同类额外守卫。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。

---
域: core/host/{shelvespline,inkshade,readingbartizan}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W476 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
