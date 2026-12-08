# 写码 W622 批单：shelfmeniscus7 / inkpalegreen7 / readingchartarium7（2026-12-08）

本单三包均为纯 JVM 的 core/host 状态机包，Kotlin，机制统一为累积直方图分桶。未本地编译，编译与红绿判定只走云端 CI。

## 一、三包判据全文

### A 包 shelfmeniscus7（类 SpanBucketHistogramModel / SpanBucketHistogramHost / SpanBucketHistogramStats）

- 路径：`core/src/main/java/io/legado/app/core/host/shelfmeniscus7/{Model.kt,Host.kt,Stats.kt}`；测试：`core/src/test/java/io/legado/app/core/host/shelfmeniscus7/SpanBucketHistogramHostTest.kt`。
- 字段 `span:Int`，域内 `[0, 20]`；`bucket = span / 4`（0..5，共 6 桶）。
- 累积口径：每次 Push 把钳制后的域内值整除落桶，该桶计数 +1，永久累积、不滑动；`totalCount = 全部计数之和`。
- `scoreMilli = round(10000.0 * Σ(i * count_i) / (5 * totalCount))`，`totalCount = 0` 时取 0。
- `modeBucket`：计数最大的桶下标，并列取下标最小者，全空取 0。
- snapshot 键：`bucket0Count`…`bucket5Count`、`totalCount`、`modeBucket`、`scoreMilli`。
- 越界输入 clamp 到 `[0, 20]` 并累加 `spanClampCount`，原始越界值不落桶。

### B 包 inkpalegreen7（类 ChalkBucketHistogramModel / ChalkBucketHistogramHost / ChalkBucketHistogramStats）

- 路径：`…/host/inkpalegreen7/…`；测试：`…/test/…/inkpalegreen7/ChalkBucketHistogramHostTest.kt`。
- 字段 `chalk:Int`，域内 `[0, 9]`；`bucket = chalk / 2`（0..4，共 5 桶）。
- `scoreMilli = round(10000.0 * Σ(i * count_i) / (4 * totalCount))`，`totalCount = 0` 时取 0。
- snapshot 键：`bucket0Count`…`bucket4Count`、`totalCount`、`modeBucket`、`scoreMilli`。
- 越界输入 clamp 到 `[0, 9]` 并累加 `chalkClampCount`，原始越界值不落桶。

### C 包 readingchartarium7（类 SheetBucketHistogramModel / SheetBucketHistogramHost / SheetBucketHistogramStats）

- 路径：`…/host/readingchartarium7/…`；测试：`…/test/…/readingchartarium7/SheetBucketHistogramHostTest.kt`。
- 字段 `sheets:Int`，域内 `[0, 40]`；`bucket = sheets / 8`（0..5，共 6 桶）。
- `scoreMilli = round(10000.0 * Σ(i * count_i) / (5 * totalCount))`，`totalCount = 0` 时取 0。
- snapshot 键：`bucket0Count`…`bucket5Count`、`totalCount`、`modeBucket`、`scoreMilli`。
- 越界输入 clamp 到 `[0, 40]` 并累加 `sheetsClampCount`，原始越界值不落桶。

## 二、四闸命令与输出

自检脚本：`/tmp/w622_check.py`，只接收 12 个显式路径（脚本内无 glob、无目录遍历）。命令：

```
python3 /tmp/w622_check.py \
  …/shelfmeniscus7/Model.kt …/shelfmeniscus7/Host.kt …/shelfmeniscus7/Stats.kt …/shelfmeniscus7/SpanBucketHistogramHostTest.kt \
  …/inkpalegreen7/Model.kt …/inkpalegreen7/Host.kt …/inkpalegreen7/Stats.kt …/inkpalegreen7/ChalkBucketHistogramHostTest.kt \
  …/readingchartarium7/Model.kt …/readingchartarium7/Host.kt …/readingchartarium7/Stats.kt …/readingchartarium7/SheetBucketHistogramHostTest.kt
```

