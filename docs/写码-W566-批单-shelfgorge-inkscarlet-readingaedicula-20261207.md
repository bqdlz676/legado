# 写码-W566-批单-shelfgorge-inkscarlet-readingaedicula-20261207

## §范围
- 派单 W566（重派）：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 三包互不 import：main 三件零 import，test 三件仅同包 import + org.junit；仅用 kotlin 标准库 + org.junit，禁 android/androidx/java.io/java.nio/系统时钟/随机/日志。
- 体例硬约束：`package io.legado.app.core.host.<包名>`；Host 纯状态机 `fun dispatch(ev): XState` + `var stats`；Stats 为 data class，`snapshot(): Map<String,Int>` + `companion object { val Empty }`；Test 每包 ≥11 条逐条对应判据 + 边界，禁 @Ignore 与占位断言；每件首写 KDoc。
- 开工撞名预检（命令：`git ls-files "core/src/*/java/io/legado/app/core/host/{shelfgorge,inkscarlet,readingaedicula}/*"`）：三包索引零命中；近名仅既有 `shelfgorgerin`（W537，类型名 `GorgerinSpec/State`、`Shelfgorgerin*`，与本单 `GorgeSpec/State`、`Shelfgorge*` 逐字不同，不撞名）。
- 工作树既有他人改动未触碰、未提交、未回滚；未删除 `.git/index.lock`，未跑任何 git 写命令；临时脚本写 /tmp。

## §测试框架（org.junit 4）
- core 模块 `core/build.gradle` 的 `testImplementation` 仅声明 `libs.junit`（junit:junit 4），仓内现存单测均用 `org.junit`，未声明 kotlin-test。
- 三个测试文件头固定：`import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertFalse` / `import org.junit.Assert.assertTrue`；断言 `assertEquals(期望, 实际)` 期望在左，浮点 `assertEquals(期望, 实际, 1e-4f)`（牢固度/饱和度/专注度基线 1e-6f）；未引入任何 `kotlin.test` 符号。

## §文件清单与行数
### 包 A `shelfgorge`（前缀 Shelfgorge；规格名 Gorge）
- `core/src/main/java/io/legado/app/core/host/shelfgorge/ShelfgorgeModel.kt` — 74 行
- `core/src/main/java/io/legado/app/core/host/shelfgorge/ShelfgorgeHost.kt` — 223 行
- `core/src/main/java/io/legado/app/core/host/shelfgorge/ShelfgorgeStats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/shelfgorge/ShelfgorgeHostTest.kt` — 158 行（14 条 @Test）

### 包 B `inkscarlet`（前缀 Inkscarlet；规格名 Scarlet）
- `core/src/main/java/io/legado/app/core/host/inkscarlet/InkscarletModel.kt` — 74 行
- `core/src/main/java/io/legado/app/core/host/inkscarlet/InkscarletHost.kt` — 236 行
- `core/src/main/java/io/legado/app/core/host/inkscarlet/InkscarletStats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/inkscarlet/InkscarletHostTest.kt` — 175 行（16 条 @Test）

### 包 C `readingaedicula`（前缀 Readingaedicula；规格名 Aedicula）
- `core/src/main/java/io/legado/app/core/host/readingaedicula/ReadingaediculaModel.kt` — 74 行
- `core/src/main/java/io/legado/app/core/host/readingaedicula/ReadingaediculaHost.kt` — 223 行
- `core/src/main/java/io/legado/app/core/host/readingaedicula/ReadingaediculaStats.kt` — 36 行
- `core/src/test/java/io/legado/app/core/host/readingaedicula/ReadingaediculaHostTest.kt` — 156 行（14 条 @Test）

行数预算对照（Model ~74 / Stats ~36 / Host 200–280 / Test 150–220；预算只报不拦，不为压行数砍逻辑）：Model 三件均 74；Stats 三件均 36；Host 223/236/223 均在区间内；Test 158/175/156 均在区间内。12 件合计 1501 行（有效行 1300，去空行/纯注释/KDoc 块行）。

