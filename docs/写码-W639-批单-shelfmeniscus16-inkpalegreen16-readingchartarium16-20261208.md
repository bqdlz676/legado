# W639 批单：三包饱和曲线状态机（shelfmeniscus16 / inkpalegreen16 / readingchartarium16）

日期：2026-12-08
范围：纯 JVM 的 core/host 状态机包，Kotlin；新增 12 个源码文件 + 本报告；未本地编译。

## 一、判据全文

本批三包共用同一机制：饱和曲线（Michaelis-Menten 式）。

- 字段钳制到各自域内；越界输入 clamp 到域内并累加 `clampCount`，得分一律用钳后值计算。
- 得分口径：`scoreMilli = round(10000.0 * v.toDouble() / (v.toDouble() + ref))`，`v` 是钳后整数字段值，`ref` 是该包固定参考量；取整用 `kotlin.math.round` 后 `toInt()`（half-up）。
- 每次接受的推送累加 `pushCount`；`reset()` 把字段、`pushCount`、`clampCount` 一并清零。
- snapshot 键固定为 `"value"`、`"scoreMilli"`、`"pushCount"`、`"clampCount"`，键序一致。

A 包 `shelfmeniscus16`：类 `SpanSaturateCurveModel` / `SpanSaturateCurveHost` / `SpanSaturateCurveStats`；字段 `span:Int`，域 [0, 20]，`ref = 12`。
B 包 `inkpalegreen16`：类 `ChalkSaturateCurveModel` / `ChalkSaturateCurveHost` / `ChalkSaturateCurveStats`；字段 `chalk:Int`，域 [0, 9]，`ref = 5`。
C 包 `readingchartarium16`：类 `SheetSaturateCurveModel` / `SheetSaturateCurveHost` / `SheetSaturateCurveStats`；字段 `sheets:Int`，域 [0, 40]，`ref = 25`。

硬约束执行情况：

- 纯 JVM：未 import android / androidx / java.io / java.nio；无系统时钟、无 Random、无 println；三包互不 import，未 import 其它 host 包。
- Stats 为 data class，未手写 copy/equals/hashCode/toString。
- companion object 只放 `val Empty`；类体内无 `const val`；成员常量一律 `private val`；初始化要用的常量提为顶层 `private const val`；类体属性初始化未前向引用后声明属性。
- Double 字面量带小数点；Int/Long 显式转换；未用 StringBuilder(Char)、未取 IntRange.end、未写 minByOrNull 返回 Pair。
- 每包 18 条 @Test，共 54；测试类名与 Host 逐字对应；断言真实期望值；无占位断言、无 @Ignore。

## 二、四闸输出

自检脚本：`/tmp/w639_check.py`，仅接收 12 个显式路径，无 glob、无整树扫描。末行原文：

```
== 闸一 平台与依赖 ==
forbidden_import: 0
cross_host_import: 0
app_pkg_import: 0
== 闸二 实现体 ==
forbidden_body_token: 0
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
forward_ref: 0
== 闸三 测试 ==
ignore_total: 0
placeholder_assertions: 0
test_total: 54
  inkpalegreen16: 18
  readingchartarium16: 18
  shelfmeniscus16: 18
test_class_match: 0
== 闸四 结构汇总 ==
GATE: PASS（四闸全过）
```

闸一：平台与依赖（禁 import、跨 host 包、app 包外部引用）。
闸二：实现体（类体常量/println/Random/时钟/StringBuilder、手写 override、Pair 返回、Reset 带括号、前向引用）。
闸三：测试（@Ignore、占位断言、总数 54、每包 18、测试类名匹配）。
闸四：结构汇总（前三闸合并判定）。

## 三、五层查重

