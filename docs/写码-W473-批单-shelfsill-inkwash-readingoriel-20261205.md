# 写码-W473-批单-shelfsill-inkwash-readingoriel-20261205

## §范围
一次性写码单 W-473：新建 12 个纯 JVM 文件，三包互不 import，仅用 Kotlin 标准库 + org.junit；
禁 android/androidx/java.io/java.nio/系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；
禁 @Ignore 与占位断言；未跑本地编译、未做 git 写操作、未联网。

生产件 `core/src/main/java/io/legado/app/core/host/`：
1. `shelfsill/`：ShelfsillModel.kt / ShelfsillHost.kt / ShelfsillStats.kt
2. `inkwash/`：InkwashModel.kt / InkwashHost.kt / InkwashStats.kt
3. `readingoriel/`：ReadingorielModel.kt / ReadingorielHost.kt / ReadingorielStats.kt

测试件 `core/src/test/java/io/legado/app/core/host/`：
1. `shelfsill/ShelfsillHostTest.kt`（17 条 @Test）
2. `inkwash/InkwashHostTest.kt`（16 条 @Test）
3. `readingoriel/ReadingorielHostTest.kt`（17 条 @Test）

合计 12 文件，物理行 1590；@Test 共 50 条；判废 0；对照组 0。

## §契约（判据编号 ↔ 文件:行）

### 包 A shelfsill（书架窗台板）
- ① sillDepthMm 钳到 [60, 400]，越界计 clamped：`ShelfsillHost.kt:121`（clamped 判定）、`:122`（coerceIn）。
- ② windowHeightMm 钳到 [300, 1800]，越界计 clamped：`ShelfsillHost.kt:166`、`:167`。
- ③ convenience = min(1, sillDepthMm/400 × 0.6 + windowHeightMm/1800 × 0.4)，钳到 [0,1]：`ShelfsillHost.kt:206`（recomputeConvenience）、`:209`（min + coerceIn）。
- ④ sillDepthMm > 300 且 windowHeightMm < 600 时 shading=true，计 shading：`ShelfsillHost.kt:126`、`:171`（闸门 `:39` SHADING_DEPTH / `:42` SHADING_HEIGHT）、`publish()` 状态落盘。
- ⑤ 同深同窗高幂等，计 idempotent：`ShelfsillHost.kt:114`、`:159`。
- ⑥ Ready/Degraded(有 clamped/shading)/Empty(未设窗台深)/Failed：`ShelfsillHost.kt:216-219`（`:217` Empty）。

### 包 B inkwash（墨洗）
- ① washLayers 钳到 [1, 8]，越界计 clamped：`InkwashHost.kt:114`、`:115`。
- ② inkSeepage 钳到 [0, 1]，越界计 clamped：`InkwashHost.kt:159`、`:160`。
- ③ diffusion = min(1, washLayers/8 × 0.5 + inkSeepage × 0.5)，钳到 [0,1]：`InkwashHost.kt:199`（recomputeDiffusion）、`:202`（min + coerceIn）。
- ④ inkSeepage > 0.9 时 bled=true，计 bled：`InkwashHost.kt:119`、`:164`（闸门 `:39` BLEED_SEEPAGE）、`publish()` 状态落盘。
- ⑤ 同层同渗度幂等，计 idempotent：`InkwashHost.kt:107`、`:152`。
- ⑥ Ready/Degraded(clamped/bled)/Empty(未设层数)/Failed：`InkwashHost.kt:209-212`（`:210` Empty）。

### 包 C readingoriel（阅读凸窗）
- ① projectionDp 钳到 [200, 900]，越界计 clamped：`ReadingorielHost.kt:121`、`:122`。
- ② glassRatio 钳到 [0, 1]，越界计 clamped：`ReadingorielHost.kt:166`、`:167`。
- ③ outlook = min(1, projectionDp/900 × 0.5 + glassRatio × 0.5)，钳到 [0,1]：`ReadingorielHost.kt:206`（recomputeOutlook）、`:209`（min + coerceIn）。
- ④ glassRatio > 0.85 且 projectionDp > 700 时 sunBaked=true，计 sunBaked：`ReadingorielHost.kt:126`、`:171`（闸门 `:39` BAKED_PROJECTION / `:42` BAKED_GLASS）、`publish()` 状态落盘。
- ⑤ 同进深同窗比幂等，计 idempotent：`ReadingorielHost.kt:114`、`:159`。
- ⑥ Ready/Degraded(clamped/sunBaked)/Empty(未设凸出)/Failed：`ReadingorielHost.kt:216-219`（`:217` Empty）。

