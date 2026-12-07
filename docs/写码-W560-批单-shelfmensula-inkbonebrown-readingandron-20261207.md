# 写码-W560-批单-shelfmensula-inkbonebrown-readingandron-20261207

## §范围
- 派单 W560：在分支 `wip/q549-q553-20261129` 新建 3 个互不依赖的纯 JVM Kotlin 包，每包 4 件（Model/Host/Stats/Test），共 12 个新文件；不写其他包、不改既有文件、不做任何 git 写操作、不本地编译、不联网。
- 体例硬约束：纯 Kotlin，`package io.legado.app.core.host.<包名>`；禁 android/androidx/协程/IO/系统钟/随机/日志；三包互不 import，不引用 core/host 其他包；Host 纯状态机 `fun dispatch(ev): XxxState` + `val stats`；Stats 为 data class，`snapshot(): Map<String,Int>` + `companion object { val Empty }`；Test 每包 ≥11 条 `@Test`，禁 `@Ignore` 与占位断言。
- 开工预检（`git ls-files` 只读）：三包原名 `shelfmensula` / `inkbonebrown` / `readingandron` 索引均零跟踪；目录近名层无第三处同名；无需换后缀。
- 工作树既有他人改动未触碰、未提交、未回滚；本机并行线在同一工作区跑 git 操作，本单每写完一包即 `cp -r` 到 `/home/user/host-backup/<包名>/` 兜底。

## §测试框架（org.junit）
- core 模块 `core/build.gradle` 的 `testImplementation` 仅声明 `libs.junit`（junit:junit 4），仓内现存单测均用 `org.junit`；本单 3 个测试文件头固定 `import org.junit.Test` / `import org.junit.Assert.assertEquals` / `import org.junit.Assert.assertTrue` / `import org.junit.Assert.assertFalse`；浮点断言 `assertEquals(期望, 实际, 1e-6f)`，期望在左；未引入任何 `kotlin.test` 符号。

## §文件清单与行数
### 包 A `shelfmensula`（前缀 Shelfmensula；小几搁置平稳）
- `core/src/main/java/io/legado/app/core/host/shelfmensula/ShelfmensulaModel.kt` — 53 行
- `core/src/main/java/io/legado/app/core/host/shelfmensula/ShelfmensulaHost.kt` — 145 行
- `core/src/main/java/io/legado/app/core/host/shelfmensula/ShelfmensulaStats.kt` — 33 行
- `core/src/test/java/io/legado/app/core/host/shelfmensula/ShelfmensulaHostTest.kt` — 183 行（17 条 @Test）

### 包 B `inkbonebrown`（前缀 Inkbonebrown；骨褐沉静）
- `core/src/main/java/io/legado/app/core/host/inkbonebrown/InkbonebrownModel.kt` — 53 行
- `core/src/main/java/io/legado/app/core/host/inkbonebrown/InkbonebrownHost.kt` — 145 行
- `core/src/main/java/io/legado/app/core/host/inkbonebrown/InkbonebrownStats.kt` — 33 行
- `core/src/test/java/io/legado/app/core/host/inkbonebrown/InkbonebrownHostTest.kt` — 183 行（17 条 @Test）

### 包 C `readingandron`（前缀 Readingandron；男宾读厅私密）
- `core/src/main/java/io/legado/app/core/host/readingandron/ReadingandronModel.kt` — 53 行
- `core/src/main/java/io/legado/app/core/host/readingandron/ReadingandronHost.kt` — 133 行
- `core/src/main/java/io/legado/app/core/host/readingandron/ReadingandronStats.kt` — 33 行
- `core/src/test/java/io/legado/app/core/host/readingandron/ReadingandronHostTest.kt` — 184 行（17 条 @Test）

合计：新建 12 件，物理行 1231；测试 51 条（17/17/17）。行数预算只报不拦，不为压行数砍逻辑。

## §判据 ↔ 文件:行号锚点
### 包 A shelfmensula（`ShelfmensulaHost.kt`）
- ① topWidthMm 钳到 [80, 700]：常量 22–23；钳制 80（`v.coerceIn(WIDTH_MIN, WIDTH_MAX)`）。
- ② legSpanMm 钳到 [50, 600]：常量 24–25；钳制 100（`v.coerceIn(LEG_MIN, LEG_MAX)`）。
- ③ stability = min(1, 宽度/700×0.5 + 腿距/600×0.5) 钳 [0,1]：权重 27–28；raw 128；封顶与钳制 129。
- ④ legSpanMm < topWidthMm×0.4f → wobbling：阈值 26；判定 127（`legSpan < width * WOBBLE_RATIO`）。
- ⑤ 同参幂等：SetWidth 76；SetLegs 96；早退不改快照，只计 `idempotentCount`。
- ⑥ 四态穷尽：Empty 初值 36；Empty 分支 112、121；Degraded/Ready 136；Failed 70、90（非有限浮点）。

