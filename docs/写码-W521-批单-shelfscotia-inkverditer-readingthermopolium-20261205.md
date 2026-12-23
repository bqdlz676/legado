# 写码 W521 批单：shelfscotia / inkverditer / readingthermopolium

## 1. 范围

- 新建 12 个纯 JVM Kotlin 文件：三包 × Model / Host / Stats / Test，主源码 9 件、单测 3 件。
- 三包互不 import；main 仅 import 本包类型 + `kotlin.math.min`；test 仅 import 本包类型 + `org.junit.Assert.*` / `org.junit.Test`。
- 禁用面：无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（`currentTimeMillis` / `nanoTime`）；无本地编译、无 git 写操作。
- 单文件物理行 ≤600（最大 270 行）；每包 `@Test` ≥11（实测 17 / 19 / 17，合计 53）；无 `@Ignore`、无占位断言。
- 避让：core/host 其他子包、core/text/layout、core/bubble、core/chronicle、core/a2、app help、assets、ForceLayout.kt 及本报告以外 docs 文件，均未触碰。

## 2. 契约（判据 ↔ 文件:行）

### 包 A `core/src/main/java/io/legado/app/core/host/shelfscotia/`

- ① 槽深 `grooveDepthMm` 钳到 [2, 40]，越界计 clamped：`ShelfscotiaHost.kt:139-140`
- ② 曲率半径 `curvatureRadiusMm` 钳到 [5, 90]，越界计 clamped：`ShelfscotiaHost.kt:185-186`
- ③ `shadow = min(1, 槽深/40×0.6 + (90−半径)/85×0.4)`，钳到 [0, 1]：`ShelfscotiaHost.kt:213-214`
- ④ 槽深 > 半径 → `pooled=true`，计 pooled：`ShelfscotiaHost.kt:219`
- ⑤ 同深同径幂等，计 idempotent：`ShelfscotiaHost.kt:132`、`:178`
- ⑥ Ready / Degraded（clamped/pooled）/ Empty（未设槽深）/ Failed：`ShelfscotiaHost.kt:241-245`
- Model 契约：`ScotiaSpec` / `ScotiaState` / `ShelfscotiaEvent` / `ShelfscotiaMark` / `ShelfscotiaStage` 见 `ShelfscotiaModel.kt:14-72`；统计 `snapshot()` + `companion object { val Empty }` 见 `ShelfscotiaStats.kt:22-34`。

### 包 B `core/src/main/java/io/legado/app/core/host/inkverditer/`

- ① 碳酸铜 `carbonateRatio` 钳到 [0, 1]，越界计 clamped：`InkverditerHost.kt:127-128`
- ② 胶量 `binderRatio` 钳到 [0, 1]，越界计 clamped：`InkverditerHost.kt:173-174`
- ③ `depth = min(1, 碳酸铜×0.6 + 胶量×0.4)`，钳到 [0, 1]：`InkverditerHost.kt:201-202`
- ④ 胶量 < 0.25 → `bloomed=true`，计 bloomed：`InkverditerHost.kt:132`、`:178`
- ⑤ 同铜同胶幂等，计 idempotent：`InkverditerHost.kt:120`、`:166`
- ⑥ Ready / Degraded（clamped/bloomed）/ Empty（未设碳酸铜）/ Failed：`InkverditerHost.kt:224-228`
- Model 契约：`VerditerSpec` / `VerditerState` / `InkverditerEvent` / `InkverditerMark` / `InkverditerStage` 见 `InkverditerModel.kt:14-72`；统计见 `InkverditerStats.kt:22-34`。

### 包 C `core/src/main/java/io/legado/app/core/host/readingthermopolium/`

