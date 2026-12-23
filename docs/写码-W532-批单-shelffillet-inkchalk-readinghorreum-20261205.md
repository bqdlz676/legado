# 写码-W532-批单-shelffillet-inkchalk-readinghorreum-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelffillet`（书架圆角线：按圆角半径与过渡角数算柔化过渡与是否脱层）、`inkchalk`（白垩墨：按碳酸钙纯度与胶量比例算遮盖亮度与是否粉化）、`readinghorreum`（阅读谷仓：按囤间数与气窗数算干爽存书与是否霉变）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math.min（三包 Host 各一处）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/*、app/src/test/java/io/legado/app/help/*、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelffillet/ShelffilletModel.kt`（72 行）：`FilletSpec(radiusMm, transitionAngleDeg)`、`FilletState(spec, softness, delaminated)`、`ShelffilletEvent`（SetRadius / SetAngle / Reset）、`ShelffilletMark`、`ShelffilletStage`。
2. `shelffillet/ShelffilletHost.kt`（238 行）：`dispatch(event): FilletState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelffillet/ShelffilletStats.kt`（35 行）：事件总数、拒数、clamped / delaminated / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkchalk/InkchalkModel.kt`（72 行）：`ChalkSpec(calciteRatio, binderRatio)`、`ChalkState(spec, whiteness, powdery)`、`InkchalkEvent`（SetCalcite / SetBinder / Reset）、`InkchalkMark`、`InkchalkStage`。
5. `inkchalk/InkchalkHost.kt`（231 行）：`dispatch(event): ChalkState`；可读字段同上。
6. `inkchalk/InkchalkStats.kt`（35 行）：事件总数、拒数、clamped / powdery / idempotent、成功数；快照 + Empty。
7. `readinghorreum/ReadinghorreumModel.kt`（72 行）：`HorreumSpec(bayCount, ventCount)`、`HorreumState(spec, dryness, mouldy)`、`ReadinghorreumEvent`（SetBays / SetVents / Reset）、`ReadinghorreumMark`、`ReadinghorreumStage`。
8. `readinghorreum/ReadinghorreumHost.kt`（227 行）：`dispatch(event): HorreumState`；可读字段同上。
9. `readinghorreum/ReadinghorreumStats.kt`（35 行）：事件总数、拒数、clamped / mouldy / idempotent、成功数；快照 + Empty。

测试件：

10. `shelffillet/ShelffilletHostTest.kt`（154 行，14 条 `@Test`）。
11. `inkchalk/InkchalkHostTest.kt`（156 行，14 条 `@Test`）。
12. `readinghorreum/ReadinghorreumHostTest.kt`（157 行，14 条 `@Test`）。

物理行合计 1484；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelffillet（书架圆角线）

- 判据①（radiusMm 钳到 [1, 30]，越界计 clamped）：`ShelffilletHost.kt:115`（`r.coerceIn(RADIUS_MIN, RADIUS_MAX)`）；越界判定 `123`；常量 `RADIUS_MIN = 1f` / `RADIUS_MAX = 30f` 见 `21/24`。
- 判据②（transitionAngleDeg 钳到 [10, 90]，越界计 clamped）：`ShelffilletHost.kt:155`（`n.coerceIn(ANGLE_MIN, ANGLE_MAX)`）；越界判定 `163`；常量 `ANGLE_MIN = 10` / `ANGLE_MAX = 90` 见 `27/30`。
- 判据③（softness = min(1, 半径/30×0.6 + 角数/90×0.4)，钳到 [0,1]）：`recompute` `186-189`（`radiusPart` `187` / `anglePart` `188`，`min(SOFTNESS_MAX, …coerceIn(SOFTNESS_MIN, SOFTNESS_MAX))` `189`）；`RADIUS_BASE = 30f`、`ANGLE_BASE = 90f`、`RADIUS_WEIGHT = 0.6f`、`ANGLE_WEIGHT = 0.4f` 见 `33/36/39/42`。
- 判据④（transitionAngleDeg < 25 时 delaminated=true，计 delaminated）：脱层置位 `190`（`angleDeg < DELAM_THRESHOLD`）；脱层计数 `134/173`，处置标记 `136-140/175-179`；阈值 `DELAM_THRESHOLD = 25` 见 `51`。
- 判据⑤（同 radius+angle 幂等计 idempotent）：SetRadius `118`，SetAngle `158`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加脱层 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/delaminated) / Empty(未设半径) / Failed）：`refreshStage` `206-215`；Empty 分支 `211`；Degraded 分支 `212`；降级置位 `129/133` 与 `168/172`。

### 2.2 包 B inkchalk（白垩墨）

- 判据①（calciteRatio 钳到 [0,1]，越界计 clamped）：`InkchalkHost.kt:109`（`c.coerceIn(CALCITE_MIN, CALCITE_MAX)`）；越界判定 `117`；常量 `CALCITE_MIN = 0f` / `CALCITE_MAX = 1f` 见 `21/24`。
- 判据②（binderRatio 钳到 [0,1]，越界计 clamped）：`InkchalkHost.kt:149`（`b.coerceIn(BINDER_MIN, BINDER_MAX)`）；越界判定 `157`；常量 `BINDER_MIN = 0f` / `BINDER_MAX = 1f` 见 `27/30`。
- 判据③（whiteness = min(1, 纯度×0.7 + 胶量×0.3)，钳到 [0,1]）：`recompute` `180-182`（`raw` `181`，`min(WHITENESS_MAX, raw.coerceIn(WHITENESS_MIN, WHITENESS_MAX))` `182`）；`CALCITE_WEIGHT = 0.7f`、`BINDER_WEIGHT = 0.3f` 见 `33/36`。
- 判据④（binderRatio < 0.12f 时 powdery=true，计 powdery）：粉化置位 `183`（`binderRatio < POWDER_THRESHOLD`）；粉化计数 `128/167`，处置标记 `130-134/169-173`；阈值 `POWDER_THRESHOLD = 0.12f` 见 `45`。
- 判据⑤（同 calcite+binder 幂等计 idempotent）：SetCalcite `112`，SetBinder `152`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/powdery) / Empty(未设白垩) / Failed）：`refreshStage` `199-208`；Empty 分支 `204`；Degraded 分支 `205`；降级置位 `123/127` 与 `162/166`。

### 2.3 包 C readinghorreum（阅读谷仓）

- 判据①（bayCount 钳到 [1,12]，越界计 clamped）：`ReadinghorreumHost.kt:111`（`n.coerceIn(BAY_MIN, BAY_MAX)`）；越界判定 `119`；常量 `BAY_MIN = 1` / `BAY_MAX = 12` 见 `21/24`。
- 判据②（ventCount 钳到 [0,16]，越界计 clamped）：`ReadinghorreumHost.kt:151`（`v.coerceIn(VENT_MIN, VENT_MAX)`）；越界判定 `159`；常量 `VENT_MIN = 0` / `VENT_MAX = 16` 见 `27/30`。
- 判据③（dryness = min(1, 囤间/12×0.4 + 气窗/16×0.6)，钳到 [0,1]）：`recompute` `182-185`（`bayPart` `183` / `ventPart` `184`，`min(DRYNESS_MAX, …coerceIn(DRYNESS_MIN, DRYNESS_MAX))` `185`）；`BAY_BASE = 12f`、`VENT_BASE = 16f`、`BAY_WEIGHT = 0.4f`、`VENT_WEIGHT = 0.6f` 见 `33/36/39/42`。
- 判据④（ventCount < 3 时 mouldy=true，计 mouldy）：霉变置位 `186`（`ventCount < MOULD_THRESHOLD`）；霉变计数 `130/169`，处置标记 `132-136/171-175`；阈值 `MOULD_THRESHOLD = 3` 见 `51`。
- 判据⑤（同 bays+vents 幂等计 idempotent）：SetBays `114`，SetVents `154`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/mouldy) / Empty(未设囤间) / Failed）：`refreshStage` `202-211`；Empty 分支 `207`；Degraded 分支 `208`；降级置位 `125/129` 与 `164/168`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelffillet -o -name inkchalk -o -name readinghorreum \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkchalk
core/src/main/java/io/legado/app/core/host/readinghorreum
core/src/main/java/io/legado/app/core/host/shelffillet
core/src/test/java/io/legado/app/core/host/inkchalk
core/src/test/java/io/legado/app/core/host/readinghorreum
core/src/test/java/io/legado/app/core/host/shelffillet
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录在 main 与 test 下均不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelffilletHost|ShelffilletStats|InkchalkHost|InkchalkStats|ReadinghorreumHost|ReadinghorreumStats)\b|(data )?class (FilletSpec|FilletState|ChalkSpec|ChalkState|HorreumSpec|HorreumState)\b|enum class (ShelffilletMark|ShelffilletStage|InkchalkMark|InkchalkStage|ReadinghorreumMark|ReadinghorreumStage)\b' core/src app/src | grep -vE '/(shelffillet|inkchalk|readinghorreum)/'
```
输出：空（0 行）。三包全部 Host / Stats / Mark / Stage 与 Spec / State 短名在三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(FilletSpec|FilletState|ChalkSpec|ChalkState|HorreumSpec|HorreumState|ShelffilletEvent|ShelffilletMark|ShelffilletStage|ShelffilletHost|ShelffilletStats|InkchalkEvent|InkchalkMark|InkchalkStage|InkchalkHost|InkchalkStats|ReadinghorreumEvent|ReadinghorreumMark|ReadinghorreumStage|ReadinghorreumHost|ReadinghorreumStats)\b' core/src app/src | grep -vE '/(shelffillet|inkchalk|readinghorreum)/'
```
输出：空（0 行）。本批符号在 core/src 与 app/src 的三包目录之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelffillet|inkchalk|readinghorreum'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelffillet|inkchalk|readinghorreum'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在（`origin/green` ref 已核实存在：a9e6ef930c57a001b617018aa03ba7d9f11caf20）。

## 4. 四闸末行原文

### 4.1 语法级预检

整批驱动 `python3 data_scripts/kotlin-syntax-lint.py <12 个文件>` 在满槽并发下被脚本内 git 子进程路径阻塞，rc=124（与派单 hint 预判一致：kotlin-syntax-lint 满槽并发超时）；逐文件单跑同样 124，非本批文件语法问题。按 hint 改走回退复核：只调用 lint 脚本里不依赖 git 的纯函数（S1 括号配平 / S2 条件尾逗号 / S4 模板串粘连 CJK，加内联十六进制、内部 import、风格参数、单元扩展 import 四项静态检查），git 依赖项（新增超大行、符号出处跨包扫描）不在回退覆盖内。

回退复核命令：
```
python3 /tmp/w532-lint-fallback.py <12 个文件>
```
末行原文：
```
W532-FALLBACK-LINT: PASS（12 个文件；S1/S2/S4 纯函数复核，git 依赖项未覆盖）
```
过程备注：未谎报全量 PASS；Host / Test 未引入同包自 import；枚举条目各占一行；`when` 分支体为单表达式箭头形式；未 import 不存在的顶层函数；非有限判定仅包 A 半径、包 B 纯度/胶量用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、无 Int/Float 混算（包 A 角数、包 C 囤间/气窗折算处显式 `toFloat()`，常量与操作数均为 Float 后缀）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelffillet
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkchalk
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readinghorreum
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelffillet
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkchalk
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readinghorreum
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

### 4.3 孤儿入口

补充复扫（`--roots` 指向本单三个 main 目录、`--globs *.kt`，list 模式只列不拦）：
```
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/shelffillet core/src/main/java/io/legado/app/core/host/inkchalk core/src/main/java/io/legado/app/core/host/readinghorreum --globs '*.kt' --list
```
末行原文：
```
扫描声明 18 个；无外部引用 18 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；18 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。默认根口径（`--list` 不指定 roots）在本轮满槽负载下 os.walk(app/src/main) 未在时限内跑完，rc=124，未取到基线末行；显式 roots 复扫已完成并如上。

