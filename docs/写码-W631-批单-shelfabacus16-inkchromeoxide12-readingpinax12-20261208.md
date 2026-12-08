# W631 批单：三包抖动度状态机（shelfabacus16 / inkchromeoxide12 / readingpinax12）

## 一、判据全文

- 任务范围：在 legado 仓库新增三包纯 JVM 的 core/host 状态机包，每包 Model / Host / Stats / Test 四件，共 12 个新文件，外加本报告一份。Kotlin，不本地编译。
- 通用机制（抖动度）：每次 Push 先按公式算样本 sampleMilli；delta = |sampleMilli - 上一样本|，无 prev 时 delta = 0；把 delta 入窗（最多 3 条，满则挤最旧）；scoreMilli = 窗口内 delta 之和整除窗口条数（窗口未满按实际条数）。reset() 清 prev 与窗口。
- A 包 shelfabacus16：类 BeadJitterModel / BeadJitterHost / BeadJitterStats；字段 bead:Int，域 [0,24]；sampleMilli = round(10000.0 * bead / 24.0)；快照键 "sampleMilli"、"deltaMilli"、"scoreMilli"、"windowCount"。
- B 包 inkchromeoxide12：类 ChromeJitterModel / ChromeJitterHost / ChromeJitterStats；字段 chrome:Int，域 [0,10]；sampleMilli = chrome * 1000；快照键同 A。
- C 包 readingpinax12：类 SlipJitterModel / SlipJitterHost / SlipJitterStats；字段 slips:Int，域 [0,36]；sampleMilli = round(10000.0 * slips / 36.0)；快照键同 A。
- 硬约束：禁 android/androidx/java.io/java.nio、系统时钟、Random、println；三包互不 import，不 import 其它 host 包；Stats 为 data class，禁手写 copy/equals/hashCode/toString；companion object 只放 val Empty；类体内禁 const val，成员常量一律 private val，顶层常量用 private const val；Double 字面量带小数点；when 多语句加花括号；Int/Long 显式转换；越界输入 clamp 到域内并累加 `<字段>ClampCount`，用钳后值算 sampleMilli。
- 测试口径：每包 18 条 @Test，共 54 条；测试类名与 Host 逐字对应；断言必须真实期望值，禁占位断言、禁 @Ignore；除权威基准外的期望值由 python3 按公式复算，不手估。
- 工程约束：禁 git、禁 gradlew/gradle/javac/kotlinc、禁全仓 grep/glob/整树扫描；只读 4 个模板文件，只写 12 个文件 + 1 份报告。

## 二、四闸输出

自检脚本 /tmp/w631_check.py，接收 12 个显式路径（无 glob），本次运行原文输出：

- forbidden_import: 0 []
- forbidden_body_token: 0 []
- cross_host_import: 0 []
- app_pkg_import: 0 []
- ignore_total: 0
- placeholder_assertions: 0 []
- test_total: 54
- per_package_tests: {'shelfabacus16': 18, 'inkchromeoxide12': 18, 'readingpinax12': 18}
- test_class_match: {'shelfabacus16': 'OK', 'inkchromeoxide12': 'OK', 'readingpinax12': 'OK'}
- handwritten_override: 0 []
- minByOrNull_pair: 0 []
- Reset_paren: 0 []
- class_body_const_val: 0 []
- GATE: PASS（四闸全过）

## 三、五层查重

- 第一层 跨包引用查重：三包源码与测试均未 import 其它 host 包，也未 import 任何 io.legado.app 业务包；包内只引用自身 Model/Event/Stats 与 kotlin.math、org.junit。
- 第二层 模板规则查重：模板 shelfmeniscus5 的 Fit/Widen/Raise 事件、broad/steep 派生 flag、scorePermille 乘积口径均未复制；三包只保留「样本—差值—窗口均分」这一本批机制，不沿用模板的业务判定。
- 第三层 命名查重：Model 主字段分别为 bead / chrome / slips，统计计数分别为 beadClampCount / chromeClampCount / slipsClampCount，类名前缀 Bead / Chrome / Slip 三段互不重叠；快照键三包统一为 sampleMilli、deltaMilli、scoreMilli、windowCount。
- 第四层 期望值查重：基准四步由 python3 按半进位取整与整除口径复算，与题面权威基准逐条相等；非基准用例（等值、两条窗口、挤最旧、复位、钳制、多事件终态）同样由 python3 复算，未手估。
- 第五层 历史包袱查重：未引入旧格式兼容层；未保留模板的 rejectedCount / broadCount / steepCount / idempotentCount 等本机制用不到的计数；Stats 只留 eventTotal、字段 ClampCount、successCount 三项。

