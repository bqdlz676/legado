# 接线 TR：8 件旧 XML 测试断言改指向新 Compose 组件 + 清退批次

## 0. 锚点与口径

- 任务提示基线：`b6779d32f23ccba4c5c9837c197618f411670abd`。开工 `git rev-parse main` 实测：
  `7ff5b8a575ec6f5e270b11ec7adc3b3b51ec56b9`（父链 `b6779d32f → 7ff5b8a57`，3D 并入；提示锚点仍是 main 祖先）。
- 交付引用：`refs/heads/integ/TR`；单树并入，父提交仅一个（main = `7ff5b8a57`）。
- 逐件做法：`git grep` 测试目录钉点 → 读测试看懂原断言 → 断言改指新 Compose 组件（参数 / 状态快照 / testTag 等价物 / 文案）→ `R.layout.<旧名>` 与 `<旧名>` 双扫 → 零命中删 XML；仍有命中不删，入账「卡住」。
- 本批改指的两件弹窗宿主 wrapper（`ui/widget/dialog/VariableDialog.kt`、`ui/book/read/config/ClickActionConfigDialog.kt`）对外 DialogFragment 构造 / 回调签名不动；拆除的只是旧 XML / ViewBinding 链。

## 一、逐条处置（8 件）

### 1. `dialog_variable.xml` —— 已删 ✅

- **目标新组件**：`ui/components/dialog/VariableDialog.kt`（`VariableDialog` + `VariableState`）。
- **钉住它的测试**：`app/src/test/java/io/legado/app/ui/widget/dialog/VariableDialogLayoutTest.kt:14`（main 版解析 `src/main/res/layout/dialog_variable.xml`）。
- **原来断言什么**（XML 逐 id / 内边距契约）：
  - `tv_variable` 父节点 tag = `io.legado.app.ui.widget.text.TextInputLayout`；`hint="variable"`；`layout_marginHorizontal="16dp"`；
  - `NestedScrollView`：`clipToPadding="false"`、`paddingTop="6dp"`、`paddingBottom="12dp"`；注释容器 `paddingHorizontal="16dp"`；
  - `tool_bar`：`layout_marginBottom="3dp"`。
- **改成什么**（改指新 Compose 组件源码契约，不再解析 XML）：
  - 状态快照 `data class VariableState(title/key/variable/comment)` 四字段齐全；
  - `DialogTextField(hint = "variable", value = state.variable, onValueChange = onVariableChange, label = "变量（键：${state.key}）", singleLine = true)`；
  - 注释 `if (state.comment.isNotBlank())` 才渲染 `state.comment`；
  - `DialogHeader(title = state.title, onClose = onDismiss)`；`DialogGhostButton("关闭", onClick = onDismiss)`、`DialogPrimaryButton("保存", onClick = onSave)`；
  - 宿主桥接：wrapper `arguments.getString("title"/"key"/"variable"/"comment")` 读参；`callback?.setVariable(key, variable)` 保存回传；`dismissAllowingStateLoss()` 关闭时机不变。
- **是否已删**：是，`app/src/main/res/layout/dialog_variable.xml` 已从交付树移除。
- **双扫结果**：
  - `R.layout.dialog_variable`：**零命中**。
  - 文件名串 `dialog_variable`：app/src 内仅剩 2 处既有 KDoc 历史注记（`ui/components/dialog/VariableDialog.kt:17`、`ui/widget/dialog/VariableDialog.kt:17`），无 `R.layout` / Binding / inflate / include / Manifest / 测试读取代码引用。

### 2. `dialog_click_action_config.xml` —— 已删 ✅

- **目标新组件**：`ui/components/dialog/ClickActionConfigDialog.kt`（`ClickActionConfigDialog` + `ClickActionState` + `ActionCellUi`）。
- **钉住它的测试**：`app/src/test/java/io/legado/app/ui/book/read/config/ClickActionConfigDialogInsetTest.kt:23`（main 版解析 `src/main/res/layout/dialog_click_action_config.xml`）。
- **原来断言什么**：
  - 用例一：旧宿主 `import io.legado.app.utils.applyNavigationBarPadding`；`binding.rootView.applyNavigationBarPadding(withInitialPadding = true)` 先于 `initData()`；
  - 用例二：XML 根 `@+id/root_view`；`layout_width/height="match_parent"`；`padding="3dp"`。
