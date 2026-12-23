# 接线 R3a：components/dialog、components/list 10 个独立小文件编译错误最小修复

## 概览

- 交付引用：`refs/heads/integ/R3a`；开工先 `git rev-parse main` 复核基线 `235a70532c0d607207c5bef05a4b3777dffc2a46`；提交前 main 已被另一槽推进到 `c083df5fb1a5e6a5fc638dca07a7eee83ff64bc4`（R1a scaffold，仅改 `DialogScaffold.kt` + 其回执），本批父提交锚定该新 HEAD `c083df5fb`。经 `git diff 235a70532 c083df5fb --name-only` 核对，R1a 未触碰本批 10 件，无回退风险。
- 错误清单：`docs/研究/接线/工作区/err-R3a.txt`；行号以当前 `main` 为准。
- 文件域（仅这 10 件，`app/src/main/java/io/legado/app/ui/components/`）：
  - `dialog/CodeViewDialog.kt`
  - `dialog/CurlAnalyzeUrlDialog.kt`
  - `dialog/DialogListShell.kt`
  - `dialog/EditChangeThemeDialog.kt`
  - `dialog/ServerConfigDialog.kt`
  - `dialog/WaitOverlay.kt`
  - `list/ChoiceRow.kt`
  - `list/MangaPageRow.kt`
  - `list/PlainTextRow.kt`
  - `list/RowGlyph.kt`
- 修法口径：补标准 import；形参错位归位；组件不存在的形参不硬传，改到正确内层调用；不删功能、不改回调签名、不留双轨；真缺失不硬造实现。
- 未触碰：排版引擎 / PageView / Manifest / Room；`MultipleEditTextPanel.kt`、`NumberPickerPanel.kt` 属另一槽先修的 scaffold，本批未动。

## 一、逐条（行号 → 根因 → 改前 → 改后 → 依据）

### 1. `dialog/CodeViewDialog.kt`
- 行号：L53:68（`Arrangement.spacedBy(4.dp)`）；L82:37（`heightIn(min = 160.dp)`）。
- 根因：`dp` 未解析——文件导入段止于 `androidx.compose.ui.Modifier`，缺 `androidx.compose.ui.unit.dp` 导入。
- 改前：导入段无 `dp`。
- 改后：在 `Modifier` 导入后补 `import androidx.compose.ui.unit.dp`；其余未动。
- 依据：`dp` 为 `androidx.compose.ui.unit.dp` 下的扩展；同仓 `DialogScaffold.kt` 及其他弹窗均此导入。

### 2. `dialog/CurlAnalyzeUrlDialog.kt`
- 行号：L48:60、L72:37、L85:37、L89:60（`dp`）。
- 根因：缺 `androidx.compose.ui.unit.dp` 导入。
- 改前：导入段无 `dp`。
- 改后：补 `import androidx.compose.ui.unit.dp`；其余未动。
- 依据：同 1。

### 3. `dialog/DialogListShell.kt`
- 行号：L102:31（实参类型不符：实际 `ComposableFunction1<LazyListScope, Unit>`，形参 `LazyListScope.() -> Unit`）。
- 根因：`content = rows` 把存储型 `@Composable LazyListScope.() -> Unit` 变量直传；ComposableFunction1 接收者 lambda 不能直接赋给 LazyColumn 的 content 接收者形参。
- 改前：
  ```
  else -> LazyColumn(
      Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      content = rows,
  )
  ```
- 改后：尾随 lambda 内以 LazyListScope 隐式接收者调用 `rows()`：
  ```
  else -> LazyColumn(
      Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
      rows()
  }
  ```
- 依据：`ChangeBookSourceDialog.kt:96` 等先例 LazyColumn 尾随 lambda 即 `LazyListScope.() -> Unit`；`rows()` 在该接收者上派发，槽位类型 `rows: @Composable LazyListScope.() -> Unit` 未变。

### 4. `dialog/EditChangeThemeDialog.kt`
- 行号：L46:61、L48:86、L57:86（`dp`）。
- 根因：缺 `androidx.compose.ui.unit.dp` 导入。
- 改前：导入段无 `dp`。
- 改后：补 `import androidx.compose.ui.unit.dp`；其余未动。
- 依据：同 1。

### 5. `dialog/ServerConfigDialog.kt`
- 行号：L122:35（`KeyboardOptions` 未解析）。
- 根因：缺 `import androidx.compose.foundation.text.KeyboardOptions`；文件已导 `KeyboardType` / `PasswordVisualTransformation` / `VisualTransformation`，独缺 `KeyboardOptions`。
- 改前：导入段无 `KeyboardOptions`。
- 改后：在 `BasicText` 导入后补 `import androidx.compose.foundation.text.KeyboardOptions`；调用处 `keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)` 未动。
- 依据：`DialogScaffold.kt:12` 同包同名导入；`DialogTextField` 形参清单已含 `keyboardOptions`（`DialogScaffold.kt:460`），调用形参本身合法。

