# W630 批单写码报告：shelfmeniscus11 / inkpalegreen12 / readingchartarium12

日期：2026-12-08
范围：纯 JVM core/host 状态机包，三包各 Model / Host / Stats / Test 四件，共 12 个新文件 + 本报告。
编译口径：禁本地编译（不跑 gradlew/gradle/javac/kotlinc），红绿等云端 CI。

## 一、三包判据全文

### A 包 shelfmeniscus11
- 类：`SpanRingModel` / `SpanRingHost` / `SpanRingStats`。
- 路径：`core/src/main/java/io/legado/app/core/host/shelfmeniscus11/{Model.kt,Host.kt,Stats.kt}`；测试 `core/src/test/java/io/legado/app/core/host/shelfmeniscus11/SpanRingHostTest.kt`。
- 字段 `span: Int`，域内 `[0, 20]`；`sampleMilli = span * 500`。
- snapshot 键：`"sampleMilli"`、`"cursor"`、`"wrapCount"`、`"sumMilli"`、`"scoreMilli"`。
- 权威基准：
  - `[4,8,12,16,20,3]` → `(2000,1,0,2000,500) (4000,2,0,6000,1500) (6000,3,0,12000,3000) (8000,0,1,20000,5000) (10000,1,1,28000,7000) (1500,2,1,25500,6375)`
  - `[2,6]` → `(1000,1,0,1000,250) (3000,2,0,4000,1000)`

### B 包 inkpalegreen12
- 命名说明：`inkpalegreen10` 已被 W628 占用，`inkpalegreen11` 已被 W629 占用，故本单 B 包取 `inkpalegreen12`。
- 类：`ChalkRingModel` / `ChalkRingHost` / `ChalkRingStats`。
- 路径：`core/src/main/java/io/legado/app/core/host/inkpalegreen12/{Model.kt,Host.kt,Stats.kt}`；测试 `core/src/test/java/io/legado/app/core/host/inkpalegreen12/ChalkRingHostTest.kt`。
- 字段 `chalk: Int`，域内 `[0, 9]`；`sampleMilli = chalk * 1000`。
- snapshot 键同 A 包五个。
- 权威基准：
  - `[1,3,5,7,9]` → `(1000,1,0,1000,250) (3000,2,0,4000,1000) (5000,3,0,9000,2250) (7000,0,1,16000,4000) (9000,1,1,24000,6000)`
  - `[2,4]` → `(2000,1,0,2000,500) (4000,2,0,6000,1500)`

### C 包 readingchartarium12
- 类：`SheetRingModel` / `SheetRingHost` / `SheetRingStats`。
- 路径：`core/src/main/java/io/legado/app/core/host/readingchartarium12/{Model.kt,Host.kt,Stats.kt}`；测试 `core/src/test/java/io/legado/app/core/host/readingchartarium12/SheetRingHostTest.kt`。
- 字段 `sheets: Int`，域内 `[0, 40]`；`sampleMilli = sheets * 250`。
- snapshot 键同 A 包五个。
- 权威基准：
  - `[8,16,24,32,40,4]` → `(2000,1,0,2000,500) (4000,2,0,6000,1500) (6000,3,0,12000,3000) (8000,0,1,20000,5000) (10000,1,1,28000,7000) (1000,2,1,25000,6250)`
  - `[4,12]` → `(1000,1,0,1000,250) (3000,2,0,4000,1000)`

### 统一机制（三包一致）
- 固定 4 格环形缓冲，初始全 0；游标 `cursor` 从 0 起。
- 每次 push：把样本毫秒写入 `buf[cursor]`，`cursor + 1`；`cursor` 到达 4 时置 0 且 `wrapCount + 1`。
- `sumMilli` = 四格之和（空格按 0 计）；`scoreMilli = sumMilli / 4`（整除，截断取整）。
- `reset()`：清空格子、`cursor = 0`、`wrapCount = 0`，样本与 Model 一并归零。
- 越界输入 clamp 到域内，累加 `<字段>ClampCount`；样本毫秒一律用 clamp 后的值计算。

## 二、四闸命令与输出

自检脚本：`/tmp/w630_check.py`，只接收 12 个显式路径（脚本内禁 glob / 禁全仓扫描）。

命令：

