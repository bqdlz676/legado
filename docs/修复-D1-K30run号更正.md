锚点卡：docs/锚点/D1-K30run号更正.md

# 修复-D1 K-30 run 号更正与 46205741917 单测 7 错漏条补登

## 守则回执

- 指纹：docs/机制-子代理必读.md=bb14d074664d；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:24）
- 逐字引用 2：「**编数字**：不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:39）
- 逐字引用 3：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:17）
- 适用条款：grep 回证（每处改动贴 `grep -n` 真实输出，未生效不报完成）；计数现场实测（族条数 / 合计数自己 `grep -c` 重算，不照抄任务书给定数字）；溯源可回源（每条事实标注依据哪份归因件哪一行）；禁 git 写操作（未 add/commit/push/revert/checkout）；禁本地编译（未跑 gradle/gradlew/javac/kotlinc，仅 `python3` 跑既有闸脚本）；一条缺陷一单（只做 K-30 run 号更正与 46205741917 漏条补登，不顺手改问题清单存量状态词债）；写码侧交付不自评验收通过，质量结论以独立验收代理复核为准。
- 监察复核：请监察复核本单 D1-K30run号更正｜产物 docs/修复-D1-K30run号更正.md、docs/锚点/D1-K30run号更正.md｜遗留 K-30 androidTest 零错编译真值待云端 CI 复跑确认、K-33 修复终态取自值守记录未本地复跑、文档索引待生成器刷新、㊷ 存量状态词债另单处理、本单待独立验收代理复核

- HEAD：`c1eb4a91`；日期：2026-12-01（CST）。
- 归属门禁：g80 事故台账自洽门 `data_scripts/check-incident-ledger.py`（C1 编号唯一 / C2 统计句对账 / C3 标题例数 / C4 处置归类覆盖）；配套复跑 g72 计数漂移门 `data_scripts/check-count-drift.py`、回执机检 `data_scripts/check-onboarding.py`。
- 改动对象：`docs/事故清单.md` 四处——K-30 行 run 号更正、顺延补登 K-33 条目、`docs/事故清单.md:100` 统计句数字与算式、`docs/事故清单.md:101` 已闭环归类段回填 K-33。
- 范围边界：只做事实更正与漏条补齐；不删条目、不重写他人处置结论与归类段落；未碰 `app/src`、未碰 `docs/问题清单.md`、未改 `data_scripts/` 任何脚本与基线。

## 一、修前现状（动工前实录）

动工前按任务书先跑三条既有闸脚本，末行实录（改前基线）：

```
$ python3 data_scripts/check-incident-ledger.py
  实测条数：K 族 28 / A 族 11 / S 族 8 / D 族 19 / 合计 66
INCIDENT-LEDGER: PASS（编号唯一 / 统计句与实测一致 / 标题例数一致 / 处置归类全覆盖）
rc=0

$ python3 data_scripts/check-count-drift.py
COUNT-DRIFT: PASS
rc=0

$ python3 data_scripts/check-onboarding.py
ONBOARD: PASS（14 份报告；样板已接通四份必读）
rc=0
```

台账开工前实测计数：`grep -cE "^- \*\*K-[0-9]+\*\*" docs/事故清单.md` = 28；A = 11；S = 8；D = 19；四族合计 66。

## 二、事实核查（先核实，再动手）

### 2.1 run `46205741917`：单测 UnitTestKotlin 编译错 7 条

- 归因件 `docs/归档-治理/CI归因-46205741917.md:14` 记「编译错：7 条」「单测失败：0 条」；`:24`/`:25` 两条命中为 `RegistryEntityProviderTest.kt:161:48` / `:162:48` `Unresolved reference 'query' on receiver of type 'String'`；任务链 `:23`/`:27`/`:28`/`:29` 为 `:app:compileAppDebugUnitTestKotlin`（单测编译闸，非 androidTest 闸）。
- 该 run commit `2d887efa`（`docs/归档-治理/CI归因-46205741917.md:6`），标题「test(D16): 后土双挂候选守护断言……」。
- 修复落库：commit `af58a425`「fix(D16): 后土候选测试 candidates 为 List<String>，改 startsWith/contains 修 Rhino 编译红」；CI 终态 Verify run `46206302423` 三车道全绿，见 `docs/值守-D16甲案CI与门禁.md:59`（2d 红单段）与 `docs/值守-D16甲案CI与门禁.md:76`（af58 终态段）。