### 包 B inkbonebrown（`InkbonebrownHost.kt`）
- ① charRatio 钳到 [0,1]：常量 22–23；钳制 80（`v.coerceIn(CHAR_MIN, CHAR_MAX)`）。
- ② glueDensity 钳到 [0,1]：常量 24–25；钳制 100（`v.coerceIn(GLUE_MIN, GLUE_MAX)`）。
- ③ depth = min(1, 骨炭比×0.6 + 胶浓×0.4) 钳 [0,1]：权重 27–28；raw 128；封顶与钳制 129。
- ④ glueDensity < 0.2f → ashy：阈值 26；判定 127（`glueDensity < ASHY_THRESHOLD`）。
- ⑤ 同参幂等：SetChar 76；SetGlue 96。
- ⑥ 四态穷尽：Empty 初值 36；Empty 分支 112、121；Degraded/Ready 136；Failed 70、90（非有限浮点）。

### 包 C readingandron（`ReadingandronHost.kt`）
- ① couches 钳到 [1,12]：常量 23–24；钳制 73（`n.coerceIn(COUCHES_MIN, COUCHES_MAX)`）。
- ② curtains 钳到 [0,12]：常量 25–26；钳制 86（`k.coerceIn(CURTAIN_MIN, CURTAIN_MAX)`）。
- ③ privacy = min(1, (12−席位)/11×0.45 + 帘幕/12×0.55) 钳 [0,1]：权重 27–28；raw 115–116；封顶与钳制 117。
- ④ curtains < couches/2 → disturbed：半数口径 113（`couches.toFloat() / 2f`）；判定 114。
- ⑤ 同参幂等：SetCouches 69；SetCurtains 82。
- ⑥ 四态穷尽：Empty 初值 36；Empty 分支 98、107；Degraded/Ready 124；Failed 预留（纯 Int 入参路径不发出，`invalidCount` 恒 0）。

## §五层查重
- L1 索引层（`git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"`，只读）：三包均空集，rc=0 无命中。
- L2 目录近名层（`ls core/src/main/java/io/legado/app/core/host/ | grep -iE "mensula|bonebrown|andron"`）：仅命中本单三个新目录；近名旧包为 `inkboneash`/`inkboneblack`/`inkbonewhite`、`readingtholos`/`readingpronaos`/`readingcoenatio` 等不同主题，无第三处 mensula/bonebrown/andron 命名。
- L3 跨包引用层（`grep -rnE "host\.shelfmensula|host\.inkbonebrown|host\.readingandron|Shelfmensula|Inkbonebrown|Readingandron|MensulaSpec|BonebrownSpec|AndronSpec" --include=*.kt core/src app/src modules`，排除自包目录）：空集，rc=1；三包互不 import，不被外部引用。
- L4 历史溯源层（`git log --oneline --all -- '*shelfmensula*' '*inkbonebrown*' '*readingandron*'`，只读）：空集；三包名无既往提交。
- L5 报告台账层（`ls docs/ | grep -iE "W560|mensula|bonebrown|andron"`）：见另一并行线 `写码-W560-批单-shelfvolute-inksepia-readingatrium-20261206.md`（不同 trio，三包 shelfvolute2/inksepia2/readingatrium2）；本单报告文件名不与其碰撞；W560 编号双单问题见 §新发现问题。

## §闸门（目录级口径，全仓口径留 CI）
- 闸 1 逐文件纯函数 lint（S1 括号配平 / S2 尾逗号 / S4 模板粘连汉字；自写 `/tmp/w560_s124.py`，仅扫本单 12 件，未跑 `kotlin-syntax-lint.py` 主脚本建表分支）。
  - 末行原文：`PURE-FUNC LINT: PASS（12 个文件）`
  - 末行原文：`PURE_LINT_RC=0 (FILES=12 ERRORS=0)`
