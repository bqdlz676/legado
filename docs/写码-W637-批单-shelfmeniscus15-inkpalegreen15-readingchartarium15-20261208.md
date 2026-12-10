# W637 批单交付报告：shelfmeniscus15 / inkpalegreen15 / readingchartarium15

- 批单日期：2026-12-08
- 形态：纯 JVM core/host 状态机包，Kotlin；三包互不 import，不引用其它 host 包。
- 交付物：12 个源码/测试文件 + 本报告。

## 一、判据全文

1. 机制（快慢双窗对比）：每次 push 把 `sampleMilli` 入窗，窗口最多 4 条，满则挤掉最旧；`fastMilli` = 最近 2 条样本毫秒之和整除条数（不足按实际条数），`slowMilli` = 窗口全部样本之和整除条数；`scoreMilli = clamp(5000 + fastMilli - slowMilli, 0, 10000)`；`reset()` 清空窗口。
2. A 包 `shelfmeniscus15`：类 `SpanDualWindowModel / SpanDualWindowHost / SpanDualWindowStats`；字段 `span:Int 0..20`；`sampleMilli = span * 500`。
3. B 包 `inkpalegreen15`：类 `ChalkDualWindowModel / ChalkDualWindowHost / ChalkDualWindowStats`；字段 `chalk:Int 0..9`；`sampleMilli = chalk * 1000`。
4. C 包 `readingchartarium15`：类 `SheetDualWindowModel / SheetDualWindowHost / SheetDualWindowStats`；字段 `sheets:Int 0..40`；`sampleMilli = sheets * 250`。
5. 三包 snapshot 键均为：`sampleMilli`、`fastMilli`、`slowMilli`、`windowCount`、`scoreMilli`。
6. 硬约束：纯 JVM（禁 android/androidx/java.io/java.nio、系统时钟、Random、println）；Stats 为 data class，禁手写 copy/equals/hashCode/toString；companion 只放 `val Empty`；类体禁 `const val`，成员常量一律 `private val`；类体属性初始化不得前向引用后面才声明的属性，初始化常量放顶层 `private const val`；Double 字面量带小数点；when 多语句加花括号；Int/Long 显式转换；不用 `StringBuilder(Char)`、不用 `IntRange.end`；`minByOrNull` lambda 不返回 Pair；越界输入 clamp 到域内并累加 `<字段>ClampCount`，用 clamp 后的值算 sampleMilli；每包 18 条 `@Test`（共 54），测试类名与 Host 逐字对应，断言真实期望值，禁占位断言、禁 `@Ignore`；禁 git、禁本地编译、禁全仓扫描。

## 二、四闸输出

自检脚本 `/tmp/w637_check.py`，仅接收 12 个显式路径，结果原文如下：

```
forbidden_import: 0 []
forbidden_body_token: 0 []
cross_host_import: 0 []
app_pkg_import: 0 []
ignore_total: 0
placeholder_assertions: 0 []
test_total: 54
per_package: {'shelfmeniscus15': 18, 'inkpalegreen15': 18, 'readingchartarium15': 18}
test_class_match: []
handwritten_override: 0 []
minByOrNull_pair: 0 []
Reset_paren: 0 []
forward_ref: 0 []
GATE: PASS（四闸全过）
```

- 闸一（依赖闸）：无 forbidden_import、无 forbidden_body_token、无 cross_host_import、无 app_pkg_import。
- 闸二（规格闸）：无 `@Ignore`、无占位断言、无手写覆写、无 `minByOrNull` 返回 Pair、无 `Reset()` 单例加括号。
- 闸三（数量闸）：test_total = 54，三包各 18。
- 闸四（命名闸）：测试类名与 Host 逐字对应，无前后向属性引用。

## 三、五层查重