脚本输出（本次实跑）：

- `forbidden_import: 0`：无 android / androidx / java.io / java.nio / kotlin.random / Random 引用。
- `forbidden_body_token: 0`：无 println、无系统时钟（currentTimeMillis / nanoTime）、无 Random、无缩进 `const val`。
- `cross_host_import: 0`：三包互不 import，也未 import 其它 host 包。
- `app_pkg_import: 0`：无 `io.legado.app.*` 包内交叉引用。
- `ignore_total: 0`：无 `@Ignore`。
- `placeholder_assertions: 0`：无 `assertTrue(true)` / `assertFalse(false)` / TODO / 占位断言，测试类名与 Host 类名逐字对应。
- `test_total: 54 (must 54)`；`shelfmeniscus7: 18`、`inkpalegreen7: 18`、`readingchartarium7: 18`。
- `test_class_match: True`。
- `handwritten_override: 0`：Stats 为 data class，未手写 copy / equals / hashCode / toString。
- `minByOrNull_pair: 0`：众数遍历未用 minByOrNull，更未返回 Pair。
- `Reset_paren: 0`：Reset 为 object 单例，引用处无括号。
- `benchmark_mismatch: 0`：全部基准序列按公式复算，逐条命中权威期望。

末行原文：`GATE: PASS（四闸全过）`

## 三、五层查重

1. **禁用引用层**：逐行扫描 import 与正文，阻断 android、androidx、java.io、java.nio、kotlin.random、Random、系统时钟、println；本单 12 文件命中 0 处。
2. **跨包隔离层**：解析每条 `io.legado.app.core.host.*` import，落点包名必须与本文件包名一致；三包之间、与其它 host 包之间均无引用，命中 0 处。
3. **命名对应层**：测试类名 = Host 类名 + `Test` 逐字比对；Model / Host / Stats 三类名按本单字段派生，三包命名各自独立无重名。
4. **常量与覆写层**：类体内不出现缩进 `const val`（成员常量一律 `private val`）；Stats 内不出现手写 `copy/equals/hashCode/toString`；companion object 内只放 `val Empty`。
5. **断言与基准层**：剔除占位断言与 `@Ignore`；基准序列按公式独立复算后与权威向量、总数、众数、得分逐条比对，不一致即记 `benchmark_mismatch`；本单 0 处不一致。

## 四、54 条测试清单（每包 18 条）

### A 包 shelfmeniscus7 · SpanBucketHistogramHostTest（18）

1. `sm7 empty state zero and keys`：空态总数 0、众数 0、得分 0、快照键序一致。
2. `sm7 single push twenty lands bucket five`：单点 20 落桶 5。
3. `sm7 single push zero lands bucket zero score zero`：单点 0 落桶 0、得分 0。
4. `sm7 tie mode picks smaller index`：20 与 8 计数并列，众数取小下标 2。
5. `sm7 all buckets uniform`：0/4/8/12/16/20 六桶各 1，众数 0、得分 5000。
6. `sm7 only max bucket score ten thousand`：只落桶 5，得分 10000。
7. `sm7 only zero bucket score zero`：只落桶 0，得分 0。
8. `sm7 baseline seq1 step one`：基准序列一第 1 步。
9. `sm7 baseline seq1 step two`：基准序列一第 2 步。
10. `sm7 baseline seq1 step three`：基准序列一第 3 步。
11. `sm7 baseline seq1 step four`：基准序列一第 4 步。
12. `sm7 baseline seq1 step five final`：基准序列一第 5 步终态。
13. `sm7 baseline seq2 step one`：基准序列二第 1 步。
14. `sm7 baseline seq2 step two`：基准序列二第 2 步。
15. `sm7 baseline seq2 step three final`：基准序列二第 3 步终态。
16. `sm7 clamp upper bound`：200 钳到 20 落桶 5，`spanClampCount +1`。
17. `sm7 clamp lower bound`：-5 钳到 0 落桶 0，`spanClampCount +1`。
18. `sm7 reset clears buckets and total`：Reset 后六桶、总数、众数、得分、当前字段全清。