- **改成什么**（改指宿主桥接 + 新 Compose 组件契约）：
  - 宿主 `ClickActionConfigDialog.kt`：保留 `import …applyNavigationBarPadding`；`applyNavigationBarPadding(withInitialPadding = true)` 在 `setContent {` 之前挂到 ComposeView（先内边距后组合内容的顺序保留）；
  - 组件：`data class ClickActionState(title, cells: List<ActionCellUi>)`；`data class ActionCellUi(regionKey, label)`；`state.cells.chunked(3)` 三列网格；行 `Modifier.fillMaxWidth()` + `Arrangement.spacedBy(10.dp)`；单元格 `Modifier.weight(1f)` 等宽；`onCellClick(cell.regionKey)` 回传区域键；`onClose = onClose`。
- **是否已删**：是，`app/src/main/res/layout/dialog_click_action_config.xml` 已从交付树移除。
- **双扫结果**：
  - `R.layout.dialog_click_action_config`：**零命中**。
  - 文件名串 `dialog_click_action_config`：app/src 内仅剩 2 处既有 KDoc 历史注记（`ui/book/read/config/ClickActionConfigDialog.kt:27`、`ui/components/dialog/ClickActionConfigDialog.kt:25`），无代码引用。

### 3. `fragment_explore.xml` —— 卡住 ⛔ 未删

- **目标新组件**：`ExploreScreenHost` → `InkExploreScreen`（`ui/main/explore/`）。
- **钉住它的测试**：
  - XML 名串钉点：`ui/main/HomeFastScrollerContractTest.kt:17`（`layout = "fragment_explore.xml"`，解析 `rv_find` / `fast_scroller`）；
  - 旧类源文契约：`ExploreGroupMenuStateTest.kt:40/73`、`ExploreCategoriesTest.kt:92`、androidTest `ExploreRefreshUiTest.kt:130/133/298`、`ExploreExpansionUiTest.kt:74/77/222`。
- **原来断言什么**：XML 内 `RecyclerViewAtPager2` `rv_find` + `FastScroller` `fast_scroller` 的标签 / 0dp 高 / 上下边距 dimen / 约束归属；Fragment 内 `fastScroller.attachRecyclerView(binding.rvFind)`、`AppConfig.showDiscoveryFastScroller` 开关、`detachRecyclerView()` 先于 `super.onDestroyView()`、分组菜单勾选与全部书源项等旧壳行为。
- **卡点（硬理由）**：
  - `ui/main/explore/ExploreFragment.kt:76` 仍 `VMBaseFragment<ExploreViewModel>(R.layout.fragment_explore)`；`:22` import `FragmentExploreBinding`、`:89` `viewBinding(FragmentExploreBinding::bind)`。XML 删除后 `R.layout.fragment_explore` 常量与 `FragmentExploreBinding` 不再生成，旧类编译断在 unresolved reference。
  - 新 `ExploreScreenHost` 承接的是战役 / 典籍 / 专题内容壳，旧源列表分组菜单、快速滚动条、分组勾选等行为在新屏无等价承接；把源文契约改指新屏无对应形参 / 状态可断言，直接删断言等于降门槛（纪律不许）。
  - 生产挂载：壳槽 `ShellPageSlot.EXPLORE → ExploreScreenHost`；旧 `ExploreFragment` 已无挂载（近孤儿，VC 台账 #23），退役须由旧面清退批次先摘死类、再把契约落到新屏等价语义。
- **本批处置**：测试与 XML 均保留；未改期望、未删用例、未 `@Ignore`。

### 4. `fragment_explore_ink.xml` —— 卡住 ⛔ 未删

- **目标新组件**：`ExploreScreenHost`（与 #3 同一发现页壳）。
- **钉住它的测试**：`ui/main/bookshelf/ShelfEntrySweepTest.kt:252`（读 `ExploreInkFragment.kt`，断言两处 `ShelfSearchRouter.openShelfSearch(ctx, name)` 改道计数 = 2）；`ui/components/DesignTokenGuardTest.kt:228` 裸色基线白名单。
- **卡点（硬理由）**：`ui/main/explore/ExploreInkFragment.kt:42` 仍 `BaseFragment(R.layout.fragment_explore_ink)`；`:26` import `FragmentExploreInkBinding`、`:50` `viewBinding(FragmentExploreInkBinding::bind)`。同 #3，旧类未退役，删 XML 会断 Binding 符号。生产侧无挂载（VC 台账 #24）。

### 5. `fragment_my_config.xml` —— 卡住 ⛔ 未删

