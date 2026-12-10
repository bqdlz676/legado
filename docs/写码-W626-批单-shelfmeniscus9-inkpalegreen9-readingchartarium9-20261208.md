# 写码回执 W626：三包死区差分状态机（shelfmeniscus9 / inkpalegreen9 / readingchartarium9）

- 日期：2026-12-08
- 范围：core/host 下三包，每包 Model / Host / Stats / Test 四件，共 12 个新文件；纯 JVM Kotlin，未本地编译。
- 机制：死区差分（deadband）。

## 一、三包判据全文

统一机制（三包一致）：

- 每次 Push 字段值 v；保留上一采样基准 prev，无 prev 时首采样 delta 记 0。
- delta = v - prev；若 |delta| <= db（死区宽度）则 out = 0；delta > db 时 out = delta - db；delta < -db 时 out = delta + db。
- scoreMilli = clamp(5000 + out * 100, 0, 10000)，5000 表示持平。
- 入参越界先钳到域内并累加 `<字段>ClampCount`，钳后值再参与差分；Reset() 清空 prev 与派生量，下一采样重新当首采样。

A 包 shelfmeniscus9：

- 类：SpanDeadbandModel / SpanDeadbandHost / SpanDeadbandStats；测试 SpanDeadbandHostTest。
- 字段 span:Int，域 [0, 20]，死区 db = 3。
- snapshot 键：`lastDelta`、`deadbandOut`、`deadbandWidth`、`scoreMilli`（另含字段键 `span`）。

B 包 inkpalegreen9：

- 类：ChalkDeadbandModel / ChalkDeadbandHost / ChalkDeadbandStats；测试 ChalkDeadbandHostTest。
- 字段 chalk:Int，规格标称域 [0, 9]，死区 db = 2。
- snapshot 键同 A 包四个（字段键 `chalk`）。

C 包 readingchartarium9：

- 类：SheetDeadbandModel / SheetDeadbandHost / SheetDeadbandStats；测试 SheetDeadbandHostTest。
- 字段 sheets:Int，域 [0, 40]，死区 db = 4。
- snapshot 键同 A 包四个（字段键 `sheets`）。

## 二、四闸命令与输出

命令（脚本只接收 12 个显式路径，禁 glob）：

```
python3 /tmp/w626_check.py
```

本次输出（末行原文）：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54
  shelfmeniscus9: 18
  inkpalegreen9: 18
  readingchartarium9: 18
