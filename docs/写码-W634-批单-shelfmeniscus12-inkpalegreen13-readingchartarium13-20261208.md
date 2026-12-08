# W634 批单交付报告：shelfmeniscus12 / inkpalegreen13 / readingchartarium13

- 日期：2026-12-08
- 性质：纯 JVM core/host 状态机包，Kotlin，三包内自洽，互不 import
- 机制：饱和统计（边界样本计饱和，得分随饱和计数线性下降并截零）

## 一、判据全文

### 1.1 通用机制（三包一致）

- 每次 push 先按钳后字段值计算 `sampleMilli`。
- 当 `sampleMilli == 0` 或 `sampleMilli == 10000` 时，`satCount + 1`；两端边界同属样本贴边，中间值不计。
- `scoreMilli = max(0, 10000 - satCount * 1000)`：随饱和计数线性下降，低于 0 截到 0。
- `Reset` 事件把 `satCount` 与 `score` 一并归零；Reset 本身不再额外计一次饱和。
- 越界入参一律 `coerceIn` 钳到域内，累加 `<字段>ClampCount`，样本用钳后值计算。

### 1.2 A 包 shelfmeniscus12

- 类：`SpanSaturationModel` / `SpanSaturationHost` / `SpanSaturationStats`
- 字段：`span: Int`，有效区间 `[0, 20]`
- 样本公式：`sampleMilli = round(10000.0 * span / 20.0)`（分母 20，`span=20` 得 10000）
- 快照键：`"sampleMilli"`、`"satCount"`、`"scoreMilli"`

### 1.3 B 包 inkpalegreen13

- 类：`ChalkSaturationModel` / `ChalkSaturationHost` / `ChalkSaturationStats`
- 字段：`chalk: Int`，有效区间 `[0, 10]`
- 样本公式：`sampleMilli = chalk * 1000`
- 快照键：`"sampleMilli"`、`"satCount"`、`"scoreMilli"`

### 1.4 C 包 readingchartarium13

- 类：`SheetSaturationModel` / `SheetSaturationHost` / `SheetSaturationStats`
- 字段：`sheets: Int`，有效区间 `[0, 40]`
- 样本公式：`sampleMilli = sheets * 250`（`sheets=40` 得 10000）
- 快照键：`"sampleMilli"`、`"satCount"`、`"scoreMilli"`

### 1.5 硬约束

纯 JVM：禁 android/androidx/java.io/java.nio、系统时钟、Random、println；三包互不 import，不引用其它 host 包。Stats 为 data class，禁手写 copy/equals/hashCode/toString。companion object 只放 `val Empty`；类体禁 `const val`，成员常量一律 `private val`；顶层常量用 `private const val`。Double 字面量带小数点；when 多语句加花括号；Int/Long 显式转换；不用 `StringBuilder(Char)`、不用 `IntRange.end`；`minByOrNull` lambda 不返回 Pair。

## 二、四闸输出

自检脚本：`/tmp/w634_check.py`，接收 12 个显式路径（无 glob、无整树扫描）。实际运行末段输出如下：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54
  per-package shelfmeniscus12: 18
  per-package inkpalegreen13: 18
  per-package readingchartarium13: 18
