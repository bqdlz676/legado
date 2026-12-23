# 写码-W556-批单-shelfanthemion-inkorpiment-readingperistyle-20261206

## §范围
- 派单 W556：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/日志/时间/随机；Host 纯状态机 `fun dispatch(ev): XState` + `snapshot()` + `val stats`，构造入参 `initial: XSpec`；Stats 计数 monoid 带 `bump/snapshot/merge`（KDoc 写结合律）；Test 用 `org.junit`，每包 ≥11 条逐条对应判据①–⑥ + 边界。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - 包 A 原定 `shelfanthemion`：索引命中旧 4 件 `ShelfanthemionHost.kt / ShelfanthemionModel.kt / ShelfanthemionStats.kt / ShelfanthemionHostTest.kt`（磁盘 main 侧亦在）→ 按规约绕行落地 `shelfanthemion2`。
  - 包 B 原定 `inkorpiment`：索引命中旧 4 件 → 绕行落地 `inkorpiment2`。
  - 包 C 原定 `readingperistyle`：索引命中旧 4 件 → 绕行落地 `readingperistyle2`。
  - 三个 `2` 后缀名在索引与磁盘均空，无第二处近名占用。
- 工作树既有他人改动未触碰、未提交、未回滚。

## §文件清单与行数
### 包 A `shelfanthemion2`（前缀 Shelfanthemion2；原名 shelfanthemion 被占用）
- `core/src/main/java/io/legado/app/core/host/shelfanthemion2/Shelfanthemion2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/shelfanthemion2/Shelfanthemion2Host.kt` — 198 行
- `core/src/main/java/io/legado/app/core/host/shelfanthemion2/Shelfanthemion2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/shelfanthemion2/Shelfanthemion2HostTest.kt` — 153 行（13 条 @Test）

### 包 B `inkorpiment2`（前缀 Inkorpiment2；原名 inkorpiment 被占用）
- `core/src/main/java/io/legado/app/core/host/inkorpiment2/Inkorpiment2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/inkorpiment2/Inkorpiment2Host.kt` — 206 行
- `core/src/main/java/io/legado/app/core/host/inkorpiment2/Inkorpiment2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/inkorpiment2/Inkorpiment2HostTest.kt` — 150 行（13 条 @Test）

### 包 C `readingperistyle2`（前缀 Readingperistyle2；原名 readingperistyle 被占用）
- `core/src/main/java/io/legado/app/core/host/readingperistyle2/Readingperistyle2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/readingperistyle2/Readingperistyle2Host.kt` — 159 行
- `core/src/main/java/io/legado/app/core/host/readingperistyle2/Readingperistyle2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/readingperistyle2/Readingperistyle2HostTest.kt` — 150 行（13 条 @Test）

行数预算对照（Model ~75 / Stats ~35 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑、不为凑行注水注释）：
- Model 三件均 75，贴合预算。
- Stats 三件均 68：monoid 的 `bump/snapshot/merge` 七键口径与结合律 KDoc 占行，未裁剪；高于 ~35 预算属体例固定成本。
- Host A 198（低于 200 下限 2 行）、B 206 在区间内、C 159（低于下限）：C 包事件集仅 Enter/Leave/SetShade/Reset，状态分支天然最少；Host 未填注水注释凑行，偏差如实上报。
- Test 三件 153/150/150 均在区间内。

## §判据 ↔ 文件:行号锚点
### 包 A shelfanthemion2（`Shelfanthemion2Host.kt`）
- ① leafSpan ∈ [0,1]：常量 20、23；钳制 108（`s.coerceIn(SPAN_MIN, SPAN_MAX)`）；构造钳制 192。
- ② petalCount ∈ [1,16]：常量 26、29；钳制 131（`n.coerceIn(PETAL_MIN, PETAL_MAX)`）；构造钳制 193。
- ③ bloom = min(1, 叶幅×0.8 + 瓣数×0.015)：权重 32、35；上限 38；折算 `computeBloom` 196–197；回读 `recomputeBloom` 172–174。
- ④ Unfold 后 bloom > 0.75 → Bloomed：闸门 41；判定 `onUnfold` 148–153。
- ⑤ 同参幂等：SetSpan 101、SetPetals 124；早退不改状态，只计 idempotentCount。
- ⑥ 四态穷尽：Bud 初值 63；Unfolding 153、181；Bloomed 149；Reset 166。