1. 与模板查重：骨架照抄模板（Model 为 data class + sealed Event；Host 持有私有 model 与 stats；暴露 snapshot/state/dispatch；companion 仅 `val Empty`；Stats 为 data class、字段 var 由 Host 就地累加）；字段名、事件名、计数名、得分口径为本批新写，未复制模板的乘积/交叉相乘判定逻辑。
2. 三包互查：A/B/C 的包名、类名、字段名、ref 与域值互不相同；无任何 import 交叉；快照键同名但取值域各自独立，不存在共享可变状态。
3. 命名查重：类名前缀 Span / Chalk / Sheet 与包名一一对应；测试类名 = 对应 Host 名 + `Test`；包内无重名类、无重名事件。
4. 常量查重：三包 `FIELD_MIN` / `FIELD_MAX` / `REF` 均为各自文件顶层 `private const val`，不跨文件共享；类体内无 `const val`，成员常量无重复定义。
5. 快照键查重：三包键序一致（value / scoreMilli / pushCount / clampCount）；与模板快照键（span / rise / broad / steep / scorePermille 及 stats 八键）无重叠。

## 四、54 条测试清单

### A 包 shelfmeniscus16（SpanSaturateCurveHostTest，18 条）

1. `sm16 empty state value zero score zero counts zero`
2. `sm16 snapshot keys order`
3. `sm16 push zero yields score zero`
4. `sm16 push ref yields five thousand`
5. `sm16 baseline six yields three thousand three hundred thirty three`
6. `sm16 baseline eighteen yields six thousand`
7. `sm16 baseline zero yields zero`
8. `sm16 baseline twenty yields six thousand two hundred fifty`
9. `sm16 full range score below ten thousand`
10. `sm16 clamp upper bound uses clamped value`
11. `sm16 clamp lower bound negative to zero`
12. `sm16 push count accumulates across pushes`
13. `sm16 clamp count only increments when clamped`
14. `sm16 state returns current model`
15. `sm16 reset restores empty and clears counts`
16. `sm16 reset on empty stays zero`
17. `sm16 multi push final state and score`
18. `sm16 half up rounding surplus fraction up`

### B 包 inkpalegreen16（ChalkSaturateCurveHostTest，18 条）

1. `ip16 empty state value zero score zero counts zero`
2. `ip16 snapshot keys order`
3. `ip16 push zero yields score zero`
4. `ip16 push ref yields five thousand`
5. `ip16 baseline three yields three thousand seven hundred fifty`
6. `ip16 baseline nine yields six thousand four hundred twenty nine`
7. `ip16 baseline zero yields zero`
8. `ip16 baseline one yields one thousand six hundred sixty seven`
9. `ip16 full range score below ten thousand`
10. `ip16 clamp upper bound uses clamped value`
11. `ip16 clamp lower bound negative to zero`
12. `ip16 push count accumulates across pushes`
13. `ip16 clamp count only increments when clamped`
14. `ip16 state returns current model`
15. `ip16 reset restores empty and clears counts`
16. `ip16 reset on empty stays zero`
17. `ip16 multi push final state and score`
18. `ip16 half up rounding surplus fraction up`

### C 包 readingchartarium16（SheetSaturateCurveHostTest，18 条）

1. `rc16 empty state value zero score zero counts zero`
2. `rc16 snapshot keys order`
3. `rc16 push zero yields score zero`
4. `rc16 push ref yields five thousand`
5. `rc16 baseline ten yields two thousand eight hundred fifty seven`
6. `rc16 baseline forty yields six thousand one hundred fifty four`
7. `rc16 baseline zero yields zero`
8. `rc16 baseline five yields one thousand six hundred sixty seven`
9. `rc16 full range score below ten thousand`
10. `rc16 clamp upper bound uses clamped value`
11. `rc16 clamp lower bound negative to zero`
12. `rc16 push count accumulates across pushes`
13. `rc16 clamp count only increments when clamped`
14. `rc16 state returns current model`
15. `rc16 reset restores empty and clears counts`
16. `rc16 reset on empty stays zero`
17. `rc16 multi push final state and score`
18. `rc16 half up rounding surplus fraction up`

## 五、基准复算表

复算口径：`score = round_half_up(10000.0 * v / (v + ref))`，python3 独立复算，与权威基准逐项吻合。

### A 包（ref=12，域 [0,20]）

| 钳后 v | 原式 | 浮点商 | scoreMilli | 基准 |
| --- | --- | --- | --- | --- |
| 6 | 10000×6/(6+12) | 3333.333 | 3333 | 3333 |
| 12 | 10000×12/(12+12) | 5000.000 | 5000 | 5000 |
| 18 | 10000×18/(18+12) | 6000.000 | 6000 | 6000 |
| 0 | 10000×0/(0+12) | 0.000 | 0 | 0 |
| 20 | 10000×20/(20+12) | 6250.000 | 6250 | 6250 |