- 闸 2 行数预算（`data_scripts/check-line-budget.py` 只传本单 12 件）。
  - 末行原文：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`
- 闸 3 孤儿公开入口（`data_scripts/check-orphan-entries.py --roots` 指三个 main 目录，`--globs` 指三包前缀）。
  - 末行原文：`ORPHAN-ENTRIES: FAIL（扫描声明 18 个，孤儿 18 个）`
  - 说明：本批为「写出尚未接线」阶段，18 个声明（3 Host + 3 Spec + 3 State + 3 Verdict + 3 Stage + 3 Stats）在 `app/src/main` 内暂无调用方；该闸只证明「无静态调用方」，可达性归后续接线层与云端 CI，不判死链路。未加白名单（白名单须写明谁在用，当前确无外部使用方）。
- 闸 4 纯净度扫描（12 件内禁入符号：android/androidx/kotlinx/java.io/java.nio/系统钟/随机/日志/println；自写 `/tmp/w560_purity.py`，并核对包声明与目录逐字一致）。
  - 末行原文：`PURITY-SCAN: DONE（12 件禁入符号命中 0；包声明与目录逐字一致）`
  - 末行原文：`PURITY_RC=0`
- 全仓 `kotlin-syntax-lint.py` 建表分支本单未跑（目录级口径，全仓口径留 CI）；未执行 gradlew/gradle/javac/kotlinc（本地禁编译红线遵守）；同一时刻仅 1 个 python 进程。

## §二阶三阶推演
二阶影响：
- 三包骨架同构（Model 封闭事件 + Host 纯迁移 + Stats 计数快照 + org.junit 断言），后续壳层选型须按包名认准口径：A 几面宽/腿距、B 骨炭比/胶浓、C 席位/帘幕，不可按主题词跨包混用类型。
- 状态机无时钟、无随机、无 IO：同一事件序列在任何机器回放结果一致，单测可重复；Reset 只回滚规格与在态、不清累计统计，便于事后审计全量事件。
- 钳制计数只在成功落定路径记一次；幂等路径不计 `settleCount`，避免成功数虚高污染统计口径。
- A/B 包 Failed 仅由非有限浮点（NaN/±Inf）触发，非法输入不改写既有快照、不记 settleCount，只记 `invalidCount` 并挂 reason；C 包纯 Int 输入无 Failed 入口，Failed 态与 `invalidCount` 为预留口径。

三阶影响：
- 撞名预检若不前移到派单层，执行侧仍需每单 `git ls-files` + 目录近名 + 跨包引用三层兜底；本单三包虽零占用，但 host 子包已 690+，主题词复用概率持续升高。
- 三包阈值（0.4f / 0.2f / 半数）与权重（0.5/0.5、0.6/0.4、0.45/0.55）均为构造内私有常量；后续调口径须同步改常量与对应边界测试，不可在 Host 内隐式改公式。

## §反例边界（≥3）
1. 反例：若把新契约直接并入既有近名包（如旧 `inkbonewhite`、`readingtholos`），`Spec`/`State`/`Stats`/`HostTest` 同包同名重声明无法靠 import 隔离，只能换包或覆盖重写；本单选全新包目录规避。
2. 边界：闸门为严格不等号——A `legSpan == width×0.4f` 不入 wobbling；B `glue == 0.2f` 不入 ashy；C `curtains == couches/2f` 不入 disturbed；测试各有一条临界值断言。
3. 边界：幂等重复事件（同参再发）只增 `idempotentCount`，不增 `settleCount`、不改快照；测试以 `settleCount == 1` 收口。
4. 边界：非有限浮点（NaN/±Inf）走 Failed 收口，不改快照、不计 clamped/settle；A/B 三个非法入口各有断言。
5. 反例：C 包事件集内无「改席位宽/改隔间深」旁路；若后续补该类事件，须同步调整扰扰闸门与 Reset 口径，不能只加分支。

## §认知成本
- 三包结构同构，接手者只需理解一套「事件封闭集合 → Host 纯迁移 → Stats 计数快照 → 单测逐条对判据」骨架；类型名前缀与包名逐字对应（Shelfmensula / Inkbonebrown / Readingandron），无抽象层、无跨包继承。
- 唯一需要台账提醒的点：W560 编号在另一并行线已用于不同 trio（见 §新发现问题），接手者核对批次时须按包名而非编号定位本单。

## §交接
- 三包当前为预接线状态，无生产调用方；接线层落地后由验收单核对功能可达性，孤儿闸 18 条声明不作为死链路结论。
- C 包 `Failed` 态与 `invalidCount` 预留：若后续引入可空或非法入参（如越界语义改为拒绝而非钳制），再补 Failed 路径与对应单测。
- 三包 `snapshot()` 键名稳定（eventTotal/clampedCount/降级计数/idempotentCount/settleCount/invalidCount），供后续观测打点直接接线。
- 备份落点：`/home/user/host-backup/shelfmensula/`、`/home/user/host-backup/inkbonebrown/`、`/home/user/host-backup/readingandron/`（main/test 两子目录）；本报告同份备份至 `/home/user/host-backup/`。

## §未验证项
- 12 件 Model/Host/Stats/Test 均未编译运行：本地红线禁编译，云端 CI 为唯一编译闸。
- 单测断言具体数值（0.5f / 1f / 0.5924242f 等）未经执行核验；判据①–⑥行为仅经静态走查与纯函数 lint。
- 全仓 kotlin-syntax-lint 建表分支、符号起源/可见性等需建表的检查项本单未覆盖，留 CI。
- 未联网；未执行 git add/commit/push/checkout；未修改任何既有文件；未删除 `.git/index.lock`。

## §新发现问题
- [待派单层处置] W560 批次编号在另一并行线已被占用（`写码-W560-批单-shelfvolute-inksepia-readingatrium-20261206.md`，三包 shelfvolute2/inksepia2/readingatrium2），台账存在同号双单风险；建议派单层分配编号时加全局唯一校验，避免回执按编号对账串单。
- [已知口径] core 测试依赖仅 org.junit 4，后续 core 测试不得引入 kotlin.test 断言，否则编译期依赖缺失见红；本单已沿用 org.junit。
- [观测留白] 三包 Host 目前无任何生产调用方，孤儿闸 18 条声明全为预接线状态；接线层落地前，不应据此判断功能可达。
- [口径记录] C 包扰扰阈值采用浮点半数（`couches.toFloat() / 2f`），奇数席位不做整数截断；若派单原意是 Int 整除口径，需回改 `ReadingandronHost.kt` 113 行与临界测试。

域: core/host/{shelfmensula,inkbonebrown,readingandron}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W560 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
