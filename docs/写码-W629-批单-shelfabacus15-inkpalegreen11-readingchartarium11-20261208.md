# 写码 W629 批单：shelfabacus15 / inkpalegreen11 / readingchartarium11（20261208）

## 一、三包判据全文

### 1.1 统一机制：门限采样保持
- 每次 Push 先计算 sampleMilli；held 为空则无条件接受（held = sample，acceptCount +1）。
- held 非空时，仅当 |sample - held| >= gate 才接受新值（held = sample，acceptCount +1）；不足门限则保持旧值（holdCount +1）。
- scoreMilli 恒等于当前 held；reset() 清空 held 与 acceptCount、holdCount 两个计数。
- 越界输入 clamp 到域内，累加 `<字段>ClampCount`，并用 clamp 后的值计算 sampleMilli；一次推送至多记一次 clamp。

### 1.2 A 包 shelfabacus15
- 类：BeadHoldModel / BeadHoldHost / BeadHoldStats；测试 BeadHoldHostTest。
- 字段 bead:Int，有效区间 [0, 24]；sampleMilli = round(10000.0 * bead / 24.0)；gate = 1500。
- snapshot 键：sampleMilli、heldMilli、acceptCount、holdCount、scoreMilli。

### 1.3 B 包 inkpalegreen11
- 类：ChalkHoldModel / ChalkHoldHost / ChalkHoldStats；测试 ChalkHoldHostTest。
- 字段 chalk:Int，有效区间 [0, 9]；sampleMilli = chalk * 1000；gate = 2000。
- snapshot 键同 A 包五键。

### 1.4 C 包 readingchartarium11
- 类：SheetHoldModel / SheetHoldHost / SheetHoldStats；测试 SheetHoldHostTest。
- 字段 sheets:Int，有效区间 [0, 40]；sampleMilli = sheets * 250；gate = 1000。
- snapshot 键同 A 包五键。

## 二、四闸命令与输出

### 2.1 自检命令（12 个显式路径，无 glob、无全仓扫描）
```
python3 /tmp/w629_check.py \
  core/src/main/java/io/legado/app/core/host/shelfabacus15/Model.kt \
  core/src/main/java/io/legado/app/core/host/shelfabacus15/Host.kt \
  core/src/main/java/io/legado/app/core/host/shelfabacus15/Stats.kt \
  core/src/test/java/io/legado/app/core/host/shelfabacus15/BeadHoldHostTest.kt \
  core/src/main/java/io/legado/app/core/host/inkpalegreen11/Model.kt \
  core/src/main/java/io/legado/app/core/host/inkpalegreen11/Host.kt \
  core/src/main/java/io/legado/app/core/host/inkpalegreen11/Stats.kt \
  core/src/test/java/io/legado/app/core/host/inkpalegreen11/ChalkHoldHostTest.kt \
  core/src/main/java/io/legado/app/core/host/readingchartarium11/Model.kt \
  core/src/main/java/io/legado/app/core/host/readingchartarium11/Host.kt \
  core/src/main/java/io/legado/app/core/host/readingchartarium11/Stats.kt \
  core/src/test/java/io/legado/app/core/host/readingchartarium11/SheetHoldHostTest.kt
```

### 2.2 自检输出原文
```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54 (须 54)
  per-package inkpalegreen11: 18 (须 18)
  per-package readingchartarium11: 18 (须 18)
  per-package shelfabacus15: 18 (须 18)
test_class_match: OK
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
baseline_match: OK
GATE: PASS（四闸全过）
```

### 2.3 闸口划分
- 闸一 依赖纯净：禁 android/androidx/java.io/java.nio，禁系统时钟、Random、println；三包互不 import，不引其它 host 包，不引其它 app 包。
- 闸二 体规：无类体 const val（成员常量位上未挂常量，域界/门限全部提为顶层 private const val）；无手写 copy/equals/hashCode/toString；minByOrNull 不返回 Pair；Reset 引用不带括号；无 StringBuilder(Char)、无 IntRange.end。
- 闸三 测试规模与匹配：无 @Ignore；无占位断言；测试总数 54、每包 18；测试类名与 Host 逐字对应。
- 闸四 基准复算：python 独立复算六条序列，逐条比对权威基准，零差异。

## 三、五层查重

