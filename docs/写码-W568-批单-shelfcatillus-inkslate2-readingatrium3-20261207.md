# 写码-W568-批单-shelfcatillus-inkslate2-readingatrium3-20261207

## §范围
- 派单 W568：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 三包互不 import：main 三件零 import，test 三件仅同包 import + org.junit；仅用 kotlin 标准库 + org.junit，禁 android/androidx/java.io/java.nio/系统时钟/随机/日志。
- 体例硬约束：`package io.legado.app.core.host.<包名>`；Host 纯状态机 `fun dispatch(ev): XState` + `var stats`；Stats 为 data class，`snapshot(): Map<String,Int>` + `companion object { val Empty }`；Test 每包 ≥11 条逐条对应判据 + 边界，禁 @Ignore 与占位断言；每件首写 KDoc。
- 开工撞名预检（命令：`GIT_OPTIONAL_LOCKS=0 git ls-files "core/src/*/java/io/legado/app/core/host/{shelfcatillus,inkslate2,readingatrium3}/*"`）：三包索引零命中（L1_RC=0，无输出）；近名仅既有 `readingatrium`（W461，类型名 `AtriumSpec/State/Mark/Stage`、`ReadingatriumHost/Mark/Stage/Stats/Event`）与 `readingatrium2`（`Readingatrium2Host/Stats`），本包类型名带 3（`Atrium3Spec/State`、`Readingatrium3*`），逐字不撞。
- 工作树既有他人改动未触碰、未提交、未回滚；未删除 `.git/index.lock`，未跑任何 git 写命令；临时脚本写 /tmp。

## §测试框架（org.junit 4）
- core 模块 `core/build.gradle` 的 `testImplementation` 仅声明 `libs.junit`（junit:junit 4），仓内现存单测均用 `org.junit`，未声明 kotlin-test。
- 三个测试文件头固定：`import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertFalse` / `import org.junit.Assert.assertTrue`；断言 `assertEquals(期望, 实际)` 期望在左，浮点容差：A 包 0.115 基线 ±1e-3，B/C 折算基线 ±1e-4，其余 ±1e-6f；未引入任何 `kotlin.test` 符号。

## §文件清单与行数
### 包 A `shelfcatillus`（前缀 Shelfcatillus；规格名 Catillus）
- `core/src/main/java/io/legado/app/core/host/shelfcatillus/ShelfcatillusModel.kt` — 74 行
- `core/src/main/java/io/legado/app/core/host/shelfcatillus/ShelfcatillusHost.kt` — 229 行
- `core/src/main/java/io/legado/app/core/host/shelfcatillus/ShelfcatillusStats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/shelfcatillus/ShelfcatillusHostTest.kt` — 166 行（15 条 @Test）

### 包 B `inkslate2`（前缀 Inkslate2；规格名 Inkslate2；类型名一律带 2 避让既有 inkslate）
- `core/src/main/java/io/legado/app/core/host/inkslate2/Inkslate2Model.kt` — 74 行
- `core/src/main/java/io/legado/app/core/host/inkslate2/Inkslate2Host.kt` — 236 行
- `core/src/main/java/io/legado/app/core/host/inkslate2/Inkslate2Stats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/inkslate2/Inkslate2HostTest.kt` — 185 行（17 条 @Test）

### 包 C `readingatrium3`（前缀 Readingatrium3；规格名 Atrium3；只写 `readingatrium3/`，既有 `readingatrium/` 绝对未碰）
- `core/src/main/java/io/legado/app/core/host/readingatrium3/Readingatrium3Model.kt` — 74 行
- `core/src/main/java/io/legado/app/core/host/readingatrium3/Readingatrium3Host.kt` — 234 行
- `core/src/main/java/io/legado/app/core/host/readingatrium3/Readingatrium3Stats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/readingatrium3/Readingatrium3HostTest.kt` — 167 行（15 条 @Test）

行数预算对照（Model ~74 / Stats ~36 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑）：Model 三件均 74；Stats 三件均 36；Host 229/236/234 均在区间内；Test 166/185/167 均在区间内。12 件合计 1547 行（wc -l 口径；闸 2 口径 TOTAL=1559、EFFECTIVE=1338，去空行/纯注释/KDoc 块行）。

