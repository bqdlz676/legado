# 写码-W488-批单-shelfvoussoir-inkgallnut-readingscriptorium-20261205

## §范围
一次性写码单 W-488：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfvoussoir/`：ShelfvoussoirModel.kt（72 行）/ ShelfvoussoirHost.kt（256 行）/ ShelfvoussoirStats.kt（35 行）
2. `inkgallnut/`：InkgallnutModel.kt（72 行）/ InkgallnutHost.kt（260 行）/ InkgallnutStats.kt（35 行）
3. `readingscriptorium/`：ReadingscriptoriumModel.kt（72 行）/ ReadingscriptoriumHost.kt（256 行）/ ReadingscriptoriumStats.kt（35 行）

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfvoussoir/ShelfvoussoirHostTest.kt`（191 行，18 条 @Test）
2. `inkgallnut/InkgallnutHostTest.kt`（193 行，18 条 @Test）
3. `readingscriptorium/ReadingscriptoriumHostTest.kt`（192 行，18 条 @Test）

合计 12 文件，物理行 1669；@Test 共 54 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfvoussoir（书架楔拱石）
- ① voussoirCount 钳到 [3, 31]，越界计 clamped：`ShelfvoussoirHost.kt:135`（clamped 判定）、`:136`（coerceIn）。
- ② jointMm 钳到 [1, 20]，越界计 clamped：`ShelfvoussoirHost.kt:176`、`:177`。
- ③ tightness = min(1, 楔数/31×0.6 + (1 − 灰缝/20)×0.4)，钳到 [0,1]：`ShelfvoussoirHost.kt:201`（recomputeTightness）、`:205`（min + coerceIn）。
- ④ jointMm > 12 时 misaligned=true，计 misaligned：`ShelfvoussoirHost.kt:141`（楔数维度只读回读）、`:181`（灰缝维度计数路径），闸门 `:57` MISALIGN_GATE，`publish()` 状态落盘 `:252`。
- ⑤ 同楔同缝幂等，计 idempotent：`ShelfvoussoirHost.kt:128`、`:169`。
- ⑥ Ready/Degraded(有 clamped/misaligned)/Empty(未设楔数)/Failed：`ShelfvoussoirHost.kt:229`（Empty）、`:230`（Degraded），refreshStage `:227-231`。

### 包 B inkgallnut（五倍子墨）
- ① gallNutG 钳到 [0, 60]，越界计 clamped：`InkgallnutHost.kt:139`、`:140`。
- ② ironSaltRatio 钳到 [0, 1]，越界计 clamped：`InkgallnutHost.kt:180`、`:181`。
- ③ blackness = min(1, 倍子/60×0.5 + 铁盐比×0.5)，钳到 [0,1]：`InkgallnutHost.kt:205`（recomputeBlackness）、`:209`（min + coerceIn）。
- ④ ironSaltRatio > 0.85 且 gallNutG < 20 时 reddish=true，计 reddish：`InkgallnutHost.kt:145`（倍子维度只读回读）、`:185`（铁盐维度计数路径），闸门 `:54` REDDISH_IRON_GATE、`:57` REDDISH_GALL_GATE，`publish()` 状态落盘 `:256`。
- ⑤ 同倍同铁幂等，计 idempotent：`InkgallnutHost.kt:132`、`:173`。
- ⑥ Ready/Degraded(clamped/reddish)/Empty(未设倍子)/Failed：`InkgallnutHost.kt:233`（Empty）、`:234`（Degraded），refreshStage `:230-235`。