### B 包 inkpalegreen7 · ChalkBucketHistogramHostTest（18）

1. `ip7 empty state zero and keys`：空态全零、键序一致。
2. `ip7 single push nine lands bucket four`：单点 9 落桶 4。
3. `ip7 single push zero lands bucket zero score zero`：单点 0 落桶 0、得分 0。
4. `ip7 tie mode picks smaller index`：9 与 4 并列，众数取 2。
5. `ip7 all buckets uniform`：0/2/4/6/9 五桶各 1，众数 0、得分 5000。
6. `ip7 only max bucket score ten thousand`：只落桶 4，得分 10000。
7. `ip7 only zero bucket score zero`：只落桶 0，得分 0。
8. `ip7 baseline seq1 step one`：基准序列一第 1 步。
9. `ip7 baseline seq1 step two`：基准序列一第 2 步。
10. `ip7 baseline seq1 step three`：基准序列一第 3 步。
11. `ip7 baseline seq1 step four`：基准序列一第 4 步。
12. `ip7 baseline seq1 step five final`：基准序列一第 5 步终态。
13. `ip7 baseline seq2 step one`：基准序列二第 1 步。
14. `ip7 baseline seq2 step two`：基准序列二第 2 步。
15. `ip7 baseline seq2 step three final`：基准序列二第 3 步终态。
16. `ip7 clamp upper bound`：99 钳到 9 落桶 4，`chalkClampCount +1`。
17. `ip7 clamp lower bound`：-3 钳到 0 落桶 0，`chalkClampCount +1`。
18. `ip7 reset clears buckets and total`：Reset 后五桶与派生量全清。

### C 包 readingchartarium7 · SheetBucketHistogramHostTest（18）

1. `rc7 empty state zero and keys`：空态全零、键序一致。
2. `rc7 single push forty lands bucket five`：单点 40 落桶 5。
3. `rc7 single push zero lands bucket zero score zero`：单点 0 落桶 0、得分 0。
4. `rc7 tie mode picks smaller index`：40 与 16 并列，众数取 2。
5. `rc7 all buckets uniform`：0/8/16/24/32/40 六桶各 1，众数 0、得分 5000。
6. `rc7 only max bucket score ten thousand`：只落桶 5，得分 10000。
7. `rc7 only zero bucket score zero`：只落桶 0，得分 0。
8. `rc7 baseline seq1 step one`：基准序列一第 1 步。
9. `rc7 baseline seq1 step two`：基准序列一第 2 步。
10. `rc7 baseline seq1 step three`：基准序列一第 3 步。
11. `rc7 baseline seq1 step four`：基准序列一第 4 步。
12. `rc7 baseline seq1 step five final`：基准序列一第 5 步终态。
13. `rc7 baseline seq2 step one`：基准序列二第 1 步。
14. `rc7 baseline seq2 step two`：基准序列二第 2 步。
15. `rc7 baseline seq2 step three final`：基准序列二第 3 步终态。
16. `rc7 clamp upper bound`：999 钳到 40 落桶 5，`sheetsClampCount +1`。
17. `rc7 clamp lower bound`：-7 钳到 0 落桶 0，`sheetsClampCount +1`。
18. `rc7 reset clears buckets and total`：Reset 后六桶与派生量全清。

## 五、基准复算表（每步计数向量演化）

复算口径：整除落桶、永久累积；`scoreMilli = floor(10000.0 * 加权和 / (最大下标 * 总数) + 0.5)`（半向上取整）；众数并列取下标最小者。脚本独立复算与权威期望逐条相同，差异 0。

### A 包 span / 4（6 桶，最大下标 5）

