# 写码-W564-批单-shelfsima2-inksapgreen2-readingporticus-20261207

## §范围
- 派单 W564：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/日志/系统时钟/随机；仅用 kotlin 标准库 + org.junit；Host 纯状态机 `fun dispatch(ev): XState` + `var stats`；Stats 为 data class，`snapshot(): Map<String,Int>` + `companion object { val Empty }`；Test 每包 ≥11 条逐条对应判据①–⑥ + 边界，禁 @Ignore 与占位断言。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - 包 A 原名 `shelfsima` 已跟踪旧 4 件（旧事件 SetDepth/SetTransition/Reset，旧口径弧深/过渡厚度）→ 落地 `shelfsima2`（前缀 `Shelfsima2`）。
  - 包 B 原名 `inksapgreen` 已跟踪旧 4 件（旧口径 juiceRatio/alarRatio）→ 落地 `inksapgreen2`（前缀 `Inksapgreen2`）。
  - 包 C `readingporticus` 索引零命中（近名仅 `readingcryptoporticus` / `readingcryptoporticus2`），按契约无前缀占用，目录与类型名直接落地 `readingporticus`（规格名 `PorticusSpec` / `PorticusState` 不带 Readingporticus 前缀，逐字照契约）。
- 工作树既有他人改动未触碰、未提交、未回滚；未删除 `.git/index.lock`，未跑任何 git 写命令。

## §测试框架（org.junit 4）
- core 模块 `core/build.gradle` 的 `testImplementation` 仅声明 `libs.junit`（junit:junit 4），未声明 kotlin-test；仓内现存单测均用 `org.junit`。
- 三个测试文件头固定：`import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertFalse` / `import org.junit.Assert.assertTrue`；断言 `assertEquals(期望, 实际)` 期望在左，浮点 `assertEquals(期望, 实际, 1e-4f)`；未引入任何 `kotlin.test` 符号。

## §文件清单与行数
### 包 A `shelfsima2`（前缀 Shelfsima2；原名 shelfsima 被占用）
- `core/src/main/java/io/legado/app/core/host/shelfsima2/Shelfsima2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/shelfsima2/Shelfsima2Host.kt` — 221 行
- `core/src/main/java/io/legado/app/core/host/shelfsima2/Shelfsima2Stats.kt` — 39 行
- `core/src/test/java/io/legado/app/core/host/shelfsima2/Shelfsima2HostTest.kt` — 173 行（15 条 @Test）

### 包 B `inksapgreen2`（前缀 Inksapgreen2；原名 inksapgreen 被占用）
- `core/src/main/java/io/legado/app/core/host/inksapgreen2/Inksapgreen2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/inksapgreen2/Inksapgreen2Host.kt` — 233 行
- `core/src/main/java/io/legado/app/core/host/inksapgreen2/Inksapgreen2Stats.kt` — 39 行
- `core/src/test/java/io/legado/app/core/host/inksapgreen2/Inksapgreen2HostTest.kt` — 191 行（17 条 @Test）

### 包 C `readingporticus`（规格名 Porticus；无 2 后缀）
- `core/src/main/java/io/legado/app/core/host/readingporticus/PorticusModel.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/readingporticus/ReadingporticusHost.kt` — 224 行
- `core/src/main/java/io/legado/app/core/host/readingporticus/ReadingporticusStats.kt` — 39 行
- `core/src/test/java/io/legado/app/core/host/readingporticus/ReadingporticusHostTest.kt` — 204 行（18 条 @Test）

行数预算对照（Model ~75 / Stats ~39 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑）：Model 三件均 75；Stats 三件均 39；Host 221/233/224 均在区间内；Test 173/191/204 均在区间内。12 件合计 1588 行（有效行 1114，去空行/纯注释/KDoc 块行）。