## 四、54 条测试清单

A 包 shelfabacus16（BeadJitterHostTest，18 条）：
1. ab16 empty state zeros and keys
2. ab16 baseline step one
3. ab16 baseline step two
4. ab16 baseline step three
5. ab16 baseline step four
6. ab16 first sample delta zero
7. ab16 adjacent equal delta zero
8. ab16 window single entry score equals delta
9. ab16 window two entries average
10. ab16 full window evicts oldest
11. ab16 reset clears prev and window
12. ab16 reset restores empty model
13. ab16 clamp upper bound
14. ab16 clamp lower bound
15. ab16 clamp count accumulates and uses clamped value
16. ab16 invariant event total equals success
17. ab16 snapshot key order
18. ab16 multi event final state

B 包 inkchromeoxide12（ChromeJitterHostTest，18 条）：
1. ic12 empty state zeros and keys
2. ic12 baseline step one
3. ic12 baseline step two
4. ic12 baseline step three
5. ic12 baseline step four
6. ic12 first sample delta zero
7. ic12 adjacent equal delta zero
8. ic12 window single entry score equals delta
9. ic12 window two entries average
10. ic12 full window evicts oldest
11. ic12 reset clears prev and window
12. ic12 reset restores empty model
13. ic12 clamp upper bound
14. ic12 clamp lower bound
15. ic12 clamp count accumulates and uses clamped value
16. ic12 invariant event total equals success
17. ic12 snapshot key order
18. ic12 multi event final state

C 包 readingpinax12（SlipJitterHostTest，18 条）：
1. rp12 empty state zeros and keys
2. rp12 baseline step one
3. rp12 baseline step two
4. rp12 baseline step three
5. rp12 baseline step four
6. rp12 first sample delta zero
7. rp12 adjacent equal delta zero
8. rp12 window single entry score equals delta
9. rp12 window two entries average
10. rp12 full window evicts oldest
11. rp12 reset clears prev and window
12. rp12 reset restores empty model
13. rp12 clamp upper bound
14. rp12 clamp lower bound
15. rp12 clamp count accumulates and uses clamped value
16. rp12 invariant event total equals success
17. rp12 snapshot key order
18. rp12 multi event final state

覆盖点对照：首样本 delta=0（各包第 6 条）；相邻等值 delta=0（第 7 条）；窗口未满 1 条（第 8 条）、未满 2 条（第 9 条）；满 3 条挤最旧（第 10 条）；reset 清 prev 与窗口（第 11、12 条）；越界钳制与钳后值算样本（第 13、14、15 条）。

## 五、基准复算表（含 delta 窗口演化）

A 包 bead 序列 [24, 12, 18, 6]：
- 第 1 步：sampleMilli 10000，deltaMilli 0，窗口 [0]，scoreMilli 0，windowCount 1。
- 第 2 步：sampleMilli 5000，deltaMilli 5000，窗口 [0, 5000]，scoreMilli 2500，windowCount 2。
- 第 3 步：sampleMilli 7500，deltaMilli 2500，窗口 [0, 5000, 2500]，scoreMilli 2500，windowCount 3。
- 第 4 步：sampleMilli 2500，deltaMilli 5000，挤掉最旧 0，窗口 [5000, 2500, 5000]，scoreMilli 4166，windowCount 3。

B 包 chrome 序列 [10, 4, 7, 1]：
- 第 1 步：sampleMilli 10000，deltaMilli 0，窗口 [0]，scoreMilli 0，windowCount 1。
- 第 2 步：sampleMilli 4000，deltaMilli 6000，窗口 [0, 6000]，scoreMilli 3000，windowCount 2。
- 第 3 步：sampleMilli 7000，deltaMilli 3000，窗口 [0, 6000, 3000]，scoreMilli 3000，windowCount 3。
- 第 4 步：sampleMilli 1000，deltaMilli 6000，挤掉最旧 0，窗口 [6000, 3000, 6000]，scoreMilli 5000，windowCount 3。

