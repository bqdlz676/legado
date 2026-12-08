# 修红 F 分区 — host 类体 const val 位置错核查与修复记录

- 日期：2026-12-08
- 范围：`core/src/main/java/io/legado/app/core/host/` 下本分区清单包，每包只看 Model / Host / Stats 三个 Kotlin 文件；测试文件未读未改。
- 修法参照：E 分区 readingchartarium8/9 的 Host.kt，类体内（companion object 内）的 `const val` 提到 import 段之后、第一个类声明之前的顶层，写成 `private const val <名>: <类型> = <原值>`，取值逐字不变。
- 禁令遵守：未改公式 / 阈值 / 字段名 / 类名 / 包名 / 文件路径；未跑 git、gradlew/gradle/javac/kotlinc，未做本地编译；未读规格 / 机制文档；未整仓 grep / glob。

## 一、包清单核查结果

- shelfabacus1：目录缺失（未新建）。
- shelfabacus2：已修。Host.kt 类体内 companion object 持有 9 个 `const val`，已提到顶层；Model.kt / Stats.kt 干净。
- shelfabacus3：已修。Host.kt 类体内 companion object 持有 9 个 `const val`，已提到顶层；Model.kt / Stats.kt 干净。
- shelfabacus4：目录缺失（未新建）。
- shelfabacus5：已修。Host.kt 类体内 companion object 持有 10 个 `const val`，已提到顶层；Model.kt / Stats.kt 干净。
- shelfabacus6：干净。三个文件均无 `const val`，无后置引用错误（Host.kt 的 companion object 仅含 `val Empty = BeadHost()`，非 const，依法保留）。
- shelfabacus7：干净。三个文件均无 `const val`（Host.kt 的 companion object 仅含 `val Empty = RailHost()`，依法保留）。
- shelfabacus8：干净。三个文件均无 `const val`（Host.kt 的 companion object 仅含 `val Empty = BeadLoadHost()`，依法保留）。
- inkchromeoxide1：目录缺失（未新建）。
- inkchromeoxide2：目录缺失（未新建）。
- inkchromeoxide3：干净。三个文件均无 `const val`（Host.kt 的 companion object 仅含 `val Empty = ChromeoxideHost()`，依法保留）。
- inkchromeoxide4：干净。三个文件均无 `const val`（Host.kt 的 companion object 仅含 `val Empty = ChromeHost()`，依法保留）。
- inkchromeoxide5：干净。三个文件均无 `const val`（Host.kt 的 companion object 仅含 `val Empty = ChromeGlazeHost()`，依法保留）。

类型二（类体属性初始化引用同类后置声明的常量，如 `IntArray(N)`，N 后置）：本分区在列全部文件均未出现该模式，已逐文件通读排查。

## 二、逐文件改动对照

### 1. shelfabacus2/Shelfabacus2Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus2/Shelfabacus2Host.kt`

说明：包内实际文件名为 `Shelfabacus2Host.kt`（非 `Host.kt`），角色即 Host。

删掉的类体 companion 块（原 24–51 行，整段移除）：

```
    private companion object {
        /** 盘面宽下限（判据①）。 */
        const val PANEL_MIN = 100

        /** 盘面宽上限（判据①）。 */
        const val PANEL_MAX = 900

        /** 格数下限（判据②）。 */
        const val COFFER_MIN = 1

        /** 格数上限（判据②）。 */
        const val COFFER_MAX = 9

        /** 稀疏阈值：格数严格小于此值判 gappy（判据④）。 */
        const val GAPPY_BELOW = 3

        /** 盘面宽折合铺展度权重（判据③）。 */
        const val WEIGHT_PANEL = 0.5f

        /** 格数折合铺展度权重（判据③）。 */
        const val WEIGHT_COFFER = 0.5f

        /** 盘面宽折算满额（判据③）。 */
        const val PANEL_DENOM = 900f

        /** 格数折算满额（判据③）。 */
        const val COFFER_DENOM = 9f
    }
```

新增的顶层常量（插在 import 段之后、类 KDoc 之前，现 10–19 行）：

```
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val PANEL_MIN: Int = 100
private const val PANEL_MAX: Int = 900
private const val COFFER_MIN: Int = 1
private const val COFFER_MAX: Int = 9
private const val GAPPY_BELOW: Int = 3
private const val WEIGHT_PANEL: Float = 0.5f
private const val WEIGHT_COFFER: Float = 0.5f
private const val PANEL_DENOM: Float = 900f
private const val COFFER_DENOM: Float = 9f
```