## §契约 ↔ 文件:行号锚点
### 包 A shelfsima2（`Shelfsima2Host.kt`）
- ① liftMm ∈ [0, 90]：常量 21（`LIFT_MIN`）、24（`LIFT_MAX`）；越界判定 104；钳制 105（`mm.coerceIn(LIFT_MIN, LIFT_MAX)`）。
- ② overhangMm ∈ [10, 260]：常量 27（`OVERHANG_MIN`）、30（`OVERHANG_MAX`）；越界判定 141；钳制 142。
- ③ softness = min(1, 起翘/90×0.6 + 出挑/260×0.4)：权重 33（`LIFT_WEIGHT 0.6f`）、36（`OVERHANG_WEIGHT 0.4f`）；上限 39（`SOFTNESS_MAX`）；出挑未设项守卫 172–175；折算 177–178（`raw.coerceIn(0f, SOFTNESS_MAX)`）。
- ④ liftMm×4 < overhangMm → harsh：倍率 42（`HARSH_RATIO = 4`）；判定 179（`overhangSet && lift * HARSH_RATIO < overhang`）；计 harshCount 120、157。
- ⑤ 同 (lift, overhang) 幂等：SetLift 107–110；SetOverhang 144–147；早退不改状态，只计 `idempotentCount`。
- ⑥ 四态穷尽：Empty 初值 54；Empty 回态 190、201；Degraded 置位 116/120/153/157；Failed 守卫 101/134/197。

### 包 B inksapgreen2（`Inksapgreen2Host.kt`）
- ① juiceParts ∈ [0, 18]：常量 21（`JUICE_MIN`）、24（`JUICE_MAX`）；越界判定 104；钳制 105。
- ② alumRatio ∈ [0, 1]：常量 27（`ALUM_MIN 0f`）、30（`ALUM_MAX 1f`）；越界判定 146；钳制 147。
- ③ freshness = min(1, 叶汁/18×0.65 + (1-明矾)×0.35)：权重 33（`JUICE_WEIGHT 0.65f`）、36（`ALUM_WEIGHT 0.35f`）；上限 39（`FRESHNESS_MAX`）；明矾未设项守卫 177–180；折算 182–183。
- ④ alumRatio > 0.6 → yellowing：闸门 42（`YELLOWING_GATE 0.6f`）；判定 184（`alumSet && alum > YELLOWING_GATE`）；计 yellowingCount 120、162。
- ⑤ 同 (juice, alum) 幂等：SetJuice 107–110；SetAlum 149–152。
- ⑥ 四态穷尽：Empty 初值 54；Empty 回态 195、206；Degraded 置位 116/120/158/162；非有限守卫 138（`!v.isFinite()`）；Failed 落态 220。

### 包 C readingporticus（`ReadingporticusHost.kt`）
- ① spanMm ∈ [1500, 9000]：常量 21（`SPAN_MIN`）、24（`SPAN_MAX`）；越界判定 104；钳制 105。
- ② bayMm ∈ [600, 4000]：常量 27（`BAY_MIN`）、30（`BAY_MAX`）；越界判定 141；钳制 142。
- ③ bays = span/bay 整数除法（至少 1），shelter = min(1, 间数×0.18)：每间贡献 33（`BAY_SHELTER 0.18f`）；上限 36（`SHELTER_MAX`）；柱距未设守卫 172–176；间数 178（`(span / bay).coerceAtLeast(1)`）；折算 179–180。
- ④ bays < 3 → leaking：闸门 39（`LEAKING_GATE = 3`）；判定 181（`bays < LEAKING_GATE`）；计 leakingCount 120、157。
- ⑤ 同 (span, bay) 幂等：SetSpan 107–110；SetBay 144–147。
- ⑥ 四态穷尽：Empty 初值 51；Empty 回态 193、204；Degraded 置位 116/120/153/157；Failed 守卫 101/134/200。

## §五层查重
- L1 索引层（`git ls-files`）：
  - `shelfsima2/*`：空集（rc=0，无命中）；旧 `shelfsima/*`：命中旧 4 件 `ShelfsimaHost.kt / ShelfsimaModel.kt / ShelfsimaStats.kt / ShelfsimaHostTest.kt`。
  - `inksapgreen2/*`：空集；旧 `inksapgreen/*`：命中旧 4 件 `InksapgreenHost.kt / InksapgreenModel.kt / InksapgreenStats.kt / InksapgreenHostTest.kt`。
  - `readingporticus/*`：空集；近名 `readingcryptoporticus` / `readingcryptoporticus2` 为他包，不撞名。