## §查重五层（命令 ↔ 输出）
- 层 1 目录唯一性（建前核实：三目录在仓内不存在；本单创建后回扫，生产侧与测试侧均仅出现本单三个新目录）：
  - 命令：`ls core/src/main/java/io/legado/app/core/host | grep -iE 'shelfsill|inkwash|readingoriel'` → `inkwash` / `readingoriel` / `shelfsill`（另命中既存 inkwashpan、inkwashsky，与本单无关）；测试侧 `ls core/src/test/java/io/legado/app/core/host | grep -iE 'shelfsill|inkwash|readingoriel'` 同样仅本单三条新目录。
- 层 2 文件名唯一性：`find core -name '*.kt' -printf '%f\n' | sort | uniq -c | grep -E 'Shelfsill|Inkwash|Readingoriel|SillSpec|SillState|WashSpec|WashState|OrielSpec|OrielState'`，本单 12 个生产/测试基名各计数 = 1（Shelfsill/Inkwash/Readingoriel 的 Host/Model/Stats/HostTest 各 1）；其余命中为既存 inkwashpan/inkwashsky 件。
- 层 3 同包内重名 class/object/enum：逐包 `grep -hE '^(data class|class|enum class|sealed interface|data object|object) ' <pkg>/*.kt | sort | uniq -d`，三包生产侧与测试侧均无重复行（无输出）。
- 层 4 跨包符号冲突：`grep -rnE 'SillSpec|SillState|OrielSpec|OrielState|ShelfsillEvent|ShelfsillMark|ShelfsillStage|InkwashEvent|InkwashMark|InkwashStage|ReadingorielEvent|ReadingorielMark|ReadingorielStage' core --include=*.kt | grep -vE '/(shelfsill|inkwash|readingoriel)/'`，无文件命中（rc=1）。
- 层 5 import 白名单：`grep -hE '^import ' <新12文件> | sort -u`，仅本包符号 + `org.junit.Assert.assertEquals/assertFalse/assertTrue` / `org.junit.Test` + 标准库 `kotlin.math.min`；`grep -vE 'shelfsill|inkwash|readingoriel|org\.junit\.|kotlin\.math\.'` 无命中（rc=1）。

## §四闸末行原文
- 闸 1 `kotlin-syntax-lint.py`：全量单次调用在满槽并发下内部全仓 glob 超时，RC=124（与派单预告一致，非本单代码报错）；按预告改逐文件驱动，只跑纯单文件的 S1 括号配平 / S2 条件尾逗号 / S3 样式参数 / S4 模板粘连 CJK / S6 internal import 复核，末行原文：`S1-S2-PERFILE: PASS（12 个文件；S5/S7/S8/符号出处闸留 CI）`，RC=0。
  - 如实标注：S5 import 包归属、S7 public 暴露 internal 类型、S8 单位扩展属性、符号出处四闸需全仓声明表，本沙箱未跑，留云端 CI 兜底；未谎报全量 lint PASS。
- 闸 2 `check-core-purity.py core`（全量 core）：`✓ core 纯净：3241 个 .kt 无平台/androidx 与 ui 反向依赖`，RC=0。
- 闸 3 `check-orphan-entries.py --roots <三生产目录> --globs '*.kt'`：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`，RC=1。
  - 说明：18 个公开入口（三包 Host + Spec + State + Mark + Stage + Stats 等）暂无 app/main 生产调用方，属待接线的新层（与既有 core/host 未接线件同口径），非编译缺陷；接线另单后回扫。
- 闸 4 `check-line-budget.py`（12 件）：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`，RC=0，12 件全部 IN-BAND（Host 有效 167~172、Test 有效 156~162）。