1. 包名/类名查重：shelfabacus15、inkpalegreen11、readingchartarium11 与相邻旧包（shelfabacus14、inkpalegreen12、readingchartarium12）编号不撞；BeadHold / ChalkHold / SheetHold 三套类名与模板 SpanRise 不撞。
2. 快照键查重：三包统一为 sampleMilli、heldMilli、acceptCount、holdCount、scoreMilli 五键；与模板 span、rise、broad、steep、scorePermille 不撞。
3. 机制实现查重：门限采样保持只在本批三包内各自实现，三包之间零 import；与模板的乘积/交叉相乘 flag 实现无复用、无旧格式兼容层。
4. 测试用例查重：每包 18 条，场景矩阵对齐（空态、首采、抖动保持、基准序列两组、双向越界、门限两侧、上下钳制、同值重复、连续保持、Reset 两条、score 口径、计数不变式、多步终态）；方法名前缀 ab15 / ip11 / rc11 互不撞。
5. 常量命名查重：BEAD_/CHALK_/SHEETS_ 前缀按包隔离，GATE_MILLI、SAMPLE_FACTOR 均为各文件私有顶层常量，不跨包可见。
6. 查重范围说明：按本单硬约束未做全仓 grep/glob/整树扫描，查重对象为 4 个只读模板文件 + 本批 12 个新文件；仓库其余既有包不在本次比对范围内。

## 四、54 条测试清单

### 4.1 A 包 BeadHoldHostTest（18 条）
1. `ab15 empty state keys and zero`：空态五键齐全，held/score/两计数全零，Model 默认值全等。
2. `ab15 first push accepted unconditionally`：bead 8 → sample 3333，首采无条件接受，accept 1、hold 0。
3. `ab15 jitter below gate holds old held`：8→9，sample 3750 与 held 3333 差 417 <1500，保持旧值，hold 1。
4. `ab15 baseline sequence six beats`：基准序列 [8,9,2,14,15,7] 六步逐条命中。
5. `ab15 baseline sequence two beats`：基准序列 [3,4] 两步命中。
6. `ab15 upward crossing gate accepts`：held 833，bead 24 采样 10000，向上差 9167 >=1500 接受。
7. `ab15 downward crossing gate accepts`：held 10000，bead 2 采样 833，向下差 9167 >=1500 接受。
8. `ab15 near boundary below holds`：held 0，bead 3 采样 1250，差 1250 <1500 保持。
9. `ab15 near boundary above accepts`：held 0，bead 4 采样 1667，差 1667 >=1500 接受。
10. `ab15 clamp upper counts and uses clamped sample`：100 钳到 24，采样 10000，beadClampCount 1。
11. `ab15 clamp lower counts and uses clamped sample`：-5 钳到 0，采样 0，beadClampCount 1。
12. `ab15 repeated same bead holds`：同值第二次推送差 0 <门限，保持并 hold +1。
13. `ab15 continuous hold accumulates hold count`：held 3333，9/8/9 三步全保持，hold 3。
14. `ab15 reset clears held and counts`：多次推送后 Reset，held/sample/两计数/score 全零，Model 复原。
15. `ab15 reset on empty`：空态 Reset，计数仍全零。
16. `ab15 score milli equals held after hold`：保持路径 scoreMilli 跟随旧 held，不跟随最新 sample。
17. `ab15 invariant pushes equal accept plus hold`：推送总数 == acceptCount + holdCount。
18. `ab15 multi event held migration final state`：基准序列走完，末位 bead 7，sample 与 held 均 2917。

### 4.2 B 包 ChalkHoldHostTest（18 条）
1. `ip11 empty state keys and zero`：空态五键齐全，全零，Model 默认值全等。
2. `ip11 first push accepted unconditionally`：chalk 5 → sample 5000，首采接受，accept 1、hold 0。
3. `ip11 jitter below gate holds old held`：3→4，sample 4000 与 held 3000 差 1000 <2000，保持，hold 1。
4. `ip11 baseline sequence five beats`：基准序列 [5,7,4,9,8] 五步逐条命中。
5. `ip11 baseline sequence two beats`：基准序列 [3,4] 两步命中。
6. `ip11 exact equality boundary accepts`：held 0，chalk 2 采样 2000，差 2000 == gate，等号算接受。
7. `ip11 upward crossing gate accepts`：held 3000，chalk 9 采样 9000，差 6000 >=2000 接受。
8. `ip11 downward crossing gate accepts`：held 9000，chalk 3 采样 3000，差 6000 >=2000 接受。
9. `ip11 near boundary below holds`：held 0，chalk 1 采样 1000，差 1000 <2000 保持。
10. `ip11 clamp upper counts and uses clamped sample`：50 钳到 9，采样 9000，chalkClampCount 1。
11. `ip11 clamp lower counts and uses clamped sample`：-3 钳到 0，采样 0，chalkClampCount 1。
12. `ip11 repeated same chalk holds`：同值第二次推送差 0 <门限，保持并 hold +1。
13. `ip11 continuous hold accumulates hold count`：held 3000，4/3/4 三步全保持，hold 3。
14. `ip11 reset clears held and counts`：Reset 后 held/sample/两计数/score 全零，Model 复原。
15. `ip11 reset on empty`：空态 Reset，计数仍全零。
16. `ip11 score milli equals held after hold`：保持路径 scoreMilli 跟随旧 held。
17. `ip11 invariant pushes equal accept plus hold`：推送总数 == acceptCount + holdCount。
18. `ip11 multi event held migration final state`：基准序列走完，末位 chalk 8，sample 8000、held 9000。