- L2 目录近名层：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE 'sima|sapgreen|porticus'` 输出 `inksapgreen / inksapgreen2 / readingcryptoporticus / readingcryptoporticus2 / readingporticus / shelfsima / shelfsima2`；新目录与旧目录并列，无第三处近名。
- L3 跨包引用层：`grep -rnE 'host.shelfsima2|host.inksapgreen2|host.readingporticus|Shelfsima2|Inksapgreen2|Readingporticus|PorticusSpec|PorticusState' --include=*.kt core/src app/src modules`，排除三包自身目录后空集（0 处命中，rc=1）；三包互不 import，不被外部引用。
- L4 历史溯源层：旧 `shelfsima` 出自 `7ff51f408 feat(core/host): W525 批单 3 包（shelfsima/inkantimony/readinglaconicum）12 文件`；旧 `inksapgreen` 出自 `8b3e98aeb feat(core/host): W520/W522/W523 批单 9 包（36 文件）`；近名 `readingcryptoporticus` 出自 `65dffa46a feat(core/host): W524 批单 3 包（shelfregula/inknaplesyellow/readingcryptoporticus）12 文件`。
- L5 报告台账层：`ls docs/ | grep -i shelfsima2|inksapgreen2|readingporticus` 空集；无同主题既有报告可冲突。另见「新发现问题」首条：W564 编号与 markbatch 线在册报告撞号。

## §四闸（目录级口径，全仓口径留 CI）
- 闸 1 · 纯函数语法复核（S1 括号配平 / S2 条件尾逗号 / S4 模板串粘连汉字）：绕过全仓建表分支，直接驱动 `data_scripts/kotlin-syntax-lint.py` 内 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件；脚本 `/tmp/w564_s1s2s4.py`。
  - 闸末行原文：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`
  - `LINT_RC=0`（FILES=12 ERRORS=0）。
- 闸 2 · 自写四闸脚本（S1 括号/尾逗号/超长；S2 core 纯净；S4 包内孤儿；行预算）：脚本 `/tmp/w564_gates.py`，只扫本单 12 件。
  - 闸末行原文：`W564-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`
  - `GATES_RC=0`。
- 闸 3 · core 纯净度扫描：12 个新件内 `import android.` / `import androidx.` / `import java.io.` / `import java.nio.` / `import java.time.` / `import kotlinx` / `System.currentTimeMillis` / `System.nanoTime` / `Thread.sleep` / `kotlin.random.Random` / `println` / `Log.` / `Logger` 均零命中（rc=1）；包声明与目录逐字一致；main 三件零 import，test 三件仅同包 import + org.junit。
- 闸 4 · 行预算：有效 1114 行 / 总 1588 行（有效档 1000–1600，超 2000 判红），OK，预算只报不拦。
- 全仓 `kotlin-syntax-lint.py` 主脚本建表分支未跑（满槽并发下全仓 glob/符号原点探测偏慢，仓内既有超时现象），目录级口径结论不外推全仓；未跑本地编译（禁 gradlew/gradle/javac/kotlinc，红线遵守）。
- 落盘核验：12 件源码以目录列举 + 关键符号 grep 双重确认落盘；三包逐件 `cp -r` 备份至 `/home/user/host-backup/{shelfsima2,inksapgreen2,readingporticus}/`，`diff -r` 与工作树一致（BACKUP_MATCH）；未依赖 git 写操作，未删 `.git/index.lock`。

## §二阶三阶推演
二阶影响：
- 新旧同主题包并存：旧 `shelfsima`（弧深/过渡厚度口径）与新 `shelfsima2`（起翘/出挑口径）、旧 `inksapgreen`（juiceRatio 口径）与新 `inksapgreen2`（叶汁份/明矾占比口径）语义双轨；后续壳层选型必须认准包名后缀，不可按主题词混用。C 包 `readingporticus` 无前缀双轨，但近名 `readingcryptoporticus(2)` 易混，选型时须核对规格字段名。
- Stats 不可变计数：字段经 `copy(...)` 生成新实例，累计计数与状态判定分离，Host 迁移不读统计；接线侧多路打点不串台，后续接观测层无需改 Host。Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- 状态机无时钟/无随机/无 IO：同一事件序列在任何机器上回放结果一致，单测可重复；非有限浮点仅 B 包由明矾入口守卫，快照内不出现 NaN。
- C 包 shelter 仅由间数（跨度/柱距整数除法）折算，柱距绝对值不单独衰减遮蔽；若后续要求遮蔽度随柱距绝对值变化，须另立闸门公式并补对应边界测试，不可在现有 Host 内隐式改口径。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧换后缀 2 兜底。
- 三包骨架同构（Model 封闭事件 + Host 纯迁移 + Stats 计数快照 + org.junit 断言），后续批量派新包可复用同一套体例，认知成本稳定；差异仅在公式权重、闸门不等号与第二参数守卫。