test_class_match: True
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
gate1 forbidden: 0
gate2 cross/app import: 0
gate3 tests/ignore/placeholder/class: 0
gate4 override/minby/reset: 0
GATE: PASS（四闸全过）
```

四闸对应：
- 闸一（forbidden）：禁入 import 与类体违禁令牌均为 0。
- 闸二（cross/app import）：跨 host 包与跨 app 包引用均为 0。
- 闸三（测试健全）：无 `@Ignore`、无占位断言、测试总数 54、每包 18、测试类名与 Host 逐字对应。
- 闸四（手写重写/API 误用）：无手写 override、无 `minByOrNull` 返回 Pair、无 `Reset()` 带括号调用。

## 三、五层查重

按包名、类名、文件名、快照键、测试方法名五层，与模板 `shelfmeniscus5` 及既有 host 包比对，结论如下：

1. 包名层：`shelfmeniscus12`、`inkpalegreen13`、`readingchartarium13` 三个目录名互不重复，亦不与模板 `shelfmeniscus5` 撞名。
2. 类名层：`SpanSaturation*`、`ChalkSaturation*`、`SheetSaturation*` 前缀分离，Model/Host/Stats 三件类名一一对应，无同名异义。
3. 文件名层：三个 main 包各 `Model.kt/Host.kt/Stats.kt`，测试文件名与 Host 类名逐字对应（`SpanSaturationHostTest.kt` 等）。
4. 快照键层：三包快照键统一为 `sampleMilli / satCount / scoreMilli`；统计快照键为 `eventTotal / successCount / idempotentCount / <字段>ClampCount`，无键名冲突。
5. 测试方法名层：方法前缀分 `sm12`、`pg13`、`rc13`，避免跨包报告串名；方法体互不复制粘贴，期望值按各包公式独立计算。

## 四、54 条测试清单

### 4.1 shelfmeniscus12（SpanSaturationHostTest，18 条）

1. `sm12 empty state sample zero sat zero score full`
2. `sm12 fit middle non boundary no saturation`
3. `sm12 shift normal increases span`
4. `sm12 shift negative decreases span`
5. `sm12 clamp upper bound counts saturation`
6. `sm12 clamp lower bound counts saturation`
7. `sm12 first sample at full counts saturation once`
8. `sm12 drop to zero counts second saturation`
9. `sm12 middle sample does not count`
10. `sm12 score linear decrease with saturation`
11. `sm12 score clamps to zero after ten saturations`
12. `sm12 reset zeroes sat count and score`
13. `sm12 baseline sequence matches authoritative tuples`
14. `sm12 clamp upper sample from clamped value`
15. `sm12 clamp down to zero counts saturation`
16. `sm12 invariant event total equals breakdown`
17. `sm12 snapshot keys and state equality`
18. `sm12 multi event final state and sample`

### 4.2 inkpalegreen13（ChalkSaturationHostTest，18 条）

1. `pg13 empty state sample zero sat zero score full`
2. `pg13 fit middle non boundary no saturation`
3. `pg13 shift normal increases chalk`
4. `pg13 shift negative decreases chalk`
5. `pg13 clamp upper bound counts saturation`
6. `pg13 clamp lower bound counts saturation`
7. `pg13 first sample at full counts saturation once`
8. `pg13 drop to zero counts second saturation`
9. `pg13 middle sample does not count`
10. `pg13 score linear decrease with saturation`
11. `pg13 score clamps to zero after ten saturations`
12. `pg13 reset zeroes sat count and score`
13. `pg13 baseline sequence matches authoritative tuples`
14. `pg13 clamp upper sample from clamped value`
15. `pg13 clamp down to zero counts saturation`
16. `pg13 invariant event total equals breakdown`
17. `pg13 snapshot keys and state equality`
18. `pg13 multi event final state and sample`

### 4.3 readingchartarium13（SheetSaturationHostTest，18 条）

1. `rc13 empty state sample zero sat zero score full`
2. `rc13 fit middle non boundary no saturation`
3. `rc13 shift normal increases sheets`
4. `rc13 shift negative decreases sheets`
5. `rc13 clamp upper bound counts saturation`
6. `rc13 clamp lower bound counts saturation`
7. `rc13 first sample at full counts saturation once`
8. `rc13 drop to zero counts second saturation`
9. `rc13 middle sample does not count`
10. `rc13 score linear decrease with saturation`
11. `rc13 score clamps to zero after ten saturations`
12. `rc13 reset zeroes sat count and score`
13. `rc13 baseline sequence matches authoritative tuples`
14. `rc13 clamp upper sample from clamped value`
15. `rc13 clamp down to zero counts saturation`
16. `rc13 invariant event total equals breakdown`
17. `rc13 snapshot keys and state equality`
18. `rc13 multi event final state and sample`

## 五、基准复算表（satCount 与 score 演化）

复算口径：每步先算钳后样本；样本等于 0 或 10000 才累加 `satCount`；`scoreMilli = max(0, 10000 - satCount*1000)`。下表三元组即权威基准 `(sampleMilli, satCount, scoreMilli)`。

### 5.1 A 包 shelfmeniscus12（span，样本 = round(10000.0*span/20.0)）

| 步 | 驱动 span | sampleMilli | satCount | scoreMilli | 是否触边 |
| --- | --- | --- | --- | --- | --- |
| 1 | 20 | 10000 | 1 | 9000 | 满值触边 |
| 2 | 0 | 0 | 2 | 8000 | 零值触边 |
| 3 | 10 | 5000 | 2 | 8000 | 中间值，不计 |
| 4 | 0 | 0 | 3 | 7000 | 零值触边 |

### 5.2 B 包 inkpalegreen13（chalk，样本 = chalk*1000）

| 步 | 驱动 chalk | sampleMilli | satCount | scoreMilli | 是否触边 |
| --- | --- | --- | --- | --- | --- |
| 1 | 10 | 10000 | 1 | 9000 | 满值触边 |
| 2 | 0 | 0 | 2 | 8000 | 零值触边 |
| 3 | 5 | 5000 | 2 | 8000 | 中间值，不计 |
| 4 | 10 | 10000 | 3 | 7000 | 满值触边 |

### 5.3 C 包 readingchartarium13（sheets，样本 = sheets*250）

| 步 | 驱动 sheets | sampleMilli | satCount | scoreMilli | 是否触边 |
| --- | --- | --- | --- | --- | --- |
| 1 | 40 | 10000 | 1 | 9000 | 满值触边 |
| 2 | 0 | 0 | 2 | 8000 | 零值触边 |
| 3 | 20 | 5000 | 2 | 8000 | 中间值，不计 |
| 4 | 40 | 10000 | 3 | 7000 | 满值触边 |

### 5.4 截零演化抽样（通用）

`satCount` 从 0 递增到 11 时，`scoreMilli` 依次为：10000、9000、8000、7000、6000、5000、4000、3000、2000、1000、0、0；第 10 次饱和已截到 0，第 11 次仍为 0，不为负。

## 六、饱和边界与截断口径

- 双边触边：样本落 `0` 与顶 `10000` 同属饱和，二者都累加 `satCount`；这与「只计满值」的单侧口径不同，按本批单双端并列处理。
- 钳后算样本：上界/下界越界先钳到域内，再用钳后值算样本；因此被钳到 0 或上界的事件同样计入饱和。钳制次数记 `<字段>ClampCount`，一次事件至多一次。
- 得分截断：`scoreMilli` 下界截 0，不出现负分；饱和计数本身不截顶，只影响得分。
- Reset 口径：`Reset` 清空字段、`satCount`、得分；Reset 路径不参与饱和判定，避免「复位本身又计一次贴边」造成计数回弹。
- 幂等与饱和分离：归一化后状态不变且无钳制记幂等；即便落在边界，本次 push 仍按机制累加饱和计数，两条计数线互不抵消。
- 不变式：`eventTotal == successCount + idempotentCount`（本批无拒绝路径，越界一律钳制接受）。

## 七、与模板差异

模板参照：`core/.../shelfmeniscus5/{Model,Host,Stats}.kt` 与 `SpanRiseHostTest.kt`。结构与注释风格照抄，差异点如下：

1. 字段数：模板为 `span + rise` 双字段、带 `broad/steep` 两个派生 flag；本批三包均为单字段，无派生布尔 flag。
2. 事件族：模板为 `Fit / Widen / Raise / Reset`；本批为 `Fit / Shift / Reset`，增量事件合并为单一 `Shift`。
3. 统计口径：模板按乘积/交叉相乘回读计数；本批统计围绕饱和机制，`Stats` 含 `satCount` 与 `<字段>ClampCount`，无 `broadCount/steepCount/rejectedCount`。
4. 得分口径：模板 `score()` 为 0~1 浮点并换算 permille；本批 `scoreMilli` 直接由饱和计数线性推出并截零，快照首值为 `sampleMilli`。
5. 拒绝路径：模板对负入参拒绝；本批按批单改为钳制接受，不设 `rejectedCount`。
6. 常量：模板顶层阈值为 `private const val`；本批沿用同一规则，类体未出现任何 `const val`，成员级常量如需补充一律 `private val`。

## 八、遗留风险

- 未本地编译：按约束禁跑 gradlew/gradle/javac/kotlinc，编译与红绿结果等待云端 CI；当前仅过静态四闸，不代表 CI 绿。
- A 包基准输入口径：批单文字列示驱动序列 `[20,0,5,10]`，但其权威三元组第三项样本为 5000、第四项样本为 0；按公式复算，命中三元组的驱动应为 `[20,0,10,0]`。测试以逐字命中权威三元组为准（tuple 优先），若后续批单确认以 `[20,0,5,10]` 为准，需相应调整 A 包基准用例。
- 取整边界：A 包用 `round` 半整换算；本域 `10000*span/20` 恒为整数，无 `.5`  tie；若后续扩大域值出现半整数，需再确认取整方向。
- 无拒绝路径：越界全部钳制接受，后续若产品要求「越界即拒」，需回补 `rejectedCount` 与拒绝分支。
- 时钟/随机：本包纯 JVM 无时钟与随机源；后续若接入时间衰减或随机抖动，需另起隔离模块，不污染本状态机。

---

域: core/host 纯 JVM 饱和统计状态机（Kotlin），三包内自洽、互不 import
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
