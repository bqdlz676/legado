# 接线 R7b：登录 Compose 面板 import 归位与 @Composable 标注最小修复

## 概览

- 交付引用：`refs/heads/integ/R7b`；父提交锚定 `main` 实测
  `ba8ca094182cb783ef4015bc1b8a42736aa957b2`（开工先 `git rev-parse main` 复核；任务基线 `9509aaaa3`
  已 `merge-base --is-ancestor` 验证在 main 祖先链内。开工期间 main 前进一个 docs 提交，两提交间目标文件
  blob 未变（`a7ea1039714ea804991e87f541a5c43857d8b7dd`）。
- 错误清单：`docs/研究/接线/工作区/err-R7.txt` 过滤本件；行号以当前 `main` 为准。
- 文件域（仅这 1 件）：
  `app/src/main/java/io/legado/app/ui/login/SourceLoginPanel.kt`
- 修法口径：四个 `Dialog*` import 归位 `io.legado.app.ui.components.dialog` 子包；`clickableRow`
  补 `@Composable`（保留体内 `remember`）。不改登录表单与 V2 委托链；不改回调签名；不留双轨兼容层；
  符号真不存在不硬造，登记回执。
- 未触碰：排版引擎 / PageView / Manifest / Room / DialogScaffold；`FontSelectPanel.kt`、
  `HighlightRuleEditPanel.kt` 属清单内其他件，不在本批。

## 一、逐条（行号 → 根因 → 改前 → 改后 → 依据）

### 1. L22:36 `Unresolved reference 'DialogHeader'`

- 根因：本文件包为 `io.legado.app.ui.login`，误 import 根包
  `io.legado.app.ui.components.DialogHeader`；该符号定义在 `DialogScaffold.kt` L83，其包声明 L1 为
  `io.legado.app.ui.components.dialog`。根包 `ui.components` 目录无 `DialogHeader` 类或 typealias 转发
  （`git ls-tree` 已核：根包仅 `Component*` / `Eastern*` / `Frost*` / `Ink*` 等件）。
- 改前：
  ```
  import io.legado.app.ui.components.DialogHeader
  ```
- 改后：
  ```
  import io.legado.app.ui.components.dialog.DialogHeader
  ```
- 依据：`DialogScaffold.kt:1` 包声明 `...dialog`；`DialogScaffold.kt:83` `fun DialogHeader(...)`。

### 2. L23:36 `Unresolved reference 'DialogIconButton'`

- 根因：同 1——误 import 根包；符号定义在 `DialogScaffold.kt` L214，属 `...dialog` 子包，根包无转发。
- 改前：
  ```
  import io.legado.app.ui.components.DialogIconButton
  ```
- 改后：
  ```
  import io.legado.app.ui.components.dialog.DialogIconButton
  ```
- 依据：`DialogScaffold.kt:1` 包声明；`DialogScaffold.kt:214` `fun DialogIconButton(...)`。

### 3. L24:36 `Unresolved reference 'DialogPanel'`（连带 L85:5 同错）

- 根因：同 1——误 import 根包；符号定义在 `DialogScaffold.kt` L61，属 `...dialog` 子包，根包无转发。
- 改前：
  ```
  import io.legado.app.ui.components.DialogPanel
  ```
- 改后：
  ```
  import io.legado.app.ui.components.dialog.DialogPanel
  ```
- 依据：`DialogScaffold.kt:1` 包声明；`DialogScaffold.kt:61` `fun DialogPanel(...)`。

### 4. L25:36 `Unresolved reference 'DialogTextField'`（连带 L104:42 / L111:46 同错；L107:65 / L114:65 `Unresolved reference 'it'`）

- 根因：同 1——误 import 根包；符号定义在 `DialogScaffold.kt` L452，属 `...dialog` 子包，根包无转发。
  L107/L114 的 `it` 未解析是连带级联：`DialogTextField` 未解析导致 `onValueChange` lambda 形参类型推不出来；
  import 归位后类型推断闭合，`it` 错随之消除。
- 改前：
  ```
  import io.legado.app.ui.components.DialogTextField
  ```
- 改后：
  ```
  import io.legado.app.ui.components.dialog.DialogTextField
  ```
- 依据：`DialogScaffold.kt:1` 包声明；`DialogScaffold.kt:452` `fun DialogTextField(...)`。

### 5. L248:22 `Functions which invoke @Composable functions must be marked with the @Composable annotation`；L251:29 `@Composable invocations can only happen from the context of a @Composable function`

- 根因：`private fun Modifier.clickableRow(...)` 体内调用 `remember { MutableInteractionSource() }`，
  这是 `@Composable` 调用，但函数未标 `@Composable`，Compose 编译器在非 Composable 上下文中拒绝。
- 择优：补 `@Composable` 标注，保留体内 `remember`。未采用「移除 remember」方案——同库先例
  `DialogScaffold.kt:536-538` 的 `clickableNoRipple` 即 `@Composable` Modifier 扩展 + `remember`；
  移除 `remember` 会在每次组合时新建 `MutableInteractionSource`，丢失交互源记忆，且 `remember` import
  转为未使用，行为与组件库口径分叉。
- 改前：
  ```
  /** 登录行墨触：无涟漪，整行可点。 */
  private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this
      .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
      .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onClick,
      )
  ```
- 改后：
  ```
  /** 登录行墨触：无涟漪，整行可点。 */
  @Composable
  private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this
      .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
      .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onClick,
      )
  ```
- 依据：三处调用点 L164（`SelectRow`）、L193（`ActionButtonRow`）、L214（`ToggleRow`）均位于
  `@Composable` 私有行函数内，调用上下文合法；`clickableRow` 为 `private`，无文件外调用方。

## 二、二阶影响

- 回调签名未动：`clickableRow(onClick: () -> Unit)`、`SelectRow` / `ActionButtonRow` / `ToggleRow`
  及 `SourceLoginPanel` 的六个回调 lambda 形参原样保留；表单行模型 `LoginRowKind` / `LoginRowUi` /
  `SourceLoginState` 字段未改，V2 委托链与宿主接入点不受影响。
- 符号解析路径从「错误根包 import」改为「`...dialog` 子包 import」，不新增跨包依赖；与 scaffold 及
  同包其他弹窗的引用口径一致。
- `clickableRow` 为 `private`，仅本文件三处调用，`git grep` 已核无外部调用方连带；补 `@Composable`
  不改变修饰链行为，`interactionSource` 仍由 `remember` 持有，无涟漪墨触口径不变。
- 未触碰排版引擎 / PageView / Manifest / Room / DialogScaffold；未新增双轨兼容层；未改清单外文件。
- 遗留风险登记：按纪律未跑本地编译（禁 `gradlew` / `gradle` / `javac` / `kotlinc`）；import 归位与
  `@Composable` 标注后的类型闭合为预期成立，待云端 CI 复验。

## 三、纪律自证

- 源码一律 `git show main:<path>` 读取，未信 rescue 老快照工作树。
- 改动仅限 err-R7.txt 清单本件；未 `checkout` / `worktree` / `merge` / `reset` / 工作树 `rm`；未动
  `refs/heads/main`；未 `push`。
- 未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；未做全仓扫描；未碰排版引擎 / PageView / Manifest /
  Room / scaffold 依赖件。
- 符号存在性已逐条回源核对 `DialogScaffold.kt` 行号（L61 / L83 / L214 / L452），未硬造缺失实现；
  本批根因均可在清单内闭合，无阻塞项。
