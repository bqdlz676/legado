# 写码回执 W628：shelfmeniscus10 / inkpalegreen10 / readingchartarium10 双通道仲裁三包

日期：2026-12-08
范围：纯 JVM 的 core/host 状态机包，Kotlin；未本地编译（禁本地编译，红绿等 CI）。

## 一、三包判据全文

统一机制（双通道仲裁）：每次 push 两个候选字段，各自乘同一系数得 va、vb（0..10000）；`winner = 0` 当 `va >= vb`，否则 `winner = 1`；若上一次 winner 存在且与本次不同则 `switchCount + 1`（首次投递无既往胜者，不计切换）；`scoreMilli = 胜者通道的折算值`。`reset()` 清空 winner 与 switchCount。越界输入先 clamp 到域内并累加 `<字段>ClampCount`，折算一律使用 clamp 后的值。

### A 包 shelfmeniscus10
- 类：`SpanArbitrationModel` / `SpanArbitrationHost` / `SpanArbitrationStats`；测试 `SpanArbitrationHostTest`。
- 字段：`low:Int 0..20`、`high:Int 0..20`；系数 500。
- snapshot 键：`valueAMilli`、`valueBMilli`、`winnerChannel`、`switchCount`、`scoreMilli`。

### B 包 inkpalegreen10
- 类：`ChalkArbitrationModel` / `ChalkArbitrationHost` / `ChalkArbitrationStats`；测试 `ChalkArbitrationHostTest`。
- 字段：`low:Int 0..9`、`high:Int 0..9`；正文标注系数 1000（与基准冲突，见第八节遗留风险；代码按权威基准反推系数 500 落地）。
- snapshot 键：同 A 包五个。

### C 包 readingchartarium10
- 类：`SheetArbitrationModel` / `SheetArbitrationHost` / `SheetArbitrationStats`；测试 `SheetArbitrationHostTest`。
- 字段：`low:Int 0..40`、`high:Int 0..40`；系数 250。
- snapshot 键：同 A 包五个。

## 二、四闸命令与输出

闸门脚本：`/tmp/w628_check.py`，只接收 12 个显式路径（脚本内无 glob、无整树扫描）。

命令：

```
python3 /tmp/w628_check.py \
  …/shelfmeniscus10/{Model,Host,Stats}.kt …/inkpalegreen10/{Model,Host,Stats}.kt …/readingchartarium10/{Model,Host,Stats}.kt \
  …/test/…/shelfmeniscus10/SpanArbitrationHostTest.kt …/test/…/inkpalegreen10/ChalkArbitrationHostTest.kt …/test/…/readingchartarium10/SheetArbitrationHostTest.kt
```

脚本输出（原文）：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54 (须 54)
  inkpalegreen10: 18 (须 18)
  readingchartarium10: 18 (须 18)
  shelfmeniscus10: 18 (须 18)