## §二阶三阶影响、反例边界与认知成本
- 二阶·降级黏滞：`degraded` 一旦置位，后续输入即便回到合规区间也保持 Degraded，只有 Reset 清位；这是为避免状态在 Ready/Degraded 之间抖动反复跳态。反例边界：若上层把 Degraded 误读成「当前输入仍越界」，会对合规输入重复告警——故接线侧只应把 Degraded 当「本会话曾出现越界/超限」，不应当作当下越界。
- 二阶·幂等口径基于原始入参：两条原始值不同但钳到同一区间的输入，不算幂等；其影响是「钳制后同值」不记幂等，统计不会虚高。重发同一维度且另一维度未动时早退，不重复累加钳制/负向标记计数。
- 三阶·乱序投递门槛：第二维事件（窗高/渗度/采光比）在第一维（窗台深/层数/凸出）未设时直接 reject，不落任何状态；上层若乱序投递，被拒维度需在首维就绪后重发。Reset 不清零累计统计，符合「事件总数只增不减」口径。
- 三阶·失败态熔断：NaN/±∞ 进入 Failed 后，后续事件一律 reject，不会自动回稳；Reset 可从 Failed 脱出回到 Empty（onReset 不判 Failed，直接清位）。
- 反例边界 1：阈值等号不判——A 包深度恰 300 不判遮光、窗高恰 600 不判遮光；B 包渗度恰 0.9 不判漫漶；C 包采光比恰 0.85 不判西晒、进深恰 700 不判西晒。三条闸门均为严格比较（遮光/漫漶/西晒的触发侧为严格大于或严格小于），等号用例已入单测，越线一侧（深 350/窗 500、渗度 0.91、进深 800/采光 0.9）另立用例。
- 反例边界 2：钳制维度与负向标记维度独立——某一维越界被钳，不会连带把另一维判成遮光/漫漶/西晒；反之单维极端只触发自身标记，不产生复合误报。
- 反例边界 3：各维负值一律钳到下限，不会产生负便利度/负氤氲度/负视野度；NaN 与 ±∞ 不进钳制区间，直接落 Failed，不污染快照数值。
- 认知成本：三包结构同构（Spec/State/Event/Mark/Stage/Host/Stats），统计键名跨包一致（eventTotal/rejectedCount/clampedCount/超限计数/idempotentCount/successCount）；新接手者读通一个样例包即可类推三包，无需跨包上下文。B 包首维为 Int，离差折算显式 `toFloat()`，避免 Int/Float 混算歧义；A/C 两包入参均为 Float，无该风险。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 50 条断言期望值待 CI 测试轮验。
- 闸 1 的 S5/S7/S8/符号出处四闸未在本沙箱跑（需全仓声明表，满槽并发下全量 glob 超时），随 CI 编译/静态闸一并兜底。
- orphan 静态引用：本层尚无 app/main 接线方，18 个公开入口暂为孤儿；接线另单完成后须回扫 `check-orphan-entries.py`。
- 测试基线：`data_scripts/core-test-baseline.json` 按约束本单不改；新增 50 条后基线抬升由调度侧同提交处理。

## §交接
- 三包纯 JVM、不 import 其他 host 子包；接线侧只发 Event、读 `state`/`stage`/`lastMark`/`stats`，不就地改私有态。
- `Stats.snapshot()` 键名稳定，可直接挂观测打点；`Stats.Empty` 为全零基线，勿与「跑过一趟无收口」混淆。
- 命名：A 包目录 `shelfsill`，类名前缀 `Shelfsill*`（Spec/State 取 `Sill*`）；B 包 `inkwash` → `Inkwash*`（Spec/State 取 `Wash*`）；C 包 `readingoriel` → `Readingoriel*`（Spec/State 取 `Oriel*`），与仓内 reading* 目录 → Reading* 约定一致。
- 口径备注：非有限输入进 Failed 属 INVALID 收口，不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。

## §新发现问题
- 已入队：三个 Host（ShelfsillHost/InkwashHost/ReadingorielHost）及三包公开符号共 18 个均无生产调用方，需后续接线单把三包接入窗台采书便利、墨洗氤氲、凸窗视野对应的视图模型；当前 orphan 闸 18 条待接线后复扫。
- 待裁：`WashSpec`/`WashState` 短名与既有 `inkwashpan` 包同名（既存字段为 waterMl/brushCount，本单字段为 washLayers/inkSeepage）；Kotlin 按包解析不构成编译冲突，但后续若有跨包同时引用两侧 Wash 类型，必须写显式 FQN 消歧，禁止裸名混用。
- 已处置：三包第二维默认值 0f 均不触发对应负向标记（默认窗高 0 不遮光、默认渗度 0 不漫漶、默认采光比 0 不西晒）；首维未设守卫在 reject 分支，未就绪前不出任何负向标记，无需同类额外守卫。
- 已处置：B 包层数为 Int，折算路径 `layers.toFloat() / LAYERS_MAX.toFloat() * 0.5f` 显式转 Float，基准常量取 Float，消除 Int/Float 混算；A/C 两包均为 Float 入参，无同类风险。
- 已入队：`kotlin-syntax-lint.py` 全量闸在满槽并发下内部全仓 glob 会 rc=124 超时，本单仅逐文件完成结构闸复核；建议后续把全仓声明表做一次性缓存或增量加载，避免每次派单都退化为逐文件兜底。

---
域: core/host/{shelfsill,inkwash,readingoriel}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W473 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