1. 包名层：`shelfmeniscus15`、`inkpalegreen15`、`readingchartarium15` 与既有 2~14 号同族包不冲突，目录独立。
2. 类名层：`Span/Chalk/Sheet` 前缀区分 Model/Host/Stats/Event，三包类名互不重名，也不与模板 `SpanRise*` 重名。
3. 事件层：事件族分别为 `SpanDualWindowEvent / ChalkDualWindowEvent / SheetDualWindowEvent`，`Sample` 载荷字段名随本包字段（span/chalk/sheets）。
4. 快照键层：三包统一五键，键序一致；统计键分别为 `spanClampCount / chalkClampCount / sheetsClampCount`，加 `eventTotal/pushCount/resetCount`，无跨包撞键。
5. 常量层：域界、倍率、窗长、评分基准/上下限全部提为本文件顶层 `private const val`，类体内只出现 `private var/val` 成员，无跨包共享常量。

## 四、54 条测试清单

### A 包 shelfmeniscus15（SpanDualWindowHostTest，18 条）

1. `sdw15 empty state defaults and keys` — 空态默认值与五键键序。
2. `sdw15 single sample fast equal slow score base` — 单样本快慢相等，评分持平 5000。
3. `sdw15 baseline step one` — 基准第 1 条。
4. `sdw15 baseline step two` — 基准第 2 条。
5. `sdw15 baseline step three upward` — 三样本快窗高于慢窗，上行 6167。
6. `sdw15 baseline step four full window` — 满 4 条，上行 6000。
7. `sdw15 baseline step five evict downward` — 挤最旧后快窗低于慢窗，回落 4500。
8. `sdw15 two equal samples score base` — 两样本相等，持平 5000。
9. `sdw15 upper extreme score ceiling` — 低低高高，评分触顶 10000。
10. `sdw15 lower extreme score floor` — 高高低低，评分触底 0。
11. `sdw15 clamp upper input` — 上界钳制，按钳后值算样本。
12. `sdw15 clamp lower input` — 下界钳制，按钳后值算样本。
13. `sdw15 two clamps counted separately` — 两次越界各计一次钳制。
14. `sdw15 reset clears window` — Reset 清空窗口与派生字段。
15. `sdw15 reset then fresh sample restarts window` — 复位后再推样本，窗口重新单条起步。
16. `sdw15 invariant event total equals breakdown` — eventTotal == pushCount + resetCount。
17. `sdw15 window capped at four after five pushes` — 第 5 条入窗后条数仍为 4。
18. `sdw15 companion empty baseline` — `Empty` 空基线。

### B 包 inkpalegreen15（ChalkDualWindowHostTest，18 条）

1. `cdw15 empty state defaults and keys`
2. `cdw15 single sample fast equal slow score base`
3. `cdw15 baseline step one`
4. `cdw15 baseline step two`
5. `cdw15 baseline step three upward`
6. `cdw15 baseline step four full window`
7. `cdw15 baseline step five evict downward`
8. `cdw15 two equal samples score base`
9. `cdw15 upper reachable score near ceiling`（域内极值 9500，未触顶 10000）
10. `cdw15 lower reachable score near floor`（域内极值 500，未触底 0）
11. `cdw15 clamp upper input`
12. `cdw15 clamp lower input`
13. `cdw15 two clamps counted separately`
14. `cdw15 reset clears window`
15. `cdw15 reset then fresh sample restarts window`
16. `cdw15 invariant event total equals breakdown`
17. `cdw15 window capped at four after five pushes`
18. `cdw15 companion empty baseline`

### C 包 readingchartarium15（SheetDualWindowHostTest，18 条）

1. `shdw15 empty state defaults and keys`
2. `shdw15 single sample fast equal slow score base`
3. `shdw15 baseline step one`
4. `shdw15 baseline step two`
5. `shdw15 baseline step three upward`
6. `shdw15 baseline step four full window`
7. `shdw15 baseline step five evict downward`
8. `shdw15 two equal samples score base`
9. `shdw15 upper extreme score ceiling`
10. `shdw15 lower extreme score floor`
11. `shdw15 clamp upper input`
12. `shdw15 clamp lower input`
13. `shdw15 two clamps counted separately`
14. `shdw15 reset clears window`
15. `shdw15 reset then fresh sample restarts window`
16. `shdw15 invariant event total equals breakdown`
17. `shdw15 window capped at four after five pushes`
18. `shdw15 companion empty baseline`

## 五、基准复算表（含快慢窗演化）

### A 包 span [10,14,20,12,18]，sampleMilli = span*500