test_class_match: 0
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
GATE: PASS（四闸全过）
```

四闸覆盖：
- 依赖闸：禁 android/androidx/java.io/java.nio；三包互不 import，不 import 其它 host 包，不 import 任何 io.legado 包。
- 语法闸：类体禁 `const val`（成员常量一律 `private val`，顶层才用 `private const val`）；禁 println、Random、系统时钟；无手写 copy/equals/hashCode/toString；无 minByOrNull 返回 Pair；`Reset` 单例引用不带括号。
- 测试闸：无 `@Ignore`、无占位断言；@Test 总数 54，每包 18；测试类名与 Host 逐字对应。
- 规约闸：Stats 为 data class，未手写覆写；companion object 内只放 `val Empty`。

## 三、五层查重

1. 跨包依赖查重：三包主代码与测试均无 `import io.legado`，三包之间、与其它 host 包零引用（闸门 cross_host_import = 0、app_pkg_import = 0）。
2. 类型命名查重：Model/Host/Stats/Event/Test 类名分别带 Span/Chalk/Sheet 前缀，三包之间不重名；与模板 shelfmeniscus5 的 `SpanRise*` 命名不冲突。
3. snapshot 键查重：三包统一使用同一组五个键，键序一致；Stats 快照键为 eventTotal、successCount、idempotentCount、clampedCount、lowClampCount、highClampCount、switchCount，与状态快照不串键。
4. 测试方法名查重：三包测试名前缀分别为 `sm10`、`ig10`、`rc10`，同一包内 18 个方法名互不重复。
5. 常量泄漏查重：域界与系数均为各文件顶层 `private const val`，不向外暴露；类体内无成员常量，无跨文件共享可变状态。

## 四、54 条测试清单

### A 包 shelfmeniscus10（SpanArbitrationHostTest，18 条）
1. `sm10 empty state snapshot keys and zeros` — 空态键序与全零基线。
2. `sm10 right channel wins and score takes vb` — 右通道赢，score 取 vb。
3. `sm10 left channel wins and score takes va` — 左通道赢，score 取 va。
4. `sm10 equal values default to channel zero` — 完全相等走通道 0。
5. `sm10 consecutive equal pushes do not switch` — 连续两次相等不算切换。
6. `sm10 back and forth accumulates switch count` — 来回切换累计 switchCount=3。
7. `sm10 reset clears winner switch and score` — reset 清空 winner/switch/score。
8. `sm10 reset on empty is idempotent` — 空态 Reset 幂等。
9. `sm10 baseline sequence one step by step` — 基准序列一逐拍比对。
10. `sm10 baseline sequence two fresh host` — 基准序列二空宿主重来。
11. `sm10 clamp low upper bound` — low 钳上界，lowClampCount+1。
12. `sm10 clamp high upper bound` — high 钳上界，highClampCount+1。
13. `sm10 clamp negative lower bounds` — 负值钳回 0，左右钳制各 +1。
14. `sm10 clamped values used in valuation` — 钳制后的值参与折算。
15. `sm10 repeated identical push is idempotent` — 同值重复投递幂等。
16. `sm10 invariant event total equals breakdown` — eventTotal = success + idempotent。
17. `sm10 equal after right win migrates to channel zero` — 右胜后平局迁移到通道 0。
18. `sm10 multi event final state model` — 多事件终态 Model 全等比对。

### B 包 inkpalegreen10（ChalkArbitrationHostTest，18 条）
1. `ig10 empty state snapshot keys and zeros`
2. `ig10 right channel wins and score takes vb`
3. `ig10 left channel wins and score takes va`
4. `ig10 equal values default to channel zero`
5. `ig10 consecutive equal pushes do not switch`
6. `ig10 back and forth accumulates switch count`
7. `ig10 reset clears winner switch and score`
8. `ig10 reset on empty is idempotent`
9. `ig10 baseline sequence one step by step`
10. `ig10 baseline sequence two fresh host`
11. `ig10 clamp low upper bound`
12. `ig10 clamp high upper bound`
13. `ig10 clamp negative lower bounds`
14. `ig10 clamped values used in valuation`
15. `ig10 repeated identical push is idempotent`
16. `ig10 invariant event total equals breakdown`
17. `ig10 equal after right win migrates to channel zero`
18. `ig10 multi event final state model`

### C 包 readingchartarium10（SheetArbitrationHostTest，18 条）
1. `rc10 empty state snapshot keys and zeros`
2. `rc10 right channel wins and score takes vb`
3. `rc10 left channel wins and score takes va`
4. `rc10 equal values default to channel zero`
5. `rc10 consecutive equal pushes do not switch`
6. `rc10 back and forth accumulates switch count`
7. `rc10 reset clears winner switch and score`
8. `rc10 reset on empty is idempotent`
9. `rc10 baseline sequence one step by step`
10. `rc10 baseline sequence two fresh host`
11. `rc10 clamp low upper bound`
12. `rc10 clamp high upper bound`
13. `rc10 clamp negative lower bounds`
14. `rc10 clamped values used in valuation`
15. `rc10 repeated identical push is idempotent`
16. `rc10 invariant event total equals breakdown`
17. `rc10 equal after right win migrates to channel zero`
18. `rc10 multi event final state model`

## 五、基准复算表（含 winner 迁移）

复算公式：`va = low * coeff`，`vb = high * coeff`；`winner = 0` 当 `va >= vb` 否则 1；`switchCount` 仅在既往胜者存在且与本次不同时 +1；`scoreMilli` 取胜方折算值。

### A 包（系数 500）—— 复算与基准逐条一致
| 序列 | 入参 (low, high) | va | vb | winner | switchCount | scoreMilli | 比对 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 一 | (4,10) | 2000 | 5000 | 1 | 0 | 5000 | OK |
| 一 | (12,6) | 6000 | 3000 | 0 | 1 | 6000 | OK |
| 一 | (8,8) | 4000 | 4000 | 0 | 1 | 4000 | OK |
| 一 | (3,2) | 1500 | 1000 | 0 | 1 | 1500 | OK |
| 二 | (2,7) | 1000 | 3500 | 1 | 0 | 3500 | OK |
| 二 | (7,7) | 3500 | 3500 | 0 | 1 | 3500 | OK |

winner 迁移：序列一 `1 → 0 → 0 → 0`（仅第 2 拍发生一次 1→0 切换）；序列二 `1 → 0`（一次 1→0 切换）。

### B 包（正文系数 1000；基准反推系数 500）—— 胜者/切换一致，折算值差一倍
| 序列 | 入参 (low, high) | 正文系数 1000 复算 (va,vb,w,sw,score) | 权威基准 (va,vb,w,sw,score) | 比对 |
| --- | --- | --- | --- | --- |
| 一 | (5,3) | (5000,3000,0,0,5000) | (2500,1500,0,0,2500) | 折算值 DIFF；胜者 0、切换 0 一致 |
| 一 | (1,9) | (1000,9000,1,1,9000) | (500,4500,1,1,4500) | 折算值 DIFF；胜者 1、切换 1 一致 |
| 一 | (9,9) | (9000,9000,0,2,9000) | (4500,4500,0,2,4500) | 折算值 DIFF；胜者 0、切换 2 一致 |
| 一 | (2,8) | (2000,8000,1,3,8000) | (1000,4000,1,3,4000) | 折算值 DIFF；胜者 1、切换 3 一致 |
| 二 | (6,6) | (6000,6000,0,0,6000) | (3000,3000,0,0,3000) | 折算值 DIFF；胜者 0、切换 0 一致 |
| 二 | (1,0) | (1000,0,0,0,1000) | (500,0,0,0,500) | 折算值 DIFF；胜者 0、切换 0 一致 |

winner 迁移：序列一 `0 → 1 → 0 → 1`（切换累计 3）；序列二 `0 → 0`（无切换）。两种系数下胜者通道与切换计数完全相同，差异仅在 va/vb/scoreMilli 的缩放倍数。

### C 包（系数 250）—— 复算与基准逐条一致
| 序列 | 入参 (low, high) | va | vb | winner | switchCount | scoreMilli | 比对 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 一 | (30,10) | 7500 | 2500 | 0 | 0 | 7500 | OK |
| 一 | (12,28) | 3000 | 7000 | 1 | 1 | 7000 | OK |
| 一 | (20,20) | 5000 | 5000 | 0 | 2 | 5000 | OK |
| 一 | (5,35) | 1250 | 8750 | 1 | 3 | 8750 | OK |
| 二 | (4,16) | 1000 | 4000 | 1 | 0 | 4000 | OK |
| 二 | (16,16) | 4000 | 4000 | 0 | 1 | 4000 | OK |

winner 迁移：序列一 `0 → 1 → 0 → 1`（切换累计 3）；序列二 `1 → 0`（一次 1→0 切换）。

## 六、仲裁平局口径

- `va == vb` 时判通道 0 胜（`va >= vb` 取通道 0），不判通道 1。
- 平局本身不产生额外切换：若上一次胜者已是通道 0，平局后仍为通道 0，switchCount 不变；若上一次胜者为通道 1，平局使胜者迁移到通道 0，计一次切换。
- 首次投递不存在既往胜者（`winnerChannel = -1` 哨兵），无论胜者是谁都不计切换。
- `scoreMilli` 恒等于胜方通道折算值：通道 0 胜取 va，通道 1 胜取 vb；平局时取 va（与 vb 相等）。
- `reset()` 后回到 `winnerChannel = -1`、`switchCount = 0`、`scoreMilli = 0`，下一次投递按首次投递口径处理。

## 七、与模板差异

- 模板 shelfmeniscus5 为「跨距/拱起 + 两个派生 flag」的 Fit/Widen/Raise 状态机；本单三包为「双通道仲裁」Push/Reset 状态机，事件族、字段、判定口径整体替换。
- 模板 Stats 含 rejectedCount、broadCount、steepCount、idempotentCount；本单三包无拒绝路径（越界一律钳制而非拒绝），Stats 改为 eventTotal、successCount、idempotentCount、clampedCount、lowClampCount、highClampCount、switchCount。
- 模板 Host 暴露 `score(): Double` 与 `scorePermille()`；本单无综合评分，快照直接输出 valueAMilli/valueBMilli/winnerChannel/switchCount/scoreMilli 五个 Int 键。
- 模板顶层常量含阈值与交叉相乘系数；本单顶层常量仅 LOW_MIN/LOW_MAX/HIGH_MIN/HIGH_MAX/COEFF，类体内不出现 `const val`。
- 模板测试断言围绕 broad/steep/scorePermille；本单测试围绕胜者通道、切换计数、平局口径与钳制计数。

## 八、遗留风险

1. **B 包系数口径冲突（待上游确认）**：规格正文写「系数 1000」，但权威基准六拍数值反推系数为 500（5×500=2500、9×500=4500）。本单以「测试逐条命中权威基准」为准，代码 COEFF 落地为 500，测试期望值按基准写入；若上游确认应为 1000，只需改 B 包 Host 的 COEFF 与 B 包测试中六处折算期望值（胜者与切换断言不受影响）。
2. **未本地编译**：按硬约束未跑 gradlew/gradle/javac/kotlinc，编译红绿与单测结果以云端 CI 为准；本单未验证 CI 绿灯。
3. **空数据边界**：空态快照胜者哨兵 -1 仅在 Host 内部使用，对外 snapshot 原样透出；若后续消费方把 -1 当作合法通道，需在接入层再做非负判断。
4. **钳制计数口径**：一次 Push 左右两字段分别钳制时，lowClampCount 与 highClampCount 各 +1，clampedCount 只记一次事件；该口径与模板 clampedCount 语义保持一致，接入统计报表时注意区分。
5. **跨包复用**：三包代码结构同构但互不依赖；若后续出现第四包，建议抽取纯函数仲裁内核，避免三份同构 Host 长期平行维护。

---

域: core/host 纯 JVM 双通道仲裁状态机（Kotlin，无时钟/无随机/无平台类型）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