序列一 `[20, 8, 0, 16, 4]`

| 步 | 入值 | 落桶 | 计数向量 [b0..b5] | total | mode | scoreMilli |
|---|---|---|---|---|---|---|
| 1 | 20 | 5 | [0,0,0,0,0,1] | 1 | 5 | 10000 |
| 2 | 8 | 2 | [0,0,1,0,0,1] | 2 | 2 | 7000 |
| 3 | 0 | 0 | [1,0,1,0,0,1] | 3 | 0 | 4667 |
| 4 | 16 | 4 | [1,0,1,0,1,1] | 4 | 0 | 5500 |
| 5 | 4 | 1 | [1,1,1,0,1,1] | 5 | 0 | 4800 |

序列二 `[12, 12, 13]`

| 步 | 入值 | 落桶 | 计数向量 [b0..b5] | total | mode | scoreMilli |
|---|---|---|---|---|---|---|
| 1 | 12 | 3 | [0,0,0,1,0,0] | 1 | 3 | 6000 |
| 2 | 12 | 3 | [0,0,0,2,0,0] | 2 | 3 | 6000 |
| 3 | 13 | 3 | [0,0,0,3,0,0] | 3 | 3 | 6000 |

### B 包 chalk / 2（5 桶，最大下标 4）

序列一 `[9, 4, 1, 7, 2]`

| 步 | 入值 | 落桶 | 计数向量 [b0..b4] | total | mode | scoreMilli |
|---|---|---|---|---|---|---|
| 1 | 9 | 4 | [0,0,0,0,1] | 1 | 4 | 10000 |
| 2 | 4 | 2 | [0,0,1,0,1] | 2 | 2 | 7500 |
| 3 | 1 | 0 | [1,0,1,0,1] | 3 | 0 | 5000 |
| 4 | 7 | 3 | [1,0,1,1,1] | 4 | 0 | 5625 |
| 5 | 2 | 1 | [1,1,1,1,1] | 5 | 0 | 5000 |

序列二 `[5, 5, 6]`

| 步 | 入值 | 落桶 | 计数向量 [b0..b4] | total | mode | scoreMilli |
|---|---|---|---|---|---|---|
| 1 | 5 | 2 | [0,0,1,0,0] | 1 | 2 | 5000 |
| 2 | 5 | 2 | [0,0,2,0,0] | 2 | 2 | 5000 |
| 3 | 6 | 3 | [0,0,2,1,0] | 3 | 2 | 5833 |

### C 包 sheets / 8（6 桶，最大下标 5）

序列一 `[40, 16, 8, 32, 24]`

| 步 | 入值 | 落桶 | 计数向量 [b0..b5] | total | mode | scoreMilli |
|---|---|---|---|---|---|---|
| 1 | 40 | 5 | [0,0,0,0,0,1] | 1 | 5 | 10000 |
| 2 | 16 | 2 | [0,0,1,0,0,1] | 2 | 2 | 7000 |
| 3 | 8 | 1 | [0,1,1,0,0,1] | 3 | 1 | 5333 |
| 4 | 32 | 4 | [0,1,1,0,1,1] | 4 | 1 | 6000 |
| 5 | 24 | 3 | [0,1,1,1,1,1] | 5 | 1 | 6000 |

序列二 `[20, 21, 22]`

| 步 | 入值 | 落桶 | 计数向量 [b0..b5] | total | mode | scoreMilli |
|---|---|---|---|---|---|---|
| 1 | 20 | 2 | [0,0,1,0,0,0] | 1 | 2 | 4000 |
| 2 | 21 | 2 | [0,0,2,0,0,0] | 2 | 2 | 4000 |
| 3 | 22 | 2 | [0,0,3,0,0,0] | 3 | 2 | 4000 |

## 六、分桶整除与 mode 并列口径

