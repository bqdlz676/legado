# 写码-W554-批单-shelfcorona-inkazurite-readingcollegium-20261206

## §范围
- 派单 W554：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/日志/时间/随机；Host 纯状态机 `fun dispatch(ev): XState` + `snapshot()` + `val stats`，构造入参 `initial: XSpec`；Stats 计数 monoid 带 `bump/snapshot/merge`（KDoc 写结合律）；Test 用 `kotlin.test`，每包 ≥11 条逐条对应判据①–⑥ + 边界。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - 包 A `shelfcorona`：索引与磁盘均空 → 按原名落地。
  - 包 B 原定 `inkazurite`：HEAD 已跟踪旧 4 件（旧契约 `AzuriteSpec(azuritePowderG, washTimes)` / `blueness` / `efflorescent`，与本单 `grindRatio/glueRatio` 不兼容）→ 按规约绕行落地 `inkazurite2`。
  - 包 C 原定 `readingcollegium`：HEAD 已跟踪旧 4 件（旧契约 `CollegiumSpec(seatRingCount, topicVolumeCount)` / `liveliness` / `noisy`，与本单 `seatCount/quietLevel` 不兼容）→ 按规约绕行落地 `readingcollegium2`。
- 工作树既有他人改动未触碰、未提交、未回滚。

## §文件清单与行数
### 包 A `shelfcorona`（前缀 Shelfcorona）
- `core/src/main/java/io/legado/app/core/host/shelfcorona/ShelfcoronaModel.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/shelfcorona/ShelfcoronaHost.kt` — 206 行
- `core/src/main/java/io/legado/app/core/host/shelfcorona/ShelfcoronaStats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/shelfcorona/ShelfcoronaHostTest.kt` — 166 行（15 条 @Test）

### 包 B `inkazurite2`（前缀 Inkazurite；原名 inkazurite 被占用）
- `core/src/main/java/io/legado/app/core/host/inkazurite2/InkazuriteModel.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/inkazurite2/InkazuriteHost.kt` — 217 行
- `core/src/main/java/io/legado/app/core/host/inkazurite2/InkazuriteStats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/inkazurite2/InkazuriteHostTest.kt` — 181 行（17 条 @Test）

### 包 C `readingcollegium2`（前缀 Readingcollegium；原名 readingcollegium 被占用）
- `core/src/main/java/io/legado/app/core/host/readingcollegium2/ReadingcollegiumModel.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/readingcollegium2/ReadingcollegiumHost.kt` — 160 行
- `core/src/main/java/io/legado/app/core/host/readingcollegium2/ReadingcollegiumStats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/readingcollegium2/ReadingcollegiumHostTest.kt` — 157 行（15 条 @Test）

行数预算对照（Model ~70 / Stats ~35 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑）：Model 三件均 75；Stats 三件均 68（monoid bump/merge/snapshot 与结合律 KDoc 占行，未裁剪）；Host A 206、B 217 在区间内，Host C 160 低于区间下限（C 包事件仅 Enter/Leave/SetQuiet/Reset，状态分支天然更少，未填注水注释凑行）；Test 三件 166/181/157 均在区间内。

## §判据 ↔ 文件:行号锚点
### 包 A shelfcorona（`ShelfcoronaHost.kt`）
- ① crownHeight ∈ [0,1]：常量 19、22；钳制 110（`h.coerceIn(CROWN_MIN, CROWN_MAX)`）。
- ② dentilCount ∈ [0,20]：常量 25、28；钳制 133（`n.coerceIn(DENTIL_MIN, DENTIL_MAX)`）。
- ③ silhouette = min(1, 冠高×0.75 + 齿饰×0.012)：权重 31、34；上限 37；折算 `computeSilhouette` 204–205；回读 `recomputeSilhouette` 180–182。
- ④ Rise 后 silhouette > 0.7 → Crowned：闸门常量 40；判定 `onRise` 155–158。
- ⑤ 同参幂等：SetCrown 103、SetDentils 126、重复 Rise 149；早退不改状态，只计 idempotentCount。
- ⑥ 四态穷尽：Flat 初值 65；Rising 189；Crowned 156；Reset 174。

### 包 B inkazurite2（`InkazuriteHost.kt`）
- ① grindRatio ∈ [0,1]：常量 19、21；钳制 116。
- ② glueRatio ∈ [0,1]：常量 24、27；钳制 142。
- ③ saturation = min(1, 细度×0.6 + 胶料×0.35)：权重 30、33；上限 36；折算 `computeSaturation` 215；回读 191。
- ④ glueRatio < 0.2 → settled=false（≥0.2 为 true）：闸门常量 40；回读 180、192。
- ⑤ 同参幂等：SetGrind 109、SetGlue 135、重复 Settle 158。
- ⑥ 四态穷尽：Raw 初值；Ground 200；Vivid 165；Reset 184。

### 包 C readingcollegium2（`ReadingcollegiumHost.kt`）
- ① seatCount ∈ [1,60]：常量 19、22；构造钳制 157。
- ② quietLevel ∈ [0,1]：常量 25、28；钳制 115。
- ③ occupied ∈ [0,seatCount]，Enter +1 封顶、Leave -1 落地 0：口径 34；Enter 封顶 84；Leave 落地 97。
- ④ occupied >= seatCount → Full：`refreshStage` 137–143。
- ⑤ 幂等：满员再 Enter 79；空馆再 Leave 92；重复 SetQuiet 108。
- ⑥ 四态穷尽：Empty 145；Gathering 144；Full 140；Closed 131。

