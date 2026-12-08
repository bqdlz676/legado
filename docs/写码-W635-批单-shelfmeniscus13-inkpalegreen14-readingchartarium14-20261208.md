# W635 批单：三包曲率翻转状态机（shelfmeniscus13 / inkpalegreen14 / readingchartarium14）

日期：2026-12-08
范围：纯 JVM 的 core/host 状态机包，Kotlin；每包 Model / Host / Stats / Test 四件，共 12 个新文件 + 本报告。

## 一、判据全文

机制：曲率翻转计数。窗口保留最近 3 条样本；凑够 3 条时算一阶差分
- d1 = 最新 - 次新
- d2 = 次新 - 最旧

若 d1、d2 符号相反且两者都非 0，则本次 flip = 1 并累加 flipCount；否则 flip = 0。
scoreMilli = min(10000, flipCount × 2500)。reset() 清空样本窗口与 flipCount。

三包字段与域：

- A 包 shelfmeniscus13：SpanCurvatureModel / SpanCurvatureHost / SpanCurvatureStats；字段 `span:Int 0..20`，原值入窗；钳制计数 `spanClampCount`。
- B 包 inkpalegreen14：ChalkCurvatureModel / ChalkCurvatureHost / ChalkCurvatureStats；字段 `chalk:Int 0..9`，原值入窗；钳制计数 `chalkClampCount`。
- C 包 readingchartarium14：SheetCurvatureModel / SheetCurvatureHost / SheetCurvatureStats；字段 `sheets:Int 0..40`，原值入窗；钳制计数 `sheetsClampCount`。

快照键三包一致：`"lastValue"`、`"flip"`、`"flipCount"`、`"scoreMilli"`。

硬约束落实：纯 JVM，禁 android/androidx/java.io/java.nio、系统时钟、Random、println；三包互不 import，不 import 其它 host 包；Stats 为 data class，不手写 copy/equals/hashCode/toString；companion object 只放 `val Empty`；类体内无 `const val`，成员常量一律 `private val`，顶层常量用 `private const val`；越界输入 clamp 到域内并累加对应钳制计数，用 clamp 后的值入窗；每包 18 条 @Test，测试类名与 Host 逐字对应；非基准用例期望值用 python3 按公式复算。

## 二、四闸输出

自检脚本 `/tmp/w635_check.py`，只接收 12 个显式路径（禁 glob / 整树扫描）。末行原文：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54 (须 54)
  inkpalegreen14: 18 (须 18)
  readingchartarium14: 18 (须 18)
  shelfmeniscus13: 18 (须 18)