### 包 C readingscriptorium（阅读缮写室）
- ① scribeCount 钳到 [1, 24]，越界计 clamped：`ReadingscriptoriumHost.kt:135`、`:136`。
- ② deskLengthMm 钳到 [600, 4000]，越界计 clamped：`ReadingscriptoriumHost.kt:176`、`:177`。
- ③ throughput = min(1, 抄手/24×0.5 + 案台长/4000×0.5)，钳到 [0,1]：`ReadingscriptoriumHost.kt:201`（recomputeThroughput）、`:205`（min + coerceIn）。
- ④ deskLengthMm/scribeCount < 800 时 crowded=true，计 crowded：`ReadingscriptoriumHost.kt:141`（抄手维度只读回读）、`:181`（案台维度计数路径），闸门 `:57` CROWD_PER_SCRIBE，`publish()` 状态落盘 `:252`。
- ⑤ 同抄同案幂等，计 idempotent：`ReadingscriptoriumHost.kt:128`、`:169`。
- ⑥ Ready/Degraded(clamped/crowded)/Empty(未设抄手)/Failed：`ReadingscriptoriumHost.kt:229`（Empty）、`:230`（Degraded），refreshStage `:226-231`。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在 main 与 test 下均不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'voussoir|gallnut|scriptorium'` → `inkgallnut` / `readingscriptorium` / `shelfvoussoir`；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'voussoir|gallnut|scriptorium'` 同样仅三条命中。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfvoussoir|Inkgallnut|Readingscriptorium|VoussoirSpec|VoussoirState|GallnutSpec|GallnutState|ScriptoriumSpec|ScriptoriumState'`，12 个生产/测试基名各计数 = 1（Shelfvoussoir/Inkgallnut/Readingscriptorium 的 Host/Model/Stats/HostTest 各 1）。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rlE 'Shelfvoussoir|VoussoirSpec|VoussoirState|Inkgallnut|GallnutSpec|GallnutState|Readingscriptorium|ScriptoriumSpec|ScriptoriumState' core --include=*.kt | grep -vE '/(shelfvoussoir|inkgallnut|readingscriptorium)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfvoussoir|inkgallnut|readingscriptorium|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- `kotlin-syntax-lint.py`（12 件）：**主脚本未能跑通**——本环境满槽并发下脚本内部 git 探测 / 全仓 glob 偏慢，单文件直喂即 RC=124 超时（未谎报 PASS）；按派单预案改调用脚本内 S1 配平（括号）/ S2 条件尾逗号 / S4 模板粘汉字三个纯函数逐文件复核（`scratch/w488-lint-fallback.py`），末行：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`，RC=0。主脚本全量 PASS 结论待低槽位复跑补证。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3409 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- `check-orphan-entries.py`（--roots 三生产目录 --globs '*.kt'）：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界 / 超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等（按原始值比对，与仓内样例包口径一致）；其影响是「钳制后同值」不记幂等，统计不会虚高。
- 二阶·负向标记归属维度：misaligned/reddish/crowded 分别归属灰缝 / 铁盐 / 案台维度计数，另一维度事件只回读快照标记、不重复累计，避免同态双计；但若首维极端 alone 触发负向条件而第二维迟迟未上报，负向计数要等第二维事件才落账，快照布尔值已先行置位。
- 三阶·乱序投递门槛：第二维事件（灰缝 / 铁盐 / 案台）在第一维（楔数 / 倍子 / 抄手）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不累计清零统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN / ±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包灰缝恰 12mm 不判错缝，B 包铁盐比恰 0.85 不判泛红（倍子恰 20g 同样不判），C 包人均案台恰 800mm 不判拥挤，三条闸门均为严格比较（严格大于 / 严格小于），等号用例已入单测，越线一侧（灰缝 13mm / 铁盐 0.86 且倍子 19g / 人均 799mm）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成错缝 / 泛红 / 拥挤；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维越界值一律钳到区间内，不会产生负密实度 / 负沉着度 / 负产能；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。A/C 包首维为 Int、次维为 Float，折算路径 Int 一律 `.toFloat()` 显式转 Float 再除基准，无 Int×Long、Int/Float 混算隐患；B 包两维均为 Float。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。三包折算均只用到 `min`，折算基准与权重集中在 Host 私有伴生常量，禁散落魔法数。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 54 条断言期望值待 CI 测试轮验。
- kotlin-syntax-lint 主脚本全量结论未取得：满槽并发 RC=124 超时，仅 S1/S2/S4 回退复核通过；括号配平、条件尾逗号、模板粘汉字之外的 S5/S8/SymbolOrigin/包错配/可见性等静态项待低槽位复跑。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 54 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfvoussoir`，类名前缀 `Shelfvoussoir*`，Spec/State 取 `Voussoir*`；B 包 `inkgallnut` → `Inkgallnut*`，Spec/State 取 `Gallnut*`；C 包 `readingscriptorium` → `Readingscriptorium*`，Spec/State 取 `Scriptorium*`，与仓内 reading* 目录 → Reading* 约定一致；已核 `shelfvoussoir` ≠ 既有 `shelfvault` 等近名目录，无撞名。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfvoussoirHost/InkgallnutHost/ReadingscriptoriumHost）及三包公开符号均无生产调用方，需后续接线单把三包接入书架楔拱石密实错缝、五倍子墨沉着泛红、缮写室产能拥挤对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 已入队：kotlin-syntax-lint 主脚本在本环境满槽并发下稳定 RC=124 超时（内部 git 探测 / 全仓 glob 慢），本单仅以 S1/S2/S4 纯函数回退复核；建议后续批次在低槽位复跑主脚本，或把脚本内全仓 glob 改为逐文件驱动，超时根因待裁。
- 已处置：第二维未设前默认值（灰缝 1mm / 铁盐比 0 / 案台 600mm）均不触发对应负向标记（misaligned/reddish/crowded 读取均有 known 守卫），空数据不误报。
- 已处置：A/C 包首维 Int、次维 Float，统计计数为 Int 自增，折算路径 Int 显式 `.toFloat()`；三包 `min` 均显式导入标准库，未引用不存在的顶层函数。
- 待裁：本单 grep 已确认 `VoussoirSpec/VoussoirState/GallnutSpec/GallnutState/ScriptoriumSpec/ScriptoriumState` 短名未与仓内既有件撞名；后续批次若在跨包引用处复用这些短名，须写显式 FQN，避免同名类歧义。
- 已修：派单事件名 `SetCount/SetJoint/SetGallnut/SetIron/SetScribes/SetDesk` 与 Host 分发分支逐字对齐，测试内 `XxxEvent.Reset` 均为不带括号的 data object 引用，无 `Reset()` 构造误用。

---
域: core/host/{shelfvoussoir,inkgallnut,readingscriptorium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W488 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0