### 6. `dialog/WaitOverlay.kt`
- 行号：L74:29（`animateFloat` 在 `InfiniteTransition` 接收者上未解析）；L77:25、L78:25（类型形参 T 无法推断）。
- 根因：`InfiniteTransition.animateFloat` 是 `androidx.compose.animation.core` 顶层扩展，文件未导该扩展；`animateFloat` 未解析使其形参 `InfiniteRepeatableSpec<Float>` 上下文缺失，连带 `infiniteRepeatable` / `tween` 的 T 无法推断（77/78 为连带错误）。
- 改前：导入段仅 `LinearEasing` / `infiniteRepeatable` / `rememberInfiniteTransition` / `tween`。
- 改后：补 `import androidx.compose.animation.core.animateFloat`；调用形参未动（`initialValue` / `targetValue` / `animationSpec` / `label`）。
- 依据：`CardBase.kt:13,143`、`AboutInkActivity.kt:10,108` 同形调用先例；类型推断随 `animateFloat` 解析恢复，无需显式类型实参。

### 7. `list/ChoiceRow.kt`
- 行号：L262:50（`Stroke` 未解析）。
- 根因：调用处写成全限定名 `androidx.compose.ui.graphics.Stroke`，而 `Stroke` 实际位于 `androidx.compose.ui.graphics.drawscope.Stroke`；`graphics` 包下无此类。
- 改前：`style = androidx.compose.ui.graphics.Stroke(...)`。
- 改后：补 `import androidx.compose.ui.graphics.drawscope.Stroke`，调用改为 `style = Stroke(...)`；`StrokeCap` 全限定名 `androidx.compose.ui.graphics.StrokeCap` 包路径正确，保留不动。
- 依据：`RowGlyph.kt:12` 的 `drawscope.Stroke` 别名先例；`StrokeCap` 属 `androidx.compose.ui.graphics` 包。

### 8. `list/MangaPageRow.kt`
- 行号：L127:37、L154:9（无候选适用）；L137:17、L162:13（无 `textAlign` 形参）。
- 根因：foundation `BasicText` 形参清单无 `textAlign`；`textAlign` 属 `TextStyle`。错误的命名实参使重载整体解析失败（连带 “none applicable”）。
- 改前：ERROR 态与 `MangaEdge` 两处 `BasicText` 把 `textAlign = TextAlign.Center` 作为 `BasicText` 实参。
- 改后：两处 `textAlign = TextAlign.Center` 移入各自 `TextStyle(...)` 内；`BasicText` 其余实参（text / style / modifier / maxLines）未动；`TextAlign` 导入保留（仍被 TextStyle 引用）。
- 依据：`AboutInkActivity.kt:76` 先例 `textAlign` 落 `TextStyle` 内。

### 9. `list/PlainTextRow.kt`
- 行号：L100:21（无 `tint` 形参）；L97:45（无候选适用）。
- 根因：foundation `Image` 无 `tint` 形参；图标着色走 `colorFilter = ColorFilter.tint(color)`。
- 改前：`Image(..., tint = ComponentTokens.textSecondary, ...)`。
- 改后：补 `import androidx.compose.ui.graphics.ColorFilter`，改为 `colorFilter = ColorFilter.tint(ComponentTokens.textSecondary)`；`modifier` 与点击回调未动。
- 依据：`ShellBottomBar.kt:24,130` 的 `colorFilter = ColorFilter.tint(...)` 先例。

### 10. `list/RowGlyph.kt`
- 行号：L9:37（`Stroke` 未解析）。
- 根因：导入 `androidx.compose.ui.graphics.Stroke` 包路径错误（`graphics` 包无此类）；函数体实际只用 `drawscope.Stroke` 的别名 `DrawStroke`（L12 已导 `androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke`），错误导入是多余且不可解析的一行。
- 改前：L9 `import androidx.compose.ui.graphics.Stroke`。
- 改后：删除 L9；函数体 `DrawStroke` / `StrokeCap` / `StrokeJoin` 引用不动。
- 依据：全文检索函数体无裸 `Stroke` 引用；`StrokeCap` / `StrokeJoin` 属 `graphics` 包，其导入正确。

## 二、二阶影响

- 本批全部为标准导入补齐与形参归位；未改任何回调签名、状态数据类、控件可见性与布局结构，宿主接入点不受影响。
- `DialogListShell` 的 `rows` 槽位类型不变，调用方传 lambda 的方式不变。
- 未触碰排版引擎 / PageView / Manifest / Room；`MultipleEditTextPanel.kt`、`NumberPickerPanel.kt` 未动。
- 遗留风险登记：本批按纪律未跑本地编译（禁 `gradlew` / `gradle` / `javac` / `kotlinc`）；`WaitOverlay` L77/L78 的 T 推断错误是 `animateFloat` 未解析的连带错误，导入补齐后预期随上下文类型恢复，待云端 CI 复验。

## 三、纪律自证

- 源码一律 `git show main:<path>` 读取，未信 rescue 老快照工作树。
- 改动仅限 err-R3a.txt 清单 10 件；未 `checkout` / `worktree` / `merge` / `reset` / 工作树 `rm`；未动 `main`；未 `push`。
- 未跑 `gradlew` / `gradle` / `javac` / `kotlinc`；未做全仓扫描；未碰 scaffold 依赖件。
- 未硬造缺失实现；本批根因均可在清单内闭合，无阻塞项。