## §契约 ↔ 文件:行号锚点
### 包 A shelfcatillus（`ShelfcatillusHost.kt`）
- ① rollerDiaMm ∈ [10, 80]：常量 21（`DIA_MIN`）、24（`DIA_MAX`）；越界判定 110；钳制 111（`mm.coerceIn(DIA_MIN, DIA_MAX)`）。
- ② axleMm ∈ [2, 20]：常量 27（`AXLE_MIN`）、30（`AXLE_MAX`）；越界判定 147；钳制 148。
- ③ smoothness = min(1, 轮径/80×0.6 + 轴径/20×0.4)：分母 33（`DIA_DIVISOR 80f`）、36（`AXLE_DIVISOR 20f`）；权重 39（`WEIGHT_DIA 0.6f`）、42（`WEIGHT_AXLE 0.4f`）；上限 45（`SMOOTH_MAX`）；未设守卫 178–183；折算 186（`minOf(1f, raw).coerceIn(0f, SMOOTH_MAX)`）。
- ④ jamming = 轴径×6 < 轮径：倍率 48（`JAM_RATIO 6`）；判定 187（`axle * JAM_RATIO < dia`）；计 jammingCount 127、164。
- ⑤ 同 (轮径, 轴径) 幂等：SetDia 114–115；SetAxle 151–152；早退不改状态，只计 `idempotentCount`。
- ⑥ 四态穷尽：Empty 初值 60；Empty 回态 198、209；Degraded 置位 122/126/159/163；Failed 守卫 107/140/205；拒入 215。
- 基准断言：80/20→smoothness 1（`full dia and full axle computes full smoothness`）；10/2→0.115±1e-3（`min dia and min axle computes eleven point five hundredths`）；40/10→0.5（`mid dia and mid axle computes half smoothness`）；axle1/dia20 判卡（`thin axle against twenty dia marks jamming`，1×6=6<20）；axle4/dia20 不卡（`axle four against twenty dia stays not jamming at gate`，24≥20）。

### 包 B inkslate2（`Inkslate2Host.kt`）
- ① stoneParts ∈ [0, 18]：常量 21（`STONE_MIN`）、24（`STONE_MAX`）；越界判定 107；钳制 108。
- ② glueRatio ∈ [0, 1]：常量 30（`GLUE_MIN 0f`）、33（`GLUE_MAX 1f`）；越界判定 148；钳制 149；非有限守卫 144（`!v.isFinite()`），落 fail 145、222–225。
- ③ opacity = min(1, 石份/18×0.75 + 胶比×0.25)：分母 27（`STONE_DIVISOR 18f`）；权重 39（`STONE_WEIGHT 0.75f`）、42（`GLUE_WEIGHT 0.25f`）；上限 45（`OPACITY_MAX`）；未设守卫 179–182；折算 187。
- ④ flaking = 胶比 < 0.15：闸门 36（`FLAKE_BELOW 0.15f`）；判定 188（`glue < FLAKE_BELOW`）；计 flakingCount 124、165。
- ⑤ 同 (石份, 胶比) 幂等：SetStone 111–112；SetGlue 152–153。
- ⑥ 四态穷尽：Empty 初值 57；Empty 回态 199、210；Degraded 置位 119/123/160/164；Failed 守卫 104/137/206；拒入 216。
- 基准断言：18/1→opacity 1（`full stone and full glue computes full opacity`）；0/0→0（`zero stone and zero glue computes zero opacity`）；9/0.5→0.5±1e-4（`nine stone and half glue computes half opacity`）；glue0.1 剥落（`glue below fifteen hundredths marks flaking`）、0.15 不剥（`glue at fifteen hundredths stays not flaking`）；NaN、+Inf、−Inf 各一条 Failed 测试（`non finite NaN glue fails the host` / `positive infinite glue fails the host` / `negative infinite glue fails the host`）。

