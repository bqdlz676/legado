# 写码 W618 批单：shelfabacus9 / inkchromeoxide6 / readingpinax6

- 交付日期：2026-12-08
- 形态：纯 JVM 状态机包，三包各 Model / Host / Stats / Test 四件，共 12 个代码文件 + 本报告
- 约束遵守：禁本地编译（未跑 gradlew / gradle / javac / kotlinc），未执行任何 git 命令，未做整仓扫描

## 一、三包判据全文

### A 包 shelfabacus9（PieceRailModel / PieceRailHost / PieceRailStats）

- 字段：`rail: Int` 域 [0, 16]；`bead: Int` 域 [0, 24]。
- 珠位归一化：`piece(bead) = bead / 16.0`（bead <= 12）；否则 `0.75 + (bead - 12) / 12.0 * 0.25`。
- 综合分：`score = round(5000.0 * rail / 16.0 + 5000.0 * piece(bead))`。
- 快照键：`railMilli`（rail 满量程归一化乘 10000 取整）、`beadPieceMilli`（round(piece * 10000)）、`scoreMilli`。

### B 包 inkchromeoxide6（ChromeBodyModel / ChromeBodyHost / ChromeBodyStats）

- 字段：`chrome: Int` 域 [0, 10]；`body: Int` 域 [0, 5]。
- 综合分：`score = round(10000.0 * (0.55 * chrome / 10.0 + 0.45 * body / 5.0))`。
- 快照键：`chromeMilli`、`bodyMilli`、`scoreMilli`。

### C 包 readingpinax6（SlipStepModel / SlipStepHost / SlipStepStats）

- 字段：`slips: Int` 域 [0, 36]；`gap: Int` 域 [0, 10]。
- 间距归一化：`stepGap(g) = g / 6.0 * 0.6`（g <= 6）；否则 `0.6 + (g - 6) / 4.0 * 0.4`。
- 综合分：`score = round(10000.0 * (0.6 * slips / 36.0 + 0.4 * stepGap(gap)))`。
- 快照键：`slipsMilli`、`gapStepMilli`（round(stepGap * 10000)）、`scoreMilli`。

## 二、四闸命令与输出

自检脚本：`/tmp/w618_check.py`，只接收 12 个显式文件路径，脚本内无 glob、无整树扫描。

执行命令（按 main 三件 + test 一件逐包排列）：

```
python3 /tmp/w618_check.py \
  …/host/shelfabacus9/Model.kt …/host/shelfabacus9/Host.kt …/host/shelfabacus9/Stats.kt …/test/…/shelfabacus9/PieceRailHostTest.kt \
  …/host/inkchromeoxide6/Model.kt …/host/inkchromeoxide6/Host.kt …/host/inkchromeoxide6/Stats.kt …/test/…/inkchromeoxide6/ChromeBodyHostTest.kt \
  …/host/readingpinax6/Model.kt …/host/readingpinax6/Host.kt …/host/readingpinax6/Stats.kt …/test/…/readingpinax6/SlipStepHostTest.kt
```

闸口结果（末次运行原文）：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54
  shelfabacus9 @Test: 18
  inkchromeoxide6 @Test: 18
  readingpinax6 @Test: 18