### 包 B inkorpiment2（`Inkorpiment2Host.kt`）
- ① sulfurRatio ∈ [0,1]：常量 20、23；钳制 114；构造钳制 200。
- ② glueRatio ∈ [0,1]：常量 26、29；钳制 137；构造钳制 201。
- ③ luster = min(1, 硫比×0.65 + 胶比×0.25)：权重 32、35；上限 38；折算 `computeLuster` 204–205；回读 `recompute` 179–181。
- ④ sulfurRatio > 0.7 → toxic=true：闸门 41；回读 181；初值 60；Reset 170。
- ⑤ 同参幂等：SetSulfur 107、SetGlue 130。
- ⑥ 四态穷尽：Dull 初值 69；Polished 159、189；Lustrous 155；Reset 173。

### 包 C readingperistyle2（`Readingperistyle2Host.kt`）
- ① columnCount ∈ [2,64]：常量 20、23；构造钳制 156。
- ② shadeLevel ∈ [0,1]：常量 26、29；钳制 127；构造钳制 157。
- ③ walkers 封顶 columnCount、落地 0：Enter 封顶 88（`minOf(columns, walkers + 1)`）；Leave 落地 108（`maxOf(0, walkers - 1)`）；满廊挡回 83；空廊挡回 103。
- ④ walkers >= columnCount → Crowded：判定 89–90。
- ⑤ 幂等：满廊再 Enter 83–86；空廊再 Leave 103–106；重复 SetShade 120。
- ⑥ 四态穷尽：Open 初值 48；Walking 94、109；Crowded 90；Closed 143。

