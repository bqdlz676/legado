# 写码-W559-批单-shelfplinth-inkboneblack-readingscrinium-20261206

## §范围
- 派单 W559：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/日志/时间/随机；Host 纯状态机 `fun dispatch(ev): XState` + `snapshot()` + `val stats`，构造入参 `initial: XSpec`；Stats 计数 monoid 带 `bump/snapshot/merge`（KDoc 写结合律）；Test 每包 ≥11 条逐条对应判据①–⑥ + 边界。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：三包原名索引均非空，按规约换后缀 `2` 落地——
  - 包 A 原定 `shelfplinth`：HEAD 已跟踪旧 4 件（旧事件 `SetHeight/SetGap/Reset`，旧契约与本单 `SetBase/SetSteps/Set` 不兼容）→ 落地 `shelfplinth2`（前缀 `Shelfplinth2`）。
  - 包 B 原定 `inkboneblack`：HEAD 已跟踪旧 4 件（旧事件 `SetChar/SetMinutes/Reset`，旧契约与本单 `SetChar/SetGlue/Cool` 不兼容）→ 落地 `inkboneblack2`（前缀 `Inkboneblack2`）。
  - 包 C 原定 `readingscrinium`：HEAD 已跟踪旧 4 件（旧事件 `SetWidth/SetScrolls/Reset`，旧契约与本单 `Store/Unseal/SetSeal` 不兼容）→ 落地 `readingscrinium2`（前缀 `Readingscrinium2`）。
- 工作树既有他人改动未触碰、未提交、未回滚。

## §测试框架（org.junit）
- core 模块 `core/build.gradle` 的 `testImplementation` 仅声明 `libs.junit`（junit:junit 4），未声明 `kotlin-test`；仓内现存单测均用 `org.junit`。
- 本单 3 个测试文件头固定：`import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertTrue` / `import org.junit.Assert.assertFalse`；断言 `assertEquals(期望, 实际)` 期望在左，浮点 `assertEquals(期望, 实际, 1e-6f)`；未引入任何 `kotlin.test` 符号（KDoc 中仅以说明文字提及「未引入 kotlin-test」）。

## §文件清单与行数
### 包 A `shelfplinth2`（前缀 Shelfplinth2；原名 shelfplinth 被占用）
- `core/src/main/java/io/legado/app/core/host/shelfplinth2/Shelfplinth2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/shelfplinth2/Shelfplinth2Host.kt` — 198 行
- `core/src/main/java/io/legado/app/core/host/shelfplinth2/Shelfplinth2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/shelfplinth2/Shelfplinth2HostTest.kt` — 153 行（13 条 @Test）

### 包 B `inkboneblack2`（前缀 Inkboneblack2；原名 inkboneblack 被占用）
- `core/src/main/java/io/legado/app/core/host/inkboneblack2/Inkboneblack2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/inkboneblack2/Inkboneblack2Host.kt` — 209 行
- `core/src/main/java/io/legado/app/core/host/inkboneblack2/Inkboneblack2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/inkboneblack2/Inkboneblack2HostTest.kt` — 160 行（14 条 @Test）

### 包 C `readingscrinium2`（前缀 Readingscrinium2；原名 readingscrinium 被占用）
- `core/src/main/java/io/legado/app/core/host/readingscrinium2/Readingscrinium2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/readingscrinium2/Readingscrinium2Host.kt` — 151 行
- `core/src/main/java/io/legado/app/core/host/readingscrinium2/Readingscrinium2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/readingscrinium2/Readingscrinium2HostTest.kt` — 157 行（14 条 @Test）

行数预算对照（Model ~75 / Stats ~35 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑）：Model 三件均 75；Stats 三件均 68（monoid `bump/merge/snapshot` 三方法与结合律 KDoc 占行，未裁剪）；Host B 209 在区间内，Host A 198 距区间下限差 2 行（`onSet` 判定分支与兄弟包同构，未注水凑行），Host C 151 低于区间下限（C 包事件仅 Store/Unseal/SetSeal/Reset，状态分支天然更少）；Test 三件 153/160/157 均在区间内。