test_class_match: checked
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
const_val_anywhere: 0
GATE: PASS（四闸全过）
```

闸口口径说明：

- forbidden_import：不允许 `android` / `androidx` / `java.io` / `java.nio` 导入。
- forbidden_body_token：不允许 `println`、`Random`、系统时钟、`Date` 等平台/副作用入口。
- cross_host_import / app_pkg_import：三包互不 import，也不 import `io.legado.app` 下任何其它 host 包。
- ignore_total：`@Ignore` 计数须为 0。
- placeholder_assertions：不得出现 `any()`、`assertTrue(true)`、`assertFalse(true)` 之类占位断言。
- handwritten_override：Stats 为 data class，不手写 `copy/equals/hashCode/toString`。
- minByOrNull_pair：`minByOrNull` 的 lambda 不得返回 `Pair`（本单未使用该算子，计数 0）。
- Reset_paren：`Reset` 为 object 单例，事件引用不得带括号（`.Reset()` 计数 0）。
- const_val_anywhere：类体内禁止 `const val`；本单成员常量全部写成 `private val`，companion 内只留 `val Empty`，无顶层常量。

## 三、五层查重结论

1. 包结构层：三包目录名、包名、Model/Host/Stats/Test 类名逐字按单登记，包名互不相同，无重名包、无同名类。
2. 字段判据层：A 的 rail/bead、B 的 chrome/body、C 的 slips/gap 各自独立；跨包无同名字段被复用或混淆。
3. 公式分值层：三段归一化口径独立实现，无共享常量、无共享工具函数；权重系数（0.55/0.45、0.6/0.4）各自写在本包 Host 内。
4. 快照键层：除通用的 `scoreMilli` 外，A 用 `railMilli/beadPieceMilli`，B 用 `chromeMilli/bodyMilli`，C 用 `slipsMilli/gapStepMilli`，键名不串用。
5. 测试断言层：测试方法前缀分包为 `ar9` / `ic6` / `rp6`；每条断言使用真实期望值，无跨包复制粘贴，无占位断言、无 `@Ignore`。

结论：五个层位均未发现重复定义、跨包耦合或命名冲突。

## 四、54 条测试清单

### A 包 PieceRailHostTest（18 条）

1. `ar9 empty state score zero and keys` — 空态 score 0.0、scoreMilli 0、eventTotal 0、快照键序正确。
2. `ar9 fit normal baseline eight twelve six two five zero` — Fit(8,12)，基准 6250，无钳制。
3. `ar9 shift rail normal increases rail` — ShiftRail 增量作用于 rail。
4. `ar9 shift bead normal increases bead` — ShiftBead 增量作用于 bead。
5. `ar9 clamp upper bounds` — 上界钳制 rail 16、bead 24，各计一次钳制。
6. `ar9 clamp lower bounds` — 下界钳制回 0，各计一次钳制。
7. `ar9 idempotent zero delta shift rail` — 零增量幂等，success 不加。
8. `ar9 baseline max sixteen twenty four ten thousand` — 满值 (16,24)=10000，三个毫值均 10000。
9. `ar9 baseline bead second segment eight eighteen six eight seven five` — 第二段 (8,18)=6875，beadPieceMilli 8750。
10. `ar9 baseline zero zero` — (0,0)=0，空态 Fit 算幂等。
11. `ar9 baseline sixteen zero five thousand` — (16,0)=5000，beadPieceMilli 0。
12. `ar9 baseline twelve twelve seven five zero zero` — (12,12)=7500，railMilli 7500。
13. `ar9 snapshot milli values eight twelve` — 逐条校验 railMilli 5000、beadPieceMilli 7500、scoreMilli 6250。
14. `ar9 fit negative clamped to lower bound` — 负入参钳到下界，两字段各计一次钳制，不拒绝不抛异常。
15. `ar9 multi event final state and score` — 8/4 → ShiftRail8 → ShiftBead8 = 16/12，score 8750。
16. `ar9 invariant event total equals breakdown` — eventTotal == success + idempotent。
17. `ar9 reset restores empty` — Reset 回到全零 Model。
18. `ar9 reset on empty is idempotent` — 空态 Reset 算幂等。

### B 包 ChromeBodyHostTest（18 条）

1. `ic6 empty state score zero and keys` — 空态 score 0.0、scoreMilli 0、eventTotal 0、快照键序正确。
2. `ic6 fit normal baseline six four six nine zero zero` — Fit(6,4)，基准 6900，无钳制。
3. `ic6 shift chrome normal increases chrome` — ShiftChrome 增量作用于 chrome。
4. `ic6 shift body normal increases body` — ShiftBody 增量作用于 body。
5. `ic6 clamp upper bounds` — 上界钳制 chrome 10、body 5，各计一次钳制。
6. `ic6 clamp lower bounds` — 下界钳制回 0，各计一次钳制。
7. `ic6 idempotent zero delta shift chrome` — 零增量幂等，success 不加。
8. `ic6 baseline max ten five ten thousand` — 满值 (10,5)=10000，两个毫值均 10000。
9. `ic6 baseline two one two zero zero zero` — (2,1)=2000，chromeMilli/bodyMilli 均 2000。
10. `ic6 baseline zero zero` — (0,0)=0，空态 Fit 算幂等。
11. `ic6 baseline ten zero five five zero zero` — (10,0)=5500，bodyMilli 0。
12. `ic6 baseline five five seven two five zero` — (5,5)=7250，chromeMilli 5000、bodyMilli 10000。
13. `ic6 snapshot milli values six four` — 逐条校验 chromeMilli 6000、bodyMilli 8000、scoreMilli 6900。
14. `ic6 fit negative clamped to lower bound` — 负入参钳到下界，两字段各计一次钳制。
15. `ic6 multi event final state and score` — 6/2 → ShiftChrome4 → ShiftBody3 = 10/5，score 10000。
16. `ic6 invariant event total equals breakdown` — eventTotal == success + idempotent。
17. `ic6 reset restores empty` — Reset 回到全零 Model。
18. `ic6 reset on empty is idempotent` — 空态 Reset 算幂等。

### C 包 SlipStepHostTest（18 条）

1. `rp6 empty state score zero and keys` — 空态 score 0.0、scoreMilli 0、eventTotal 0、快照键序正确。
2. `rp6 fit normal baseline eighteen six five four zero zero` — Fit(18,6)，基准 5400，无钳制。
3. `rp6 shift slips normal increases slips` — ShiftSlips 增量作用于 slips。
4. `rp6 shift gap normal increases gap` — ShiftGap 增量作用于 gap。
5. `rp6 clamp upper bounds` — 上界钳制 slips 36、gap 10，各计一次钳制。
6. `rp6 clamp lower bounds` — 下界钳制回 0，各计一次钳制。
7. `rp6 idempotent zero delta shift slips` — 零增量幂等，success 不加。
8. `rp6 baseline max thirty six ten ten thousand` — 满值 (36,10)=10000，两个毫值均 10000。
9. `rp6 baseline gap second segment twenty four eight seven two zero zero` — 第二段 (24,8)=7200，gapStepMilli 8000。
10. `rp6 baseline zero three one two zero zero` — (0,3)=1200，slipsMilli 0、gapStepMilli 3000。
11. `rp6 baseline twelve zero two zero zero zero` — (12,0)=2000，slipsMilli 3333、gapStepMilli 0。
12. `rp6 baseline thirty four six six zero zero` — (30,4)=6600，slipsMilli 8333、gapStepMilli 4000。
13. `rp6 snapshot milli values twenty four eight` — 逐条校验 slipsMilli 6667、gapStepMilli 8000、scoreMilli 7200。
14. `rp6 fit negative clamped to lower bound` — 负入参钳到下界，两字段各计一次钳制。
15. `rp6 multi event final state and score` — 12/2 → ShiftSlips24 → ShiftGap8 = 36/10，score 10000。
16. `rp6 invariant event total equals breakdown` — eventTotal == success + idempotent。
17. `rp6 reset restores empty` — Reset 回到全零 Model。
18. `rp6 reset on empty is idempotent` — 空态 Reset 算幂等。

## 五、基准复算表

复算口径：Python 按 half-up 取整（`floor(x + 0.5)`），与 Kotlin `kotlin.math.round` 对齐；复算结果与规格基准逐条比对，测试源内同时命中对应期望值字面量。

| 包 | 入参 | 规格基准 | 复算值 | 比对 |
| --- | --- | --- | --- | --- |
| A shelfabacus9 | (8, 12) | 6250 | 6250 | 一致 |
| A shelfabacus9 | (16, 24) | 10000 | 10000 | 一致 |
| A shelfabacus9 | (8, 18) | 6875 | 6875 | 一致 |
| A shelfabacus9 | (0, 0) | 0 | 0 | 一致 |
| A shelfabacus9 | (16, 0) | 5000 | 5000 | 一致 |
| A shelfabacus9 | (12, 12) | 7500 | 7500 | 一致 |
| B inkchromeoxide6 | (10, 5) | 10000 | 10000 | 一致 |
| B inkchromeoxide6 | (6, 4) | 6900 | 6900 | 一致 |
| B inkchromeoxide6 | (2, 1) | 2000 | 2000 | 一致 |
| B inkchromeoxide6 | (0, 0) | 0 | 0 | 一致 |
| B inkchromeoxide6 | (10, 0) | 5500 | 5500 | 一致 |
| B inkchromeoxide6 | (5, 5) | 7250 | 7250 | 一致 |
| C readingpinax6 | (36, 10) | 10000 | 10000 | 一致 |
| C readingpinax6 | (18, 6) | 5400 | 5400 | 一致 |
| C readingpinax6 | (24, 8) | 7200 | 7200 | 一致 |
| C readingpinax6 | (0, 3) | 1200 | 1200 | 一致 |
| C readingpinax6 | (12, 0) | 2000 | 2000 | 一致 |
| C readingpinax6 | (30, 4) | 6600 | 6600 | 一致 |

本单复算与规格基准无差异；若后续 CI 复算出现分歧，以公式为准并回查取整口径。

## 六、边界与 clamp 口径

- 越界入参（含负值）一律 `coerceIn` 钳到本包域内，不抛异常、不留空分支；本单没有「拒绝路径」，模板里的 `rejectedCount` 在本批三包中不再保留。
- 钳制计数按字段分别累加：A 为 `railClampCount` / `beadClampCount`，B 为 `chromeClampCount` / `bodyClampCount`，C 为 `slipsClampCount` / `gapClampCount`；一次事件中某字段被钳一次即记一次，一次事件至多给该字段记一次。
- 增量路径（Shift*）先把当前值与增量相加，再对结果钳制；只记录最终结果是否越界，不记录叠加中间过程。
- 归一化后状态与之前完全相等且无钳制，记 `idempotentCount`；产生状态变化记 `successCount`；`eventTotal` 对每一条进入状态机的事件先 +1。
- Reset 为 object 单例；空态 Reset 仍记幂等，不记 success。
- 浮点字面量一律带小数点（如 `0.0`、`16.0`）；Int 与 Double 混算处通过 `toDouble()` / `toInt()` 显式转换。

## 七、与模板的差异说明

模板参照：`shelfmeniscus5` 的 Model / Host / Stats / Test 四件，只沿用其结构、注释风格与类命名关系，字段与判据全部换成本单内容。

1. 入参口径：模板 Fit 对负值走拒绝路径并累加 `rejectedCount`；本单按硬约束第 5 条改为负入参同样钳到下界，不再设拒绝计数。
2. 统计字段：模板 Stats 含 `rejectedCount`、`broadCount`、`steepCount` 等 flag 计数；本批三包无派生布尔 flag，Stats 只保留 `eventTotal`、两个字段钳制计数、`idempotentCount`、`successCount`。
3. 快照内容：模板快照携带原始字段与两个 flag 的 0/1；本批快照只携带归一化毫值（两个字段毫值 + `scoreMilli`），不再回灌原始 Int 字段。
4. 常量写法：模板成员常量即为类体内 `private val`；本单保持同一写法，companion object 内只放 `val Empty`，未引入任何 `const val`。
5. 事件命名：模板为 `Fit / Widen / Raise / Reset`；本批按字段语义改为 `Fit / Shift<字段> / Reset`，sealed 穷尽与 object 单例结构不变。

## 八、遗留风险

- 未本地编译：Kotlin 语法、类型推断与 JVM 行为以云端 CI 红绿为准，本单不自称编译通过。
- 取整边界：基准用例未落在 `.5` 半进位歧义点；若后续新增用例处于整数临界，需再核对 half-up 与银行家取整的差异。
- 浮点求和顺序：Host 内加权求和顺序按公式书写顺序实现，未在本地与 JVM 严格浮点精度逐位比对；极端分值可能存在 1 以内的毫值抖动。
- 增量越界只记最终钳制，不回溯增量幅度；若后续需要审计「被截掉多少」，需另加记录口径。
- 维护回灌风险：后续改动不得在三包内引入时钟、随机、打印或 `io.legado.app` 跨包依赖，否则破坏纯 JVM 与隔离口径。

---

域: core/host 三包纯 JVM 状态机（shelfabacus9、inkchromeoxide6、readingpinax6）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