C 包 slips 序列 [36, 18, 27, 9]：
- 第 1 步：sampleMilli 10000，deltaMilli 0，窗口 [0]，scoreMilli 0，windowCount 1。
- 第 2 步：sampleMilli 5000，deltaMilli 5000，窗口 [0, 5000]，scoreMilli 2500，windowCount 2。
- 第 3 步：sampleMilli 7500，deltaMilli 2500，窗口 [0, 5000, 2500]，scoreMilli 2500，windowCount 3。
- 第 4 步：sampleMilli 2500，deltaMilli 5000，挤掉最旧 0，窗口 [5000, 2500, 5000]，scoreMilli 4166，windowCount 3。

非基准用例复算摘录（python3 半进位取整、整除）：
- A 包 [0,24,12,18] 末步 sample 7500、delta 2500、score 5833；[24,6,12] 末步 sample 5000、delta 2500、score 3333。
- B 包 [0,10,5,7] 末步 sample 7000、delta 2000、score 5666；[10,1,5] 末步 sample 5000、delta 4000、score 4333。
- C 包 [0,36,18,27] 末步 sample 7500、delta 2500、score 5833；[36,9,18] 末步 sample 5000、delta 2500、score 3333。

## 六、取整与窗口口径

- 取整：A、C 两包样本用 kotlin.math.round 后 .toInt()，等价于正半轴四舍五入（half-up）；python3 复算用 floor(x + 0.5) 对齐该口径。B 包样本为整数倍乘，无取整步骤。
- 差值：delta = abs(sampleMilli - prevSample)；prevSample 为空（首样本或 reset 之后）时 delta 记 0，该 0 同样入窗。
- 窗口：可变列表容量上限 3；超过 3 条时 removeAt(0) 挤掉最旧；scoreMilli = 窗口元素之和整除当前条数，窗口未满按实际条数整除，不做四舍五入。
- 复位：Reset 事件把 prevSample 置空、窗口清空、Model 回到全零初始态；累计计数（eventTotal、ClampCount、successCount）不随 Reset 回退。
- 钳制：入参先 coerceIn 到域内，钳后值才参与样本计算；一次 Push 至多记一次字段 ClampCount。

## 七、与模板差异

- 事件族：模板为 Fit / Widen / Raise 三事件加 Reset；本批为 Push（单字段推入）加 Reset，无拒绝路径，越界一律钳制。
- Model 字段：模板为两个读数加两个派生布尔 flag；本批为一个域内读数加 sampleMilli、deltaMilli、scoreMilli、windowCount 四个派生数值。
- Stats 计数：模板含 rejectedCount、broadCount、steepCount、idempotentCount、successCount；本批只保留 eventTotal、字段专属 ClampCount、successCount，删除本机制用不到的拒绝与 flag 计数。
- 快照：模板快照含 scorePermille 浮点换算；本批快照键固定为 sampleMilli、deltaMilli、scoreMilli、windowCount，无浮点分。
- 常量位置：三包域内边界与窗口容量均提为顶层 private const val；类体内无 const val，成员常量一律 private val（B 包每单位样本倍数亦为顶层 private const val）。

## 八、遗留风险

- 未本地编译：按禁本地编译约束，未跑 gradlew/gradle/javac/kotlinc；语法、类型与 JUnit 红绿须等云端 CI 判定。
- 窗口整除为整数除法：样本与差值均为毫秒整数，均分向下取整；若后续需要浮点抖动度，需另开口径，不改动本批整除语义。
- Reset 不回退累计计数：eventTotal 等统计量跨 Reset 持续累加；若上层需要「会话级清零」，需在 Host 外另设重置口径。
- 钳制判定以钳前钳后是否相等为准：raw 落在域内但与钳后值相等不计 ClampCount；连续越界各计一次，符合一次 Push 至多一次的口径。
- 样本上限：单样本最大 10000，窗口三条差值之和上限 30000，Int 范围内无溢出；后续若放大量程需复核整型边界。

域: core/host 三包纯 JVM 抖动度状态机（shelfabacus16 / inkchromeoxide12 / readingpinax12）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
