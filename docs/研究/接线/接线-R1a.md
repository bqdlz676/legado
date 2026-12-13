# 接线 R1a：DialogScaffold.kt 公共底件编译错最小修红

## 概览

- 交付引用：`refs/heads/integ/R1a`；开工实测 `git rev-parse main` =
  `235a70532c0d607207c5bef05a4b3777dffc2a46`（与基线 235a70532 一致）。
- 收口对象（唯一改动文件）：
  `app/src/main/java/io/legado/app/ui/components/dialog/DialogScaffold.kt`
- 错误清单来源：`docs/研究/接线/工作区/err-R1a.txt`（锚 fc0321724），逐条对照当前 main 原文复核。
- 修法口径：缺符号补标准 Compose 路径 import；委托/上下文错误按 Kotlin/Compose 标准用法最小修正；
  不删功能、不改回调签名、不留新旧双轨兼容层、不引入新依赖。
- 纪律：未跑 gradlew / gradle / javac / kotlinc / 任何本地编译（编译验证只走云端 CI）；
  未 checkout / worktree / merge / reset / 工作树 rm；未动 `refs/heads/main`；未 push；
  未改排版引擎（文本解析/分章/分页/渲染/翻页）、PageView、Manifest、Room/DAO、测试断言。

## 一、逐条错误对照（main 原文行号为准）

### 1. err 1：`DialogScaffold.kt:18:43 Unresolved reference 'onSizeChanged'`

- 根因：`onSizeChanged` 的 Modifier 扩展被误写在 `androidx.compose.foundation.layout` 包下；
  标准包路径是 `androidx.compose.ui.layout`。
- 改前写法：
  ```kotlin
  import androidx.compose.foundation.layout.onSizeChanged
  ```
- 改后写法：
  ```kotlin
  import androidx.compose.ui.layout.onSizeChanged
  ```
- 依据：Compose UI 标准库 `androidx.compose.ui.layout.onSizeChanged`
  （仓库内既有同路径可证：ShadowEditDialog.kt:32、InkBubble.kt:31、InkSlateCanvas.kt:18 等）。

### 2. err 2 / err 3：`DialogScaffold.kt:399:20` 委托无 getValue/setValue（歧义回退 stdlib Map 委托）

- 根因：`var trackWidth by remember { mutableIntStateOf(0) }` 对 `MutableIntState` 做读-写委托，
  需要 Compose runtime 的 `getValue` / `setValue` 扩展；缺这两个 import 时，编译器回退到
  kotlin 标准库 `Map` 属性委托重载，报「无 getValue(Nothing?, KMutableProperty0<*>) 方法」及歧义。
- 改前写法：
  ```kotlin
  import androidx.compose.runtime.Composable
  import androidx.compose.runtime.mutableIntStateOf
  import androidx.compose.runtime.remember
  ...
  var trackWidth by remember { mutableIntStateOf(0) }
  ```
- 改后写法（补两个委托 import，声明与读取处不动）：
  ```kotlin
  import androidx.compose.runtime.Composable
  import androidx.compose.runtime.getValue
  import androidx.compose.runtime.mutableIntStateOf
  import androidx.compose.runtime.remember
  import androidx.compose.runtime.setValue
  ...
  var trackWidth by remember { mutableIntStateOf(0) }
  ```
- 依据：Compose runtime 委托扩展 `androidx.compose.runtime.getValue` / `setValue`
  （仓库内既有同写法可证：ImportDictRuleDialog.kt:58、HeaderFooterPanel.kt:63、TypographyPanel.kt:54 等 20+ 处）。
- 备选未采用：若补 import 后仍歧义，可去掉 `by`、改 `remember { mutableIntStateOf(0) }` 并在读取处用 `.value`；
  本件按仓库主流惯例保留 `by` 委托，读取处零改动。

### 3. err 4：`DialogScaffold.kt:404:14 Unresolved reference 'onSizeChanged' on receiver of type 'Modifier'`

- 根因：err 1 的连锁——18 行错误导入导致 `Modifier.onSizeChanged` 扩展不可解析。
- 改前写法：
  ```kotlin
  .onSizeChanged { trackWidth = it.width }
  ```
- 改后写法：行内不变，仅靠 err 1 的 import 修正解析到标准扩展。
- 依据：同 err 1。

### 4. err 5：`DialogScaffold.kt:404:43 Unresolved reference 'it'`

- 根因：err 4 的连锁——`onSizeChanged` lambda（形参 `IntSize`）未解析，lambda 内 `it` 形参不可见。
- 改前写法：`{ trackWidth = it.width }`
- 改后写法：lambda 体不动；err 1 修正后 `it: IntSize`，`it.width` 正常解析。
- 依据：`Modifier.onSizeChanged(onSizeChanged: (IntSize) -> Unit)` 标准签名。

### 5. err 6：`DialogScaffold.kt:407:48 'operator' modifier is required on 'fun <T> Comparable<T>.compareTo(other: T): Int'`

- 根因：`trackWidth` 因 err 2/3 委托失败、类型未解析（落到 error/Nothing?），比较运算符 `<=`
  无法匹配到 `Int` 成员 `operator compareTo`，转而选中泛型 `Comparable<T>` 扩展（该扩展未标 operator），
  报「operator modifier required」。委托修正后 `trackWidth: Int`，`<= 0` 走 Int 自带运算符比较，无需改调用点。
- 改前写法：
  ```kotlin
  if (!enabled || trackWidth <= 0) return@detectTapGestures
  ```
- 改后写法：行内不变。
- 依据：kotlin.Int 成员 `operator fun compareTo(other: Int): Int`；Int 比较不依赖任何泛型扩展。