- **目标新组件**：`B3SettingScreen`（`ui/config/b3/`，设置槽二级覆盖层）。
- **钉住它的测试**：androidTest `ui/main/my/MyPageCustomizationTest.kt:27/143`（反射 `MyFragment.MyPreferenceFragment`）；`config/AutoTaskPersistenceContractTest.kt:243`；`ui/about/UpdateDialogLifecycleTest.kt:20`（`"check_update"` / `"check_beta_update"` 路由基线）。
- **卡点（硬理由）**：
  - `ui/main/my/MyFragment.kt:49` 仍 `BaseFragment(R.layout.fragment_my_config)`；`:15` import `FragmentMyConfigBinding`、`:59` `viewBinding(FragmentMyConfigBinding::bind)`；`:85` 嵌套 `MyPreferenceFragment : PreferenceFragment()`、`:115` `addPreferencesFromResource(R.xml.pref_main)` 整条旧偏好链未拆。
  - 删 XML 后旧类 Binding 悬空；PreferenceFragment 壳与 `pref_main.xml` 须随偏好框架退役批次一并收口。生产挂载：壳槽 `SETTINGS → MyProfileScreen`，旧 `MyFragment` 无挂载（VC 台账 #25）。

### 6. `fragment_my_ink.xml` —— 卡住 ⛔ 未删

- **目标新组件**：`B3SettingScreen`（设置槽）。
- **钉住它的测试**：`ui/components/DesignTokenGuardTest.kt:231` 裸色基线白名单；`ui/skin/spec/SpecBookRegistrationTest.kt:24`（`MY_FRAGMENT` 常量指向 `MyInkFragment.kt`）。
- **卡点（硬理由）**：`ui/main/my/MyInkFragment.kt:51` 仍 `BaseFragment(R.layout.fragment_my_ink)`；`:13` import `FragmentMyInkBinding`、`:59` `viewBinding(FragmentMyInkBinding::bind)`。旧类未退役（VC 台账 #26）。

### 7. `fragment_web_view_login.xml` —— 卡住 ⛔ 未删

- **目标新组件**：`SourceLoginPanel`（`ui/login/SourceLoginPanel.kt:76`，`SourceLoginState` + 文本 / 单选 / 动作 / 开关 / 菜单 / 关闭六类回调）。
- **钉住它的测试**：`ui/login/SourceLoginWebViewLayoutTest.kt:12`（XML 静态底色断言）、`:14/:30`（Fragment 源文 insets 契约）；`help/http/CrossGateNestingContractTest.kt:44`。
- **原来断言什么**：XML 不得含静态 `android:background="@color/background"`；Fragment `binding.root.setBackgroundColor(requireContext().backgroundColor)`；Fragment 与 `WebViewActivity` 均挂 `setOnApplyWindowInsetsListenerCompat`、`systemBars() or ime()`、`bottomPadding = getInsets(typeMask).bottom`。
- **卡点（硬理由）**：
  - `ui/login/WebViewLoginFragment.kt:44` 仍 `BaseFragment(R.layout.fragment_web_view_login)`；`:23` import `FragmentWebViewLoginBinding`、`:46` `viewBinding(FragmentWebViewLoginBinding::bind)`。
  - 该 Fragment 仍是**活链**：`ui/login/SourceLoginActivity.kt:29` 在 `source.hasLoginForm() == false` 分支 `.replace(R.id.fl_fragment, WebViewLoginFragment(), "webViewLogin")`。删 XML 直接断活链宿主 Binding。
  - `SourceLoginPanel` 尚未接宿主（WD 台账：V2 委托动态行树由 JS 逐轮驱动，未映射进静态快照；WebView 表面仍需宿主 AndroidView 承接）。需登录壳迁移批次先把该分支改挂面板 + WebView AndroidView 宿主，才能退役本件。

### 8. `view_navigation_badge.xml` —— 卡住 ⛔ 未删

- **目标新组件**：`ShellBadgeText`（`ui/main/shell/ShellBadgeText.kt`，`ShellBottomBar` 的 `BadgeDot` 承接 0 不显示 / 99+ 归并）。
- **钉住它的测试**：`ui/source/SourceImmersiveBackgroundTest.kt:52`（读 `ThemeBottomNavigationVIew.kt`，断言 `setBackgroundResource(R.drawable.bg_ink_bottom)`）。
- **卡点（硬理由）**：`lib/theme/view/ThemeBottomNavigationVIew.kt:16` import `ViewNavigationBadgeBinding`、`:92` `ViewNavigationBadgeBinding.inflate(LayoutInflater.from(context))` 挂角标。旧底栏类在 Java / XML 零外部实例化（旧底栏已由 MainShell 拆除，近孤儿），但 Binding 委托未摘；删 XML 后该类 Binding 符号悬空。退役须连同死类摘除，并把底色 / 角标契约改指 `ShellBadgeText` / `ShellBottomBar`。

