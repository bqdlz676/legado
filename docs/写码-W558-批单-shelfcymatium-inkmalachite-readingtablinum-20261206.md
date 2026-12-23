# 写码-W558-批单-shelfcymatium-inkmalachite-readingtablinum-20261206

## §范围
- 派单 W558：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/日志/时间/随机；Host 纯状态机 `fun dispatch(ev): XState` + `snapshot()` + `val stats`，构造入参 `initial: XSpec`；Stats 计数 monoid 带 `bump/snapshot/merge`（KDoc 写结合律）；Test 用 `org.junit`，每包 ≥11 条逐条对应判据①–⑥ + 边界。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - 包 A 原定 `shelfcymatium`：索引命中旧 4 件 `ShelfcymatiumHost.kt / ShelfcymatiumModel.kt / ShelfcymatiumStats.kt / ShelfcymatiumHostTest.kt`（磁盘 main/test 侧亦在）→ 按规约绕行落地 `shelfcymatium2`。
  - 包 B 原定 `inkmalachite`：索引命中旧 4 件 → 绕行落地 `inkmalachite2`。
  - 包 C 原定 `readingtablinum`：索引命中旧 4 件 → 绕行落地 `readingtablinum2`。
  - 三个 `2` 后缀名在索引与磁盘均空（`git ls-files` 命中 0 件），无第二处近名占用。
- 工作树既有他人改动未触碰、未提交、未回滚。

## §文件清单与行数
### 包 A `shelfcymatium2`（前缀 Shelfcymatium2；原名 shelfcymatium 被占用）
- `core/src/main/java/io/legado/app/core/host/shelfcymatium2/Shelfcymatium2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/shelfcymatium2/Shelfcymatium2Host.kt` — 203 行
- `core/src/main/java/io/legado/app/core/host/shelfcymatium2/Shelfcymatium2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/shelfcymatium2/Shelfcymatium2HostTest.kt` — 156 行（13 条 @Test）

### 包 B `inkmalachite2`（前缀 Inkmalachite2；原名 inkmalachite 被占用）
- `core/src/main/java/io/legado/app/core/host/inkmalachite2/Inkmalachite2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/inkmalachite2/Inkmalachite2Host.kt` — 210 行
- `core/src/main/java/io/legado/app/core/host/inkmalachite2/Inkmalachite2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/inkmalachite2/Inkmalachite2HostTest.kt` — 160 行（14 条 @Test）

### 包 C `readingtablinum2`（前缀 Readingtablinum2；原名 readingtablinum 被占用）
- `core/src/main/java/io/legado/app/core/host/readingtablinum2/Readingtablinum2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/readingtablinum2/Readingtablinum2Host.kt` — 201 行
- `core/src/main/java/io/legado/app/core/host/readingtablinum2/Readingtablinum2Stats.kt` — 68 行
- `core/src/test/java/io/legado/app/core/host/readingtablinum2/Readingtablinum2HostTest.kt` — 162 行（14 条 @Test）

行数预算对照（Model ~75 / Stats ~35 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑、不为凑行注水注释）：
- Model 三件均 75，贴合预算。
- Stats 三件均 68：monoid 的 `bump/snapshot/merge` 七键口径与结合律 KDoc 占行，未裁剪；高于 ~35 预算属体例固定成本，如实上报。
- Host 三件 203 / 210 / 201，均在 200–280 区间内。
- Test 三件 156 / 160 / 162，均在 150–220 区间内。

## §判据 ↔ 文件:行号锚点
### 包 A shelfcymatium2（`Shelfcymatium2Host.kt`；Model `Shelfcymatium2Model.kt`）
- ① curveDepth ∈ [0,1]：常量 `DEPTH_MIN` 20、`DEPTH_MAX` 23；钳制 111（`c.coerceIn(DEPTH_MIN, DEPTH_MAX)`）；构造钳制 197。
- ② rollCount ∈ [1,6]：常量 `ROLL_MIN` 26、`ROLL_MAX` 29；钳制 134（`n.coerceIn(ROLL_MIN, ROLL_MAX)`）；构造钳制 198。
- ③ sweep = min(1, 弧弯深×0.8 + 已卷次×0.04)：权重 32、35；上限 38；折算 `computeSweep` 202；回读 `recomputeSweep` 176。
- ④ Roll 后 sweep > 0.8 → Swept：闸门 `SWEPT_GATE` 41；判定 `onRoll` 149–157（153 入 Swept、157 回落 Curved）。
- ⑤ 同参幂等：SetCurve 103–106；SetRolls 126–129；早退不改状态，只计 idempotentCount。
- ⑥ 四态穷尽：枚举 `CymatiumStage` Model 71–75（Plain/Curved/Swept/Reset）；初值 Plain 66；Swept 153；Curved 157、186；Reset 171。
- 测试锚点：① Test 28；② 39；③ 50；④ 62（含 74 闸门下留 Curved 反例条）；⑤ 82；⑥ 94；下界边界 106；上界边界 114；非法输入 123；复位留统计 131；monoid 142。