### 2.2 run `46466152762`：androidTest 393 错基线

- `docs/修复-Q-776-androidTest编译归零.md:24` 记：按 wip 分支拉取最近 run `46466152762`（sha `e44c83d`，2026-11-30T16:48:39Z）日志，扫描 `androidtest-compile` job 分步日志，`e:` 行去重合计 **393**，出错文件 8 个。
- 处置链：Q-776 按类处置 8 个 androidTest 文件（2 整删 6 方法级摘除，commit `94c75444`）；`docs/归档-治理/反思-Q776-androidTest编译归零.md:21` 仍记「零错结论未由 CI 证实」，运行期通过性未验证。

### 2.3 错配归属时点与漏条核查

- 归属时点自证：`git show HEAD:docs/事故清单.md` 中 K-30 即挂 `46205741917`，run 号错配是 HEAD 历史遗留，非本单引入（旁证 `docs/验收-复核-N05-g80归类.md:83`）。
- 漏条核查（台账内 grep）：`46205741917` 在 `docs/事故清单.md` 仅 K-30 一处；`RegistryEntityProviderTest` 在台账零命中；该 7 条单测编译错在 K 族无独立条目（旁证 `docs/验收-复核-N05-g80归类.md:83`：K-28 为另一 run `46295265424` 的 UnitTest 编译错，非本条）。
- 既有编号：K 族在册 K-01~K-21、K-26~K-32，顺延下一空号为 **K-33**；不插号、不改既有编号。

## 三、台账改动（逐处 before/after + grep 回证）

### 3.1 K-30 run 号更正（`docs/事故清单.md:116`）

- before：`- **K-30** run \`46205741917\`（conclusion=failure）· 存量：androidTest 编译闸 393 错 + 静态闸 · 处置：Q-776 按类处置 8 个 androidTest 文件（2 整删 6 方法级摘除，\`94c75444\`），Q-776 后该闸转绿 · 状态 ✅`
- after：`- **K-30** run \`46466152762\`（commit \`e44c83d\`，conclusion=failure）· 存量：androidTest 编译闸 393 错 + 静态闸 · 处置：Q-776 按类处置 8 个 androidTest 文件（2 整删 6 方法级摘除，\`94c75444\`），Q-776 后该闸转绿 · 状态 ✅（原记 \`46205741917\` 实为单测编译错 7 条，2026-12-01 更正）`
- 处置结论未动：Q-776、`94c75444`、2 整删 6 方法级摘除、✅ 状态与归类段落均保留原文；原号 `46205741917` 以括注形式留档可追溯。

### 3.2 漏条补登 K-33（`docs/事故清单.md:119`，紧随 K-32）

条目全文（照 K 族既有体例：run/commit、根因、处置、证据、状态）：

```
- **K-33** 2026-11-29 · 单测编译红 · run `46205741917`（`2d887efa`，failure，`compileAppDebugUnitTestKotlin` 编译错 7 条：`RegistryEntityProviderTest.kt:161:48/162:48 Unresolved reference 'query'`，单测失败 0） · 根因：契约 `candidates` 类型为裸串 `List<String>`，新断言误按候选对象字段写 `it.query`，String 接收器上不存在 `query` 属性 · 处置：commit `af58a425` 去 `.query`，改 `it.startsWith("社神")` / `it.contains("后土")`；CI 终态 Verify run `46206302423` 三车道全绿 · 证据 `docs/归档-治理/CI归因-46205741917.md`、`docs/值守-D16甲案CI与门禁.md:59` · 状态 ✅
```