## 二、双扫原文（组装过程树，commit 前自证）

扫描口径：`git grep -n` 分别打 `R.layout.<旧名>` 与旧名串，范围 `app/src`（回执文档本身在 `docs/`，不计入 app/src 扫描；下列行号取自 main 基线，最终交付树 app/src 与基线一致）。

### 2.1 `R.layout.` 常量扫描（8 件并扫）

```
app/src/main/java/io/legado/app/ui/login/WebViewLoginFragment.kt:44:class WebViewLoginFragment : BaseFragment(R.layout.fragment_web_view_login) {
app/src/main/java/io/legado/app/ui/main/explore/ExploreFragment.kt:76:class ExploreFragment() : VMBaseFragment<ExploreViewModel>(R.layout.fragment_explore),
app/src/main/java/io/legado/app/ui/main/explore/ExploreInkFragment.kt:42:class ExploreInkFragment() : BaseFragment(R.layout.fragment_explore_ink), MainFragmentInterface {
app/src/main/java/io/legado/app/ui/main/my/MyFragment.kt:49:class MyFragment() : BaseFragment(R.layout.fragment_my_config), MainFragmentInterface {
app/src/main/java/io/legado/app/ui/main/my/MyInkFragment.kt:51:class MyInkFragment() : BaseFragment(R.layout.fragment_my_ink), MainFragmentInterface {
```

- 5 处命中 = 卡住件 #3 / #4 / #5 / #6 / #7 的旧宿主类；#8 走 Binding inflate（见下）。
- 已删件 #1 / #2：`R.layout.dialog_variable`、`R.layout.dialog_click_action_config` **零命中**。

### 2.2 Binding 委托扫描（#8 badge 专属）

```
app/src/main/java/io/legado/app/lib/theme/view/ThemeBottomNavigationVIew.kt:16:import io.legado.app.databinding.ViewNavigationBadgeBinding
app/src/main/java/io/legado/app/lib/theme/view/ThemeBottomNavigationVIew.kt:92:        val badgeBinding = ViewNavigationBadgeBinding.inflate(LayoutInflater.from(context))
```

### 2.3 旧名串扫描（8 件并扫，app/src）

```
…/ui/book/read/config/ClickActionConfigDialog.kt:27: * 点击区域设置弹窗（旧 `dialog_click_action_config.xml` / `DialogClickActionConfigBinding`
…/ui/components/dialog/ClickActionConfigDialog.kt:25: * 点击区域动作配置弹窗（对应旧 `dialog_click_action_config.xml`）。
…/ui/components/dialog/VariableDialog.kt:17: * 变量设置弹窗（旧 `dialog_variable` / `VariableDialog` 重写）。
…/ui/login/WebViewLoginFragment.kt:44:class WebViewLoginFragment : BaseFragment(R.layout.fragment_web_view_login) {
…/ui/main/explore/ExploreFragment.kt:76:class ExploreFragment() : VMBaseFragment<ExploreViewModel>(R.layout.fragment_explore),
…/ui/main/explore/ExploreInkFragment.kt:42:class ExploreInkFragment() : BaseFragment(R.layout.fragment_explore_ink), MainFragmentInterface {
…/ui/main/my/MyFragment.kt:49:class MyFragment() : BaseFragment(R.layout.fragment_my_config), MainFragmentInterface {
…/ui/main/my/MyInkFragment.kt:51:class MyInkFragment() : BaseFragment(R.layout.fragment_my_ink), MainFragmentInterface {
…/ui/widget/dialog/VariableDialog.kt:17: * 变量设置弹窗（旧 `dialog_variable.xml` / `DialogVariableBinding` 链已替换为 Compose
…/ui/login/SourceLoginWebViewLayoutTest.kt:12:        val xml = readProjectFile("src/main/res/layout/fragment_web_view_login.xml")
…/ui/main/HomeFastScrollerContractTest.kt:17:            layout = "fragment_explore.xml",
```