## §判据 ↔ 文件:行号锚点
### 包 A shelfplinth2（`Shelfplinth2Host.kt`）
- ① baseHeight ∈ [0,1]：常量 20、23；钳制 108（`b.coerceIn(BASE_MIN, BASE_MAX)`）；构造入口钳制 192。
- ② stepCount ∈ [1,4]：常量 26、29；钳制 131（`n.coerceIn(STEP_MIN, STEP_MAX)`）；构造入口钳制 193。
- ③ footing = min(1, 基底高×0.85 + 步数×0.02)：权重 32、35；上限 38；折算 `computeFooting` 196；回读 `recomputeFooting` 172–173。
- ④ Set 后 footing > 0.7 → Set：闸门常量 41；判定 `onSet` 148–153。
- ⑤ 同参幂等：SetBase 101–103；SetSteps 124–126；早退不改状态，只计 `idempotentCount`。
- ⑥ 四态穷尽：Loose 初值 63；Bedded 153、181；Set 149；Reset 166。

### 包 B inkboneblack2（`Inkboneblack2Host.kt`）
- ① charRatio ∈ [0,1]：常量 20、23；钳制 114；构造入口钳制 203。
- ② glueRatio ∈ [0,1]：常量 26、29；钳制 140；构造入口钳制 204。
- ③ depth = min(1, 炭料×0.8 + 胶料×0.15)：权重 32、35；上限 38；折算 `computeDepth` 207；回读 `recomputeDepth` 183–184。
- ④ charRatio > 0.6 时 cooled 须经 Cool 才置 true：退火闸门常量 44；回读 `onCool` 156。
- ⑤ 同参幂等：SetChar 107–109；SetGlue 133–135。
- ⑥ 四态穷尽：Raw 初值 69；Burnt 163、192；Deep 159；Reset 177。

### 包 C readingscrinium2（`Readingscrinium2Host.kt`）
- ① capsuleCount ∈ [1,80]：常量 20、23；构造入口钳制 148。
- ② sealLevel ∈ [0,1]：常量 26、29；钳制 118（`s.coerceIn(SEAL_MIN, SEAL_MAX)`）；构造入口钳制 149。
- ③ capsules 封顶 capsuleCount、Reset 落地 0：`onStore` 封顶 80；`onReset` 落地 131。
- ④ capsules >= capsuleCount → Sealed：`onStore` 判定 82–84。
- ⑤ 同参幂等：SetSeal 111–113。
- ⑥ 四态穷尽：Empty 初值 45、复位回态 135；Stored 86；Sealed 82；Opened 100。

## §五层查重
- L1 索引层（`git ls-files`）：
  - `shelfplinth/*`：命中旧 4 件 `ShelfplinthHost.kt / ShelfplinthModel.kt / ShelfplinthStats.kt / ShelfplinthHostTest.kt`；`shelfplinth2/*`：空集（rc=0，无命中）。
  - `inkboneblack/*`：命中旧 4 件 `InkboneblackHost.kt / InkboneblackModel.kt / InkboneblackStats.kt / InkboneblackHostTest.kt`；`inkboneblack2/*`：空集。
  - `readingscrinium/*`：命中旧 4 件 `ReadingscriniumHost.kt / ReadingscriniumModel.kt / ReadingscriniumStats.kt / ReadingscriniumHostTest.kt`；`readingscrinium2/*`：空集。
