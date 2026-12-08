# 写码 W619 批单：shelfmeniscus6 / inkpalegreen6 / readingchartarium6

日期：2026-12-08。范围：纯 JVM core/host 状态机三包，Kotlin，每包 Model / Host / Stats / Test 四件，共 12 个新文件 + 本报告。机制统一为滞回开关（带记忆的双阈值布尔状态机）。

## 一、三包判据全文

### A 包 shelfmeniscus6（SpanRiseHysteresisModel / SpanRiseHysteresisHost / SpanRiseHysteresisStats）

- 字段：span:Int ∈ [0, 20]，rise:Int ∈ [0, 14]。
- flag broad（滞回）：span*rise >= 180 置真；span*rise < 120 回落转假；120 ≤ span*rise < 180 中间保持。
- flag steep（滞回）：5*rise >= 3*span 置真；5*rise < 2*span 回落转假；其余中间保持。
- score = round(4000.0*span/20.0 + 3000.0*rise/14.0 + 1500.0*broad + 1500.0*steep)。
- snapshot 键：`spanMilli`、`riseMilli`、`broadFlag`(1/0)、`steepFlag`(1/0)、`scoreMilli`。

### B 包 inkpalegreen6（ChalkWashHysteresisModel / ChalkWashHysteresisHost / ChalkWashHysteresisStats）

- 字段：chalk:Int ∈ [0, 9]，wash:Int ∈ [0, 2]。
- flag matte（滞回）：2*chalk >= 13 置真；2*chalk < 10 回落转假；10 ≤ 2*chalk < 13 中间保持。
- flag rich（滞回）：2*chalk*wash >= 10 置真；2*chalk*wash < 7 回落转假；7 ≤ 2*chalk*wash < 10 中间保持。
- score = round(5000.0*chalk/9.0 + 3000.0*wash/2.0 + 1000.0*matte + 1000.0*rich)。
- snapshot 键：`chalkMilli`、`washMilli`、`matteFlag`、`richFlag`、`scoreMilli`。

### C 包 readingchartarium6（SheetMarginHysteresisModel / SheetMarginHysteresisHost / SheetMarginHysteresisStats）

- 字段：sheets:Int ∈ [0, 40]，margin:Int ∈ [0, 14]。
- flag packed（滞回）：sheets >= 30 置真；sheets < 24 回落转假；24 ≤ sheets < 30 中间保持。
- flag dense（滞回）：sheets*margin >= 320 置真；sheets*margin < 260 回落转假；260 ≤ sheets*margin < 320 中间保持。
- score = round(4500.0*sheets/40.0 + 3500.0*margin/14.0 + 1000.0*packed + 1000.0*dense)。
- snapshot 键：`sheetsMilli`、`marginMilli`、`packedFlag`、`denseFlag`、`scoreMilli`。

### 统一滞回机制

每个 flag 维护布尔状态 on。每次 push：若当前为真且命中回落条件则转 false；若当前为假且命中置真条件则转 true；否则保持原状态。Host 提供 `reset()`，把全部 flag 与全部计数清零。越界输入 clamp 到域内，并按字段累加 `<字段>ClampCount`，不抛异常。

## 二、四闸命令与输出

校验脚本：`/tmp/w619_check.py`，接收 12 个显式路径，不做 glob / 整树扫描。

命令：

```
python3 /tmp/w619_check.py \
core/src/main/java/io/legado/app/core/host/shelfmeniscus6/Model.kt \
core/src/main/java/io/legado/app/core/host/shelfmeniscus6/Host.kt \
core/src/main/java/io/legado/app/core/host/shelfmeniscus6/Stats.kt \
core/src/test/java/io/legado/app/core/host/shelfmeniscus6/SpanRiseHysteresisHostTest.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen6/Model.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen6/Host.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen6/Stats.kt \
core/src/test/java/io/legado/app/core/host/inkpalegreen6/ChalkWashHysteresisHostTest.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium6/Model.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium6/Host.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium6/Stats.kt \
core/src/test/java/io/legado/app/core/host/readingchartarium6/SheetMarginHysteresisHostTest.kt
```