```
python3 /tmp/w630_check.py \
core/src/main/java/io/legado/app/core/host/shelfmeniscus11/Model.kt \
core/src/main/java/io/legado/app/core/host/shelfmeniscus11/Host.kt \
core/src/main/java/io/legado/app/core/host/shelfmeniscus11/Stats.kt \
core/src/test/java/io/legado/app/core/host/shelfmeniscus11/SpanRingHostTest.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen12/Model.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen12/Host.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen12/Stats.kt \
core/src/test/java/io/legado/app/core/host/inkpalegreen12/ChalkRingHostTest.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium12/Model.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium12/Host.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium12/Stats.kt \
core/src/test/java/io/legado/app/core/host/readingchartarium12/SheetRingHostTest.kt
```

实际输出（原文）：

```
forbidden_import: []
forbidden_body_token: []
cross_host_import: []
app_pkg_import: []
ignore_total: 0
placeholder_assertions: []
test_total: 54
per_pkg_test: {'shelfmeniscus11': 18, 'inkpalegreen12': 18, 'readingchartarium12': 18}
test_class_match: []
handwritten_override: []
minByOrNull_pair: []
Reset_paren: []
gate1: PASS
gate2: PASS
gate3: PASS
gate4: PASS
GATE: PASS（四闸全过）
```

四闸口径：
- 闸一：`forbidden_import`（android / androidx / java.io / java.nio / Random / kotlin.random）+ `forbidden_body_token`（println、Random、系统时钟、类体缩进 `const val`）。
- 闸二：`cross_host_import`（三包互引或引其它 host 包）+ `app_pkg_import`（引 io.legado.app 其它子树）。
- 闸三：`ignore_total`（@Ignore 数）、`placeholder_assertions`（TODO / 占位真断言）、`test_total` 须 54、每包 18、`test_class_match`（测试类名与 Host 逐字对应并引用宿主类）。
- 闸四：`handwritten_override`（手写 copy/equals/hashCode/toString）、`minByOrNull_pair`（lambda 返回 Pair）、`Reset_paren`（object 事件误加括号）。

## 三、五层查重

1. 包名 / 类名查重：`inkpalegreen10`（W628）、`inkpalegreen11`（W629）已占用，本单 B 包取 `inkpalegreen12`；三包目录与类名在本单范围内互不重名，快照键同名属于统一机制约定，不构成冲突。
2. 导入查重：三包互不 import，不 import 其它 host 包；测试只引 JUnit 4 断言与 `@Test`。闸二 `cross_host_import`、`app_pkg_import` 均为空。
3. 快照键查重：三包对外快照五键一致（sampleMilli / cursor / wrapCount / sumMilli / scoreMilli）；统计快照键按字段前缀区分（`spanClampCount` / `chalkClampCount` / `sheetsClampCount`），不会跨包串键。
4. 结构查重：三包均按 Model（不可变 data class + sealed 事件族）/ Host（纯 JVM 状态机）/ Stats（累计 data class）三层拆分；容量 4、域界、换算系数均为顶层 `private const val`，类体内无成员常量，无手写 override。
5. 断言查重：每包基准序列独立用 Python 复算，期望值来自公式推导，不跨包抄写；A/B/C 同形用例的数值随各自换算系数与域界分别落地。

## 四、54 条测试清单

### A 包 shelfmeniscus11（SpanRingHostTest，18 条）
1. `sr11 empty state snapshot keys and zeros`
2. `sr11 first push writes slot zero`
3. `sr11 second push accumulates`
4. `sr11 third push no wrap`
5. `sr11 fourth push wraps to zero`
6. `sr11 fifth push overwrites oldest`
7. `sr11 baseline first sequence six steps`
8. `sr11 baseline second sequence two steps`
9. `sr11 fit upper bound clamps to twenty`
10. `sr11 fit lower bound clamps to zero`
11. `sr11 adjust upper clamp`
12. `sr11 adjust lower clamp`
13. `sr11 reset clears buffer cursor wrap`
14. `sr11 event total counts push and reset`
15. `sr11 score equals sum divided by four`
16. `sr11 success count equals push events`
17. `sr11 reset on empty does not write buffer`
18. `sr11 two wraps after eight pushes`

### B 包 inkpalegreen12（ChalkRingHostTest，18 条）
1. `ip12 empty state snapshot keys and zeros`
2. `ip12 first push writes slot zero`
3. `ip12 second push accumulates`
4. `ip12 third push no wrap`
5. `ip12 fourth push wraps to zero`
6. `ip12 fifth push overwrites oldest`
7. `ip12 baseline first sequence five steps`
8. `ip12 baseline second sequence two steps`
9. `ip12 fit upper bound clamps to nine`
10. `ip12 fit lower bound clamps to zero`
11. `ip12 adjust upper clamp`
12. `ip12 adjust lower clamp`
13. `ip12 reset clears buffer cursor wrap`
14. `ip12 event total counts push and reset`
15. `ip12 score equals sum divided by four`
16. `ip12 success count equals push events`
17. `ip12 reset on empty does not write buffer`
18. `ip12 two wraps after eight pushes`