### 4.3 C 包 SheetHoldHostTest（18 条）
1. `rc11 empty state keys and zero`：空态五键齐全，全零，Model 默认值全等。
2. `rc11 first push accepted unconditionally`：sheets 20 → sample 5000，首采接受，accept 1、hold 0。
3. `rc11 jitter below gate holds old held`：8→10，sample 2500 与 held 2000 差 500 <1000，保持，hold 1。
4. `rc11 baseline sequence five beats`：基准序列 [20,24,10,36,33] 五步逐条命中。
5. `rc11 baseline sequence two beats`：基准序列 [8,10] 两步命中。
6. `rc11 exact equality boundary accepts`：held 0，sheets 4 采样 1000，差 1000 == gate，等号算接受。
7. `rc11 upward crossing gate accepts`：held 2500，sheets 36 采样 9000，差 6500 >=1000 接受。
8. `rc11 downward crossing gate accepts`：held 9000，sheets 10 采样 2500，差 6500 >=1000 接受。
9. `rc11 near boundary below holds`：held 0，sheets 2 采样 500，差 500 <1000 保持。
10. `rc11 clamp upper counts and uses clamped sample`：100 钳到 40，采样 10000，sheetsClampCount 1。
11. `rc11 clamp lower counts and uses clamped sample`：-7 钳到 0，采样 0，sheetsClampCount 1。
12. `rc11 repeated same sheets holds`：同值第二次推送差 0 <门限，保持并 hold +1。
13. `rc11 continuous hold accumulates hold count`：held 2000，10/8/10 三步全保持，hold 3。
14. `rc11 reset clears held and counts`：Reset 后 held/sample/两计数/score 全零，Model 复原。
15. `rc11 reset on empty`：空态 Reset，计数仍全零。
16. `rc11 score milli equals held after hold`：保持路径 scoreMilli 跟随旧 held。
17. `rc11 invariant pushes equal accept plus hold`：推送总数 == acceptCount + holdCount。
18. `rc11 multi event held migration final state`：基准序列走完，末位 sheets 33，sample 8250、held 9000。

## 五、基准复算表（含 held 迁移）

复算口径：python 按门限采样保持公式独立模拟；每步记 (sampleMilli, heldMilli, acceptCount, holdCount)。六条序列与权威基准逐条一致，零差异。

### 5.1 A1：[8, 9, 2, 14, 15, 7]，gate 1500
- 步 1：bead 8，sample 3333，held 空 → 3333，(3333, 3333, 1, 0)。
- 步 2：bead 9，sample 3750，held 3333 保持，差 417 <1500，(3750, 3333, 1, 1)。
- 步 3：bead 2，sample 833，held 3333 → 833，差 2500 >=1500，(833, 833, 2, 1)。
- 步 4：bead 14，sample 5833，held 833 → 5833，差 5000 >=1500，(5833, 5833, 3, 1)。
- 步 5：bead 15，sample 6250，held 5833 保持，差 417 <1500，(6250, 5833, 3, 2)。
- 步 6：bead 7，sample 2917，held 5833 → 2917，差 2916 >=1500，(2917, 2917, 4, 2)。

### 5.2 A2：[3, 4]，gate 1500
- 步 1：bead 3，sample 1250，held 空 → 1250，(1250, 1250, 1, 0)。
- 步 2：bead 4，sample 1667，held 1250 保持，差 417 <1500，(1667, 1250, 1, 1)。

### 5.3 B1：[5, 7, 4, 9, 8]，gate 2000
- 步 1：chalk 5，sample 5000，held 空 → 5000，(5000, 5000, 1, 0)。
- 步 2：chalk 7，sample 7000，held 5000 → 7000，差 2000 == gate，(7000, 7000, 2, 0)。
- 步 3：chalk 4，sample 4000，held 7000 → 4000，差 3000 >=2000，(4000, 4000, 3, 0)。
- 步 4：chalk 9，sample 9000，held 4000 → 9000，差 5000 >=2000，(9000, 9000, 4, 0)。
- 步 5：chalk 8，sample 8000，held 9000 保持，差 1000 <2000，(8000, 9000, 4, 1)。