### 6. err 7：`DialogScaffold.kt:414:48 'operator' modifier is required on ...compareTo...`

- 根因：与 err 6 同源，拖拽回调里同一处 `trackWidth <= 0`。
- 改前写法：
  ```kotlin
  if (!enabled || trackWidth <= 0) return@detectHorizontalDragGestures
  ```
- 改后写法：行内不变，委托修正后自动消解。
- 依据：同 err 6。

### 7. err 8：`DialogScaffold.kt:535:23 Functions which invoke @Composable functions must be marked with the @Composable annotation`

- 根因：`Modifier.clickableNoRipple` 函数体调用 `remember { MutableInteractionSource() }`（@Composable），
  但函数本身未标注 `@Composable`。
- 改前写法：
  ```kotlin
  internal fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
      this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
  ```
- 改后写法（补 `@Composable` 注解，签名/实现不动）：
  ```kotlin
  @Composable
  internal fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
      this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
  ```
- 依据：Compose 编译期规则——在 @Composable 上下文中调用 @Composable 函数的声明自身必须标 `@Composable`；
  仓库内 `Modifier` 扩展内调 `remember` 的同类写法均带该注解。

### 8. err 9：`DialogScaffold.kt:536:40 @Composable invocations can only happen from the context of a @Composable function`

- 根因：err 8 的连锁——未标 @Composable 的函数体内出现 @Composable 调用。
- 改前/改后：随 err 8 补注解一并消解，行内实现不变。

### 顺手清理（非报错，不强制）

- 原 13 行与 19 行重复 `import androidx.compose.foundation.layout.padding`，去重删除 19 行；
  不改变任何可解析符号。

## 二、二阶 / 三阶影响推演

### 2.1 本件对外暴露的公共符号

- `DialogPanel` / `DialogHeader` / `DialogFooter` / `DialogPrimaryButton` / `DialogGhostButton` /
  `DialogIconButton` / `DialogRadioOption` / `DialogCheckRow` / `DialogSliderRow` / `DialogTextField` /
  `DialogSectionLabel` / `clickableNoRipple`；`DialogSeekBar` 为 private。
- 本件是弹窗公共底件：编译通过后，上述符号才对引用方可见。

### 2.2 引用方清点（main 原文，同包内无需 import）

- `clickableNoRipple` 调用方（均已核到 @Composable 函数体内，补注解后调用上下文成立）：
  ChangeBookSourceDialog.kt:117/138、ChangeChapterSourceDialog.kt:133/164、ChangeCoverDialog.kt:94、
  ClickActionConfigDialog.kt:84、CustomGroupDialog.kt:124、EditSettingsDialog.kt:62、
  GroupEditDialog.kt:132/157。
- `DialogTextField` 等骨架符号被多个配置面板与弹窗复用（HttpTtsEditPanel、PageKeyPanel、
  ReaderInfoTemplatePanel、BookMemoDialog、BookmarkDialog、CodeViewDialog、ContentEditDialog、
  CurlAnalyzeUrlDialog、DialogListShell、DownloadChoiceDialog 等）。
- 同包 `MultipleEditTextPanel.kt`（DialogPanel/Header/Footer/TextField）与
  `NumberPickerPanel.kt`（DialogPanel/Header/Footer）依赖本件符号可见。

### 2.3 二阶影响与边界推演

- `clickableNoRipple` 加 `@Composable` 后，只允许在 @Composable 上下文链式调用；已清点的全部调用方
  都在 @Composable 函数内，不存在非 Composable 调用点，无签名级破坏。
- 本件未改任何回调参数类型、默认值与 lambda 签名；调用方传参口径不变。
- 委托保留 `by` 写法，`trackWidth` 的读写语义与原实现一致；onSizeChanged 回调、点按定位、拖拽定位、
  拇指起始偏移逻辑一行未动。
- 三阶：本件符号被弹窗壳与配置面板间接引用，若后续批次改动 `FrostPanel` / `ComponentTokens` /
  `EasternTokens`，需回归本件视觉与编译；本批未动这三处。

## 三、跨模块观察（登记交接，不在本件改动范围）

- `MultipleEditTextPanel.kt:9-12` 与 `NumberPickerPanel.kt:9-11` 导入的是
  `io.legado.app.ui.components.DialogFooter/DialogHeader/DialogPanel/DialogTextField`（根包路径）；
  当前 main 上这四个符号只定义在 `io.legado.app.ui.components.dialog` 子包（即本文件），
  根包内无 typealias 或转发声明。该两面板的「Unresolved reference」错误归属 err-R3 批次清单，
  本件按约束不改这两个面板；R3 批次需核对导入包名或补根包转发。
- 旁注：`app/src/main/java/io/legado/app/ui/components/viewlayer/ViewLayerControls.kt:14`
  存在与本件 err 1 同型的错误导入 `androidx.compose.foundation.layout.onSizeChanged`，
  属另一文件、不在 R1a 改动清单内，登记给后续修红批次。

## 四、阻塞项

- 无「被调用组件根本不存在」的阻塞点；err 1–9 均为 import 包名 / 委托导入 / 注解缺失类标准修法，
  已在本件闭合。
- 编译结论以云端 CI 为准；本环境未做任何本地编译验证。

## 五、差异面文件清单（integ/R1a 相对 main）

1. `app/src/main/java/io/legado/app/ui/components/dialog/DialogScaffold.kt`
   —— 改后 blob `68be131eb4b83f5df1ab574c59ebf34becbff69e`。
2. `docs/研究/接线/接线-R1a.md`（本回执，随同一分支入库）。