状态判定依据：7 条编译错已由 `af58a425` 消除，`docs/值守-D16甲案CI与门禁.md:76` 记 Verify/Screenshot/Package 三车道全 `success`，按既有「修完且 CI 终态全绿」口径标 ✅（不替后续 CI 复跑背书，见遗留 1、2）。

### 3.3 统计句对账（`docs/事故清单.md:100`）

- 实测：补登 K-33 后 `grep -cE "^- \*\*K-[0-9]+\*\*" docs/事故清单.md` = 29；A = 11；S = 8；D = 19；四族合计 67。
- 行内数字与算式回改：K 族 28→29、合计 66→67、算式 `28+11+8+19`→`29+11+8+19`；A/S/D 三族与行内历史注记未动。

### 3.4 归类段回填（`docs/事故清单.md:101`）

- K-33 状态 ✅，按 C4 口径回填「已闭环 ✅」段：段内编号追加 `K-33`，其余编号与机制化段、未闭环段一字未动。

### 3.5 grep 回证（改后实录）

```
$ grep -n "46466152762\|46205741917\|2026-12-01 更正" docs/事故清单.md
116:- **K-30** run `46466152762`（commit `e44c83d`，conclusion=failure）· 存量：androidTest 编译闸 393 错 + 静态闸 · 处置：Q-776 按类处置 8 个 androidTest 文件（2 整删 6 方法级摘除，`94c75444`），Q-776 后该闸转绿 · 状态 ✅（原记 `46205741917` 实为单测编译错 7 条，2026-12-01 更正）
119:- **K-33** 2026-11-29 · 单测编译红 · run `46205741917`（`2d887efa`，failure，`compileAppDebugUnitTestKotlin` 编译错 7 条：`RegistryEntityProviderTest.kt:161:48/162:48 Unresolved reference 'query'`，单测失败 0） · 根因：契约 `candidates` 类型为裸串 `List<String>`，新断言误按候选对象字段写 `it.query`，String 接收器上不存在 `query` 属性 · 处置：commit `af58a425` 去 `.query`，改 `it.startsWith("社神")` / `it.contains("后土")`；CI 终态 Verify run `46206302423` 三车道全绿 · 证据 `docs/归档-治理/CI归因-46205741917.md`、`docs/值守-D16甲案CI与门禁.md:59` · 状态 ✅

$ grep -n "K-33" docs/事故清单.md
101:- 已闭环 ✅：K-01~K-08、K-11、K-16~K-19、K-26~K-29、K-30、K-31、K-33、D-04、D-06、D-07、S-01、S-07。
119:- **K-33** 2026-11-29 · 单测编译红 · run `46205741917` …… 状态 ✅

$ grep -n "K 族 29\|合计 67\|29+11+8+19" docs/事故清单.md
100:- 逐条计数（**2026-12-01 按 `grep -c` 实测改正**……）：K 族 29 条……逐条合计 67 条（29+11+8+19，……）。
```

## 四、改后闸复跑（末行与 rc）

```
$ python3 data_scripts/check-incident-ledger.py
  实测条数：K 族 29 / A 族 11 / S 族 8 / D 族 19 / 合计 67
INCIDENT-LEDGER: PASS（编号唯一 / 统计句与实测一致 / 标题例数一致 / 处置归类全覆盖）
rc=0

$ python3 data_scripts/check-count-drift.py
COUNT-DRIFT: PASS
rc=0

$ python3 data_scripts/check-onboarding.py
ONBOARD: PASS（16 份报告；样板已接通四份必读）
rc=0
```

- g80 闸四条判据复跑全过：C1 编号唯一（K-33 无重号）；C2 统计句与实测 29/11/8/19/67 一致；C3 A 族标题例数未变；C4 K-33 已入已闭环段，三段归类全覆盖。
- g72 计数漂移门不扫事故台账，本单计数改动不派生新漂移，复跑仍 PASS。

## 五、二阶 / 三阶影响与边界

