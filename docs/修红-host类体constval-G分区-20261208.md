# 修红记录 — G 分区（host 类体 const val / 前向引用位置错）

- 分区根目录：`core/src/main/java/io/legado/app/core/host/`
- 修红日期：2026-12-08
- 修红范围：仅清单内 9 个包、每包 3 个源文件（Model.kt / Host.kt / Stats.kt）；测试文件不读不改；未做整仓 grep/glob；未跑编译。
- 判定口径：const val 只允许顶层 / 命名对象 / companion；挂在类实例作用域即非法。类体属性初始化引用同类后声明的常量（must be initialized）一并提为顶层 const。

## 一、包清单核查结果

| 序号 | 包名 | 核查结论 | 说明 |
| --- | --- | --- | --- |
| 1 | readingpinax1 | 目录缺失 | 路径下无该目录，未新建。 |
| 2 | readingpinax2 | 已修 | 文件名带 `Readingpinax2` 前缀（见下），Host 内 9 个 const 由类内 companion 块提至顶层。 |
| 3 | readingpinax3 | 干净 | 无类体 const val，无前向引用初始化。 |
| 4 | readingpinax4 | 干净 | 无类体 const val，无前向引用初始化。 |
| 5 | readingpinax5 | 干净 | 无类体 const val，无前向引用初始化。 |
| 6 | shelfmeniscus1 | 目录缺失 | 路径下无该目录，未新建。 |
| 7 | shelfmeniscus2 | 干净 | 无类体 const val，无前向引用初始化。 |
| 8 | shelfmeniscus3 | 干净 | 无类体 const val，无前向引用初始化。 |
| 9 | shelfmeniscus4 | 干净 | 9 个常量已在顶层 private const val，类体内无 const val。 |

### readingpinax2 文件命名偏差（如实记录）

清单约定三文件为 `Model.kt` / `Host.kt` / `Stats.kt`，该包实际文件名为前缀形式：

- `Readingpinax2Host.kt`（Host 角色，本次修改）
- `Readingpinax2Model.kt`（Model 角色，未改）
- `Readingpinax2Stats.kt`（Stats 角色，未改）

## 二、逐文件改动对照

### 1. readingpinax2 / Readingpinax2Host.kt（唯一被修改文件）

绝对路径：
`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingpinax2/Readingpinax2Host.kt`

#### 删掉的内容（原类内 `private companion object` 整块，位于 `class Readingpinax2Host {` 之后）

```kotlin
    private companion object {
        /** 版数下限（判据①）。 */
        const val TABLETS_MIN = 1

        /** 版数上限（判据①）。 */
        const val TABLETS_MAX = 10

        /** 版数折算基准：10 版时版数项为 0（判据③）。 */
        const val TABLETS_BASE = 9f

        /** 架宽下限（毫米，判据②）。 */
        const val RAIL_MIN = 500

        /** 架宽上限（毫米，判据②）。 */
        const val RAIL_MAX = 2000

        /** 架宽折算基准：2000mm 时架宽项为 1（判据③）。 */
        const val RAIL_BASE = 2000f

        /** 局促闸门：架宽严格小于此值判 cramped（判据④）。 */
        const val CRAMP_BELOW = 700

        /** 架宽项权重（判据③）。 */
        const val WEIGHT_RAIL = 0.6f

        /** 版数项权重（判据③）。 */
        const val WEIGHT_TABLETS = 0.4f
    }
```

说明：该 companion 块内除上述 9 个常量外无其他成员；类内无 `Companion.` 前缀引用，块可整体删除。

#### 新增的内容（import 段之后、第一个类声明 `class Readingpinax2Host {` 之前）

```kotlin
// 说明：类体属性初始化要用它，const 只能放顶层；这些常量仅此文件使用，故提为顶层 private const。
/** 版数下限（判据①）。 */
private const val TABLETS_MIN: Int = 1

/** 版数上限（判据①）。 */
private const val TABLETS_MAX: Int = 10

/** 版数折算基准：10 版时版数项为 0（判据③）。 */
private const val TABLETS_BASE: Float = 9f

/** 架宽下限（毫米，判据②）。 */
private const val RAIL_MIN: Int = 500

/** 架宽上限（毫米，判据②）。 */
private const val RAIL_MAX: Int = 2000

/** 架宽折算基准：2000mm 时架宽项为 1（判据③）。 */
private const val RAIL_BASE: Float = 2000f

/** 局促闸门：架宽严格小于此值判 cramped（判据④）。 */
private const val CRAMP_BELOW: Int = 700

/** 架宽项权重（判据③）。 */
private const val WEIGHT_RAIL: Float = 0.6f

/** 版数项权重（判据③）。 */
private const val WEIGHT_TABLETS: Float = 0.4f
```

取值逐字对照（原值 → 新值，均未改动）：

