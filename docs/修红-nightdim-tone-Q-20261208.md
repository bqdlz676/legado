# 修红报告 · nightdim/tone 编译错（Q-20261208）

- 关联 CI：run `48039601283`，纯 JVM job `147388569697`。
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`。
- 改动范围：仅 `core/src/main/java/io/legado/app/core/nightdim/tone/` 下两个源文件；未改判定公式、阈值、数值、包名、文件路径、测试。
- 全程未 git、未跑 gradlew/gradle/javac/kotlinc、未本地编译；引用点 grep 仅限 `core/src/main/java/io/legado/app/core/nightdim/` 精确目录（测试目录仅做影响面复核）。

## 一、CI 实证五条错误

1. `core/src/main/java/io/legado/app/core/nightdim/tone/ToneCurve.kt:7:5` — Primary constructor of data class must only have property ('val' / 'var') parameters.
2. 同文件 `:8:5` — 同型错误（warmth 裸参数）。
3. 同文件 `:9:5` — 同型错误（contrast 裸参数）。
4. `core/src/main/java/io/legado/app/core/nightdim/tone/TonePreset.kt:6:12` — Redeclaration。
5. 同文件 `:23:8` — Redeclaration。

## 二、ToneCurve.kt 改动前后对照

### 2.1 改动前原文（工作树修复前，共 24 行）

```kotlin
1  package io.legado.app.core.nightdim.tone
2
3  /**
4   * 夜间调光三通道纯数值曲线；三通道统一 0..100，与系统亮度/色温 API 完全解耦。
5   */
6  data class ToneCurve(
7      brightness: Int,
8      warmth: Int,
9      contrast: Int
10 ) {
11     /** 亮度档位 0..100：0 全黑、100 原值。 */
12     val brightness: Int = clamp100(brightness)
13
14     /** 暖色温偏移 0..100：越高越偏暖黄。 */
15     val warmth: Int = clamp100(warmth)
16
17     /** 对比度增益档位 0..100：压暗后用于维持字边清晰。 */
18     val contrast: Int = clamp100(contrast)
19
20     companion object {
21         /** 把任意整数夹到 0..100；所有外部数值进入曲线前先过这道闸，避免脏值越界。 */
22         fun clamp100(v: Int): Int = if (v < 0) 0 else if (v > 100) 100 else v
23     }
24 }
```

- 病因：data class 主构造器三个参数 `brightness / warmth / contrast` 都是裸参数（无 `val`/`var`），Kotlin 规定 data class 主构造器参数必须是属性；同时类体里又用同名 `val` 重新声明了夹紧后的属性。裸参数在 data class 里不合法，编译直接报错。
- 原语义：外部传入原始整数 → 逐通道 `clamp100` 夹到 0..100 → 对外暴露夹紧后的三个档位值；原始值不进入对外字段。

### 2.2 改动后原文（共 27 行）

```kotlin
1  package io.legado.app.core.nightdim.tone
2
3  /**
4   * 夜间调光三通道纯数值曲线；三通道统一 0..100，与系统亮度/色温 API 完全解耦。
5   *
6   * 主构造器私有：只接收已夹紧的终值；对外构造统一走 companion 的 invoke 工厂，
7   * 工厂先逐通道过 [clamp100] 再构造，保留 `ToneCurve(brightness, warmth, contrast)` 调用写法。
8   */
9  data class ToneCurve private constructor(
10     /** 亮度档位 0..100：0 全黑、100 原值。 */
11     val brightness: Int,
12
13     /** 暖色温偏移 0..100：越高越偏暖黄。 */
14     val warmth: Int,
15
16     /** 对比度增益档位 0..100：压暗后用于维持字边清晰。 */
17     val contrast: Int
18 ) {
19     companion object {
20         /** 把任意整数夹到 0..100；所有外部数值进入曲线前先过这道闸，避免脏值越界。 */
21         fun clamp100(v: Int): Int = if (v < 0) 0 else if (v > 100) 100 else v
22
23         /** 公开构造入口：逐通道夹紧到 0..100 后再构造曲线；脏值不进入对象字段。 */
24         operator fun invoke(brightness: Int, warmth: Int, contrast: Int): ToneCurve =
25             ToneCurve(clamp100(brightness), clamp100(warmth), clamp100(contrast))
26     }
27 }
```

### 2.3 修法说明与先例对齐

- 主构造器改为 `private constructor`，三个参数全部为 `val` 属性（夹紧后的终值），满足 data class 规则。
- 夹紧逻辑上移到 companion 的 `operator fun invoke(...)` 工厂：先 `clamp100` 再调私有构造器；外部调用写法 `ToneCurve(a, b, c)` 保持不变。
- 仓内已有同型先例：`core/src/main/java/io/legado/app/core/backup/verify/check/VerifyPolicy.kt:15` 即 `data class VerifyPolicy private constructor(...)` + companion `operator fun invoke(...)`（`:34`），本次按同一模式落地。
- 为什么不把裸参数直接加 `val` 留在主构造器：那样原始未夹紧值会成为 data class 的相等性/复制字段，且与类体同名 `val` 冲突（重复声明）；夹紧后的值才是对外语义，故终值进字段、原始值只在工厂内临时使用。
- `clamp100` 签名、阈值口径（0..100）、三通道含义均未改动；`ToneCurve.clamp100(...)` 的外部静态调用点（`ToneCurveBuilder.kt:38`）继续可解析。

## 三、TonePreset.kt 重复声明处理

### 3.1 工作树现状（修复后复核，共 35 行）

- `:6` `enum class TonePreset { PAPER, INK, NIGHT, DAY }` —— 保留。
- `:24` `object TonePresetMap { fun toCurve(p: TonePreset): ToneCurve ... }` —— 保留（映射对象）。
- 顶层声明 grep 结果（`grep -nE '^(enum class|object|class|data class|typealias) ' TonePreset.kt`）：仅上述两行，无第二处同名符号。

### 3.2 CI 视角的重复声明判断

- CI 报错位置 `:6:12` 与 `:23:8` 同指一个名字声明了两次：`:6` 是 `enum class TonePreset` 的名字列；`:23:8` 是另一个与 enum 同名的顶层对象（旧源码中映射对象也叫 `TonePreset`，与 enum 撞同一个 JVM 类名，Kotlin 判 Redeclaration）。
- 工作树中该映射对象已命名为 `TonePresetMap`，与 enum 分名；文件 `:22` 注释「与上面的 enum class TonePreset 分名，避免二者撞同一个 JVM 类名」即记录此取舍。
- 保留哪一份的依据（nightdim 目录内 grep 引用点）：
  - enum `TonePreset` 被 `TonePreset.kt:29` 形参类型引用，被 `:30-33` 的 `TonePreset.PAPER / INK / NIGHT / DAY` 条目引用；测试 `ToneCurveBuilderTest.kt:6` import、`:78-81` 条目引用。
  - 映射对象 `TonePresetMap` 被测试 `ToneCurveBuilderTest.kt:7` import、`:78-81` `TonePresetMap.toCurve(...)` 调用。
  - 两份语义不同：enum 是预设标识（四档枚举），object 是预设→曲线的映射表；二者职责都需要保留，消除撞名的方式是映射对象改名 `TonePresetMap`，而不是删除其中一份职责。
- 被删/被改的是哪一份：与 enum 同名的旧 `object TonePreset`（重复名那份），映射职责以 `TonePresetMap` 名义保留；enum `TonePreset` 原样保留。
- 跨文件复核：在 `core/src/main/java/io/legado/app/core` 范围内 grep `(enum class|object|class|data class|typealias)\s+TonePreset`，仅命中 `TonePreset.kt` 一处 enum 声明 + 一处 `TonePresetMap` 对象声明，不存在第二个同包同名类。

## 四、二阶影响：equals / hashCode / toString / copy 字段变化

- 修复后 data class `ToneCurve` 参与自动 `equals` / `hashCode` / `toString` / `copy` 的字段为 `brightness`、`warmth`、`contrast` 三个 `val`，取值均为夹紧后的终值。
- 与原设计意图一致：原类体对外暴露的就是夹紧后的三个档位；本次只是把它们合法地提升为主构造器属性，相等性口径没有放宽到未夹紧的原始值。
- nightdim 目录内引用点复核（grep `copy(|.equals|hashCode|toString|== `）：
  - 主代码：无 `copy(` 调用、无手动 `equals`、无 `hashCode`/`toString` 断言；`DimNotice.kt:27` 的 `toString()` 是 Int 两位补零扩展函数，与 ToneCurve 无关。
  - 测试 `ToneCurveBuilderTest.kt`：
    - `:16`、`:54`、`:63`、`:71` 构造曲线后只逐通道断言属性值（`:21-23`、`:29-31`、`:37`、`:43`、`:49`、`:56-58`、`:65-66`、`:72-73`），不依赖整对象相等。
    - `:78-81` 四条预设映射用例用 `assertEquals(ToneCurve(...), TonePresetMap.toCurve(...))` 做整对象比较，依赖生成的 `equals`；两侧都经 invoke 工厂夹紧，数值同口径，比较成立。
  - 其余两个测试 `AutoDimPlannerTest.kt`、`DimWindowResolverTest.kt` 不引用 tone 包类型。
- 日志/断言影响：目录内没有对 `ToneCurve.toString()` 格式或哈希值的硬编码断言；属性名未变，既有属性读取点（`t.brightness`、`base.warmth` 等）不受影响。
- copy 风险提示（静态，未在调用点出现）：若后续新增 `copy(...)` 调用，复制出的对象字段仍是夹紧终值；工厂夹紧在构造入口，copy 路径不经过工厂，属于既有 data class 语义，本次未改变该行为。

## 五、自检记录

1. `ToneCurve.kt` 主构造器三参数逐个核对：`:11` `val brightness: Int`、`:14` `val warmth: Int`、`:17` `val contrast: Int`，全部带 `val`，无裸参数。
2. `TonePreset.kt` 报错行号处符号：`TonePreset` 仅 `:6` 一处 enum 声明；`TonePresetMap` 仅 `:24` 一处 object 声明；无重复声明。
3. 引用点回源：
   - `ToneClamp.kt:13` 形参 `t: ToneCurve`、`:24` `ToneCurve(...)` → 解析到 `ToneCurve.kt:9` 类与 `:24` invoke 工厂。
   - `ToneCurveBuilder.kt:21` 形参 `base: ToneCurve`、`:30` `ToneCurve(...)`、`:38` `ToneCurve.clamp100(...)` → 分别解析到类、invoke 工厂、`:21` 伴生方法。
   - `TonePreset.kt:29-33` `TonePreset` 类型与条目 → 解析到 `:6` enum；`TonePresetMap` → 解析到 `:24` object。
4. 未做本地编译与单测执行；编译绿灯以云端 CI（run 后续轮次）为准。

## 六、未取证项与边界

- CI 原始日志只回收到五条错误摘要；旧源码中 `object TonePreset` 的原文行内容未在工作树保留，本报告依据报错列号（`:6:12` / `:23:8`）、工作树注释、测试 import 三方交叉判断重复类型，未臆造旧对象体内容。
- 沙箱负载较高期间，仓级递归 find/grep 多次超时；跨目录重复类排查收敛在 `core/src/main/java/io/legado/app/core` 范围，nightdim 目录内引用点已逐处回源。
- 本报告不替 CI 下绿结论：待云端 CI 编译 + 单测轮次出结果后复核。

## 守则回执

- 禁改判定公式/阈值/数值/测试/包名/路径：已遵守；三通道 0..100 夹紧口径、预设映射数值（82/40/60、45/30/78、20/70/55、100/25/68）原样保留。
- 禁 git、禁本地编译、禁整仓扫描：已遵守；引用 grep 收口在 nightdim 精确目录。
- 每条规则附适用条件：data class 裸参数仅在主构造器；重复声明仅统计顶层声明；测试目录仅做影响面复核不改测试。