## §契约 ↔ 文件:行号锚点
### 包 A shelfgorge（`ShelfgorgeHost.kt`）
- ① slotWidthMm ∈ [6, 80]：常量 21（`WIDTH_MIN`）、24（`WIDTH_MAX`）；越界判定 101；钳制 102（`mm.coerceIn(WIDTH_MIN, WIDTH_MAX)`）。
- ② slotDepthMm ∈ [3, 60]：常量 27（`DEPTH_MIN`）、30（`DEPTH_MAX`）；越界判定 138；钳制 139。
- ③ holding = min(1, 槽深/槽宽×1.4)：倍率 36（`HOLD_DEPTH_RATIO 1.4f`）；上限 39（`HOLD_MAX`）；未设守卫 169–177；折算 180（`minOf(1f, raw).coerceIn(0f, HOLD_MAX)`）。
- ④ pinching = 槽宽 < 12：闸门 33（`PINCH_BELOW = 12`）；判定 176（槽深未设分支）、181（完备分支）；计 pinchedCount 118、155。
- ⑤ 同 (槽宽, 槽深) 幂等：SetWidth 105–106；SetDepth 142–143；早退不改状态，只计 `idempotentCount`。
- ⑥ 四态穷尽：Empty 初值 51；Empty 回态 192、203；Degraded 置位 113/117/150/154；Failed 守卫 98/131/199；拒入 210。
- 基准断言：width40/depth20→holding 0.7（Test `width forty depth twenty holds seven tenths`）；width80/depth60→holding 1（`width eighty depth sixty clamps holding to full one`）；width10/depth5→夹（`width ten depth five marks pinching`）；width12/depth3→不夹（`width twelve depth three stays not pinching at gate`）。

### 包 B inkscarlet（`InkscarletHost.kt`）
- ① vermilionParts ∈ [0, 15]：常量 21（`VERMILION_MIN`）、24（`VERMILION_MAX`）；越界判定 107；钳制 108。
- ② binderRatio ∈ [0, 1]：常量 30（`BINDER_MIN 0f`）、33（`BINDER_MAX 1f`）；越界判定 148；钳制 149；非有限守卫 144（`!v.isFinite()`），落 fail 145、222–225。
- ③ chroma = min(1, 银朱/15×0.8 + (1−胶水)×0.2)：分母 27（`VERMILION_DIVISOR 15f`）；权重 39（`VERMILION_WEIGHT 0.8f`）、42（`BINDER_WEIGHT 0.2f`）；上限 45（`CHROMA_MAX`）；未设守卫 179–181；折算 187。
- ④ darkened = 胶水 > 0.75：闸门 36（`DARKEN_ABOVE 0.75f`）；判定 188；计 darkenedCount 124、165。
- ⑤ 同 (银朱, 胶水) 幂等：SetVermilion 111–112；SetBinder 152–153。
- ⑥ 四态穷尽：Empty 初值 57；Empty 回态 199、210；Degraded 置位 119/123/160/164；Failed 守卫 104/137/206；拒入 218。
- 基准断言：15/0→1（`full vermilion and no binder computes full chroma`）；0/1→0（`zero vermilion and full binder computes zero chroma`）；10/0.5→0.6333±1e-4（`ten vermilion and half binder computes six point three three`）；0.8 判暗、0.75 不判（`binder above seventy five marks darkened` / `binder at seventy five stays not darkened`）；NaN 与 ±Inf 各一条 Failed 测试。