- **直接效果**：K-30 条目 run 号锚定到真实的 393 错基线 `46466152762`；46205741917 的 7 条单测编译错由 K-33 独立登记，台账内两 run 各归其条，下游回查不再误取证据链。
- **连带影响排查**：
  - C4 归类段是纯编号清单，追加 `K-33` 不改动任何条目行；`RANGE_RE` 区间解析只在归类段内生效，不波及条目区（闸脚本 `data_scripts/check-incident-ledger.py:39` 条目正则与 `:84-98` C4 判定）。
  - 台账被多条闸解析：㊷ 闸只读 `docs/问题清单.md`；g72 计数漂移闸扫规则类文档；本单改动不向这两条闸派生新判红。
  - 统计句现行登记只在 `docs/事故清单.md:100` 一处；其余历史验收报告里的旧计数属留档快照，本单不回改他单历史记录。
- **空数据 / 断网边界**：本单事实依据全部为仓内归因件、值守记录与 git 历史，不依赖在线服务；无网络断开场景。

## 六、自查反例（改坏推演）

- **反例 1：若把 K-30 的 run 号直接换成 46466152762 却不留原号**——后人对照旧归档件 `CI归因-46205741917.md` 会找不到编号出处，溯源链断裂；故按任务书在同句括注「原记 `46205741917`……2026-12-01 更正」保留原号可追溯。
- **反例 2：若漏条补登插号到 K-22~K-25 空档**——既有验收报告与锚点卡按 K-01~21、K-26~32 枚举编号，插号会打乱历史引用；故顺延取 K-33，不动既有编号。
- **反例 3：若只补条目、不回填归类段与统计句**——g80 C4 会判 K-33 未归类，C2 会判 K 族写 28 实测 29、合计写 66 实测 67，闸持续判红；故条目、`docs/事故清单.md:100` 统计句、`docs/事故清单.md:101` 归类段三处同批改后复跑。
- **反例 4：若把 K-33 状态直接标 ⚠ 待验证**——`af58a425` 修法落库且值守记录三车道全绿，标未闭环与既有「修完即入已闭环」口径（K-16~K-19 先例）不符；但编译真值仍以 CI 复跑为准，若后续复跑编译红，K-33 与 K-30 一并从已闭环段回退。
- **反例 5：若顺手改 `docs/问题清单.md` 的存量状态词债**——越出一条缺陷一单边界；该闸只读问题清单、与事故台账无关，44 条状态词违规与 2 条脱钩属各业务单回写债，另单处理。

## 七、遗留（单列）

1. K-30 androidTest 零错的云端 CI 复跑结论仍待确认：`docs/归档-治理/反思-Q776-androidTest编译归零.md:21` 与 `docs/修复-Q-776-androidTest编译归零.md` §七 均记编译真值待 CI；本单只更正 run 号，不替该闸复跑背书。
2. K-33 的 7 错修复终态取自 `docs/值守-D16甲案CI与门禁.md:76` 值守记录（Verify `46206302423` 三车道全绿）；本环境禁本地编译，未复跑 JVM 单测，若后续复红需回退归类。
3. 文档索引 `docs/索引-文档.md` 为生成器 `GEN:START…END` 区间，本单两份产物的索引条目留待 `docs-index.py --write` 收口时刷新；本单未手改索引人工区。
4. ㊷ 闸存量：报告脱钩 2 条、状态词违规 44 条，属各业务单回写债，另单处理，本单未修。
5. 本单为写码侧交付，未自评验收通过；归类正确性与计数口径以独立验收代理复核为准。未做 git add / commit / push；未跑 gradle / gradlew / javac / kotlinc。

## 未验证项

- 未编译、未跑 JVM 单测、未跑仪器测试；K-30 androidTest 与 K-33 单测的编译/运行真值均以云端 CI 复跑结论为准。
- 本单未逐行复核 Q-776 八个 androidTest 文件的摘除完整性；该处置链事实以 `docs/修复-Q-776-androidTest编译归零.md` 及其验收复核为准。