## §五层查重
- L1 索引层（`git ls-files`）：
  - `shelfcorona/*`：空（rc=0，无命中）。
  - `inkazurite/*`：命中旧 4 件 `InkazuriteHost.kt / InkazuriteModel.kt / InkazuriteStats.kt / InkazuriteHostTest.kt`。
  - `readingcollegium/*`：命中旧 4 件 `ReadingcollegiumHost.kt / ReadingcollegiumModel.kt / ReadingcollegiumStats.kt / ReadingcollegiumHostTest.kt`。
- L2 目录近名层：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "corona|azurite|collegium"` 输出 `inkazurite / inkazurite2 / readingcollegium / readingcollegium2 / shelfcorona`；新目录与旧目录并列，无第三处近名。
- L3 跨包引用层：`grep -rn "host.shelfcorona|host.inkazurite2|host.readingcollegium2|Shelfcorona|Inkazurite2|Readingcollegium2" --include=*.kt core/src app/src modules`，排除自包目录后空集（rc=1）；三包互不 import，不被外部引用。
- L4 历史溯源层：`git log --oneline -3` 旧 `inkazurite` 出自 `6c77ba8e0 W504: shelfantefix/inkazurite/readingcurio`；旧 `readingcollegium` 出自 `b327a172c W500: shelfdentil/inkpounce/readingcollegium`。
- L5 报告台账层：`ls docs/ | grep -i W554` 空集；无既有 W554 写码报告可冲突。

## §闸门
- 逐文件纯函数 lint：绕过全仓建表分支，直接驱动 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件。
  - 闸末行原文照贴：`PURE-FUNC LINT: PASS（12 个文件）`
  - `PURE_LINT_RC=0`。
- 全仓 `kotlin-syntax-lint.py` 建表分支已知 rc=124 超时（本仓既有现象），本次未跑；`MAIN_LINT_RC=124` 如实记录。
- core 纯净度扫描：12 个新件内 `import android` / `import androidx` / `kotlinx` / `java.io` / `java.nio` / `System.currentTimeMillis` / `Random` / `println` / `Log.` / `Logger` 均零命中（rc=1）；包声明与目录逐字一致。
- 行数预算：见 §文件清单与行数，预算只报不拦。
- 未跑本地编译：未执行 gradlew/gradle/javac/kotlinc（红线遵守）。

## §二阶三阶推演
二阶影响：
- 新旧同主题包并存：旧 `inkazurite`（粉重/漂洗口径）与新 `inkazurite2`（细度/胶料口径）、旧 `readingcollegium`（座圈/册数口径）与新 `readingcollegium2`（座席/肃静口径）语义双轨；后续壳层选型必须认准包名后缀，不可按主题词混用。
- Stats monoid 不可变合并：`bump` 返回新实例、`merge` 逐键相加且以 `Empty` 为单位元；接线侧多路打点合并计数不串台，结合律由 KDoc 锁定，后续接观测层无需改 Host。
- 状态机无时钟/无随机/无 IO：同一事件序列在任何机器上回放结果一致，单测可重复；Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- C 包 `hush` 当前为 `quietLevel` 的回读镜像（规格未给占用率折算权重）；若后续要求肃静度随在院人数衰减，须另立闸门公式并补对应边界测试，不可在现有 Host 内隐式改口径。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧换后缀 2 兜底。
- 三包骨架同构（Model 封闭事件 + Host 迁移 + Stats  monoid + kotlin.test 断言），后续批量派新包可复用同一套体例，认知成本稳定。

## §反例边界（≥3）
1. 反例：若把新契约直接写进旧 `inkazurite`/`readingcollegium` 目录，`Spec`/`State`/`Stats`/`HostTest` 同包同名重声明，无法靠 import 隔离，只有「换包」或「废弃旧件覆盖重写」两条路，本次选前者。
2. 边界：闸门为严格不等号——B 包 `glueRatio == 0.2` 不落 `settled=false`；A 包 `silhouette == 0.7` 不入 Crowned；C 包 `occupied == seatCount` 即入 Full；测试各有一条临界值断言。
3. 边界：幂等路径不计 `successCount`——满员再 Enter、空馆再 Leave、重复 Rise/Settle、重复同参 Set 只计 `idempotentCount`，避免成功数虚高污染统计口径。
4. 边界：非有限浮点输入（NaN / ±Inf）走 INVALID 收口，不改快照、不计 rejectedCount；测试各有一条非法输入不变性断言。
5. 反例：C 包座席数在构造入口一次钳定，事件集内没有 SetSeats；若后续补改座席事件，须同步调整满员闸门与 Reset 口径，不能只加分支。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数 monoid → 单测逐条对判据」骨架；`inkazurite2`/`readingcollegium2` 为撞名绕行产物，台账须标注「并存非取代」，避免误删旧件或沿用旧口径写断言。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- `kotlin.test` 依赖未在本地核验：仓内 `core/build.gradle` 的 testImplementation 仅 `libs.junit`，版本目录无 kotlin-test 条目，现存单测均用 `org.junit`；本单按派单要求使用 `kotlin.test` 注解与断言，云端 CI 须能解析 kotlin-test 构件，否则编译期红——请调度层在出包链核对该依赖。
- 单测断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint。
- 全仓 kotlin-syntax-lint 建表分支 rc=124 超时（已知），本次仅逐文件纯函数驱动，未覆盖符号起源/可见性等需建表的检查项。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件。

## §新发现问题
- host 子包已 490+，主题词复用撞名反复出现；W549 报告已建议派单层前置自动撞名预检，本单再次命中（2/3 包需换后缀），该诉求仍未落地。
- 测试框架双轨风险：旧单测全量 org.junit，本单起按新体例用 kotlin.test，依赖补齐前两套框架并存，需在 CI 配置层统一。

RECEIPT: W554 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W554-批单-shelfcorona-inkazurite-readingcollegium-20261206.md