- L2 目录近名层：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "plinth|inkbone|scrinium"` 输出 `inkboneash / inkboneblack / inkboneblack2 / readingplinth / readingscrinium / readingscrinium2 / shelfplinth / shelfplinth2`；新目录与旧目录并列，无第三处近名。
- L3 跨包引用层：`grep -rnE "host.shelfplinth2|host.inkboneblack2|host.readingscrinium2|Shelfplinth2|Inkboneblack2|Readingscrinium2" --include=*.kt core/src app/src modules`，排除自包目录后空集（0 处命中）；三包互不 import，不被外部引用。
- L4 历史溯源层：`git log --oneline` 旧 `readingscrinium` 出自 `6f78c6d7d feat(core/host): W535 批单 3 包（shelftholus/inkviridian/readingscrinium）`；旧 `shelfplinth` / `inkboneblack` 出自 `3444919ab feat(core/host): W501-W503/W509-W512 批单 21 包补提交`。
- L5 报告台账层：`ls docs/ | grep -i W559` 空集；无既有 W559 写码报告可冲突。

## §闸门
- 逐文件纯函数 lint：绕过全仓建表分支，直接驱动 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件。
  - 闸末行原文照贴：`PURE-FUNC LINT: PASS（12 个文件）`
  - `PURE_LINT_RC=0`（FILES=12 ERRORS=0）。
- 全仓 `kotlin-syntax-lint.py` 建表分支已知 rc=124 超时（本仓既有现象），本次未跑；`MAIN_LINT_RC=124` 如实记录。
- core 纯净度扫描：12 个新件内 `import android` / `import androidx` / `kotlinx` / `java.io` / `java.nio` / `System.currentTimeMillis` / `Random` / `println` / `Log.` / `Logger` 均零命中（rc=1）；包声明与目录逐字一致。
- 行数预算：见 §文件清单与行数，预算只报不拦。
- 落盘核验：`git status --porcelain` 在本仓范围扫描 rc=124 超时（与全仓 lint 同类环境现象，另一线并发持有索引）；12 件源码与本报告以目录列举 + 关键符号 grep 双重确认落盘，未依赖 git 写操作。
- 未跑本地编译：未执行 gradlew/gradle/javac/kotlinc（红线遵守）。

## §二阶三阶推演
二阶影响：
- 新旧同主题包并存：旧 `shelfplinth`（高/缝口径）与新 `shelfplinth2`（基高/步数口径）、旧 `inkboneblack`（炭料/分钟口径）与新 `inkboneblack2`（炭料/胶料口径）、旧 `readingscrinium`（宽/卷数口径）与新 `readingscrinium2`（匣数/封缄口径）语义双轨；后续壳层选型必须认准包名后缀，不可按主题词混用。
- Stats monoid 不可变合并：`bump` 返回新实例、`merge` 逐键相加且以 `Empty` 为单位元；接线侧多路打点合并计数不串台，结合律由 KDoc 锁定，后续接观测层无需改 Host。
- 状态机无时钟/无随机/无 IO：同一事件序列在任何机器上回放结果一致，单测可重复；Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- C 包 `seal` 当前为 `sealLevel` 的回读镜像（规格未给在册匣数折算权重）；若后续要求封缄度随在册匣数衰减，须另立闸门公式并补对应边界测试，不可在现有 Host 内隐式改口径。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧换后缀 2 兜底。
- 三包骨架同构（Model 封闭事件 + Host 迁移 + Stats monoid + org.junit 断言），后续批量派新包可复用同一套体例，认知成本稳定。

## §反例边界（≥3）
1. 反例：若把新契约直接写进旧 `shelfplinth` / `inkboneblack` / `readingscrinium` 目录，`Spec`/`State`/`Stats`/`HostTest` 同包同名重声明，无法靠 import 隔离，只有「换包」或「废弃旧件覆盖重写」两条路，本次选前者。
2. 边界：闸门为严格不等号——A 包 `footing == 0.7` 不入 Set；B 包 `depth == 0.7` 不入 Deep；C 包 `capsules == capsuleCount` 即入 Sealed；测试各有一条临界值断言。
3. 边界：幂等路径不计 `successCount`——重复同参 Set 只计 `idempotentCount`，避免成功数虚高污染统计口径。
4. 边界：非有限浮点输入（NaN / ±Inf）走 INVALID 收口，不改快照、不计 rejectedCount；测试各有一条非法输入不变性断言。
5. 反例：C 包匣容在构造入口一次钳定，事件集内没有 SetCapacity；若后续补改匣容事件，须同步调整满匣闸门与 Reset 口径，不能只加分支。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数 monoid → 单测逐条对判据」骨架；`shelfplinth2` / `inkboneblack2` / `readingscrinium2` 为撞名绕行产物，台账须标注「并存非取代」，避免误删旧件或沿用旧口径写断言。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 单测断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint。
- 全仓 kotlin-syntax-lint 建表分支 rc=124 超时（已知），本次仅逐文件纯函数驱动，未覆盖符号起源/可见性等需建表的检查项。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件。

## §新发现问题
- host 子包已 512 个，主题词复用撞名反复出现；W549 / W554 报告已建议派单层前置自动撞名预检，本单再次 3/3 包需换后缀，该诉求仍未落地。
- 测试框架口径：旧单测全量 org.junit，本单沿用 org.junit 4；core 未声明 kotlin-test，后续不得在 core 测试里引入 kotlin.test 断言，避免依赖缺失导致编译期红。

RECEIPT: W559 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W559-批单-shelfplinth-inkboneblack-readingscrinium-20261206.md