### 包 B inkmalachite2（`Inkmalachite2Host.kt`；Model `Inkmalachite2Model.kt`）
- ① crushRatio ∈ [0,1]：常量 `CRUSH_MIN` 20、`CRUSH_MAX` 23；钳制 111；构造钳制 204。
- ② binderRatio ∈ [0,1]：常量 `BINDER_MIN` 26、`BINDER_MAX` 29；钳制 137；构造钳制 205。
- ③ verdure = min(1, 碎料比×0.62 + 胶结比×0.3)：权重 32、35；上限 38；折算 `computeVerdure` 209；回读 `recomputeVerdure` 183。
- ④ binderRatio < 0.15 → caked=false：闸门 `BINDER_GATE` 41；SetBinder 跌破闸门强制 false 140–142；Cake 低于闸门挡回 156–157。
- ⑤ 同参幂等：SetCrush 103–106；SetBinder 129–132。
- ⑥ 四态穷尽：枚举 `MalachiteStage` Model 71–75（Lumpy/Crushed/Vivid/Reset）；初值 Lumpy 66；Vivid 164；Reset 178；回落 Crushed 193。
- 测试锚点：① Test 26；② 37；③ 48；④ 57（闸门下拒入）/ 67（达标入 Vivid）；⑤ 77；⑥ 89；下界边界 101；上界边界 108；非法输入 116；二阶回落 124；复位留统计 135；monoid 146。

### 包 C readingtablinum2（`Readingtablinum2Host.kt`；Model `Readingtablinum2Model.kt`）
- ① shelfSlots ∈ [1,120]：常量 `SLOT_MIN` 28、`SLOT_MAX` 31；构造钳制 198（`clampSpec`）。
- ② lightLevel ∈ [0,1]：常量 `LIGHT_MIN` 34、`LIGHT_MAX` 37；钳制 143；构造钳制 199。
- ③ volumes ∈ [0, shelfSlots]，Place 封顶 / Remove 落地 0：Place 封顶 100–102（`minOf(shelfSlots, volumes + n)`）；Remove 落地 122–123（`maxOf(0, volumes - n)`）；非正册数挡回 94、116。
- ④ volumes >= shelfSlots → Full：谓词 `isFull` 182–183；跨入满架计 fullCount 176。
- ⑤ 同参幂等：SetLight 135–138；早退不改状态，只计 idempotentCount。
- ⑥ 四态穷尽：枚举 `TablinumStage` Model 71–75（Bare/Filling/Full/Shut）；初值 Bare 59；状态回读 171；Shut 163。
- 测试锚点：① Test 25；② 33；③ 44；④ 56；⑤ 67；⑥ 77；下界边界 89；上界边界 97；非法输入 106；非正册数拒入 114；二阶回落 137；复位留统计 126；monoid 148。