### 包 C readingatrium3（`Readingatrium3Host.kt`）
- ① courtMm ∈ [1200, 8000]：常量 21（`COURT_MIN`）、24（`COURT_MAX`）；越界判定 110；钳制 111。
- ② porticoes ∈ [0, 8]：常量 27（`PORTICO_MIN`）、30（`PORTICO_MAX`）；越界判定 147；钳制 148。
- ③ airiness = min(1, 院宽/8000×0.55 + 廊柱/8×0.45)：分母 33（`COURT_DIVISOR 8000f`）、36（`PORTICO_DIVISOR 8f`）；权重 39（`WEIGHT_COURT 0.55f`）、42（`WEIGHT_PORTICO 0.45f`）；上限 45（`AIRINESS_MAX`）；未设守卫 178–186；折算 191。
- ④ draughty = 院宽 > 6000：闸门 48（`DRAUGHT_ABOVE 6000`）；判定 185（廊柱未设分支）、192（完备分支）；计 draughtyCount 127、164。
- ⑤ 同 (院宽, 廊柱数) 幂等：SetCourt 114–115；SetPorticoes 151–152。
- ⑥ 四态穷尽：Empty 初值 60；Empty 回态 203、214；Degraded 置位 122/126/159/163；Failed 守卫 107/140/210；拒入 220。
- 基准断言：8000/8→airiness 1（`full court and full porticoes computes full airiness`）；1200/0→0.0825±1e-4（`min court and zero porticoes computes eight point two five hundredths`）；4000/4→0.5（`mid court and mid porticoes computes half airiness`）；court7000 判穿堂风（`court seven thousand marks draughty`）、6000 不判（`court six thousand stays not draughty at gate`）。

## §五层查重
- L1 索引层（`GIT_OPTIONAL_LOCKS=0 git ls-files "core/src/*/java/io/legado/app/core/host/shelfcatillus/*" "core/src/*/java/io/legado/app/core/host/inkslate2/*" "core/src/*/java/io/legado/app/core/host/readingatrium3/*"`）：三包空集（L1_RC=0，无命中）。
- L2 目录近名层（`ls core/src/main/java/io/legado/app/core/host/ | grep -iE 'catillus|slate|atrium'` 与 test 目录同列）：main 输出 `inkslate2 / readingatrium / readingatrium2 / readingatrium3 / shelfcatillus`；test 同列；`readingatrium`、`readingatrium2` 为既有他包，本单三目录为新增，无第三处近名。
- L3 跨包引用层（`grep -rnE 'host\.shelfcatillus|host\.inkslate2|host\.readingatrium3|ShelfcatillusHost|ShelfcatillusModel|ShelfcatillusStats|Inkslate2Host|Inkslate2Model|Inkslate2Stats|Readingatrium3Host|Readingatrium3Model|Readingatrium3Stats|CatillusSpec|CatillusState|Inkslate2Spec|Inkslate2State|Atrium3Spec|Atrium3State' --include=*.kt core/src app/src modules`，排除三包自身目录）：空集（L3_RC=1，0 处命中）；三包互不 import，不被外部引用。
- L4 历史溯源层（`GIT_OPTIONAL_LOCKS=0 git log --oneline -3 -- core/src/main/java/io/legado/app/core/host/shelfcatillus core/src/main/java/io/legado/app/core/host/inkslate2 core/src/main/java/io/legado/app/core/host/readingatrium3`）：三包无提交历史（空，L4_RC=0）。
- L5 报告台账层（`ls docs/ | grep -iE 'shelfcatillus|inkslate2|readingatrium3|W568'`）：本三主题词无既有报告；命中 `写码-W568-批单-excerptcard-20261206.md`（W568 编号撞号，见新发现问题）。