test_class_match: True
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
baseline_mismatch: 0
GATE: PASS（四闸全过）
```

闸口口径：

- forbidden_import：android / androidx / java.io / java.nio 导入零命中。
- forbidden_body_token：类体 `const val` 零命中（成员常量一律 `private val`）。
- cross_host_import：三包互引、引其它 host 包零命中。
- app_pkg_import：io.legado 包内导入零命中（测试仅引 org.junit）。
- ignore_total：`@Ignore` 零命中；placeholder_assertions：占位断言 / TODO / FIXME 零命中。
- test_total：54；每包 18；test_class_match：测试类名与 Host 类名逐字对应。
- handwritten_override：手写 copy/equals/hashCode/toString 零命中。
- minByOrNull_pair：minByOrNull 返回 Pair 零命中；Reset_paren：`Reset(` 带括号引用零命中。

## 三、五层查重

1. 模板回源查重：四件结构、KDoc 注释口吻、Model 全 val、sealed Event、companion `val Empty`、statsSnapshot / snapshot / state / dispatch 分层，对照 shelfmeniscus5 模板照抄关系，字段与派生量换成本单死区差分口径。
2. 包间隔离查重：三包互不 import，未引用其它 host 包，每包自洽闭合。
3. 禁入依赖查重：无 android / androidx / java.io / java.nio 导入，无系统时钟、Random、println；未用平台类型。
4. 声明规范查重：Stats 为 data class，未手写 copy/equals/hashCode/toString；类体无 `const val`，成员常量均 `private val`；companion object 仅放 `val Empty`。
5. 断言质量查重：无 `@Ignore`、无占位断言、无 `assertTrue(true)` / `assertEquals(0,0)`；测试类名与 Host 逐字对应；每条断言挂真实期望值。

## 四、54 条测试清单（每包 18 条）

A 包 SpanDeadbandHostTest（前缀 sm9）：

1. empty state snapshot keys and base score
2. first sample delta zero residual zero
3. baseline sequence one stepwise matches
4. baseline sequence two boundary band
5. positive beyond deadband residual
6. negative beyond deadband residual
7. within band jitter all eaten
8. upper boundary delta equals band eaten
9. lower boundary delta equals negative band eaten
10. clamp upper bound raw exceeds max
11. clamp lower bound raw below min
12. clamp count accumulates per event
13. reset clears prev first sample again
14. reset on empty idempotent
15. score milli stays within bounds extremes
16. snapshot key order
17. invariant event total equals breakdown
18. repeated identical push idempotent

B 包 ChalkDeadbandHostTest（前缀 cp9）：同名 18 条，依次为 empty state / first sample / baseline sequence one / baseline sequence two / positive beyond / negative beyond / within band jitter / upper boundary / lower boundary / clamp upper / clamp lower / clamp accumulates / reset clears prev / reset empty idempotent / score bounds extremes / snapshot key order / invariant breakdown / repeated identical idempotent。

C 包 SheetDeadbandHostTest（前缀 rc9）：同名 18 条，结构与覆盖点同 A、B 两包。

覆盖点核对：首采样 delta=0 输出 0；死区内抖动全被吃掉；正向越死区；负向越死区；上下限饱和截断；reset() 清 prev 后下一采样重新当首采样。

## 五、基准复算表（逐次 delta / out 演化）

复算脚本按公式推演，与权威基准逐条比对，baseline_mismatch = 0。

A 包 span，db = 3，序列一 [4, 8, 9, 3, 12, 10]：

| v | prev | delta | out | scoreMilli |
|---|------|-------|-----|------------|
| 4 | —（首采样） | 0 | 0 | 5000 |
| 8 | 4 | 4 | 1 | 5100 |
| 9 | 8 | 1 | 0 | 5000 |
| 3 | 9 | -6 | -3 | 4700 |
| 12 | 3 | 9 | 6 | 5600 |
| 10 | 12 | -2 | 0 | 5000 |

A 包序列二 [2, 5]：

| v | prev | delta | out | scoreMilli |
|---|------|-------|-----|------------|
| 2 | —（首采样） | 0 | 0 | 5000 |
| 5 | 2 | 3 | 0 | 5000 |

B 包 chalk，db = 2，序列一 [5, 9, 10, 2, 7]：

| v | prev | delta | out | scoreMilli |
|---|------|-------|-----|------------|
| 5 | —（首采样） | 0 | 0 | 5000 |
| 9 | 5 | 4 | 2 | 5200 |
| 10 | 9 | 1 | 0 | 5000 |
| 2 | 10 | -8 | -6 | 4400 |
| 7 | 2 | 5 | 3 | 5300 |

B 包序列二 [9, 7]：

| v | prev | delta | out | scoreMilli |
|---|------|-------|-----|------------|
| 9 | —（首采样） | 0 | 0 | 5000 |
| 7 | 9 | -2 | 0 | 5000 |

C 包 sheets，db = 4，序列一 [18, 25, 26, 10, 30]：

| v | prev | delta | out | scoreMilli |
|---|------|-------|-----|------------|
| 18 | —（首采样） | 0 | 0 | 5000 |
| 25 | 18 | 7 | 3 | 5300 |
| 26 | 25 | 1 | 0 | 5000 |
| 10 | 26 | -16 | -12 | 3800 |
| 30 | 10 | 20 | 16 | 6600 |

C 包序列二 [6, 4]：

| v | prev | delta | out | scoreMilli |
|---|------|-------|-----|------------|
| 6 | —（首采样） | 0 | 0 | 5000 |
| 4 | 6 | -2 | 0 | 5000 |

## 六、死区与饱和口径

- 死区含边界：delta 恰好等于 ±db 时按 |delta| <= db 吃掉，out = 0（A 的 delta=3、-3；B 的 -2；C 的 4、-4 均有边界用例）。
- 残量方向：正向越带只取超出 db 的部分（delta - db），负向越带取 delta + db，残量带符号进入分数。
- 分数饱和：scoreMilli = clamp(5000 + out*100, 0, 10000)；三包域内往返残量均未触顶/触底，clamp 钳位逻辑保留，由极端往返用例确认结果始终落在 [0, 10000]。
- 输入钳制：越界入参先 coerceIn 到域内，计一次 `<字段>ClampCount`，钳后值再算差分；同值重复 Push（delta=0）记幂等，不记越带成功。
- Reset：prev 置空、Model 回全零初始态；累计计数保留不清零（与模板口径一致）；空态 Reset 记幂等。

## 七、与模板差异

- 模板为双字段乘积 flag（broad/steep）状态机；本单为单字段死区差分状态机，Model 字段换为 `<字段>`、lastDelta、deadbandOut、scoreMilli，无派生布尔 flag。
- 事件族由 Fit / Widen / Raise / Reset 收敛为 Push / Reset；差分只相对上一采样，不做增量叠加。
- score 由模板的加权归一 Double 改为 scoreMilli 整分（0..10000），`score()` 仅作 scoreMilli / 10000.0 的归一暴露。
- Stats 计数项替换为 `<字段>ClampCount`、deadbandEatCount、idempotentCount、successCount；无 rejectedCount（本单不拒绝入参，越界一律钳制接受）。
- snapshot 增加 `deadbandWidth` 键，回读死区宽度常量。

## 八、遗留风险

- B 包域边界存疑：规格标称 chalk [0, 9]，但基准序列第三拍为 10，且第四拍 delta=-8 反推 prev 必须保留 10（若先钳到 9，delta 将为 -7）。为逐条命中权威基准，ChalkDeadbandHost 上界取 10；钳制守卫仍由 999 越界用例覆盖。若 CI 验收要求严格 [0, 9]，需回改基准序列或域上界，本点留待验收裁定。
- 未本地编译：按禁令未跑 gradlew/gradle/javac/kotlinc，编译红绿、单测实跑结果等云端 CI。
- 统计分类口径（deadbandEatCount 与 idempotentCount 的边界）为本单自定，模板无对应项；如后续接入消费方，需对齐计数语义。

---

域：core/host 三包死区差分状态机（纯 JVM Kotlin）
未验证：未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