取值对照：100 / 900 / 1 / 9 / 3 / 0.5f / 0.5f / 900f / 9f，与原值逐字一致。Int 常量标注 `: Int`，Float 常量标注 `: Float`。

### 2. shelfabacus3/Shelfabacus3Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus3/Shelfabacus3Host.kt`

删掉的类体 companion 块（原 26–53 行，整段移除）：

```
    private companion object {
        /** 柱宽下限 mm（判据①）。 */
        const val PILLAR_MIN = 8

        /** 柱宽上限 mm（判据①）。 */
        const val PILLAR_MAX = 60

        /** 线脚下限（判据②）。 */
        const val MOULD_MIN = 0

        /** 线脚上限（判据②）。 */
        const val MOULD_MAX = 4

        /** 崩边阈值：柱宽严格小于此值判 chipped（判据④）。 */
        const val CHIPPED_BELOW = 14

        /** 线脚折合利落度权重（判据③）。 */
        const val WEIGHT_MOULD = 0.6f

        /** 柱宽折合利落度权重（判据③）。 */
        const val WEIGHT_PILLAR = 0.4f

        /** 线脚归一满量程（判据③）。 */
        const val MOULD_FULL = 4f

        /** 柱宽归一满量程（判据③）。 */
        const val PILLAR_FULL = 60f
    }
```

新增的顶层常量（插在 import 段之后、类 KDoc 之前，现 10–19 行）：

```
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val PILLAR_MIN: Int = 8
private const val PILLAR_MAX: Int = 60
private const val MOULD_MIN: Int = 0
private const val MOULD_MAX: Int = 4
private const val CHIPPED_BELOW: Int = 14
private const val WEIGHT_MOULD: Float = 0.6f
private const val WEIGHT_PILLAR: Float = 0.4f
private const val MOULD_FULL: Float = 4f
private const val PILLAR_FULL: Float = 60f
```

取值对照：8 / 60 / 0 / 4 / 14 / 0.6f / 0.4f / 4f / 60f，与原值逐字一致。
备注：类体属性 `state` 初始化处引用 `PILLAR_MIN`、`MOULD_MIN`（现 39 行），常量已在类声明之前的顶层，声明行号小于使用行号。

### 3. shelfabacus5/ShelfAbacus5Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus5/ShelfAbacus5Host.kt`

删掉的类体 companion 块（原 25–55 行，整段移除）：

```
    private companion object {
        /** 板格数下限（判据①）。 */
        const val TILE_MIN = 1

        /** 板格数上限（判据①）。 */
        const val TILE_MAX = 9

        /** 倒角下限 mm（判据②）。 */
        const val BEVEL_MIN = 4

        /** 倒角上限 mm（判据②）。 */
        const val BEVEL_MAX = 36

        /** 缺损闸门：倒角严格小于此值判 chipped（判据④）。 */
        const val CHIPPED_BELOW = 10

        /** 板格折合平板感权重（判据③）。 */
        const val WEIGHT_TILE = 0.55f

        /** 倒角折合平板感权重（判据③）。 */
        const val WEIGHT_BEVEL = 0.45f

        /** 板格归一分母（判据③）。 */
        const val TILE_NORM = 9f

        /** 倒角归一分母 mm（判据③）。 */
        const val BEVEL_NORM = 36f

        /** 平板感归一上限（判据③）。 */
        const val PLATE_MAX = 1f
    }
```

新增的顶层常量（插在 import 段之后、类 KDoc 之前，现 10–20 行）：

```
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val TILE_MIN: Int = 1
private const val TILE_MAX: Int = 9
private const val BEVEL_MIN: Int = 4
private const val BEVEL_MAX: Int = 36
private const val CHIPPED_BELOW: Int = 10
private const val WEIGHT_TILE: Float = 0.55f
private const val WEIGHT_BEVEL: Float = 0.45f
private const val TILE_NORM: Float = 9f
private const val BEVEL_NORM: Float = 36f
private const val PLATE_MAX: Float = 1f
```

取值对照：1 / 9 / 4 / 36 / 10 / 0.55f / 0.45f / 9f / 36f / 1f，与原值逐字一致。

## 三、grep 复核输出