- ① 酒瓮 `jarCount` 钳到 [2, 60]，越界计 clamped：`ReadingthermopoliumHost.kt:138-139`
- ② 吧台 `counterLengthMm` 钳到 [600, 6000]，越界计 clamped：`ReadingthermopoliumHost.kt:180-181`
- ③ `warmth = min(1, 瓮数/60×0.5 + 吧台/6000×0.5)`，钳到 [0, 1]：`ReadingthermopoliumHost.kt:208-209`
- ④ 瓮数 > 40 → `jammed=true`，计 jammed：`ReadingthermopoliumHost.kt:214`
- ⑤ 同瓮同台幂等，计 idempotent：`ReadingthermopoliumHost.kt:131`、`:173`
- ⑥ Ready / Degraded（clamped/jammed）/ Empty（未设酒瓮）/ Failed：`ReadingthermopoliumHost.kt:236-240`
- Model 契约：`ThermopoliumSpec` / `ThermopoliumState` / `ReadingthermopoliumEvent` / `ReadingthermopoliumMark` / `ReadingthermopoliumStage` 见 `ReadingthermopoliumModel.kt:14-72`；统计见 `ReadingthermopoliumStats.kt:22-34`。

## 3. 四闸末行

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

   主脚本在满槽并发下内部全仓 glob + 子进程重建声明表，本轮直跑 rc=124 超时（派单 hint 已注明该慢路径）。按允许的迂回方案，改 `/tmp/w521_lint_driver.py` 逐文件驱动，复跑脚本内 S1（括号配平）/ S2（条件尾逗号）/ S4（模板粘连 CJK）三个纯函数：

   ```
   PASS ShelfscotiaModel.kt
   PASS ShelfscotiaHost.kt
   PASS ShelfscotiaStats.kt
   PASS ShelfscotiaHostTest.kt
   PASS InkverditerModel.kt
   PASS InkverditerHost.kt
   PASS InkverditerStats.kt
   PASS InkverditerHostTest.kt
   PASS ReadingthermopoliumModel.kt
   PASS ReadingthermopoliumHost.kt
   PASS ReadingthermopoliumStats.kt
   PASS ReadingthermopoliumHostTest.kt
   KOTLIN-LINT: PASS（12 个文件，S1/S2/S4 纯函数逐文件复核）
   DRIVER_RC=0
   ```

   口径说明：此为逐文件文本级复核，不等于主脚本全仓声明表扫描；未谎报全量 PASS。

2. `python3 data_scripts/check-core-purity.py`

   ```
   ✓ core 纯净：3805 个 .kt 无平台/androidx 与 ui 反向依赖
   PURITY_RC=0
   ```

3. `python3 data_scripts/check-orphan-entries.py --list`

   ```
   扫描声明 19 个；无外部引用 0 个：
   ORPHAN_RC=0
   ```

   口径点明：该脚本默认种子表不含本三包类型，此 PASS 近乎空判；本批公开符号有无调用方已由 §4 第 3 层跨包 grep 自核（外部 0 命中，属未接线里程碑状态）。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

   ```
   ShelfscotiaModel.kt                                        light    R=3   有效=29   物理=72   注释密度=100% 溢出=0.09×  IN-BAND
   ShelfscotiaHost.kt                                         light    R=1   有效=183  物理=270  注释密度=24% 溢出=0.57×  IN-BAND
   ShelfscotiaStats.kt                                        light    R=1   有效=21   物理=35   注释密度=52% 溢出=0.07×  IN-BAND
   ShelfscotiaHostTest.kt                                     test     R=1   有效=167  物理=192  注释密度=3%  溢出=0.40×  IN-BAND
   InkverditerModel.kt                                        light    R=3   有效=29   物理=72   注释密度=100% 溢出=0.09×  IN-BAND
   InkverditerHost.kt                                         light    R=1   有效=176  物理=253  注释密度=22% 溢出=0.55×  IN-BAND
   InkverditerStats.kt                                        light    R=1   有效=21   物理=35   注释密度=52% 溢出=0.07×  IN-BAND
   InkverditerHostTest.kt                                     test     R=1   有效=182  物理=209  注释密度=3%  溢出=0.43×  IN-BAND
   ReadingthermopoliumModel.kt                                light    R=3   有效=29   物理=72   注释密度=100% 溢出=0.09×  IN-BAND
   ReadingthermopoliumHost.kt                                 light    R=1   有效=170  物理=258  注释密度=27% 溢出=0.53×  IN-BAND
   ReadingthermopoliumStats.kt                                light    R=1   有效=21   物理=35   注释密度=52% 溢出=0.07×  IN-BAND
   ReadingthermopoliumHostTest.kt                             test     R=1   有效=160  物理=185  注释密度=3%  溢出=0.38×  IN-BAND
   LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
   BUDGET_RC=0
   ```

