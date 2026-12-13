# 接线 R3b：components/dialog 两个 Panel 面板编译错误最小修复

## 概览

- 交付引用：`refs/heads/integ/R3b`；父提交锚定 `main` 实测 `c083df5fb1a5e6a5fc638dca07a7eee83ff64bc4`（开工先 `git rev-parse main` 复核）。
- 错误清单：`docs/研究/接线/工作区/err-R3b.txt`；行号以当前 `main` 为准。
- 文件域（仅这 2 件，`app/src/main/java/io/legado/app/ui/components/dialog/`）：
  - `MultipleEditTextPanel.kt`
  - `NumberPickerPanel.kt`
- 修法口径：删错误 import（符号确在同包）；`List` → `Array` 用 `toTypedArray()`；不删功能、不改回调签名、不留双轨；符号若真不存在不硬造，登记回执阻塞。
- 未触碰：排版引擎 / PageView / Manifest / Room / DialogScaffold；R1a 已并入 main，scaffold 编译底件已通，本批未改 scaffold。

## 一、逐条（行号 → 根因 → 改前 → 改后 → 依据）

### 1. `MultipleEditTextPanel.kt`：L9:36 `DialogFooter`、L10:36 `DialogHeader`、L11:36 `DialogPanel`、L12:36 `DialogTextField` 未解析

- 根因：文件 `package io.legado.app.ui.components.dialog`，却 import 了根包 `io.legado.app.ui.components.DialogFooter/DialogHeader/DialogPanel/DialogTextField`；这四个符号定义在同目录 `DialogScaffold.kt` 内、同属 `...dialog` 子包（`DialogScaffold.kt` L61 `DialogPanel`、L83 `DialogHeader`、L125 `DialogFooter`、L452 `DialogTextField`），根包既无类定义也无 typealias 转发（`git grep typealias Dialog(Footer|Header|Panel|TextField)` 无命中）。同包引用本就不需要 import，错误 import 指向不存在的根包符号，故四处 Unresolved reference。
- 改前：
  ```
  import androidx.compose.ui.unit.dp
  import io.legado.app.ui.components.DialogFooter
  import io.legado.app.ui.components.DialogHeader
  import io.legado.app.ui.components.DialogPanel
  import io.legado.app.ui.components.DialogTextField
  ```
- 改后：删除上述四条根包错误 import，androidx 导入段原样保留；函数体对 `DialogPanel` / `DialogHeader` / `DialogTextField` / `DialogFooter` 的同包引用不动。
- 依据：`DialogScaffold.kt:1` 包声明为 `...dialog`；同目录 `EditTextDialog.kt` 引用 scaffold 符号亦无 import，仅从根包导入 `ComponentTokens`，为先例。

### 2. `NumberPickerPanel.kt`：L9:36 `DialogFooter`、L10:36 `DialogHeader`、L11:36 `DialogPanel` 未解析

- 根因：同 1——包声明 `...dialog`，错误 import 根包 `io.legado.app.ui.components.DialogFooter/DialogHeader/DialogPanel`；三符号在 `DialogScaffold.kt` 同包（L125 / L83 / L61），根包无转发。
- 改前：
  ```
  import androidx.compose.ui.viewinterop.AndroidView
  import io.legado.app.ui.components.DialogFooter
  import io.legado.app.ui.components.DialogHeader
  import io.legado.app.ui.components.DialogPanel
  ```
- 改后：删除上述三条根包错误 import；函数体同包引用 `DialogPanel` / `DialogHeader` / `DialogFooter` 不动。
- 依据：同 1。

### 3. `NumberPickerPanel.kt`：L62:73 赋值类型不符——实际 `List<String>`，期望 `Array<(out) String!>!`

- 根因：`picker.displayedValues = it` 中 `it` 来自 `state.displayedValues`，快照类型为 `List<String>?`（`NumberPickerState.displayedValues`，L30）；而原生 `android.widget.NumberPicker.displayedValues` 形参类型是 `Array<String>`。Kotlin 不允许 `List` 直赋 `Array`。
- 改前：
  ```
  state.displayedValues?.let { picker.displayedValues = it }
  ```
- 改后：
  ```
  state.displayedValues?.let { picker.displayedValues = it.toTypedArray() }
  ```
- 依据：`List.toTypedArray()` 为 Kotlin stdlib 扩展，返回 `Array<String>`；快照数据类 `displayedValues: List<String>?` 的类型与宿主接入点不变，转换只发生在 `AndroidView` 更新回调内的原生控件边界。空值分支仍由 `?.let` 保护，`displayedValues` 为 null 时不赋值，行为不变。

## 二、二阶影响

- 本批未改任何回调签名、状态数据类字段、控件可见性与布局结构；`MultipleEditTextPanel` 的 `onFieldChange` / `onCancel` / `onOk`，`NumberPickerPanel` 的 `onValueChange` / `onNeutral` / `onCancel` / `onOk` 签名原样保留。
- 符号解析路径从「错误根包 import」改为「同包直接引用」，不引入新的跨包依赖；同目录其他弹窗本就是同包直引，解析口径一致。
- `toTypedArray()` 每次 `AndroidView` 更新时把 `List` 拷贝为新 `Array`；`NumberPicker` 只在 `displayedValues` 非空时收到数组，null 路径不变。快照仍收 `List`，宿主无需改传值类型。
- 全仓检索：main 内暂无其他文件引用这两个 Panel（`git grep MultipleEditTextPanel|NumberPickerPanel` 除自身两文件外无命中），无连带调用方需调整。
- 未触碰排版引擎 / PageView / Manifest / Room / DialogScaffold；未新增双轨兼容层。
- 遗留风险登记：按纪律未跑本地编译（禁 `gradlew` / `gradle` / `javac` / `kotlinc`）；删除错误 import 后同包符号解析与 `toTypedArray()` 类型闭合预期成立，待云端 CI 复验。

## 三、纪律自证

- 源码一律 `git show main:<path>` 读取，未信 rescue 老快照工作树。
- 改动仅限 err-R3b.txt 清单 2 件；未 `checkout` / `worktree` / `merge` / `reset` / 工作树 `rm`；未动 `main`；未 `push`。
- 未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；未做全仓扫描；未碰 scaffold 依赖件及清单外文件。
- 符号存在性已逐条回源核对（`DialogScaffold.kt` 行号），未硬造缺失实现；本批根因均可在清单内闭合，无阻塞项。