### 改动文件：顶层 `private const val` 存在、类体内已无 `const val`、无残留 companion

```
-- shelfabacus2/Shelfabacus2Host.kt
11:private const val PANEL_MIN: Int = 100
12:private const val PANEL_MAX: Int = 900
13:private const val COFFER_MIN: Int = 1
14:private const val COFFER_MAX: Int = 9
15:private const val GAPPY_BELOW: Int = 3
16:private const val WEIGHT_PANEL: Float = 0.5f
17:private const val WEIGHT_COFFER: Float = 0.5f
18:private const val PANEL_DENOM: Float = 900f
19:private const val COFFER_DENOM: Float = 9f
33:class Shelfabacus2Host {

-- shelfabacus3/Shelfabacus3Host.kt
11:private const val PILLAR_MIN: Int = 8
12:private const val PILLAR_MAX: Int = 60
13:private const val MOULD_MIN: Int = 0
14:private const val MOULD_MAX: Int = 4
15:private const val CHIPPED_BELOW: Int = 14
16:private const val WEIGHT_MOULD: Float = 0.6f
17:private const val WEIGHT_PILLAR: Float = 0.4f
18:private const val MOULD_FULL: Float = 4f
19:private const val PILLAR_FULL: Float = 60f
35:class Shelfabacus3Host {

-- shelfabacus5/ShelfAbacus5Host.kt
11:private const val TILE_MIN: Int = 1
12:private const val TILE_MAX: Int = 9
13:private const val BEVEL_MIN: Int = 4
14:private const val BEVEL_MAX: Int = 36
15:private const val CHIPPED_BELOW: Int = 10
16:private const val WEIGHT_TILE: Float = 0.55f
17:private const val WEIGHT_BEVEL: Float = 0.45f
18:private const val TILE_NORM: Float = 9f
19:private const val BEVEL_NORM: Float = 36f
20:private const val PLATE_MAX: Float = 1f
35:class ShelfAbacus5Host {
```

三个改动文件：常量声明行号（11–20）均小于类体内各使用点行号；`companion` 关键字已无残留；花括号配平（abacus2 23/23，abacus3 23/23，abacus5 25/25）；常量引用处均为裸名，无 `Host.CONST` 限定符残留。

### 全包清单 `const val` 计数复核

```
shelfabacus1 : 目录缺失
shelfabacus2/Shelfabacus2Host.kt : const val=9
shelfabacus2/Shelfabacus2Model.kt : const val=0
shelfabacus2/Shelfabacus2Stats.kt : const val=0
shelfabacus3/Shelfabacus3Host.kt : const val=9
shelfabacus3/Shelfabacus3Model.kt : const val=0
shelfabacus3/Shelfabacus3Stats.kt : const val=0
shelfabacus4 : 目录缺失
shelfabacus5/ShelfAbacus5Host.kt : const val=10
shelfabacus5/ShelfAbacus5Model.kt : const val=0
shelfabacus5/ShelfAbacus5Stats.kt : const val=0
shelfabacus6/Host.kt : const val=0
shelfabacus6/Model.kt : const val=0
shelfabacus6/Stats.kt : const val=0
shelfabacus7/Host.kt : const val=0
shelfabacus7/Model.kt : const val=0
shelfabacus7/Stats.kt : const val=0
shelfabacus8/Host.kt : const val=0
shelfabacus8/Model.kt : const val=0
shelfabacus8/Stats.kt : const val=0
inkchromeoxide1 : 目录缺失
inkchromeoxide2 : 目录缺失
inkchromeoxide3/Host.kt : const val=0
inkchromeoxide3/Model.kt : const val=0
inkchromeoxide3/Stats.kt : const val=0
inkchromeoxide4/Host.kt : const val=0
inkchromeoxide4/Model.kt : const val=0
inkchromeoxide4/Stats.kt : const val=0
inkchromeoxide5/Host.kt : const val=0
inkchromeoxide5/Model.kt : const val=0
inkchromeoxide5/Stats.kt : const val=0
```

## 四、未决 / 边界说明

- 四个缺失目录（shelfabacus1、shelfabacus4、inkchromeoxide1、inkchromeoxide2）按要求未新建、未补包；若 CI 后续引用这些包名，属上游生成缺口，需另行确认。
- 本分区未发现类型二（后置常量被属性初始化引用）错误；未做本地编译，最终编译结论以云端 CI 为准。