- **整除落桶**：桶下标 = 钳制后域内值 `//` 除数（A：`/4`，B：`/2`，C：`/8`）。整数整除向下取整，因此域内边界值自然落入末桶：20/4=5、9/2=4、40/8=5。
- **越界不进桶**：原始值小于下界或大于上界时，先 `coerceIn` 钳到边界，钳制值落边界桶，并在 `<字段>ClampCount` 记一次；被拒绝的原始越界值不参与桶下标计算。
- **永久累积**：计数只增不减，无滑动窗口、无衰减；Reset 才把全部桶与总数清零。
- **得分口径**：加权桶位 `Σ(i * count_i)` 除以 `最大下标 * totalCount`，再乘 10000，半向上取整为整数；`totalCount = 0` 时得分直接取 0，不做除法。
- **众数口径**：遍历桶下标，仅在计数严格更大时改写最优下标；计数并列时先遍历到的小下标胜出；全空（最优计数 ≤ 0）时取 0。
- **类型转换**：加权和、总数、最大下标在算分前显式转 `Double`；`round(...)` 结果显式 `toInt()`，无隐式 Int/Long 转换。

## 七、与模板差异

模板 `shelfmeniscus5` 是双字段 flag 状态机（Fit/Widen/Raise 三事件、broad/steep 两个乘积 flag、score 为两字段归一化均值）。本单三包在保留其分层与注释风格的前提下，做了如下结构性替换：

- **Model**：模板持有 `span/rise` 两个字段与两个 Boolean flag；本单 Model 只持有最近一次落桶的单个读数（span / chalk / sheets），无 flag。
- **Event**：模板为 Fit/Widen/Raise/Reset；本单简化为 `Push(字段)` 与 `Reset` 两个事件族，无增量事件。
- **Stats**：模板统计 eventTotal/rejected/clamped/broad/steep/idempotent/success；本单统计 eventTotal/`<字段>ClampCount`/success，无拒绝路径与幂等路径。
- **Host 派生量**：模板派生两个 Boolean flag 与 `scorePermille`；本单派生六个/五个桶计数、totalCount、modeBucket、scoreMilli，内部用 `IntArray` 累积直方图。
- **快照键**：模板快照为字段 + flag + scorePermille；本单快照为 `bucketNCount` 序列 + totalCount + modeBucket + scoreMilli。
- **常量位置**：沿用模板成员常量写法，类体内全部 `private val`，未使用 `const val`；companion object 内只放 `val Empty`。
- **注释风格**：保留「为什么全 val / 为什么 sealed / 守卫口径」这类成段中文注释与 `@param` 说明，判据注释回源 W622 包号。

## 八、遗留风险

- **未本地编译**：按硬约束未跑 gradlew/gradle/javac/kotlinc，语法与类型正确性待云端 CI 编译与单测红绿确认。
- **Reset 不清累计统计**：Reset 按规格只清桶计数与 totalCount；`eventTotal`、`<字段>ClampCount`、`successCount` 仍保留累计值。若后续产品要求 Reset 一并清零统计，需回传调用方确认口径。
- **钳制值落边界桶**：越界输入钳到边界后按边界值落桶（而非丢弃）。这是按「clamp 到域内」口径实现；若后续要求越界值只记钳制计数、不落桶，需调整 `onPush`。
- **半向上取整**：scoreMilli 采用半向上取整（`round`），与 Python `round` 的银行家舍入不同；基准边界值本单未出现 .5 恰好tie 的样本，CI 阶段若出现新样本需复核取整方向。
- **桶容量固定**：桶数与除数写死为成员常量；域内值若后续扩容，需同步调整 `BUCKET_COUNT`、`MAX_BUCKET_INDEX`、`BUCKET_DIVISOR` 三处常量与快照键。

---

域: core/host 纯 JVM 直方图分桶状态机（shelfmeniscus7 / inkpalegreen7 / readingchartarium7）

未验证: 未本地编译（禁本地编译，红绿等 CI）

state: 待验

RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