| 步 | 入窗样本（毫秒） | fastMilli | slowMilli | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 5000 | 5000 | 5000 | 5000 | 1 |
| 2 | 5000,7000 | 6000 | 6000 | 5000 | 2 |
| 3 | 5000,7000,10000 | 8500 | 7333 | 6167 | 3 |
| 4 | 5000,7000,10000,6000 | 8000 | 7000 | 6000 | 4 |
| 5 | 7000,10000,6000,9000 | 7500 | 8000 | 4500 | 4 |

### B 包 chalk [4,6,9,5,8]，sampleMilli = chalk*1000

| 步 | 入窗样本（毫秒） | fastMilli | slowMilli | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 4000 | 4000 | 4000 | 5000 | 1 |
| 2 | 4000,6000 | 5000 | 5000 | 5000 | 2 |
| 3 | 4000,6000,9000 | 7500 | 6333 | 6167 | 3 |
| 4 | 4000,6000,9000,5000 | 7000 | 6000 | 6000 | 4 |
| 5 | 6000,9000,5000,8000 | 6500 | 7000 | 4500 | 4 |

### C 包 sheets [12,20,30,16,26]，sampleMilli = sheets*250

| 步 | 入窗样本（毫秒） | fastMilli | slowMilli | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 3000 | 3000 | 3000 | 5000 | 1 |
| 2 | 3000,5000 | 4000 | 4000 | 5000 | 2 |
| 3 | 3000,5000,7500 | 6250 | 5166 | 6084 | 3 |
| 4 | 3000,5000,7500,4000 | 5750 | 4875 | 5875 | 4 |
| 5 | 5000,7500,4000,6500 | 5250 | 5750 | 4500 | 4 |

三组基准均已用 python3 独立复算，与测试断言逐条一致。

## 六、整除与截断口径

1. 均值一律整数整除（向下取整）：fast = 尾部之和 // 尾部条数，slow = 全部之和 // 条数；条数为 1 时快慢相等。
2. 评分：`raw = 5000 + fastMilli - slowMilli`，再 `coerceIn(0, 10000)`；5000 为持平，正值上行，负值回落。
3. 入参钳制：`coerceIn(下界, 上界)`，钳后值才参与 `sampleMilli` 计算；原始值与钳后值不等即记一次 `<字段>ClampCount`。
4. 窗口淘汰：满 4 条时 `removeAt(0)` 挤最旧，新样本追加尾部；Reset 清空列表并回到全零默认模型。

## 七、与模板差异

1. 模板 `SpanRise` 为双乘积 flag 状态机（broad/steep + Fit/Widen/Raise）；本批三包改为快慢双窗时序状态机，事件仅 `Sample` 与 `Reset`。
2. 模板派生分 `score(): Double` 与 `scorePermille`；本批派生字段为 `fastMilli/slowMilli/scoreMilli`，全部 Int，不再产出 Double 评分。
3. 统计口径：模板有 rejected/broad/steep/idempotent/success；本批为 eventTotal、`<字段>ClampCount`、pushCount、resetCount，与双窗机制对齐。
4. 结构沿用模板：Model 全 val data class、sealed 事件族、Host 私有 model/stats/window、snapshot/statsSnapshot/state/dispatch 四入口、companion `Empty`、顶层 private const 常量、中文注释与「为什么」说明风格保持一致。

## 八、遗留风险

1. 未本地编译（禁本地编译，红绿等 CI）；语法、类型与 JUnit 装配待云端 CI 与单测确认。
2. B 包域内极值受倍率 1000 与上界 9 限制，可达评分上沿 9500、下沿 500，天然不触及 10000/0 截断边界；截断逻辑由 A、C 包触顶/触底用例覆盖，B 包仅验证域内极值。
3. 窗口用 `MutableList` 头删尾插，样本量级为个位数，无性能压力；若后续窗长放大需重估淘汰复杂度。
4. 统计字段未保留 idempotent 口径：当前每次 Sample 都入窗并计 pushCount，重复同值不判幂等；如后续需要幂等统计需另立口径。

域: core/host 纯 JVM 快慢双窗状态机三包
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