## §反例边界（≥3）
1. 边界 · 严格不等号闸门：A `lift×4 == overhang` 不入 harsh（测试 25×4=100 对 100）；B `alum == 0.6` 不入 yellowing；C `bays == 3` 不入 leaking；三处临界值各有一条断言，等于闸门值均落 Ready。
2. 边界 · 第二参数未设守卫：出挑/明矾/柱距未设前，对应折算项按中性 0 计，不触发 flag；先设第二参数（SetOverhang/SetAlum/SetBay）在未设第一参数时被 reject，快照保持 Empty，计 rejectedCount 不改成功数。
3. 边界 · 幂等路径不计 success：重复同参 Set 只计 `idempotentCount`，`successCount` 不重复累计，避免成功数虚高污染统计口径；钳制计数只在成功路径记一次。
4. 边界 · 整数除法截断与下限抬 1：C 包 3500/1000 舍 0.5 间得 3；1500/4000 商 0 由 `coerceAtLeast(1)` 抬到 1 间，仍按 `<3` 判漏雨，不会出现 0 间除零或零遮蔽空态。
5. 反例 · 若把新契约直接写进旧 `shelfsima` / `inksapgreen` 目录，`Spec`/`State`/`Stats`/`HostTest` 同包同名重声明，无法靠 import 隔离；本次选换后缀 2 绕行，旧件一行未碰。
6. 反例 · 非有限输入可达性不对称：B 包明矾为 Float，NaN/±Inf 进 Failed 且不改快照；A/C 输入全为 Int，当前事件集无非有限入口，Failed 态在 A/C 为对称保留的不可达分支（见新发现问题）。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数快照 → 单测逐条对判据」骨架；`shelfsima2` / `inksapgreen2` 为撞名绕行产物，台账须标注「并存非取代」，避免误删旧件或沿用旧口径写断言。
- C 包类名前缀与包名不一致：包名 `readingporticus`，规格/状态类型名 `PorticusSpec` / `PorticusState`（契约逐字），Host/Event/Mark/Stage/Stats 用 `Readingporticus` 前缀；接手者按类型名而非包名首段检索，避免找错文件。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 单测断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint。
- 全仓 kotlin-syntax-lint 建表分支未跑，符号起源/可见性等需建表的检查项未覆盖，留 CI 全仓口径。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件；未触碰 `.gitignore`、`app/src`、`core/a2`、`core/text/layout`、`core/bubble`、`core/chronicle` 及其他 host 子目录。

## §交接
- 三包未接线任何壳层/观测层；后续 green-next 云端 CI 跑单测，若变红按 §契约锚点行号回改，禁止在 core 测试引入 kotlin.test 断言。
- 备份位置：`/home/user/host-backup/shelfsima2/`、`/home/user/host-backup/inksapgreen2/`、`/home/user/host-backup/readingporticus/`，各 4 件与工作树一致；本报告同份备份至 `/home/user/host-backup/`。
- 临时脚本：`/tmp/w564_gates.py`、`/tmp/w564_s1s2s4.py`，随本单作废，不入库。

## §新发现问题
- 状态词 · 待派单层处理：W564 编号撞号——`docs/写码-W564-批单-markbatch-20261206.md` 已在册（4 文件 16 测试，markbatch 包）；本单按派单口令沿用 W564，台账需标注双单共用编号，后续派单应前置编号唯一性预检，避免回执归集串线。
- 状态词 · 已记录待后续：A/C 两包输入全为 Int，无 NaN/Inf 入口，Failed 态与 `failedCount` / `FAILED_INPUT` 标记在当前事件集内不可达；枚举与字段为三包对称保留，若后续接入浮点输入须补 NonFinite 守卫与对应边界测试。
- 状态词 · 持续未落地：host 子包已 751 个目录，主题词复用撞名反复出现；W549/W554/W559 报告已建议派单层前置自动撞名预检，本单再次 2/3 包需换后缀，该诉求仍未落地。
- 状态词 · 口径锁定：测试框架延续 org.junit 4；core 未声明 kotlin-test，后续不得在 core 测试引入 kotlin.test 断言，避免依赖缺失导致编译期红。

域: core/host/{shelfsima2,inksapgreen2,readingporticus}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W564 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W564-批单-shelfsima2-inksapgreen2-readingporticus-20261207.md