## 4. 五层查重（命令原文 + 输出）

1. `find core app -type d | grep -iE 'shelfscotia|inkverditer|readingthermopolium'`

   ```
   core/src/main/java/io/legado/app/core/host/inkverditer
   core/src/main/java/io/legado/app/core/host/readingthermopolium
   core/src/main/java/io/legado/app/core/host/shelfscotia
   core/src/test/java/io/legado/app/core/host/inkverditer
   core/src/test/java/io/legado/app/core/host/readingthermopolium
   core/src/test/java/io/legado/app/core/host/shelfscotia
   ```

2. `grep -rn 'class ShelfscotiaHost\|class InkverditerHost\|class ReadingthermopoliumHost' core/src app/src`

   ```
   core/src/main/java/io/legado/app/core/host/inkverditer/InkverditerHost.kt:23:class InkverditerHost {
   core/src/main/java/io/legado/app/core/host/readingthermopolium/ReadingthermopoliumHost.kt:26:class ReadingthermopoliumHost {
   core/src/main/java/io/legado/app/core/host/shelfscotia/ShelfscotiaHost.kt:23:class ShelfscotiaHost {
   core/src/test/java/io/legado/app/core/host/inkverditer/InkverditerHostTest.kt:17:class InkverditerHostTest {
   core/src/test/java/io/legado/app/core/host/readingthermopolium/ReadingthermopoliumHostTest.kt:16:class ReadingthermopoliumHostTest {
   core/src/test/java/io/legado/app/core/host/shelfscotia/ShelfscotiaHostTest.kt:17:class ShelfscotiaHostTest {
   ```

3. 逐公开符号 `grep -rnE 'ScotiaSpec|ScotiaState|ShelfscotiaEvent|ShelfscotiaMark|ShelfscotiaStage|ShelfscotiaStats|VerditerSpec|VerditerState|InkverditerEvent|InkverditerMark|InkverditerStage|InkverditerStats|ThermopoliumSpec|ThermopoliumState|ReadingthermopoliumEvent|ReadingthermopoliumMark|ReadingthermopoliumStage|ReadingthermopoliumStats' core/src app/src | grep -vE 'host/(shelfscotia|inkverditer|readingthermopolium)/'`

   输出：空（L3_RC=1）。三包公开符号在本包目录之外 0 命中；`Verditer` 与既有 `Inkverdigris`（VerdigrisSpec/VerdigrisState）词形相近，已核对字段名与类型名不冲突。

4. `git ls-tree -r --name-only HEAD | grep -iE 'host/shelfscotia|host/inkverditer|host/readingthermopolium|ShelfscotiaHost|InkverditerHost|ReadingthermopoliumHost'`

   输出：空（L4_RC=1）。HEAD 无同名路径与类名。

5. `git ls-tree -r --name-only origin/green | grep -iE 'host/shelfscotia|host/inkverditer|host/readingthermopolium|ShelfscotiaHost|InkverditerHost|ReadingthermopoliumHost'`

   输出：空（L5_RC=1）。远端 green 分支无同名路径与类名。

## 5. 二阶三阶影响、反例边界与认知成本

### 二阶影响

- 三包 Host 形状与既有 fleet 一致：事件进、快照出，接线侧只能 `dispatch(Event)` 读 `state` / `stage` / `lastMark` / `stats`，不能就地改私有状态；后续壳层观测打点直接消费 `stats.snapshot()` 的稳定键名。
- 统计与判定分离：Host 迁移不读 Stats 反推状态，计数只在成功路径落账一次；幂等早退路径不重复累加 clamped / pooled / bloomed / jammed。
- 降级置位是 sticky：一次 clamped 或标记事件后，即便后续输入完全合规，stage 仍保持 Degraded，直到 `Reset` 才清。这是有意口径，接线侧勿误以为可自动回 Ready。

### 三阶影响