- `TABLETS_MIN`：`1` → `1`（Int）
- `TABLETS_MAX`：`10` → `10`（Int）
- `TABLETS_BASE`：`9f` → `9f`（Float）
- `RAIL_MIN`：`500` → `500`（Int）
- `RAIL_MAX`：`2000` → `2000`（Int）
- `RAIL_BASE`：`2000f` → `2000f`（Float）
- `CRAMP_BELOW`：`700` → `700`（Int）
- `WEIGHT_RAIL`：`0.6f` → `0.6f`（Float）
- `WEIGHT_TABLETS`：`0.4f` → `0.4f`（Float）

未改动：字段名、常量名、类名 `Readingpinax2Host`、包名、公式与阈值、全部方法体；`Readingpinax2Model.kt`、`Readingpinax2Stats.kt` 未改。

### 2. 其余包文件

- readingpinax3 / Model.kt、Host.kt、Stats.kt：无改动。
- readingpinax4 / Model.kt、Host.kt、Stats.kt：无改动。
- readingpinax5 / Model.kt、Host.kt、Stats.kt：无改动。
- shelfmeniscus2 / Model.kt、Host.kt、Stats.kt：无改动。
- shelfmeniscus3 / Model.kt、Host.kt、Stats.kt：无改动。
- shelfmeniscus4 / Model.kt、Host.kt、Stats.kt：无改动（常量本已在顶层）。

### 第二类位置错（类体属性前向引用）排查结论

清单内文件均未出现 `IntArray(N)` 之类「类体属性初始化引用同类后声明常量」的写法；各 Host 的实例属性初始化只引用自身数据类构造器或字面量，不存在 `Variable must be initialized` 前向引用。readingpinax3 Host 内 `private val crowdedAtRows = 30`、`private val looseAtGutter = 9` 为普通 `private val`（非 const），仅在方法体内使用，声明先于使用，不构成非法位置错，未提层。

## 三、grep 复核输出

命令口径：仅对清单内精确目录逐文件 grep `const val` / `companion object`，未做整仓扫描。

```text
### readingpinax1
ls: cannot access 'readingpinax1': No such file or directory

### readingpinax2
readingpinax2/Readingpinax2Host.kt:12:private const val TABLETS_MIN: Int = 1
readingpinax2/Readingpinax2Host.kt:15:private const val TABLETS_MAX: Int = 10
readingpinax2/Readingpinax2Host.kt:18:private const val TABLETS_BASE: Float = 9f
readingpinax2/Readingpinax2Host.kt:21:private const val RAIL_MIN: Int = 500
readingpinax2/Readingpinax2Host.kt:24:private const val RAIL_MAX: Int = 2000
readingpinax2/Readingpinax2Host.kt:27:private const val RAIL_BASE: Float = 2000f
readingpinax2/Readingpinax2Host.kt:30:private const val CRAMP_BELOW: Int = 700
readingpinax2/Readingpinax2Host.kt:33:private const val WEIGHT_RAIL: Float = 0.6f
readingpinax2/Readingpinax2Host.kt:36:private const val WEIGHT_TABLETS: Float = 0.4f
readingpinax2/Readingpinax2Stats.kt:31:    companion object {

### readingpinax3
readingpinax3/Host.kt:121:    companion object {

### readingpinax4
readingpinax4/Host.kt:123:    companion object {

### readingpinax5
readingpinax5/Host.kt:134:    companion object {

### shelfmeniscus1
ls: cannot access 'shelfmeniscus1': No such file or directory

### shelfmeniscus2
shelfmeniscus2/Host.kt:136:    companion object {

### shelfmeniscus3
shelfmeniscus3/Host.kt:114:    companion object {

### shelfmeniscus4
shelfmeniscus4/Host.kt:7:private const val RIM_MIN: Int = 0
shelfmeniscus4/Host.kt:8:private const val RIM_MAX: Int = 160
shelfmeniscus4/Host.kt:9:private const val BOW_MIN: Int = 0
shelfmeniscus4/Host.kt:10:private const val BOW_MAX: Int = 48
shelfmeniscus4/Host.kt:11:private const val LIP_MIN: Int = 0
shelfmeniscus4/Host.kt:12:private const val LIP_MAX: Int = 8
shelfmeniscus4/Host.kt:13:private const val SHARP_FLAG: Int = 120
shelfmeniscus4/Host.kt:14:private const val BOWED_FLAG: Int = 36
shelfmeniscus4/Host.kt:15:private const val LIPPED_FLAG: Int = 6
shelfmeniscus4/Host.kt:171:    companion object {
```

复核要点：

- readingpinax2 Host：9 个常量均为顶层 `private const val`（行 12–36），位于类声明行 50 之前；类体内已无 `const val`；所有使用点（行 54、80、118、119、146、147、171、172、178、182、219）行号均大于对应声明行号。
- 其余包保留的 `companion object` 块体内经逐块核查均无 `const val`，仅含合法的 `val Empty = ...` 基线单例。
- shelfmeniscus4 的 9 个顶层常量行号 7–15，先于类声明，取值与原阈值一致。

## 四、遗留与边界

- readingpinax1、shelfmeniscus1 目录缺失：按口径未新建；若上游清单应包含这两个包，需导航层核对包名是否改名或漏派。
- 未执行本地编译（禁 gradlew/gradle/javac/kotlinc），编译结论以云端 CI 为准。