### C 包 readingchartarium12（SheetRingHostTest，18 条）
1. `rc12 empty state snapshot keys and zeros`
2. `rc12 first push writes slot zero`
3. `rc12 second push accumulates`
4. `rc12 third push no wrap`
5. `rc12 fourth push wraps to zero`
6. `rc12 fifth push overwrites oldest`
7. `rc12 baseline first sequence six steps`
8. `rc12 baseline second sequence two steps`
9. `rc12 fit upper bound clamps to forty`
10. `rc12 fit lower bound clamps to zero`
11. `rc12 adjust upper clamp`
12. `rc12 adjust lower clamp`
13. `rc12 reset clears buffer cursor wrap`
14. `rc12 event total counts push and reset`
15. `rc12 score truncating integer division`
16. `rc12 success count equals push events`
17. `rc12 reset on empty does not write buffer`
18. `rc12 two wraps after eight pushes`

覆盖口径：前 3 次不环绕（用例 2/3/4）、第 4 次写满末格后游标归 0 且 wrapCount=1（用例 5）、第 5 次覆盖最旧格且和随之重算（用例 6）、和始终为四格之和（用例 2–8、15、18）、reset() 归零（用例 13、17）。

## 五、基准复算表（含游标与环绕演化）

复算方式：Python 按统一环形缓冲模型逐格推演，与批单权威基准逐条比对；六组序列结果全部 MATCH。

### A1 `[4,8,12,16,20,3]`，系数 500

| 步 | 入参 | sampleMilli | 写入格 | cursor | wrapCount | sumMilli | scoreMilli | 基准命中 |
|---|---|---|---|---|---|---|---|---|
| 1 | 4 | 2000 | buf[0] | 1 | 0 | 2000 | 500 | 是 |
| 2 | 8 | 4000 | buf[1] | 2 | 0 | 6000 | 1500 | 是 |
| 3 | 12 | 6000 | buf[2] | 3 | 0 | 12000 | 3000 | 是 |
| 4 | 16 | 8000 | buf[3] | 0 | 1 | 20000 | 5000 | 是 |
| 5 | 20 | 10000 | buf[0] | 1 | 1 | 28000 | 7000 | 是 |
| 6 | 3 | 1500 | buf[1] | 2 | 1 | 25500 | 6375 | 是 |

### A2 `[2,6]`，系数 500

| 步 | 入参 | sampleMilli | 写入格 | cursor | wrapCount | sumMilli | scoreMilli | 基准命中 |
|---|---|---|---|---|---|---|---|---|
| 1 | 2 | 1000 | buf[0] | 1 | 0 | 1000 | 250 | 是 |
| 2 | 6 | 3000 | buf[1] | 2 | 0 | 4000 | 1000 | 是 |

### B1 `[1,3,5,7,9]`，系数 1000

| 步 | 入参 | sampleMilli | 写入格 | cursor | wrapCount | sumMilli | scoreMilli | 基准命中 |
|---|---|---|---|---|---|---|---|---|
| 1 | 1 | 1000 | buf[0] | 1 | 0 | 1000 | 250 | 是 |
| 2 | 3 | 3000 | buf[1] | 2 | 0 | 4000 | 1000 | 是 |
| 3 | 5 | 5000 | buf[2] | 3 | 0 | 9000 | 2250 | 是 |
| 4 | 7 | 7000 | buf[3] | 0 | 1 | 16000 | 4000 | 是 |
| 5 | 9 | 9000 | buf[0] | 1 | 1 | 24000 | 6000 | 是 |

### B2 `[2,4]`，系数 1000

| 步 | 入参 | sampleMilli | 写入格 | cursor | wrapCount | sumMilli | scoreMilli | 基准命中 |
|---|---|---|---|---|---|---|---|---|
| 1 | 2 | 2000 | buf[0] | 1 | 0 | 2000 | 500 | 是 |
| 2 | 4 | 4000 | buf[1] | 2 | 0 | 6000 | 1500 | 是 |

### C1 `[8,16,24,32,40,4]`，系数 250