## §四闸（目录级口径，全仓口径留 CI）
- 闸 1 · 纯函数语法复核（S1 括号配平 / S2 条件尾逗号 / S4 模板串粘连汉字）：绕过全仓建表分支，通过 importlib 驱动 `data_scripts/kotlin-syntax-lint.py` 内 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件；脚本 `/tmp/w568_s1s2s4.py`。
  - 闸末行原文：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`
  - `LINT_RC=0`（FILES=12 ERRORS=0）。
- 闸 2 · 自写四闸脚本（包名一致 / main 零 import / test 白名单 / 纯净度 / Stats 禁手写覆写 / Reset 不带括号 / 行预算）：脚本 `/tmp/w568_gates.py`，只扫本单 12 件。
  - 闸末行原文：`W568-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`
  - `GATES_RC=0`（FILES=12 TOTAL=1559 EFFECTIVE=1338）。
- 闸 3 · core 纯净度扫描：12 个新件内 `import android.` / `import androidx.` / `import java.io.` / `import java.nio.` / `import java.time.` / `import kotlinx` / `System.currentTimeMillis` / `System.nanoTime` / `Thread.sleep` / `kotlin.random.Random` / `println` / `Log.` / `Logger` 均零命中（grep rc=1）；包声明与目录逐字一致；main 三件零 import，test 三件仅同包 import + org.junit。
- 闸 4 · 行预算：有效 1338 行 / 总 1559 行（有效档 1000–1600，超 2000 判红），OK，预算只报不拦。
- 全仓 `kotlin-syntax-lint.py` 主脚本建表分支未跑（满槽并发下全仓 glob/符号原点探测偏慢，仓内既有超时现象），目录级口径结论不外推全仓；未跑本地编译（禁 gradlew/gradle/javac/kotlinc，红线遵守）。
- 落盘核验：12 件源码以目录列举 + 关键符号 grep 双重确认落盘；三包逐件 `cp -r` 备份至 `/home/user/host-backup/{shelfcatillus,inkslate2,readingatrium3}/{main,test}/`，`diff -r` 与工作树一致（三件 BACKUP_MATCH）；未依赖 git 写操作，未删 `.git/index.lock`。

## §二阶三阶推演
二阶影响：
- 三包骨架同构（Model 封闭事件 + Host 纯迁移 + Stats 计数快照 + org.junit 断言），后续壳层选型只需认包名与规格字段名；A 包轮径/轴径、B 包石份/胶比、C 包院宽/廊柱各自独立，事件序列可在任意机器回放一致，单测可重复。
- Stats 不可变计数：字段经 `copy(...)` 生成新实例，累计计数与状态判定分离，Host 迁移不读统计；接线侧多路打点不串台，后续接观测层无需改 Host。Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- 第二参数守卫不对称：A 轴径、B 胶比、C 廊柱在第一参数未设前入站均被 reject，快照保持 Empty，计 rejectedCount 不改成功数；若后续接线侧先发包第二参数，须由调用方调整顺序，Host 不做隐式补零接受。
- B 包不透明度是石份与胶比的加权和，胶比同时承担起皮闸门（<0.15）；同一胶比值既压低不透明度又可能判起皮，两个口径在快照里分别落 `opacity` 与 `flaking`，接线侧不可互相替代。
- C 包通透度按院宽与廊柱双参数加权，穿堂风只看院宽（>6000）；廊柱未设时穿堂风闸门仍按院宽独立判定，通透度折算待双参数齐备才出值，两个口径不耦合。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧逐包核对近名。
- 三包差异仅在公式权重、闸门不等号、第二参数守卫与浮点入口；批量派新包可复用同一套体例，认知成本稳定；A/C 无浮点入口、B 有浮点入口的对称性差异应在派单模板里显式标注，避免后续给 A/C 补浮点时漏守卫。

## §反例边界（≥3）
1. 边界 · 严格不等号闸门：A 轴径×6 == 轮径不入 jamming（axle4/dia20：24≥20 断言不卡）；B 胶比 == 0.15 不入 flaking；C 院宽 == 6000 不入 draughty；三处临界值各有一条断言，等于闸门值均落 Ready。
2. 边界 · 第二参数未设守卫：轴径/胶比/廊柱未设前，对应折算项按中性 0 计，不触发 flag；先设第二参数在未设第一参数时被 reject，快照保持 Empty，计 rejectedCount 不改成功数。
3. 边界 · 幂等路径不计 success：重复同参 Set 只计 `idempotentCount`，`successCount` 不重复累计，避免成功数虚高污染统计口径；钳制计数只在成功路径记一次。
4. 边界 · 折算双保险与零基线：smoothness/opacity/airiness 均先 `minOf(1f, raw)` 再 `coerceIn(0f, MAX)`，越界负值与超 1 值都不会漏出 [0,1]；0/0 基线断言为 0，不存在除零或负通透度空态。
5. 反例 · 非有限输入可达性不对称：B 包胶比为 Float，NaN/+Inf/−Inf 进 Failed 且不改快照（三条测试）；A/C 输入全为 Int，当前事件集无非有限入口，Failed 态与 INVALID 标记为对称保留的不可达分支（见未验证项与新发现问题）。
6. 反例 · 若把新契约写进近名 `readingatrium/` 或 `readingatrium2/` 目录，类型名虽带 3 但主题词重叠，后续选型易混；本次三目录独立落地，旧件一行未碰。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数快照 → 单测逐条对判据」骨架；规格类型名与包名不同段（Catillus/Inkslate2/Atrium3），Host/Event/Mark/Stage/Stats 用各自前缀，按类型名而非包名首段检索，避免找错文件。
- A/C 两包无 Float 入口，Host 内无 `fail()` 私有方法；B 包有 `fail(reasonText)` 私有方法与 `!v.isFinite()` 守卫，接手者对照时不要把 B 的非有限守卫反向移植到 A/C，也不要因 A/C 没有 fail 调用就判枚举 Failed/INVALID 为冗余删除。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 单测断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint；B 包 9/0.5→0.5、C 包 1200/0→0.0825、A 包 10/2→0.115 为浮点折算，容差内是否被 CI 接受待 green-next 实跑。
- A/C 两包输入全为 Int，NaN/Inf 入口不存在，Failed 态与 INVALID 标记在当前事件集不可达；未为不可达分支补测试（契约要求 B 必须真做 NaN/Inf 校验并各给一条测试，已落实 NaN/+Inf/−Inf 三条）。
- 全仓 kotlin-syntax-lint 建表分支未跑，符号起源/可见性等需建表的检查项未覆盖，留 CI 全仓口径。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件；未触碰 `.gitignore`、`app/src`、`core/a2`、`core/text/layout`、`core/bubble`、`core/chronicle`、`readingatrium/`、`readingatrium2/` 及其他 host 子目录。

## §交接
- 三包未接线任何壳层/观测层；后续 green-next 云端 CI 跑单测，若变红按 §契约锚点行号回改，禁止在 core 测试引入 kotlin.test 断言。
- 备份位置：`/home/user/host-backup/shelfcatillus/{main,test}/`、`/home/user/host-backup/inkslate2/{main,test}/`、`/home/user/host-backup/readingatrium3/{main,test}/`，各 4 件与工作树一致；本报告同份备份至 `/home/user/host-backup/`。
- 临时脚本：`/tmp/w568_s1s2s4.py`、`/tmp/w568_gates.py`，随本单作废，不入库。

## §新发现问题
- 状态词 · 待派单层处理：W568 编号撞号——`docs/写码-W568-批单-excerptcard-20261206.md` 已在册（excerptcard 包 3+1 文件 19 测试）；本单为 W568 另一批三包十二件，台账需标注双单共用编号，后续派单应前置编号唯一性预检，避免回执归集串线。
- 状态词 · 已记录待后续：A/C 两包输入全为 Int，无 NaN/Inf 入口，Failed 态与 INVALID 标记在当前事件集内不可达；枚举与字段为三包对称保留，若后续接入浮点输入须补 NonFinite 守卫与对应边界测试。
- 状态词 · 持续未落地：host 子包主题词复用撞名反复出现；`readingatrium/`、`readingatrium2/`、`readingatrium3/` 仅一词之差，L3 正则须用精确类型名而非主题词前缀匹配；W549 起多份报告已建议派单层前置自动撞名预检，该诉求仍未落地。
- 状态词 · 口径锁定：测试框架延续 org.junit 4；core 未声明 kotlin-test，后续不得在 core 测试引入 kotlin.test 断言，避免依赖缺失导致编译期红。

域: core/host/{shelfcatillus,inkslate2,readingatrium3}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W568 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W568-批单-shelfcatillus-inkslate2-readingatrium3-20261207.md