## §五层查重
- L1 索引层（`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - `shelfcymatium/*`：命中旧 4 件（Host/Model/Stats/Test）。
  - `inkmalachite/*`：命中旧 4 件。
  - `readingtablinum/*`：命中旧 4 件。
  - `shelfcymatium2/*` / `inkmalachite2/*` / `readingtablinum2/*`：空（rc=0，命中 0 件）。
- L2 目录近名层：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "cymatium|malachite|tablinum"` 输出 `inkmalachite / inkmalachite2 / readingtablinum / readingtablinum2 / shelfcymatium / shelfcymatium2`；新目录与旧目录并列，无第三处近名。
- L3 跨包引用层：对六个新目录扫描 `import io.legado.app.core.host`，空集（无跨包 import）；三包互不依赖，亦不被外部新引用。
- L4 类型名层：简单名 `CymatiumSpec/CymatiumState`、`MalachiteSpec/MalachiteState`、`TablinumSpec/TablinumState` 与已占用旧包同名，但包限定不同、字段口径不同、无 import 耦合；Kotlin 按包名解析，同模块跨包同名合法；新包内类型互不重名。
- L5 文件路径层：12 个新路径在 `git ls-files` 中 0 跟踪，未覆盖、未改名、未删除任何既有文件。

## §闸门
- 逐文件纯函数 lint：绕过全仓建表分支，纯 Python 驱动逐文件检查——包声明与目录逐字一致、花括号配平、圆括号配平、禁用 token（android/androidx/kotlinx/协程/java.io/Logger/Random/Thread/系统时间/kotlin.test）扫描；12 个新件全过。
  - 闸末行原文照贴：`BAD= []`
  - `PURE_LINT_RC=0`（TOTAL_ERR 0）。
- 全仓 `kotlin-syntax-lint` 建表分支已知 rc=124 超时（本仓既有现象），本次未跑；`MAIN_LINT_RC=124` 如实记录。
- core 纯净度扫描：12 个新件内 `import android` / `import androidx` / `kotlinx` / `java.io` / `System.currentTimeMillis` / `Random` / `Thread` / `Logger` / `println` 均零命中；包声明与目录逐字一致，无 MISMATCH。
- 测试框架核验：三件 Test 头部均为 `import org.junit.Test` + `org.junit.Assert.assertEquals/assertFalse/assertTrue`；仓内 `core/build.gradle` 第 34 行 `testImplementation(libs.junit)`，版本目录 `junit = { module = "junit:junit", version = "4.13.2" }`，无 kotlin-test 条目；12 件内无 `kotlin.test` import。断言口径：`assertEquals(期望, 实际)` 期望在左；浮点近似 `assertEquals(期望, 实际, 1e-6f)`。
- 行数预算：见 §文件清单与行数，预算只报不拦。
- 未跑本地编译：未执行 gradlew/gradle/javac/kotlinc（红线遵守）。

## §二阶三阶推演
二阶影响：
- 新旧同主题包并存：旧 `shelfcymatium` / `inkmalachite` / `readingtablinum`（旧口径）与新 `*2`（本单口径）语义双轨；后续壳层选型必须认准包名后缀，不可按主题词混用，亦不可误删旧件。
- A 包 sweep 公式取状态 `rolls`（已卷次）而非规格 `rollCount`；`rollCount` 仅作规格档钳制与语义占位，不参与折算。若后续要求按规格档折算，须另立公式并补边界测试，不可在 Host 内隐式换口径。
- B 包结饼只由 Cake 促成：SetBinder 跌破闸门强制 `caked=false`，并使 Vivid 粘性态回落 Crushed；高于闸门不自动结饼，避免参数事件越权改布尔态。新鲜态恒未结饼。
- C 包封顶以钳制后档数为准，避免构造期档数越界导致「档数 0、册数恒负」的退化；满架不做粘性锁，下架跌破档数即回落 Filling，册数落地 0 回落 Bare；SetLight 不动册数与册数状态；`warmth` 为采光档的回读镜像。
- Stats monoid 不可变合并：`bump` 返回新实例、`merge` 逐键相加且以 `Empty` 为单位元；接线侧多路打点合并计数不串台，结合律由 KDoc 锁定，后续接观测层无需改 Host。
- 状态机无时钟 / 无随机 / 无 IO：同一事件序列在任何机器上回放结果一致，单测可重复；Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。

三阶影响：
- 撞名绕行依赖执行层预检；本单 3/3 包需换后缀 2，建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧换后缀兜底。
- 三包骨架同构（Model 封闭事件 + Host 迁移 + Stats monoid + org.junit 断言），后续批量派新包可复用同一套体例，认知成本稳定；七键统计口径（eventTotal/rejectedCount/invalidCount/clampedCount/达成Count/idempotentCount/successCount）跨包一致，便于观测层统一汇总。

## §反例边界（≥3）
1. 反例：若把新契约直接写进旧 `shelfcymatium/inkmalachite/readingtablinum` 目录，`Spec/State/Stats/HostTest` 同包同名重声明，无法靠 import 隔离；本次选「换包后缀 2」绕行，不废弃旧件。
2. 边界：闸门严格不等号——A 包 `sweep == 0.8` 不入 Swept（须 `> 0.8`）；B 包 `binderRatio == 0.15` 不触发结饼拒入（须 `< 0.15`）；C 包 `volumes >= shelfSlots` 即入 Full（含等号）；测试各有临界值断言。
3. 边界：幂等路径不计 `successCount`——重复同参 Set 只计 `idempotentCount`，避免成功数虚高污染统计口径；非正册数的 Place/Remove 计 rejectedCount，册数不变。
4. 边界：非有限浮点输入（NaN / ±Inf）走 INVALID 收口，不改快照、不计 rejectedCount；三件 Test 各有一条非法输入不变性断言。
5. 反例：C 包档数在构造入口一次钳定，事件集内没有 SetSlots；若后续补改档数事件，须同步调整封顶闸门、满架谓词与 Reset 口径，不能只加分支。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数 monoid → 单测逐条对判据」骨架；`*2` 为撞名绕行产物，台账须标注「并存非取代」，避免误删旧件或沿用旧口径写断言。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint。
- 全仓 kotlin-syntax-lint 建表分支 rc=124 超时（已知），本次仅逐文件纯函数驱动，未覆盖符号起源 / 可见性等需建表的检查项。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件。

## §新发现问题
- host 子包已近 500，主题词复用撞名反复出现；本单再次 3/3 命中，派单层前置自动撞名预检的诉求仍未落地。
- 测试框架：本单 12 件全部回归 `org.junit`（core 依赖仅 junit 4.13.2）；历史批次中曾出现按 `kotlin.test` 写断言的单测，而 core 未声明该依赖，两套框架并存的风险需在 CI 配置层统一收口。

RECEIPT: W558 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W558-批单-shelfcymatium-inkmalachite-readingtablinum-20261206.md