| 步 | 入参 | sampleMilli | 写入格 | cursor | wrapCount | sumMilli | scoreMilli | 基准命中 |
|---|---|---|---|---|---|---|---|---|
| 1 | 8 | 2000 | buf[0] | 1 | 0 | 2000 | 500 | 是 |
| 2 | 16 | 4000 | buf[1] | 2 | 0 | 6000 | 1500 | 是 |
| 3 | 24 | 6000 | buf[2] | 3 | 0 | 12000 | 3000 | 是 |
| 4 | 32 | 8000 | buf[3] | 0 | 1 | 20000 | 5000 | 是 |
| 5 | 40 | 10000 | buf[0] | 1 | 1 | 28000 | 7000 | 是 |
| 6 | 4 | 1000 | buf[1] | 2 | 1 | 25000 | 6250 | 是 |

### C2 `[4,12]`，系数 250

| 步 | 入参 | sampleMilli | 写入格 | cursor | wrapCount | sumMilli | scoreMilli | 基准命中 |
|---|---|---|---|---|---|---|---|---|
| 1 | 4 | 1000 | buf[0] | 1 | 0 | 1000 | 250 | 是 |
| 2 | 12 | 3000 | buf[1] | 2 | 0 | 4000 | 1000 | 是 |

差异说明：复算值与权威基准逐字段相等，无差异；整除截断口径下，C 包用例 `sheets=1`（样本 250，sum 250，score 62）单独覆盖余数丢弃路径。

## 六、环绕与空格口径

- 空格口径：尚未写入的格子按 0 计入 `sumMilli`；因此前三次推送的和等于已写样本之和，第四次写满后和为四格之和。
- 环绕口径：第四次推送写入 `buf[3]` 后游标越过第 4 格，`cursor` 归 0，`wrapCount` 置 1；此后每次推送覆盖当前最旧格，`wrapCount` 只在游标回绕时递增，与覆盖动作不重复计数。
- 覆盖口径：第五次推送写回 `buf[0]`，最旧样本被替换，`sumMilli` 用替换后的四格重新求和；不保留被覆盖样本的历史值。
- 重置口径：`Reset` 把四格清零、游标归 0、环绕计数归零、最近样本与 Model 归默认；`resetCount` 累加，不计入 `successCount`。
- 钳制口径：入参或增量先 `coerceIn` 到域内，钳制发生才累加 `<字段>ClampCount`；样本毫秒始终用钳制后的值计算，不存在「越界原值进缓冲」的路径。

## 七、与模板（shelfmeniscus5）差异

1. 状态机形态：模板是双字段（span/rise）乘积 / 交叉相乘派生布尔 flag 的判定机；本单三包是单字段四格环形缓冲采样机，无派生布尔 flag。
2. 拒绝路径：模板存在 `rejectedCount`（负入参拒绝、状态与计数不动）；本单越界一律钳制接受，无拒绝路径，统计键改为 `<字段>ClampCount`。
3. 统计字段：模板为 eventTotal / rejectedCount / clampedCount / broadCount / steepCount / idempotentCount / successCount；本单为 eventTotal / `<字段>ClampCount` / successCount / resetCount，另设 resetCount 承接重置事件。
4. 快照键：模板为 span / rise / broad / steep / scorePermille；本单为 sampleMilli / cursor / wrapCount / sumMilli / scoreMilli 五个环形缓冲量。
5. 常量落点：模板阈值与系数为顶层 `private const val`；本单沿用同一落点（容量 4、域界、换算系数），类体内不写 `const val`，成员常量如需声明一律 `private val`（本单类体内无成员常量）。
6. 事件族：模板 Fit 双参、Widen / Raise 分字段增量；本单 Fit 单参、Adjust 统一增量，Reset 同为 object 单例。
7. 评分口径：模板 `score()` 返回 Double 并配 permille 取整；本单 `scoreMilli` 为 `sumMilli / 4` 的整除 Int，无 Double 评分。

## 八、遗留风险

1. 未本地编译：按禁本地编译约束，未跑 gradlew/gradle/javac/kotlinc；语法与类型正确性待云端 CI 验证，红绿以 CI 为准。
2. 整数边界：三包最大样本分别为 10000 / 9000 / 10000，四格之和上限 40000 / 36000 / 40000，远低于 Int 上限；未额外做溢出保护，若后续放大域界需重估。
3. 测试框架：沿用模板的 JUnit 4 断言写法；若宿主模块后续切换 JUnit 平台，断言导入需同步调整。
4. 空数据 / 断线边界：本包为纯内存状态机，无网络与持久化依赖；空态、连续 Reset、单格重复写入均有对应用例覆盖。
5. 跨模块影响：三包互不依赖，也未被既有模块引用；接入层若复用本快照键名，需注意五键与模板 permille 键不可混用。

---

域：core/host 纯 JVM 四格环形缓冲状态机（shelfmeniscus11 / inkpalegreen12 / readingchartarium12）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