### 4.4 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 150-160、Test 有效行 134-136；物理行均远低于 600 行单文件上限（最大 238 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`FilletState` / `ChalkState` / `HorreumState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架圆角线排版接包 A（柔化过渡与脱层提示），白垩墨画境渲染接包 B（遮盖亮度与粉化提示），读书谷仓布局接包 C（干爽存书与霉变提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（§3.2/§3.3 已核），接线时仍应按全限定名引用。
- 回收面：三包半径 / 角数、纯度 / 胶量、囤间 / 气窗参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [1,30] 半径、[10,90] 角数、30/90 满档基准、0.6/0.4 权重、25 脱层阈值，包 B 的 [0,1] 纯度、[0,1] 胶量、0.7/0.3 权重、0.12 粉化阈值，包 C 的 [1,12] 囤间、[0,16] 气窗、12/16 满档基准、0.4/0.6 权重、3 霉变阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设半径落 Empty，先到的 `SetAngle` 进入空态不崩；包 B 未设纯度落 Empty，先到的 `SetBinder` 进入空态；包 C 未设囤间落 Empty，先到的 `SetVents` 进入空态；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 半径双向钳到 [1,30]、角数双向钳到 [10,90]；包 B 纯度双向钳到 [0,1]、胶量双向钳到 [0,1]；包 C 囤间双向钳到 [1,12]、气窗双向钳到 [0,16]；包 A 半径、包 B 纯度与胶量收到 NaN / Infinite 浮点输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举三包均保留。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 脱层 / 粉化 / 霉变类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 角数恰为 25 不脱层（严格小于）；包 B 胶量恰为 0.12 不粉化（严格小于）；包 C 气窗恰为 3 不霉变（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：三包折算分母均为 companion 常量且满档 > 0，无除零面；公式结果为负时由 `coerceIn(0, 1)` 钳 0，即便未来放开输入域也不会产出负值。
6. 能力回落：包 A 柔化过渡按半径与角数一维线性折算，不承担材质硬度、接缝走向与漆面老化；包 B 遮盖亮度按纯度与胶量一维线性折算，不承担笔触厚薄、底色透出与叠色干湿；包 C 干爽存书按囤间与气窗一维线性折算，不承担地坪高程、外界湿度与密封条件；脱层 / 粉化 / 霉变判定只看对应阈值，不承担结构强度与化学耐久。
7. 包 C 入参边界：囤间数与气窗数均为 Int，不存在非有限浮点输入路径；`Failed` 状态与 `INVALID` 标记在包 C 保留以对齐三包契约，但本批事件流无法主动触发该态，后续若引入浮点配置项再补对应失败路径。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 powdery / mouldy 键位，包 B 无 delaminated / mouldy 键位，包 C 无 delaminated / powdery 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批短名已核三包之外无命中（§3.2/§3.3）；新增成员时不要在三包之间复制粘贴符号名，跨包引用务必核对全限定名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelffilletHost` / `InkchalkHost` / `ReadinghorreumHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架圆角线柔化域、白垩墨遮盖域、阅读谷仓干爽霉变域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 半径与角数、包 B 纯度与胶量、包 C 囤间与气窗均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套柔化 / 遮盖 / 干爽算法。
- 同名提示：三包短名本批无仓内重名；后续若在同文件同时引用两包类型，仍必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 C `Failed` 状态无触发路径（已入队）：囤间 / 气窗均为 Int，没有 NaN / Infinite 输入面；`Stage.Failed` 与 `INVALID` 标记按契约保留，当前事件流不可达，后续若给包 C 增加浮点配置项须补失败路径与对应单测。
- 语法闸与孤儿闸在满槽并发下超时（已处置）：`kotlin-syntax-lint.py` 内 git 子进程路径、`check-orphan-entries.py` 的 os.walk(app/src/main) 在本轮负载下 rc=124；本单按 hint 走纯函数回退复核并如实标注未覆盖项，未谎报全量 PASS；建议主控后续给这两个闸加读路径超时降级或分批扫描。
- 三包 Stats 键位互不相同（已处置）：delaminatedCount / powderyCount / mouldyCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。
- Int 字段参与浮点折算的口径（已处置）：包 A 角数、包 C 囤间 / 气窗在 `recompute()` 内显式 `toFloat()` 后再除 Float 分母；后续若再增 Int 字段参与浮点折算，须沿用同一显式转换口径，避免 Int/Float 混算踩编译坑。

## 9. 回执

域: core/host/{shelffillet,inkchalk,readinghorreum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W532 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