### B 包（ref=5，域 [0,9]）

| 钳后 v | 原式 | 浮点商 | scoreMilli | 基准 |
| --- | --- | --- | --- | --- |
| 3 | 10000×3/(3+5) | 3750.000 | 3750 | 3750 |
| 5 | 10000×5/(5+5) | 5000.000 | 5000 | 5000 |
| 9 | 10000×9/(9+5) | 6428.571 | 6429 | 6429 |
| 0 | 10000×0/(0+5) | 0.000 | 0 | 0 |
| 1 | 10000×1/(1+5) | 1666.667 | 1667 | 1667 |

### C 包（ref=25，域 [0,40]）

| 钳后 v | 原式 | 浮点商 | scoreMilli | 基准 |
| --- | --- | --- | --- | --- |
| 10 | 10000×10/(10+25) | 2857.143 | 2857 | 2857 |
| 25 | 10000×25/(25+25) | 5000.000 | 5000 | 5000 |
| 40 | 10000×40/(40+25) | 6153.846 | 6154 | 6154 |
| 0 | 10000×0/(0+25) | 0.000 | 0 | 0 |
| 5 | 10000×5/(5+25) | 1666.667 | 1667 | 1667 |

## 六、曲线取整口径（含 ref 处正好 5000）

- 实现：`val v = model.<field>.toDouble()`；`val ref = REF.toDouble()`；`round(10000.0 * v / (v + ref)).toInt()`。
- `kotlin.math.round` 采用 half-away-from-zero；本场景 `v ≥ 0`，非负半轴等价于 half-up（四舍五入）。
- 参考点：`v = ref` 时，`10000.0 × ref / (ref + ref) = 10000.0 / 2 = 5000.0`，正好 5000，无取整偏差。
- 边界：`v = 0` 得 0；`v` 越大越趋近 10000 但永远达不到；域内满量程得分仍小于 10000（A 6250、B 6429、C 6154）。
- 越界输入先 `coerceIn(FIELD_MIN, FIELD_MAX)` 钳制，再以钳后值进入上式；钳制发生才累加 `clampCount`。

## 七、与模板差异

- 判定模型：模板是双字段乘积 / 交叉相乘的布尔 flag 状态机（broad、steep 由乘积与交叉相乘决定）；本批是单字段饱和曲线，无派生布尔 flag。
- 事件族：模板为 Fit / Widen / Raise / Reset；本批简化为 Push / Reset。
- 计数口径：模板统计 eventTotal、rejectedCount、clampedCount、broadCount、steepCount、idempotentCount、successCount；本批只统计 pushCount、clampCount。
- 拒绝路径：模板对负入参拒绝（状态与计数不变，只加 rejectedCount）；本批无拒绝路径，越界一律钳制接受。
- 得分口径：模板 `scorePermille = floor(score * 10000.0 + 0.5)`，得分由两个归一化字段加权；本批 `scoreMilli = round(10000.0 * v / (v + ref))`，走饱和曲线。
- 快照键：模板为 span / rise / broad / steep / scorePermille；本批为 value / scoreMilli / pushCount / clampCount。
- 复位口径：模板 Reset 复原 Model 与 flag；本批 `reset()` 同时清零字段与两项计数（属本批批单口径）。

## 八、遗留风险

- 未本地编译：按约束禁跑 gradlew/gradle/javac/kotlinc，编译红绿与单测结果等待云端 CI；本批仅过静态四闸。
- 并发假设：状态机按单线程使用设计，未做线程安全保护；多线程并发推送不在本批口径内。
- 曲线外推：公式在域内封顶；若后续放宽字段域，满量程得分仍趋近但不达到 10000，需复核展示口径。
- 计数复位：`reset()` 清空 pushCount/clampCount；若上层需要跨复位累计总量，需另设持久层，当前 Stats 不保留历史。

域: core/host 纯 JVM 状态机三包（shelfmeniscus16、inkpalegreen16、readingchartarium16）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