### 包 C readingaedicula（`ReadingaediculaHost.kt`）
- ① nicheWidthMm ∈ [600, 3000]：常量 21（`WIDTH_MIN`）、24（`WIDTH_MAX`）；越界判定 104；钳制 105。
- ② lamps ∈ [0, 6]：常量 27（`LAMPS_MIN`）、30（`LAMPS_MAX`）；越界判定 141；钳制 142。
- ③ perLamp = 龛宽/max(灯具,1)；focus = min(1, 每灯龛宽/700)：参照 33（`FOCUS_PER_LAMP 700f`）；上限 36（`FOCUS_MAX`）；未设守卫 172–175；每灯 178（`width / maxOf(lamps, 1)`）；折算 179。
- ④ spill = 每灯龛宽 < 300：闸门 39（`SPILL_BELOW = 300`）；判定 180；计 spillCount 121、158。
- ⑤ 同 (龛宽, 灯具) 幂等：SetWidth 108–109；SetLamps 145–146。
- ⑥ 四态穷尽：Empty 初值 51；Empty 回态 192、203；Degraded 置位 116/120/153/157；Failed 守卫 101/134/199；拒入 211。
- 基准断言：700/1→focus 1（`seven hundred width one lamp computes full focus`）；1400/2→focus 1（`fourteen hundred width two lamps computes full focus`）；600/2→300 不溢（`six hundred width two lamps per lamp three hundred stays not spill`）；1000/5→200 溢（`one thousand width five lamps per lamp two hundred spills`）。

## §五层查重
- L1 索引层（`git ls-files "core/src/*/java/io/legado/app/core/host/shelfgorge/*" "core/src/*/java/io/legado/app/core/host/inkscarlet/*" "core/src/*/java/io/legado/app/core/host/readingaedicula/*"`）：三包空集（rc=0，无命中）。
- L2 目录近名层（`ls core/src/main/java/io/legado/app/core/host/ | grep -iE 'gorge|scarlet|aedicula|edicula'`）：输出 `inkscarlet / readingaedicula / shelfgorge / shelfgorgerin`；test 目录同列；`shelfgorgerin` 为 W537 既有他包，本单三目录为新增，无第三处近名。
- L3 跨包引用层（`grep -rnE 'host\.shelfgorge|host\.inkscarlet|host\.readingaedicula|ShelfgorgeHost|ShelfgorgeModel|ShelfgorgeStats|InkscarletHost|InkscarletModel|InkscarletStats|ReadingaediculaHost|ReadingaediculaModel|ReadingaediculaStats|GorgeSpec|GorgeState|ScarletSpec|ScarletState|AediculaSpec|AediculaState' --include=*.kt core/src app/src modules`，排除三包自身目录与近名 `shelfgorgerin` 目录）：空集（rc=1，0 处命中）；三包互不 import，不被外部引用。
- L4 历史溯源层（`GIT_OPTIONAL_LOCKS=0 git log --oneline -3 -- <三包路径>`）：三包无提交历史（空）；近名 `shelfgorgerin` 出自 `48408eaa1 feat(core/host): W537 批单 3 包（shelfgorgerin/inkpalegold/readingcist）12 文件`。
- L5 报告台账层（`ls docs/ | grep -iE 'shelfgorge|inkscarlet|readingaedicula|W566'`）：本三主题词无既有报告；仅在册 `写码-W537-批单-shelfgorgerin-...` 与 `写码-W566-批单-readinggoal-20261206.md`（W566 编号撞号，见新发现问题）。

## §四闸（目录级口径，全仓口径留 CI）
- 闸 1 · 纯函数语法复核（S1 括号配平 / S2 条件尾逗号 / S4 模板串粘连汉字）：绕过全仓建表分支，通过 importlib 驱动 `data_scripts/kotlin-syntax-lint.py` 内 `strip_noise / check_balance / check_cond_trailing_comma / check_template_glued_cjk` 四个纯函数，逐文件扫描 12 个新件；脚本 `/tmp/w566_s1s2s4.py`。
  - 闸末行原文：`FALLBACK-S1S2S4: PASS（12 个文件，硬错 0）`
  - `LINT_RC=0`（FILES=12 ERRORS=0）。
- 闸 2 · 自写四闸脚本（包名一致 / main 零 import / test 白名单 / 纯净度 / 包内孤儿 / Stats 禁手写覆写 / Reset 不带括号 / 行预算）：脚本 `/tmp/w566_gates.py`，只扫本单 12 件。
  - 闸末行原文：`W566-GATES: PASS（12 文件 · FAIL 0 · WARN 0）`
  - `GATES_RC=0`（FILES=12 TOTAL=1501 EFFECTIVE=1300）。