输出（原文）：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
test_total: 54 (须 54)
  shelfmeniscus6: 18 (须 18)
  inkpalegreen6: 18 (须 18)
  readingchartarium6: 18 (须 18)
test_class_match:
  shelfmeniscus6: OK actual=SpanRiseHysteresisHostTest expect=SpanRiseHysteresisHostTest
  inkpalegreen6: OK actual=ChalkWashHysteresisHostTest expect=ChalkWashHysteresisHostTest
  readingchartarium6: OK actual=SheetMarginHysteresisHostTest expect=SheetMarginHysteresisHostTest
baseline_diff: 0
GATE: PASS（四闸全过）
```

四闸口径：
- 闸一（纯净依赖）：禁 android/androidx/java.io/java.nio 导入，禁跨 host 包导入，禁其它 io.legado.app 包导入；forbidden_import / cross_host_import / app_pkg_import 全 0。
- 闸二（身体令牌）：禁 println、Random、系统时钟、StringBuilder(Char)、IntRange.end、类体内 const val；禁 @Ignore、占位断言、手写 copy/equals/hashCode/toString、minByOrNull 返回 Pair、Reset 带括号调用。
- 闸三（测试结构）：test_total = 54，每包 18，测试类名与 Host 类名逐字对应。
- 闸四（基准复算）：Python 按公式重放全部 7 条序列，score 与逐次 flag 迁移逐条比对，baseline_diff = 0。

## 三、五层查重

1. 包名层：shelfmeniscus6、inkpalegreen6、readingchartarium6 与既有 shelfmeniscus5 及更早同族包仅尾号递增，目录路径互不重叠，三包之间互不 import。
2. 类名层：三类主类统一带 `Hysteresis` 后缀（SpanRiseHysteresisModel 等），与模板 SpanRiseModel / SpanRiseHost / SpanRiseStats 区分；测试类名 = Host 类名 + `Test`，逐字对应。
3. 快照键层：A 用 spanMilli/riseMilli/broadFlag/steepFlag/scoreMilli，B 用 chalkMilli/washMilli/matteFlag/richFlag/scoreMilli，C 用 sheetsMilli/marginMilli/packedFlag/denseFlag/scoreMilli；与模板的 span/rise/broad/steep/scorePermille 键名不冲突。
4. 字段层：数值字段 span/rise、chalk/wash、sheets/margin 各成体系；统计计数字段按字段命名 `<字段>ClampCount` 与 `<flag>Count`，无跨包重名引用。
5. 阈值常量层：置真/回落阈值一律包内私有 `private val`，不向上暴露，不被其它包引用；类体内无 `const val`。

## 四、54 条测试清单

### A 包 shelfmeniscus6（18 条）

1. sm6 empty state score zero and keys
2. sm6 baseline seq1 first broad steep true
3. sm6 baseline seq1 second broad holds in band
4. sm6 baseline seq1 third broad falls false
5. sm6 baseline seq2 high then drop steep holds
6. sm6 baseline seq3 cold start broad middle stays false
7. sm6 broad holds in middle band after set true
8. sm6 broad falls below off threshold
9. sm6 cold start middle band does not set broad true
10. sm6 reset restores empty and clears flags
11. sm6 reset clears all counts
12. sm6 clamp upper bounds
13. sm6 clamp lower bounds
14. sm6 clamp counts accumulate per field
15. sm6 steep set true baseline
16. sm6 flag counts increment on accepted change
17. sm6 invariant event total equals breakdown
18. sm6 multi event final score and snapshot

### B 包 inkpalegreen6（18 条）

1. ip6 empty state score zero and keys
2. ip6 baseline seq1 first matte rich true
3. ip6 baseline seq1 second matte holds in band
4. ip6 baseline seq1 third matte falls false
5. ip6 baseline seq2 cold start both false
6. ip6 baseline seq2 second both true
7. ip6 matte holds in middle band after set true
8. ip6 matte falls below off threshold
9. ip6 cold start middle band does not set matte true
10. ip6 rich holds in middle band after set true
11. ip6 rich falls below off threshold
12. ip6 reset restores empty and clears flags
13. ip6 reset clears all counts
14. ip6 clamp upper bounds
15. ip6 clamp lower bounds
16. ip6 clamp counts accumulate per field
17. ip6 flag counts increment on accepted change
18. ip6 multi event final score and snapshot

### C 包 readingchartarium6（18 条）

1. rc6 empty state score zero and keys
2. rc6 baseline seq1 first packed dense true
3. rc6 baseline seq1 second both hold in band
4. rc6 baseline seq1 third packed falls false
5. rc6 baseline seq2 first both true
6. rc6 baseline seq2 second both hold
7. rc6 packed holds in middle band after set true
8. rc6 packed falls below off threshold
9. rc6 cold start middle band does not set packed true
10. rc6 dense holds in middle band after set true
11. rc6 dense falls below off threshold
12. rc6 reset restores empty and clears flags
13. rc6 reset clears all counts
14. rc6 clamp upper bounds
15. rc6 clamp lower bounds
16. rc6 clamp counts accumulate per field
17. rc6 flag counts increment on accepted change
18. rc6 multi event final score and snapshot

必备覆盖项（每包均有专门用例）：保持带内不变（hold in band）、跌破回落转假（falls below off threshold）、冷启动不误置真（cold start middle band does not set … true）、reset() 归位（reset restores empty and clears flags + reset clears all counts）。

## 五、基准复算表（含逐次 flag 迁移过程）

round 口径：floor(x + 0.5).toInt()。flag 记 (置真flag1, 置真flag2)，1 为真、0 为假。

### A 包

| 序列 | 读数 | 判定过程 | broad | steep | score |
| --- | --- | --- | --- | --- | --- |
| A1 第 1 次 | (15,12) | 乘积 180≥180 broad 假→真；5*12=60≥3*15=45 steep 假→真 | 1 | 1 | 8571 |
| A1 第 2 次 | (12,10) | 乘积 120，不<120 broad 保持真；5*10=50≥3*12=36 steep 保持真 | 1 | 1 | 7543 |
| A1 第 3 次 | (10,9) | 乘积 90<120 broad 真→假；5*9=45≥3*10=30 steep 保持真 | 0 | 1 | 5429 |
| A2 第 1 次 | (16,14) | 乘积 224≥180 broad 真；5*14=70≥3*16=48 steep 真 | 1 | 1 | 9200 |
| A2 第 2 次 | (6,4) | 乘积 24<120 broad 真→假；5*4=20≥2*6=12 steep 保持真 | 0 | 1 | 3557 |
| A3 第 1 次 | (9,14) | 乘积 126，不≥180 且不<120 broad 保持假；5*14=70≥3*9=27 steep 假→真 | 0 | 1 | 6300 |
| A3 第 2 次 | (9,14) | 读数与上一次相同，两个 flag 保持 | 0 | 1 | 6300 |
| A3 第 3 次 | (4,7) | 乘积 28 broad 保持假；5*7=35≥3*4=12 steep 保持真 | 0 | 1 | 3800 |

### B 包

| 序列 | 读数 | 判定过程 | matte | rich | score |
| --- | --- | --- | --- | --- | --- |
| B1 第 1 次 | (9,2) | 2*9=18≥13 matte 假→真；2*9*2=36≥10 rich 假→真 | 1 | 1 | 10000 |
| B1 第 2 次 | (5,1) | 2*5=10，不≥13 且不<10 matte 保持真；2*5*1=10≥10 rich 保持真 | 1 | 1 | 6278 |
| B1 第 3 次 | (4,2) | 2*4=8<10 matte 真→假；2*4*2=16≥10 rich 保持真 | 0 | 1 | 6222 |
| B2 第 1 次 | (3,1) | 2*3=6<10 matte 保持假；2*3*1=6<7 rich 保持假 | 0 | 0 | 3167 |
| B2 第 2 次 | (7,1) | 2*7=14≥13 matte 假→真；2*7*1=14≥10 rich 假→真 | 1 | 1 | 7389 |

### C 包

| 序列 | 读数 | 判定过程 | packed | dense | score |
| --- | --- | --- | --- | --- | --- |
| C1 第 1 次 | (34,10) | 34≥30 packed 假→真；乘积 340≥320 dense 假→真 | 1 | 1 | 8325 |
| C1 第 2 次 | (26,11) | 26 在 [24,30) packed 保持真；乘积 286 在 [260,320) dense 保持真 | 1 | 1 | 7675 |
| C1 第 3 次 | (20,13) | 20<24 packed 真→假；乘积 260 不<260 dense 保持真 | 0 | 1 | 6500 |
| C2 第 1 次 | (40,14) | 40≥30 packed 真；乘积 560≥320 dense 真 | 1 | 1 | 10000 |
| C2 第 2 次 | (28,10) | 28 在 [24,30) packed 保持真；乘积 280 在 [260,320) dense 保持真 | 1 | 1 | 7650 |

复算结论：7 条序列全部与权威基准一致，score 与逐次 flag 迁移无差异。

## 六、滞回带边界说明

- 置真阈值（上阈）含等号：达到即置真，如 broad 乘积 180、matte 2*chalk=13、packed sheets=30、dense 乘积 320。
- 回落阈值（下阈）用严格小于：等于下阈不回落，保持原状态，如 broad 乘积 120 保持真、dense 乘积 260 保持真、matte 2*chalk=10 保持真。
- 冷启动两个 flag 均为假：落在保持带内不会被误置真；只有命中置真条件才从假转真。
- 保持带宽度：A broad [120,180)、steep 由 2*span 与 3*span 夹出；B matte [10,13)、rich [7,10)；C packed [24,30)、dense [260,320)。
- 数值先 clamp 到域内，再用钳制后的值参与阈值比较；clamp 只改计入参，不改变滞回记忆。

## 七、与模板（shelfmeniscus5）差异

1. 事件模型：模板为 sealed event 族（Fit / Widen / Raise / Reset）；本单 Host 直接暴露 `push(字段1, 字段2)` 与 `reset()` 两个方法，不再构造事件对象。
2. 判定机制：模板 flag 为无记忆单次回读；本单 flag 为双阈值滞回，记忆上一状态，中间带保持。
3. 拒绝路径：模板对负入参拒绝并累计 rejectedCount；本单无拒绝路径，越界一律 clamp 到域内，改为按字段累加 `<字段>ClampCount`，Stats 不再设 rejectedCount。
4. 快照键：模板用 span/rise/broad/steep/scorePermille；本单按规格用 `<field>Milli`、`<flag>Flag`、`scoreMilli`。
5. 常量口径：模板成员常量为 `private val`；本单延续该口径，类体内一律 `private val`，不写 `const val`（规避上一批 9 包造成的 CI 编译错）。
6. 统计口径：broadCount/steepCount 等 flag 计数只在接受且非幂等、回读后为真时累加；幂等（状态不变且无钳制）计入 idempotentCount，不计 successCount。

## 八、遗留风险

- 未本地编译：按约束禁跑 gradlew/gradle/javac/kotlinc，编译红绿与单测结果等待云端 CI 判定，本单 state 留「待验」。
- reset() 同时把 eventTotal 一并清零；若后续需要保留历史事件流水或跨 reset 累计，需再议计数口径。
- 本包不设拒绝路径，负入参被钳到 0 并计一次 clamp；上游若依赖「负入参被拒」语义，需在调用侧另行判断。
- 滞回比较全部用 Int 算术，三包乘积上界（A 20*14=280、B 2*9*2=36、C 40*14=560）远低于 Int 溢出区间，无溢出风险。
- 快照 Map 键序按 Model 字段声明顺序固定；若后续字段增删，需同步调整快照键序与测试断言。

---

域: io.legado.app.core.host.shelfmeniscus6 / inkpalegreen6 / readingchartarium6
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
