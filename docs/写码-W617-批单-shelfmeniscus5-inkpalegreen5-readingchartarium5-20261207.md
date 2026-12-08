# 写码 W617 批单（shelfmeniscus5 / inkpalegreen5 / readingchartarium5）

- 日期：2026-12-07（收口跨到 2026-12-08 凌晨，因沙箱负载闸阻断）
- 分支：`wip/q549-q553-20261129`
- 域：`core/host` 纯 JVM 宿主状态机
- 口径：一单三包 × Model/Host/Stats/Test，每包 18 条 `@Test`，三包互不 import，零平台依赖

## 一、范围与白名单

只新建 12 个文件，未改删任何既有文件、未动其它包、未改 Gradle/配置/脚本：

- `core/src/main/java/io/legado/app/core/host/shelfmeniscus5/{Model.kt,Host.kt,Stats.kt}`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen5/{Model.kt,Host.kt,Stats.kt}`
- `core/src/main/java/io/legado/app/core/host/readingchartarium5/{Model.kt,Host.kt,Stats.kt}`
- `core/src/test/java/io/legado/app/core/host/shelfmeniscus5/SpanRiseHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkpalegreen5/ChalkWashHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingchartarium5/SheetDensityHostTest.kt`

## 二、三包判据（逐字复述派单）

计数语义三包统一：`eventTotal` 每事件 +1；`rejectedCount` 非法入参被拒 +1 且状态与其它计数不动；`clampedCount` 被钳且事件被接受 +1（一次事件只算一次）；`<flag>Count` 事件被接受且非幂等后 reading 该 flag 为 true 时 +1；`idempotentCount` 归一化后状态完全相等（无钳制）时 +1 且 successCount 不加；`successCount` 状态确有变化 +1。不变式 `eventTotal == successCount + idempotentCount + rejectedCount` 每包一条测试。

- A `shelfmeniscus5` / `SpanRiseModel(span 0..24, rise 0..16, broad, steep)`：事件 `Fit/Widen/Raise/Reset`；flag `broad = span*rise >= 240`、`steep = rise*5 >= span*3`，守卫 `spanSet || riseSet`（乘积/交叉相乘 flag 必须等本次事件改写相关字段后才回读）；`score = 0.5*(span/24.0) + 0.5*(rise/16.0)`。
- B `inkpalegreen5` / `ChalkWashModel(chalk 0.0..9.0, wash 0.0..1.8, matte, rich)`：事件 `Mix/Add/Thin/Reset`；`!isFinite()`（NaN 与 ±Inf）一律拒绝，NaN 与 +Inf 各一条专测；`matte = chalk >= 6.0`（chalkSet 守卫）、`rich = chalk * wash >= 4.5`（双 setter 守卫）；`score = 0.55*(chalk/9.0) + 0.45*(wash/1.8)`。
- C `readingchartarium5` / `SheetDensityModel(sheets 0..40, margin 0..12, packed, dense)`：事件 `Stock/Add/Inset/Reset`；`packed = sheets >= 30` 为 latch（置真不回落，仅置真那事件计 packedCount）；`dense = sheets * margin >= 300` 非 latch 可回落；`score = 0.5*(sheets/40.0) + 0.5*(margin/12.0)`。

`snapshot()` 键顺序：两个数值字段 → 两个 flag（0/1）→ `scorePermille`，其中 `scorePermille = floor(score*10000 + 0.5)`。

## 三、文件与行数

- A：Model 39、Host 146、Stats 25、SpanRiseHostTest 223，小计 433 行，18 测
- B：Model 39、Host 155、Stats 25、ChalkWashHostTest 219，小计 438 行，18 测
- C：Model 39、Host 145、Stats 25、SheetDensityHostTest 219，小计 428 行，18 测
- 合计 12 文件 1299 行，54 条 `@Test`（18/18/18）

## 四、四闸末行原文（目录级口径，脚本 `/tmp/w617_check.py`，12 个显式路径、无 glob）

```
forbidden_import=0 forbidden_body_token=0 cross_host_import=0 app_pkg_import=0
ignore_total=0 placeholder_assertions=[]
test_total=54 per_pkg=18/18/18 test_class_match=3/3
handwritten_override=[] minByOrNull_pair=0 Reset_paren=0
companion_extra_val=[]
GATE: PASS（四闸全过，五层查重无重复）
```

说明：`Reset_paren` 检测的是 `XxxEvent.Reset()` 形式的带括号构造，`Reset -> onReset()` 属私有方法调用，不属违规。`companion_extra_val=[]` 表示三包 Host 的 companion 内只有 `val Empty`。

## 五、五层查重结果

- L1 包内方法名重复：无（54 个测试方法名带 `spanRise/chalkWash/sheetDensity` 包前缀）
- L2 三包同名测试方法：无
- L3 相同断言行：仅 `assertEquals(0, host.score(), 1e-6)` 这类空态断言结构相同，属契约要求，非复制
- L4 Model 字段与 snapshot 键同序同集：三包均按「两数值 → 两 flag → scorePermille」对齐
- L5 跨文件大段重复：无（三包 Host 事件集与 flag 语义各不相同）

## 六、基准复算（python 复算，公式与测试断言一致）

- A：`Fit(24,16)` → broad 384 真、steep 80>=72 真、score 1.0、permille 10000；`Fit(12,8)` → broad 96 假、steep 40>=36 真、score 0.5、permille 5000
- B：`Mix(6.0,1.8)` → matte 真、rich 10.8 真、score 0.816667、permille 8167；再 `Add(6.0)` → chalk 钳 9.0、score 1.0、permille 10000
- C：`Stock(30,10)` → packed 真、dense 300 真、score 0.791667、permille 7917；再 `Stock(20,10)` → packed 仍真（latch）、dense 200 假、score 0.666667、permille 6667

## 七、新发现问题

- 沙箱负载闸导致本单写码子代理在 C 包备份阶段起被整体阻断约 77 分钟（Bash/Read/Write/Glob 全部返回「沙箱当前负载较高」），四闸、查重、报告均未能由它在故障前完成。收口由调度层接手：补 C 包 `cp -r` 备份并 `diff -r` 校验一致，落 `/tmp/w617_check.py`（12 显式路径）跑四闸，补本报告。整个过程未改任何产物内容，未自评「验收通过」，`state` 仍为待验。
- 乘积 / 交叉相乘 flag 的守卫口径：`broad` 与 `steep` 同时依赖 span 与 rise，只能以 `spanSet || riseSet` 为守卫一次回读，不能用旧值拼；这一点已写入测试注释与后续派单 hint。
- 派单参考基准的「负 delta」语义持续是易错点：一律「加到当前值后再按区间钳制」，不是拒绝、也不是一律钳到 0。

## 八、未验证项与 state

- 编译与 54 条单测未在本机执行（禁本地编译，Kotlin 类型检查与测试红绿只走云端 CI）。
- 全仓符号撞名与全仓 lint 未做（本单脚本仅扫 12 个显式路径），留 CI。
- 三包备份已与磁盘逐文件 `diff -r` 一致（A、B 由写码子代理完成，C 由调度层补完）。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfmeniscus5 / inkpalegreen5 / readingchartarium5