- 闸 3 · core 纯净度扫描：12 个新件内 `import android.` / `import androidx.` / `import java.io.` / `import java.nio.` / `import java.time.` / `import kotlinx` / `System.currentTimeMillis` / `System.nanoTime` / `Thread.sleep` / `kotlin.random.Random` / `println` / `Log.` / `Logger` 均零命中（rc=1）；包声明与目录逐字一致；main 三件零 import，test 三件仅同包 import + org.junit。
- 闸 4 · 行预算：有效 1300 行 / 总 1501 行（有效档 1000–1600，超 2000 判红），OK，预算只报不拦。
- 全仓 `kotlin-syntax-lint.py` 主脚本建表分支未跑（满槽并发下全仓 glob/符号原点探测偏慢，仓内既有超时现象），目录级口径结论不外推全仓；未跑本地编译（禁 gradlew/gradle/javac/kotlinc，红线遵守）。
- 落盘核验：12 件源码以目录列举 + 关键符号 grep 双重确认落盘；三包逐件 `cp -r` 备份至 `/home/user/host-backup/{shelfgorge,inkscarlet,readingaedicula}/{main,test}/`，`diff -r` 与工作树一致（BACKUP_MATCH）；未依赖 git 写操作，未删 `.git/index.lock`。

## §二阶三阶推演
二阶影响：
- 三包骨架同构（Model 封闭事件 + Host 纯迁移 + Stats 计数快照 + org.junit 断言），后续壳层选型只需认包名与规格字段名；A 包槽宽/槽深、B 包银朱/胶水、C 包龛宽/灯具各自独立，事件序列可在任意机器回放一致，单测可重复。
- Stats 不可变计数：字段经 `copy(...)` 生成新实例，累计计数与状态判定分离，Host 迁移不读统计；接线侧多路打点不串台，后续接观测层无需改 Host。Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- 第二参数守卫不对称：A 槽深、B 胶水、C 灯具在第一参数未设前入站均被 reject，快照保持 Empty，计 rejectedCount 不改成功数；若后续接线侧先发包第二参数，须由调用方调整顺序，Host 不做隐式补零接受。
- B 包饱和度是银朱份与胶水比例的加权和，胶水同时承担偏暗闸门（>0.75）；同一胶水值既压低饱和度又可能判暗，两个口径在快照里分别落 `chroma` 与 `darkened`，接线侧不可互相替代。
- C 包每灯龛宽为整数除法（灯具按 max(lamps,1) 抬 1），灯具数为 0 时按 1 计，不会除零；专注度只随每灯龛宽折算，龛宽绝对值不单独衰减，若后续要求按龛宽绝对规模再加权，须另立公式并补边界测试。

三阶影响：
- 撞名绕行依赖执行层预检；建议把 `git ls-files` + 目录近名 + 跨包引用三层拦截前移到派单层，避免每单都靠执行侧逐包核对近名。
- 三包差异仅在公式权重、闸门不等号、第二参数守卫与浮点入口；批量派新包可复用同一套体例，认知成本稳定；A/C 无浮点入口、B 有浮点入口的对称性差异应在派单模板里显式标注，避免后续给 A/C 补浮点时漏守卫。