### 5.4 B2：[3, 4]，gate 2000
- 步 1：chalk 3，sample 3000，held 空 → 3000，(3000, 3000, 1, 0)。
- 步 2：chalk 4，sample 4000，held 3000 保持，差 1000 <2000，(4000, 3000, 1, 1)。

### 5.5 C1：[20, 24, 10, 36, 33]，gate 1000
- 步 1：sheets 20，sample 5000，held 空 → 5000，(5000, 5000, 1, 0)。
- 步 2：sheets 24，sample 6000，held 5000 → 6000，差 1000 == gate，(6000, 6000, 2, 0)。
- 步 3：sheets 10，sample 2500，held 6000 → 2500，差 3500 >=1000，(2500, 2500, 3, 0)。
- 步 4：sheets 36，sample 9000，held 2500 → 9000，差 6500 >=1000，(9000, 9000, 4, 0)。
- 步 5：sheets 33，sample 8250，held 9000 保持，差 750 <1000，(8250, 9000, 4, 1)。

### 5.6 C2：[8, 10]，gate 1000
- 步 1：sheets 8，sample 2000，held 空 → 2000，(2000, 2000, 1, 0)。
- 步 2：sheets 10，sample 2500，held 2000 保持，差 500 <1000，(2500, 2000, 1, 1)。

## 六、门限边界与首采样口径

1. 首采样口径：held 为空时无条件接受，不与任何旧值比较，也不做门限判断；空态 scoreMilli 记 0。
2. 等号口径：接受判据为 |sample - held| >= gate，正好等于门限算接受。B 包 5→7（差 2000）、C 包 20→24（差 1000）基准步即为等号接受；B/C 另有专门等号用例锁定。
3. A 包网格说明：sample 步长约 416.67ms，域内不产生恰好 1500ms 的等号点；内侧 bead 3（1250，差 1250）保持、外侧 bead 4（1667，差 1667）接受，两侧方向均有用例覆盖。
4. 保持路径：held 不迁移，model.sampleMilli 仍记录本次最新采样；scoreMilli 恒等于 held，不跟随最新 sample。
5. 越界口径：先 clamp 到域内再算 sample；clampCount 一次推送至多一次；上界、下界各有专门用例。
6. Reset 口径：清空 held、acceptCount、holdCount 并复原 Model；`<字段>ClampCount` 按累计违例口径保留，不随 Reset 清零（此为本单实现决定，见第八节遗留风险）。
7. 双向越界：向上、向下两个方向越过门限均接受，三包各有专门用例；同值重复差 0，必然保持。

## 七、与模板（shelfmeniscus5）差异

1. 判定机制不同：模板是乘积 / 交叉相乘派生 flag（broad、steep）状态机；本批改为门限采样保持（held 记忆 + 抖动保持 + 越界接受）。
2. 事件族不同：模板为 Fit / Widen / Raise；本批仅 Push / Reset 两个事件。
3. 统计字段不同：模板 Stats 七字段（eventTotal、rejectedCount、clampedCount、broadCount、steepCount、idempotentCount、successCount）；本批 Stats 三字段（acceptCount、holdCount、`<字段>ClampCount`）。
4. 分值口径不同：模板 score 为 Double 归一化分并折算 permille；本批 scoreMilli = held（Int 毫秒）。
5. Model 形态不同：模板 Model 携带两个派生 flag；本批 Model 携带 sampleMilli 与 heldMilli 两个采样态。
6. 沿用不变的骨架：Model 全 val 不可变、sealed 事件族、Host 内部私有 model/stats、snapshot 与 statsSnapshot 只读出口、state() 返回不可变状态、companion 只放 `val Empty`、常量提为顶层 private const val。

## 八、遗留风险

1. 未本地编译：按硬约束禁跑 gradlew/gradle/javac/kotlinc，类型推断、导入解析、JVM 字节码正确性以云端 CI 红绿为准；本批未出包、未做真机验证。
2. A 包无等号采样点：门限等号接受口径由 B/C 用例与基准步锁定；若后续 A 包采样公式改为密网格，需补等号用例。
3. Reset 不清 clampCount：如验收口径要求违例计数随 Reset 一并清零，需要在 onReset 中补一行清零并补测试；当前实现按“累计违例保留”处理。
4. 无时钟/随机/网络依赖：空态、越界、抖动、保持、迁移路径均由单测覆盖；外部数据源注入、持久化不在本批范围。
5. 查重范围有限：按硬约束未做全仓扫描，三包与仓库其它既有 host 包是否存在命名/键名碰撞，留待 CI 与后续全量索引复核。

---

域: core/host 纯 JVM 状态机（Kotlin）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