test_class_match: 0
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
GATE: PASS（四闸全过）
```

四闸口径：
- 闸一（禁用面）：forbidden_import、forbidden_body_token 均为 0；无平台包、无时钟、无随机、无打印。
- 闸二（隔离面）：cross_host_import、app_pkg_import 均为 0；三包互不引用，也不反向依赖应用层。
- 闸三（测试面）：test_total = 54，每包 18；测试类名与 Host 逐字匹配。
- 闸四（手写面）：无 @Ignore、无占位断言、无手写 data class 覆写、无 minByOrNull 返回 Pair、无 `Reset()` 带括号调用。

补充核查：三个 Host 的 `const val` 全部位于顶层（文件第 5–9 行，类声明之前），类体内无成员 `const val`，规避上一批 33 条 e: 的历史坑。

## 三、五层查重

- 包名层：shelfmeniscus13、inkpalegreen14、readingchartarium14 三者互不相同，路径段独立，无嵌套包含。
- 类名层：SpanCurvature*、ChalkCurvature*、SheetCurvature* 前缀分离；Host / Model / Stats / Test 四类命名逐包对应，无同名冲突。
- 字段名层：span / chalk / sheets 各自独立；公共派生字段 flip、flipCount 语义三包一致，不构成跨包耦合。
- 快照键层：三包 snapshot 键序完全一致（lastValue、flip、flipCount、scoreMilli），便于上层统一读取；键名不与任何旧包冲突。
- 计数字段层：eventTotal、successCount、idempotentCount 三包同名同义；钳制计数按字段命名（spanClampCount / chalkClampCount / sheetsClampCount），互不串用。

代码复制仅限机制同构部分（窗口维护、差分符号判定、计分截断）；域边界、字段名、钳制计数名均按包替换，未留跨包兼容层。

## 四、54 条测试清单

### A 包 shelfmeniscus13 — SpanCurvatureHostTest（18）

1. `sc13 empty state zero and keys`：空态四值全 0，事件总数 0。
2. `sc13 snapshot key order`：快照键序与判据一致。
3. `sc13 first sample no flip`：首条样本不翻转。
4. `sc13 second sample no flip`：第二条样本不翻转。
5. `sc13 third monotonic rise no flip`：第三条单调上升不翻转。
6. `sc13 baseline sequence step by step`：基准 [4,8,12,16,14,10] 逐条命中。
7. `sc13 valley down then up flips once`：谷底 [10,6,9] 翻转一次。
8. `sc13 second reversal after peak valley`：[10,6,9,7] 累计翻转 2 次。
9. `sc13 flip count accumulates across reversals`：[10,6,9,7,11] 累计 3 次，scoreMilli 7500。
10. `sc13 score milli equals count times 2500`：一次翻转对应 2500。
11. `sc13 score milli capped at ten thousand`：五次翻转 scoreMilli 截断为 10000。
12. `sc13 constant sequence no flip`：平顶序列不翻转。
13. `sc13 reset clears window and count`：Reset 清窗口与计数，后续样本不继承旧窗口。
14. `sc13 reset on empty is idempotent`：空态 Reset 记幂等。
15. `sc13 clamp upper bound counts and clamps value`：25 钳到 20。
16. `sc13 clamp lower bound counts and clamps value`：-3 钳到 0。
17. `sc13 clamped value enters window`：钳后值入窗参与差分。
18. `sc13 invariant event total equals breakdown`：eventTotal == successCount + idempotentCount。

### B 包 inkpalegreen14 — ChalkCurvatureHostTest（18）

1. `cc14 empty state zero and keys`
2. `cc14 snapshot key order`
3. `cc14 first sample no flip`
4. `cc14 second sample no flip`
5. `cc14 third monotonic rise no flip`
6. `cc14 baseline sequence step by step`：基准 [2,4,6,8,7,5]
7. `cc14 valley down then up flips once`：[8,4,7]
8. `cc14 second reversal after peak valley`：[8,4,7,5]
9. `cc14 flip count accumulates across reversals`：[8,4,7,5,9]，scoreMilli 7500
10. `cc14 score milli equals count times 2500`
11. `cc14 score milli capped at ten thousand`：[8,4,7,5,9,3,8]，截断 10000
12. `cc14 constant sequence no flip`
13. `cc14 reset clears window and count`
14. `cc14 reset on empty is idempotent`
15. `cc14 clamp upper bound counts and clamps value`：20 钳到 9
16. `cc14 clamp lower bound counts and clamps value`：-5 钳到 0
17. `cc14 clamped value enters window`
18. `cc14 invariant event total equals breakdown`

### C 包 readingchartarium14 — SheetCurvatureHostTest（18）

1. `sc14 empty state zero and keys`
2. `sc14 snapshot key order`
3. `sc14 first sample no flip`
4. `sc14 second sample no flip`
5. `sc14 third monotonic rise no flip`
6. `sc14 baseline sequence step by step`：基准 [6,12,18,24,21,15]
7. `sc14 valley down then up flips once`：[30,10,25]
8. `sc14 second reversal after peak valley`：[30,10,25,18]
9. `sc14 flip count accumulates across reversals`：[30,10,25,18,35]，scoreMilli 7500
10. `sc14 score milli equals count times 2500`
11. `sc14 score milli capped at ten thousand`：[30,10,25,18,35,12,30]，截断 10000
12. `sc14 constant sequence no flip`
13. `sc14 reset clears window and count`
14. `sc14 reset on empty is idempotent`
15. `sc14 clamp upper bound counts and clamps value`：60 钳到 40
16. `sc14 clamp lower bound counts and clamps value`：-7 钳到 0
17. `sc14 clamped value enters window`
18. `sc14 invariant event total equals breakdown`

## 五、基准复算表（含符号演化）

差分记号：d1 = 最新 - 次新，d2 = 次新 - 最旧；「—」表示窗口不足 3 条，不参与判定。

### A 包 [4, 8, 12, 16, 14, 10]

| 步 | 原值 | 窗口 | d1 | d2 | 符号关系 | flip | flipCount |
|---|---|---|---|---|---|---|---|
| 1 | 4 | [4] | — | — | 不足 3 条 | 0 | 0 |
| 2 | 8 | [4, 8] | — | — | 不足 3 条 | 0 | 0 |
| 3 | 12 | [4, 8, 12] | 4 | 4 | 同号（正,正） | 0 | 0 |
| 4 | 16 | [8, 12, 16] | 4 | 4 | 同号（正,正） | 0 | 0 |
| 5 | 14 | [12, 16, 14] | -2 | 4 | 异号（负,正） | 1 | 1 |
| 6 | 10 | [16, 14, 10] | -4 | -2 | 同号（负,负） | 0 | 1 |

### B 包 [2, 4, 6, 8, 7, 5]

| 步 | 原值 | 窗口 | d1 | d2 | 符号关系 | flip | flipCount |
|---|---|---|---|---|---|---|---|
| 1 | 2 | [2] | — | — | 不足 3 条 | 0 | 0 |
| 2 | 4 | [2, 4] | — | — | 不足 3 条 | 0 | 0 |
| 3 | 6 | [2, 4, 6] | 2 | 2 | 同号（正,正） | 0 | 0 |
| 4 | 8 | [4, 6, 8] | 2 | 2 | 同号（正,正） | 0 | 0 |
| 5 | 7 | [6, 8, 7] | -1 | 2 | 异号（负,正） | 1 | 1 |
| 6 | 5 | [8, 7, 5] | -2 | -1 | 同号（负,负） | 0 | 1 |

### C 包 [6, 12, 18, 24, 21, 15]

| 步 | 原值 | 窗口 | d1 | d2 | 符号关系 | flip | flipCount |
|---|---|---|---|---|---|---|---|
| 1 | 6 | [6] | — | — | 不足 3 条 | 0 | 0 |
| 2 | 12 | [6, 12] | — | — | 不足 3 条 | 0 | 0 |
| 3 | 18 | [6, 12, 18] | 6 | 6 | 同号（正,正） | 0 | 0 |
| 4 | 24 | [12, 18, 24] | 6 | 6 | 同号（正,正） | 0 | 0 |
| 5 | 21 | [18, 24, 21] | -3 | 6 | 异号（负,正） | 1 | 1 |
| 6 | 15 | [24, 21, 15] | -6 | -3 | 同号（负,负） | 0 | 1 |

三包基准终态一致：flipCount = 1，scoreMilli = 2500。以上数值均由 python3 按同一公式复算，测试逐条断言命中。

## 六、零差值与截断口径

- 零差值判定：翻转要求 d1、d2 **符号相反且都非 0**。任一差分等于 0（平顶、相邻持平）即不满足「都非 0」，本次 flip = 0；常数序列 d1 = 0、d2 = 0，不翻转。
- 同号不翻转：d1、d2 同为正（单调上升）或同为负（单调下降）均不记翻转。
- 计分截断：scoreMilli = min(10000, flipCount × 2500)。flipCount 本身不设上限，随折返次数持续累加；分数在 flipCount ≥ 4 后封顶 10000。测试中的截断序列实际产生 5 次翻转，flipCount 断言 5、scoreMilli 断言 10000，用以区分「计数未封顶」与「分数已截断」。
- 钳制口径：越界值先 coerceIn 到域内，钳制计数 +1，再以钳后值入窗参与差分；不拒绝、不丢事件。

## 七、与模板差异

对照只读模板 shelfmeniscus5（Model / Host / Stats / Test）：

- 状态语义不同：模板是跨距/拱起双字段乘积 flag；本单是三样本窗口的曲率差分翻转，无 broad/steep 类派生 flag。
- 事件族精简：模板有 Fit / Widen / Raise / Reset 四事件；本单只保留 Fit（投递样本）与 Reset，无增量事件。
- 统计字段不同：模板含 rejectedCount、broadCount、steepCount；本单为 eventTotal、`<字段>ClampCount`、successCount、idempotentCount，无拒绝路径（越界一律钳制接受）。
- 计分函数不同：模板 score() 返回 Double 并折算 permille；本单 scoreMilli() 返回 Int，直接由 flipCount × 2500 截断，文件内无 Double 字面量。
- 保留一致的骨架：data class Model 全 val；sealed Event + object Reset（不带括号）；Stats 独立 data class 且字段 var；companion 仅 `val Empty`；顶层 private const 常量；注释说明「为什么」与适用条件；测试按字段全等比对。

## 八、遗留风险

- 未本地编译：按硬约束禁跑 gradlew/gradle/javac/kotlinc，红绿以云端 CI 为准；本单状态为待验，需等 CI 编译与单测结果回填。
- 窗口为内存态：进程重建即丢失；本单定位纯 JVM 状态机，不承担持久化。
- 幂等口径：样本值未变且无钳制记 idempotent，但重复样本仍会轮换窗口；若上层依赖「幂等事件不改变任何内部状态」，需在接入前再确认窗口轮换是否可接受。
- 差分对噪声敏感：单点持平即判零差值，不做平滑；后续若接入真实读数序列，可能需要在 Host 外另设防抖层，本单不擅自加窗。
- 截断只作用于分数：flipCount 不封顶；若上层直接读取 flipCount 做阈值判断，需自行考虑量级。

---

域: core/host 纯 JVM 曲率翻转状态机（shelfmeniscus13、inkpalegreen14、readingchartarium14）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