## §反例边界（≥3）
1. 边界 · 严格不等号闸门：A 槽宽 == 12 不入 pinching（width12/depth3 断言不夹）；B 胶水 == 0.75 不入 darkened；C 每灯龛宽 == 300 不入 spill（600/2 断言不溢）；三处临界值各有一条断言，等于闸门值均落 Ready。
2. 边界 · 第二参数未设守卫：槽深/胶水/灯具未设前，对应折算项按中性 0 计，不触发 flag；先设第二参数在未设第一参数时被 reject，快照保持 Empty，计 rejectedCount 不改成功数。
3. 边界 · 幂等路径不计 success：重复同参 Set 只计 `idempotentCount`，`successCount` 不重复累计，避免成功数虚高污染统计口径；钳制计数只在成功路径记一次。
4. 边界 · 整数除法截断与下限抬 1：C 包 1000/5 得 200、1400/2 得 700；灯具 0 由 `maxOf(lamps,1)` 抬到 1，700/0 按 700/1 得满专注度，不会出现 0 灯除零或零专注空态。
5. 反例 · 非有限输入可达性不对称：B 包胶水为 Float，NaN/±Inf 进 Failed 且不改快照（NaN、Inf 各一条测试）；A/C 输入全为 Int，当前事件集无非有限入口，Failed 态与 INVALID 标记为对称保留的不可达分支（见未验证项与新发现问题）。
6. 反例 · 若把新契约写进近名 `shelfgorgerin` 目录，`Spec/State/Stats/HostTest` 虽前缀不同但主题词重叠，后续选型易混；本次三目录独立落地，旧件一行未碰。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数快照 → 单测逐条对判据」骨架；规格类型名与包名不同段（Gorge/Scarlet/Aedicula），Host/Event/Mark/Stage/Stats 用各自前缀，按类型名而非包名首段检索，避免找错文件。
- A/C 两包无 Float 入口，Host 内无 fail() 分支；B 包有 `fail(reasonText)` 私有方法与 `!v.isFinite()` 守卫，接手者对照时不要把 B 的非有限守卫反向移植到 A/C，也不要因 A/C 没有 fail 调用就判枚举 Failed/INVALID 为冗余删除。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 单测断言具体数值未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint；B 包 10/0.5→0.6333 为浮点折算，1e-4 容差内是否被 CI 接受待 green-next 实跑。
- A/C 两包输入全为 Int，NaN/Inf 入口不存在，Failed 态与 INVALID 标记在当前事件集不可达；未为不可达分支补测试（契约要求 B 必须真做 NaN/Inf 校验并各给一条测试，已落实）。
- 全仓 kotlin-syntax-lint 建表分支未跑，符号起源/可见性等需建表的检查项未覆盖，留 CI 全仓口径。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件；未触碰 `.gitignore`、`app/src`、`core/a2`、`core/text/layout`、`core/bubble`、`core/chronicle` 及其他 host 子目录。

## §交接
- 三包未接线任何壳层/观测层；后续 green-next 云端 CI 跑单测，若变红按 §契约锚点行号回改，禁止在 core 测试引入 kotlin.test 断言。
- 备份位置：`/home/user/host-backup/shelfgorge/{main,test}/`、`/home/user/host-backup/inkscarlet/{main,test}/`、`/home/user/host-backup/readingaedicula/{main,test}/`，各 4 件与工作树一致；本报告同份备份至 `/home/user/host-backup/`。
- 临时脚本：`/tmp/w566_s1s2s4.py`、`/tmp/w566_gates.py`，随本单作废，不入库。

## §新发现问题
- 状态词 · 待派单层处理：W566 编号撞号——`docs/写码-W566-批单-readinggoal-20261206.md` 已在册（3+1 文件 18 测试，readinggoal 包）；本单为 W566 重派，台账需标注双单共用编号，后续派单应前置编号唯一性预检，避免回执归集串线。
- 状态词 · 已记录待后续：A/C 两包输入全为 Int，无 NaN/Inf 入口，Failed 态与 INVALID 标记在当前事件集内不可达；枚举与字段为三包对称保留，若后续接入浮点输入须补 NonFinite 守卫与对应边界测试。
- 状态词 · 持续未落地：host 子包主题词复用撞名反复出现；近名 `shelfgorgerin` 与本单 `shelfgorge` 仅一词之差，L3 正则须用精确类型名而非主题词前缀匹配；W549 起多份报告已建议派单层前置自动撞名预检，该诉求仍未落地。
- 状态词 · 口径锁定：测试框架延续 org.junit 4；core 未声明 kotlin-test，后续不得在 core 测试引入 kotlin.test 断言，避免依赖缺失导致编译期红。

域: core/host/{shelfgorge,inkscarlet,readingaedicula}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W566 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W566-批单-shelfgorge-inkscarlet-readingaedicula-20261207.md
