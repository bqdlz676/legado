# 写码-W565-批单-shelfphiale-inksaffron2-readingalipterion-20261207

## §范围
- 派单 W565（重派）：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/日志/系统时钟/随机；仅用 kotlin 标准库 + org.junit；Host 纯状态机 `fun dispatch(ev): XState` + `var stats`；Stats 为 data class，`snapshot(): Map<String,Int>` + `companion object { val Empty }`；Test 每包 ≥11 条逐条对应判据①–⑥ + 边界，禁 @Ignore 与占位断言。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`）：
  - 包 A `shelfphiale` 索引零命中，目录与类型名直接落地。
  - 包 B 原名 `inksaffron` 已跟踪旧 4 件（旧事件 SetRatio/SetTemp，旧口径 SaffronSpec 比值/温度）→ 落地 `inksaffron2`（前缀 `Inksaffron2`）。
  - 包 C `readingalipterion` 索引零命中，目录与 Host/Event/Mark/Stage/Stats 用 `Readingalipterion` 前缀，规格/状态类型名按契约取 `AlipterionSpec` / `AlipterionState`。
- 工作树既有他人改动未触碰、未提交、未回滚；未删除 `.git/index.lock`，未跑任何 git 写命令；临时脚本只写 /tmp。

## §测试框架（org.junit 4）
- core 模块 `core/build.gradle` 的 `testImplementation` 仅声明 `libs.junit`（junit:junit 4），未声明 kotlin-test；仓内现存单测均用 `org.junit`。
- 三个测试文件头固定：`import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertFalse` / `import org.junit.Assert.assertTrue`；断言 `assertEquals(期望, 实际)` 期望在左，浮点 `assertEquals(期望, 实际, 1e-4f)`；未引入任何 `kotlin.test` 符号。

## §文件清单与行数
### 包 A `shelfphiale`（浅盘托 phiale）
- `core/src/main/java/io/legado/app/core/host/shelfphiale/ShelfphialeModel.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/shelfphiale/ShelfphialeHost.kt` — 224 行
- `core/src/main/java/io/legado/app/core/host/shelfphiale/ShelfphialeStats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/shelfphiale/ShelfphialeHostTest.kt` — 177 行（15 条 @Test）

### 包 B `inksaffron2`（藏红花黄 saffron；原名 inksaffron 被占用）
- `core/src/main/java/io/legado/app/core/host/inksaffron2/Inksaffron2Model.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/inksaffron2/Inksaffron2Host.kt` — 228 行
- `core/src/main/java/io/legado/app/core/host/inksaffron2/Inksaffron2Stats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/inksaffron2/Inksaffron2HostTest.kt` — 183 行（16 条 @Test）

### 包 C `readingalipterion`（油浴室 alipterion）
- `core/src/main/java/io/legado/app/core/host/readingalipterion/AlipterionModel.kt` — 75 行
- `core/src/main/java/io/legado/app/core/host/readingalipterion/ReadingalipterionHost.kt` — 231 行
- `core/src/main/java/io/legado/app/core/host/readingalipterion/ReadingalipterionStats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/readingalipterion/ReadingalipterionHostTest.kt` — 183 行（16 条 @Test）

行数预算对照（Model ~75 / Stats ~36 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑）：Model 三件均 75；Stats 三件均 36；Host 224/228/231 均在区间内；Test 177/183/183 均在区间内。12 件合计 1559 行（有效行 1336，去空行/纯注释/KDoc 块行）。

## §契约 ↔ 文件:行号锚点
### 包 A shelfphiale（`ShelfphialeHost.kt`）
- ① dishDiaMm ∈ [60, 400]：常量 28（`DIA_MIN`）、31（`DIA_MAX`）；越界判定 108；钳制 109（`mm.coerceIn(DIA_MIN, DIA_MAX)`）。
- ② dishDepthMm ∈ [5, 120]：常量 34（`DEPTH_MIN`）、37（`DEPTH_MAX`）；越界判定 145；钳制 146。
- ③ grip = min(1, 盘深/盘径×3)：倍率 40（`GRIP_MULT 3f`）、上限 43（`GRIP_MAX 1f`）；ratio 折算 180；grip 181（`minOf(GRIP_MAX, ratio * GRIP_MULT).coerceIn(0f, GRIP_MAX)`）。
- ④ ratio < 0.08f 判 slipping：闸门 46（`SLIP_BELOW 0.08f`）；判定 182（`diaSet && depthSet && ratio < SLIP_BELOW`）；计 slippingCount 125、162。
- ⑤ 同 (盘径, 盘深) 幂等：SetDia 112–115；SetDepth 149–152；早退不改状态，只计 `idempotentCount`。
- ⑥ 四态穷尽：Empty 初值 58；Empty 回态 185、204；Degraded 置位 120/125/157/162；Failed 守卫 106/139。

### 包 B inksaffron2（`Inksaffron2Host.kt`）
- ① threadParts ∈ [0, 14]：常量 28（`THREAD_MIN`）、31（`THREAD_MAX`）；越界判定 111；钳制 112。
- ② sunHours ∈ [0, 72]：常量 34（`SUN_MIN`）、37（`SUN_MAX`）；越界判定 148；钳制 149。
- ③ warmth = min(1, 蕊份/14×0.75 + (72−日晒)/72×0.25)：权重 40（`THREAD_WEIGHT 0.75f`）、43（`SUN_WEIGHT 0.25f`）；上限 46（`WARMTH_MAX 1f`）；日晒未设项守卫 182–184；折算 185。
- ④ sunHours > 48 判 faded：闸门 49（`FADED_ABOVE 48`）；判定 186（`threadsSet && sunSet && sun > FADED_ABOVE`）；计 fadedCount 128、165。
- ⑤ 同 (蕊份, 日晒) 幂等：SetThreads 115–118；SetSun 152–155。
- ⑥ 四态穷尽：Empty 初值 61；Empty 回态 189、208；Degraded 置位 123/128/160/165；Failed 守卫 109/142。

### 包 C readingalipterion（`ReadingalipterionHost.kt`）
- ① unguentG ∈ [0, 200]：常量 28（`UNGUENT_MIN`）、31（`UNGUENT_MAX`）；越界判定 114；钳制 115。
- ② roomTempC ∈ [10, 40]：常量 34（`TEMP_MIN`）、37（`TEMP_MAX`）；越界判定 151；钳制 152。
- ③ ease = min(1, 油膏/200×0.5 + (室温−10)/30×0.5)：跨度 40（`TEMP_SPAN 30`）、权重 43（`UNGUENT_WEIGHT 0.5f`）、46（`TEMP_WEIGHT 0.5f`）；上限 49（`EASE_MAX 1f`）；室温未设项守卫 185–187；折算 188。
- ④ temp > 32 判 sticky：闸门 52（`STICKY_ABOVE 32`）；判定 189（`unguentSet && tempSet && temp > STICKY_ABOVE`）；计 stickyCount 131、168。
- ⑤ 同 (油膏, 室温) 幂等：SetUnguent 118–121；SetTemp 155–158。
- ⑥ 四态穷尽：Empty 初值 64；Empty 回态 192、211；Degraded 置位 126/131/163/168；Failed 守卫 112/145。

## §五层查重
- L1 索引层（`git ls-files`）：
  - `shelfphiale/*`：空集（rc=0，无命中）。
  - `inksaffron2/*`：空集；旧 `inksaffron/*`：命中旧 4 件 `InksaffronHost.kt / InksaffronModel.kt / InksaffronStats.kt / InksaffronHostTest.kt`。
  - `readingalipterion/*`：空集。
- L2 目录近名层：`ls core/src/main/java/io/legado/app/core/host/ | grep -iE 'phiale|saffron|alipterion|alipter'` 输出 `inksaffron / inksaffron2 / readingalipterion / shelfphiale`；新目录与旧目录并列，无第三处近名。
- L3 跨包引用层：`grep -rnE 'host.shelfphiale|host.inksaffron2|host.readingalipterion|Shelfphiale|Inksaffron2|Readingalipterion|PhialeSpec|PhialeState|AlipterionSpec|AlipterionState' --include=*.kt core/src app/src modules`，排除三包自身目录后空集（0 处命中，rc=1）；三包互不 import，不被外部引用。
- L4 历史溯源层：旧 `inksaffron` 出自 `015d1a6e6 feat(core/host): W544 批单 3 包（shelfmetope/inksaffron/readingcapitulum）12 文件 56 测`；`shelfphiale` / `readingalipterion` 无历史目录。
- L5 报告台账层：`ls docs/ | grep -iE 'phiale|saffron|alipterion|w565'` 命中旧册 `写码-W544-批单-shelfmetope-inksaffron-readingcapitulum-20261206.md` 与 `写码-W565-批单-chapterprefetch-20261206.md`；本单主题无既有报告可冲突（编号撞号见「新发现问题」首条）。

## §四闸（目录级口径，全仓口径留 CI）
- 闸 1 · 纯函数语法复核（S1 括号配平 / S2 条件尾逗号 / S4 模板串粘连汉字）：绕过全仓建表分支，直接驱动 `data_scripts/kotlin-syntax-lint.py` 内 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件；脚本 `/tmp/w565_gates.py`。
  - 闸末行原文：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`
  - `LINT_RC=0`（FILES=12 ERRORS=0）。
- 闸 2 · 自写四闸脚本（S1 括号/尾逗号/模板粘连；core 纯净；包内孤儿；行预算）：脚本 `/tmp/w565_gates.py`，只扫本单 12 件。
  - 闸末行原文：`W565-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`
  - `GATES_RC=0`。
- 闸 3 · core 纯净度扫描：12 个新件内 `import android.` / `import androidx.` / `import java.io.` / `import java.nio.` / `import java.time.` / `import kotlinx` / `System.currentTimeMillis` / `System.nanoTime` / `Thread.sleep` / `kotlin.random.Random` / `println` / `Log.` / `Logger` / `@Ignore` 均零命中（rc=1）；包声明与目录逐字一致；main 三件 Host 仅同包 import，test 三件仅同包 import + org.junit。
- 闸 4 · 行预算：有效 1336 行 / 总 1559 行（有效档 1000–1600，超 2000 判红），OK，预算只报不拦。
- 全仓 `kotlin-syntax-lint.py` 主脚本建表分支未跑（满槽并发下全仓 glob/符号原点探测偏慢，仓内既有超时现象），目录级口径结论不外推全仓；未跑本地编译（禁 gradlew/gradle/javac/kotlinc，红线遵守）。
- 落盘核验：12 件源码以目录列举 + 关键符号 grep 双重确认落盘；三包逐件 `cp` 备份至 `/home/user/host-backup/{shelfphiale,inksaffron2,readingalipterion}/`，逐文件 `cmp` 与工作树一致（BACKUP_MATCH）；未依赖 git 写操作，未删 `.git/index.lock`。

## §二阶三阶推演
二阶影响：
- 新旧同主题包并存：旧 `inksaffron`（SetRatio/SetTemp，SaffronSpec 比值/温度口径）与新 `inksaffron2`（蕊份/日晒时长口径）语义双轨；后续壳层选型必须认准包名后缀，不可按主题词混用。A `shelfphiale`、C `readingalipterion` 无前缀双轨，但 C 类型名 `Alipterion*` 与包名前缀不一致，选型时须核对规格字段名。
- Stats 不可变计数：字段经 `copy(...)` 生成新实例，累计计数与状态判定分离，Host 迁移不读统计；接线侧多路打点不串台，后续接观测层无需改 Host。Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- 状态机无时钟/无随机/无 IO：同一事件序列在任何机器上回放结果一致，单测可重复；快照内不出现 NaN/Inf。
- 三包折算均为两段线性加权：A 由深径比、B 由蕊份与日晒、C 由油膏与室温线性合成；若后续要求非线性衰减或阈值拐点，须另立闸门公式并补对应边界测试，不可在现有 Host 内隐式改口径。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧换后缀 2 兜底。
- 三包骨架同构（Model 封闭事件 + Host 纯迁移 + Stats 计数快照 + org.junit 断言），后续批量派新包可复用同一套体例，认知成本稳定；差异仅在公式权重、闸门不等号与第二参数守卫。

## §反例边界（≥3）
1. 边界 · 严格不等号闸门：A `ratio == 0.08` 不入 slipping（100/8 基准）；B `sunHours == 48` 不入 faded；C `roomTempC == 32` 不入 sticky；三处临界值各有一条断言，等于闸门值均落 Ready。
2. 边界 · 第二参数未设守卫：盘深/日晒/室温未设前，对应折算项按中性 0 计，不触发 flag；先设第二参数（SetDepth/SetSun/SetTemp）在未设第一参数时被 reject，快照保持 Empty，计 rejectedCount 不改成功数。
3. 边界 · 幂等路径不计 success：重复同参 Set 只计 `idempotentCount`，`successCount` 不重复累计，避免成功数虚高污染统计口径；钳制计数只在成功路径记一次。
4. 反例 · 若把新契约直接写进旧 `inksaffron` 目录，`Spec`/`State`/`Stats`/`HostTest` 同包同名重声明，无法靠 import 隔离；本次选换后缀 2 绕行，旧件一行未碰。
5. 反例 · 非有限输入可达性不对称：三包输入全为 Int，当前事件集无非有限入口；Failed 态与 `INVALID` 标记为三包对称保留的不可达分支（见新发现问题），类型层不存在 NaN/Inf 落库路径。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数快照 → 单测逐条对判据」骨架；`inksaffron2` 为撞名绕行产物，台账须标注「并存非取代」，避免误删旧件或沿用旧口径写断言。
- C 包类名前缀与包名不一致：包名 `readingalipterion`，规格/状态类型名 `AlipterionSpec` / `AlipterionState`（契约逐字），Host/Event/Mark/Stage/Stats 用 `Readingalipterion` 前缀；接手者按类型名而非包名首段检索，避免找错文件。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 单测断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint；基准值 100/10→0.30、100/5→滑、100/8→不滑、60/120→1；14/0→1、0/72→0、7/36→0.5；200/40→1、0/10→0、100/25→0.5 均经独立算术复核，未上 JVM 跑。
- 全仓 kotlin-syntax-lint 建表分支未跑，符号起源/可见性等需建表的检查项未覆盖，留 CI 全仓口径。
- 三包输入全 Int，Failed/INVALID 分支在当前事件集不可达，未补对应触发测试；若后续接入浮点输入须补 NonFinite 守卫与边界测试。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件；未触碰 `.gitignore`、`app/src`、`core/a2`、`core/text/layout`、`core/bubble`、`core/chronicle` 及其他 host 子目录。

## §交接
- 三包未接线任何壳层/观测层；后续 green-next 云端 CI 跑单测，若变红按 §契约锚点行号回改，禁止在 core 测试引入 kotlin.test 断言。
- 备份位置：`/home/user/host-backup/shelfphiale/`、`/home/user/host-backup/inksaffron2/`、`/home/user/host-backup/readingalipterion/`，各 4 件与工作树一致；本报告同份备份至 `/home/user/host-backup/`。
- 临时脚本：`/tmp/w565_gates.py`，随本单作废，不入库。

## §新发现问题
- 状态词 · 待派单层处理：W565 编号撞号——`docs/写码-W565-批单-chapterprefetch-20261206.md` 已在册；本单按派单口令沿用 W565，台账需标注双单共用编号，后续派单应前置编号唯一性预检，避免回执归集串线。
- 状态词 · 已记录待后续：三包输入全为 Int，无 NaN/Inf 入口，Failed 态与 `INVALID` 标记在当前事件集内不可达；枚举与字段为三包对称保留，若后续接入浮点输入须补 NonFinite 守卫与对应边界测试。
- 状态词 · 持续未落地：host 子包目录已约 795 个，主题词复用撞名反复出现；W549/W554/W559/W564 报告已建议派单层前置自动撞名预检，本单再次 1/3 包需换后缀，该诉求仍未落地。
- 状态词 · 口径锁定：测试框架延续 org.junit 4；core 未声明 kotlin-test，后续不得在 core 测试引入 kotlin.test 断言，避免依赖缺失导致编译期红。

域: core/host/{shelfphiale,inksaffron2,readingalipterion}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W565 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W565-批单-shelfphiale-inksaffron2-readingalipterion-20261207.md