- `dialog_variable` / `dialog_click_action_config` 残留 4 行全是 main 既有文件的 KDoc 历史注记（无代码引用）；本批新增 / 改写的两个测试文件旧名串零命中。
- `data_scripts/scan-orphan-res.*.json` / `scan-orphan-strings.json` 为既往孤儿资源扫描的历史快照数据（报告产物，非编译 / 资源引用），内文仍记旧 XML 路径；不参与编译，下次孤儿复扫工具重跑后自然刷新，本批不回写历史快照。
- 快照测试 `DialogRewriteSnapshotPartA.kt:468` / `DialogRewriteSnapshotPartC.kt:258` 仅注释提及旧名，画面已挂新 Compose 组件（`ClickActionConfigDialog` / `VariableDialog`），无旧布局读取。
- `fragment_web_view_login` / `fragment_explore` 仍被各自测试读取 XML（卡点 #7 / #3）；`fragment_explore_ink` / `fragment_my_config` / `fragment_my_ink` 仅剩旧类 `R.layout` 引用；`view_navigation_badge` 名串不在 kt 出现，卡点见 2.2 Binding 扫描。
- res / Manifest 复扫：8 件均无 `@layout/<名>` include、无 Manifest 声明、无 `getIdentifier` 动态取布局。

## 三、二阶 / 三阶影响推演

1. **回归保护是否流失**：
   - 两件已删弹窗：旧 XML 的几何 / 内边距断言改为新组件形参 / 状态字段 / 回调 / 网格排布断言——状态快照四字段、变量值上行、注释非空显隐、关闭 / 保存回调、九宫格三列与区域键回传均有正向断言；未删用例、未放宽期望。
   - 旧 XML 的 3dp 根内边距、NestedScrollView 6dp/12dp 内边距、16dp 水平边距等数值在新组件落在 `DialogTextField` 6dp spacedBy / 10dp 单元格 padding 与 DialogPanel 容器上，未逐字保留旧 dp 值；视觉间距以云端 CI 拍帧复核（口径同 VC / WD 批次）。
   - 已知交互缺口（如实入账，未伪造承接）：旧注释文案 `textIsSelectable="true"` 长按可选，新组件 `BasicText(state.comment)` 未包 `SelectionContainer`，长按选择暂未承接；旧注释固定标签串（`@string/variable_comment`）在新组件未单列标签行。两项待组件补选择槽位 / 标签槽位后收口，本批不在宿主补假文案。
   - 卡住 6 件的旧契约测试原样保留，旧壳行为回归保护不流失；本批未动其断言。
2. **宿主桥接边界**：`widget/dialog/VariableDialog.kt`、`book/read/config/ClickActionConfigDialog.kt` 两个 DialogFragment 包装类保留，构造参数 / `Callback.setVariable` / `bottomDialog` 计数 / `detectClickArea()` 时机不变；新组件不接 SP / DAO / Context，状态由宿主读侧装配、回调上抛。
3. **后续退役顺序**（接 VC 台账 #23–#27 / #11）：先把近孤儿旧 Fragment / 旧底栏类的源文契约改到新屏等价语义，再摘死类与 Binding 委托，最后删剩余 6 件 XML；`fragment_my_config` 须连同 `pref_main.xml` 与旧 Preference 子类一并退役；`fragment_web_view_login` 须先完成登录壳 SourceLoginPanel + WebView AndroidView 宿主接线。
4. **无兼容层残留**：两件已删 XML 无第二处 inflate / include；新组件未保留旧 XML 回退分支。

## 四、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 `checkout` / `worktree` / `merge` / `reset`；`rm -f` 仅按口径清临时索引 `idx-TR`；未动 `refs/heads/main`，未 push 远端；交付只写 `refs/heads/integ/TR`，单父提交。
- 断言纪律：未直接删断言、未改期望值凑绿、未加 `@Ignore`；两件改指测试的 36 处子串断言逐条对 main 源码核验存在（脚本比对全绿）。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-TR` → `rm -f` 索引 → `git read-tree <main>` → `update-index --add --cacheinfo 100644,<blob>,<path>` 入两件测试 → `update-index --force-remove` 两件 XML → `git write-tree` → `git commit-tree $T -p <main>`（单父）→ `git update-ref refs/heads/integ/TR $C`。
- 差异面自证：相对 main 仅 4 路径（2 件测试改写 + 2 件 XML 删除）+ 本回执文档；未碰 VM / DAO / 实体 / 路由 / build.gradle / verify.yml / 既有快照帧。