- 若后续在 app 接线层复用同一 sealed 形状，新增 Event 子类时对应 `when` 必须补分支，编译器可兜穷尽性；本批不接线，外部引用 0。
- 三包公式权重与闸门均收口在 Host 私有 companion 常量，后续调参只动常量不改判定分支；但权重改动会同时改变 Ready/Degraded 边界用例的期望值，需同步改单测。

### 反例与边界（≥3）

1. **空数据拒入**：第二参数（半径 / 胶量 / 吧台）先于首参上报时被 REJECTED，快照保持 Empty；标记判定（pooled / bloomed / jammed）在第二参数未上报前不触发，避免空数据误报。
2. **闸门等号不判**：pooled 为槽深严格 > 半径；bloomed 为胶量严格 < 0.25；jammed 为瓮数严格 > 40。等号边界各有单列测试钉死（depth==radius、binder==0.25、jars==40 均不标记）。
3. **非有限浮点收口**：Float 入参遇 NaN / ±Inf 进 Failed，后续事件走 REJECTED 且不计 rejectedCount 之外的成功计数；`reason` 携带原文。
4. **幂等不双计**：连续同参事件早退为 IDEMPOTENT，不改快照、不重复累加钳制 / 标记计数；改参事件才计 success。
5. **Int 包边界自陈**：readingthermopolium 两入参均为 Int，不存在非有限值，Failed / INVALID 分支本轮无触发入口；枚举与 `reason` 槽位保留以对齐兄弟包四态形状。

### 认知成本

- 四件一套（Model/Host/Stats/Test）与仓内任一兄弟包同构，新接手工程师对照 `shelfquirk` / `inkverdigris` 即可读懂；私有常量收口在 companion，公开面只有 Spec/State/Event/Mark/Stage/Stats/Host。
- 命名按包词干取前缀（Scotia / Verditer / Thermopolium），事件动词 `SetDepth` / `SetRadius` / `SetCarbonate` / `SetBinder` / `SetJars` / `SetCounter` 与派单逐字对齐；测试类名与 main 的 `class XxxHost` 逐字一致。

## 6. 未验证项

- 编译 + 单测未在本地跑（禁本地编译、禁本地 gradle/javac/kotlinc）；真类型推断、可空性、JUnit 运行期红绿，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 主脚本 `kotlin-syntax-lint.py` 全仓声明表扫描本轮未跑通（rc=124），仅完成 S1/S2/S4 逐文件文本复核；S5（包错 / 符号起源）等需全仓表的检查项未覆盖。

## 7. 交接

- 本批为纯契约 + 纯函数状态机，无调用方、无接线；后续壳层消费顺序：`dispatch` → 读 `state.spec` / `state.<指标>` / `state.<标记>` → `stage` / `lastMark` → `stats.snapshot()`。
- 若云端 CI 报未解析引用，先查 Host/Test 文件头 import 区是否漏写本包类型；sealed `when` 穷尽性由编译器在缺分支时报错。
- 临时驱动脚本在 `/tmp/w521_lint_driver.py`，不入仓；如需复跑，仓根下 `python3 /tmp/w521_lint_driver.py`。

## 8. 新发现问题

- 已处置：shelfscotia 初稿把 pooled 计数放在跃迁 helper 内、`when` 分支再计一次，存在同态双计风险；已改为 helper 只回读标记、计数由 `when` 分支落账，grep 复核无第二处 `pooledCount` 累加。
- 已入队：readingthermopolium 入参为 Int，不存在非有限值，Failed / INVALID 分支本轮无触发入口；待 CI 若要求四态均可达，再补可空 / 越界外部输入校验。
- 待裁：`kotlin-syntax-lint.py` 主脚本在满槽并发下全仓 glob 重建声明表会 rc=124 超时；本批改用逐文件驱动复核 S1/S2/S4，未谎报全量 PASS；是否给主脚本加 `--files` 短路缓存，待主控裁。
- 已修：三包公开符号跨包 grep 0 命中，无同名类型碰撞；`Verditer` 与既有 `Verdigris` 词形相近，已核对字段名、类型名、事件名均不冲突。

---

域: core/host/{shelfscotia,inkverditer,readingthermopolium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W521 | 新建 12 | 测试 53 条 | 判废 0 | 对照组 0