## §五层查重
- L1 索引层（`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - `shelfanthemion/*`：命中旧 4 件（Host/Model/Stats/Test）。
  - `inkorpiment/*`：命中旧 4 件。
  - `readingperistyle/*`：命中旧 4 件。
  - `shelfanthemion2/*` / `inkorpiment2/*` / `readingperistyle2/*`：空（rc=0，无命中）。
- L2 目录近名层：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "anthemion|orpiment|peristyle"` 输出 `inkorpiment / inkorpiment2 / readingperistyle / readingperistyle2 / shelfanthemion / shelfanthemion2`；新目录与旧目录并列，无第三处近名。
- L3 跨包引用层：`grep -rn "host.shelfanthemion2|host.inkorpiment2|host.readingperistyle2|Shelfanthemion2|Inkorpiment2|Readingperistyle2" --include=*.kt core/src app/src modules`，排除自包目录后空集（rc=1）；三包互不 import，不被外部引用。
- L4 历史溯源层：`git log --oneline -3` 最近入库为 `ae008ca37 W555`、`f032b5e28 W552`、`a9cfc4278 W553`；旧 `shelfanthemion/inkorpiment/readingperistyle` 出自更早批次，本次未改其任何一行。
- L5 报告台账层：`ls docs/ | grep -i W556` 空集；无既有 W556 写码报告可冲突。

## §闸门
- 逐文件纯函数 lint：绕过全仓建表分支，直接驱动 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件。
  - 闸末行原文照贴：`PURE-FUNC LINT: PASS（12 个文件）`
  - `PURE_LINT_RC=0`（TOTAL_ERR 0）。
- 全仓 `kotlin-syntax-lint.py` 建表分支已知 rc=124 超时（本仓既有现象），本次未跑；`MAIN_LINT_RC=124` 如实记录。
- core 纯净度扫描：12 个新件内 `import android` / `import androidx` / `kotlinx` / `java.io` / `java.nio` / `System.currentTimeMillis` / `Random` / `println` / `Log.` / `Logger` 均零命中（rc=1）；包声明与目录逐字一致（PKG_CHECK_DONE，无 MISMATCH）。
- 测试框架核验：三件 Test 头部均为 `import org.junit.Test` + `org.junit.Assert.assertEquals/assertFalse/assertTrue`；仓内 `core/build.gradle` 第 34 行 `testImplementation(libs.junit)`，版本目录 `junit = { module = "junit:junit", version = "4.13.2" }`，无 kotlin-test 条目；12 件内无 `kotlin.test` import。
- 行数预算：见 §文件清单与行数，预算只报不拦。
- 未跑本地编译：未执行 gradlew/gradle/javac/kotlinc（红线遵守）。

## §二阶三阶推演
二阶影响：
- 新旧同主题包并存：旧 `shelfanthemion` / `inkorpiment` / `readingperistyle`（旧口径）与新 `*2`（本单口径）语义双轨；后续壳层选型必须认准包名后缀，不可按主题词混用，亦不可误删旧件。
- Stats monoid 不可变合并：`bump` 返回新实例、`merge` 逐键相加且以 `Empty` 为单位元；接线侧多路打点合并计数不串台，结合律由 KDoc 锁定，后续接观测层无需改 Host。
- 状态机无时钟 / 无随机 / 无 IO：同一事件序列在任何机器上回放结果一致，单测可重复；Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- B 包 `LUSTER_GATE = 0.7`（光泽达成阈值）与 C 包 `shade` 为 `shadeLevel` 的回读镜像，均为规格未显式给定项；若后续要求光泽阈值另立口径、或遮荫度随在廊人数衰减，须另立闸门公式并补对应边界测试，不可在现有 Host 内隐式改口径。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧换后缀 2 兜底（本单 3/3 撞名）。
- 三包骨架同构（Model 封闭事件 + Host 迁移 + Stats monoid + org.junit 断言），后续批量派新包可复用同一套体例，认知成本稳定。

## §反例边界（≥3）
1. 反例：若把新契约直接写进旧 `shelfanthemion/inkorpiment/readingperistyle` 目录，`Spec/State/Stats/HostTest` 同包同名重声明，无法靠 import 隔离，只有「换包」或「废弃旧件覆盖重写」两条路，本次选前者。
2. 边界：闸门严格不等号——A 包 `bloom == 0.75` 不入 Bloomed；B 包 `sulfurRatio == 0.7` 不落 toxic=true；C 包 `walkers >= columnCount` 即入 Crowded（含等号）；测试各有一条临界值断言。
3. 边界：幂等路径不计 `successCount`——满廊再 Enter、空廊再 Leave、重复同参 Set 只计 `idempotentCount`，避免成功数虚高污染统计口径。
4. 边界：非有限浮点输入（NaN / ±Inf）走 INVALID 收口，不改快照、不计 rejectedCount；三件 Test 各有一条非法输入不变性断言。
5. 反例：C 包柱数在构造入口一次钳定，事件集内没有 SetColumns；若后续补改柱数事件，须同步调整满廊闸门与 Reset 口径，不能只加分支。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数 monoid → 单测逐条对判据」骨架；`*2` 为撞名绕行产物，台账须标注「并存非取代」，避免误删旧件或沿用旧口径写断言。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint。
- 全仓 kotlin-syntax-lint 建表分支 rc=124 超时（已知），本次仅逐文件纯函数驱动，未覆盖符号起源 / 可见性等需建表的检查项。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件。

## §新发现问题
- host 子包已近 500，主题词复用撞名反复出现；W549/W554 报告已建议派单层前置自动撞名预检，本单再次命中（3/3 包需换后缀），该诉求仍未落地。
- 测试框架：本单 12 件全部回归 `org.junit`（core 依赖仅 junit 4.13.2）；历史批次中曾出现按 `kotlin.test` 写断言的单测，而 core 未声明该依赖，两套框架并存的风险需在 CI 配置层统一收口。

RECEIPT: W556 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W556-批单-shelfanthemion-inkorpiment-readingperistyle-20261206.md
