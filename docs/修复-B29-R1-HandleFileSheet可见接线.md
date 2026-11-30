# 修复-B29-R1：HandleFileSheet 常量 visible 接线（六组入口清零）

锚点卡：`docs/锚点/B29-R1-HandleFileSheet可见接线.md`

> 日期：2026-11-29 ｜ 执行代理：B29-R1 写码专单 ｜ 基线：任务书给定 HEAD `fff86b8`（已核为当前 HEAD `4493d43` 的祖先，其间仅 1 个 `ci(screenshot)` 提交），分支 `wip/q549-q553-20261129`；本单未执行 git add / commit / push（沙箱禁提交）。
> 缺陷条目：`docs/问题清单.md:73` B29 行。
> 标准来源：`docs/修复-B26-常量visible接线.md`（两段式关闭实现范式）；阶段机事实源 `app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt`。
> E3 结果：✓ 已落码待 CI——grep 回证每处改动真写入；本地禁编译 / 禁跑测（沙箱无 gradle / JDK21 / SDK），编译与单测结果一律标「未验证，等 CI」。
> 仓库：`bqdlz676/legado`；工作树改动，未做任何 `git add / commit / push`。

## 1. 任务与范围

- 目标：清掉 B29 域外最后一处同形态残留 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47`（改前行号）常量 `visible = true`，让 B29 从「五域清零」变成「六组入口清零」。
- 本单改动面（红线内）：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt` 一处 + 同包测试 `app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt` + 本报告 + 锚点卡。
- 未触碰（红线）：`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt`、`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt`、`app/src/main/java/io/legado/app/ui/config/sections/BackupSection.kt`；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt` 本单未编辑（仅 import 复用其工厂函数）。口径补注（补强 D1）：该控制器文件在工作区承载他单 B30-R2 未提交的共享改动 `openIfAllowed(): Boolean = gate.tryOpen()`（现 `app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:74`，归属以 `app/src/test/java/io/legado/app/ui/config/settings/SheetExitControllerOpenGateTest.kt:10` 头注为准）；本单是该入口的消费方，不声明「控制器本体零改动」——文件 diff 归 B30-R2，本单只复用工厂与入口。B30 相关未提交工作区改动零碰。
- 一单一缺陷：同文件同域其它形态（动作行墨触闸、手动输入 Dialog）不顺手改。

## 2. 缺陷原貌与本单结论

### 2.1 缺陷原貌（对照 HEAD 现役代码复核）

- 改前 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47`：`InkHalfSheet(visible = true, onDismiss = onCancel, title = title, content = {`，可见性恒真。
- 宿主 `app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt:128`：透明主题独立 Activity（`app/src/main/AndroidManifest.xml:424-427` `AppTheme.Transparent`），整窗 Compose 内容即本面板；`onCancel = { finish() }`（`app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt:132`）。遮罩点击 / 下拉关闭 / 取消按钮三条关闭路径都直摘窗口，`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:121-130` 的 `visible=false` 离场分支（遮罩回亮 200ms + Sheet 下降 250ms）永不执行，与 B26 修复前 `HighlightNoteDialog` 同形态。

### 2.2 本单处置口径（对齐 B21 / B26 / B29 两段式关闭）

1. 关闭不直摘：面板持有复用的 B29 共享离场控制器；dismiss 先走 `beginExit()` 进 EXITING 段，派生 `visible=false`，子树保留组合，播组件内离场动画。
2. 收束再摘：离场段按 HalfSheet 两段时长（`app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:50` `RISE_DURATION_MS=250`、`app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:53` `MASK_DURATION_MS=200`，合计 450ms）等效延时后 `finishExit()` 回 REMOVED 段，再回调 `onCancel()` 摘除 Activity 窗口。摘除时机有明确依据，不写「立即摘」。
3. 离场拒收：控制器 `canOpen` 在 EXITING 段为 false；本面板为单实例整窗，无叠新浮层路径，重复关闭请求由基类拒收计数兜底，阶段不乱迁移。
4. 阶段机复用：枚举 `ReaderSheetExitPhase`、迁移规则与 `visible` / `isComposed` / `canOpen` 派生口径全部走 B30 纯 JVM 基类 `app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt`；本单未造第二份枚举、未复制第三份守卫迁移规则。

### 2.3 豁免判据复核（为什么不登记「有意静态常驻」）

任务书判据 2 允许「宿主确实没有离场阶段需求」时保持常量并登记豁免。本单复核后**不适用豁免**：

- 组件离场分支客观存在（`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:121-130`），且被直摘路径跳过；壳层宿主（透明 Activity 整窗）与 B26 DialogFragment 壳同形态，具备离场动画需求。
- 唯一与 B26 弹窗的差异：摘载体是 Activity 窗口而非 Fragment；两段式收束回调对接的仍是宿主既有关闭入口 `onCancel`，口径不变。
- 既有 B29 五域收口均按两段式处理条件渲染宿主；本处为同形态残余，无独立豁免理由。

## 3. 改动清单（文件:行 + before/after）

### 3.1 修改文件

- `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt`（26 行新增 / 2 行删除，`git diff --stat` 回证见 §4.4）
  - import：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:14` 新增 `androidx.compose.runtime.LaunchedEffect`；`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:28` 新增 `io.legado.app.ui.config.settings.rememberSheetExitController`；`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:29` 新增 `kotlinx.coroutines.delay`。
  - 状态持有：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:56` `val exit = rememberSheetExitController()`（每个面板实例各持一份，互不串阶段）。
  - 打开过闸：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:58` `LaunchedEffect(Unit) { exit.openIfAllowed() }`，程序化打开唯一入口走基类 `tryOpen()` 口径。
  - 收束宿主：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:62-68` `LaunchedEffect(exit.isExiting)`，离场段延时 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:64`（两段时长之和）→ `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:65` `exit.finishExit()` → `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:66` `onCancel()` 摘窗口；非离场段不动作。
  - 可见性接线：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:70` `InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, ...)`。
  - 取消按钮：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:100` `InkButton("取消", { exit.beginExit() }, ...)`，与遮罩 / 下拉同走离场段入口。
  - before（改前 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47`）：`InkHalfSheet(visible = true, onDismiss = onCancel, ...)`；取消按钮 `InkButton("取消", onCancel, ...)`。
  - after：见上；签名参数表、动作行墨触闸、手动输入两个 `ManualInputDialog` 槽位原样未动。

### 3.2 新增文件

- `app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt`（5 例纯 JVM 断言）
  - 静态回证 2 例：可见性派生非常量；复用共享控制器且本文件无第二份阶段枚举。
  - 守卫同款 3 例：在场态可见 / 子树保留 / 可开；离场段可见性 false 而子树保留；收束后摘除、重开回在场可见。

### 3.3 未触碰（范围红线）

- reader 域 `app/src/main/java/io/legado/app/ui/book/read/**`、`app/src/main/java/io/legado/app/ui/book/read/ink/**` 零改动。
- `app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt` 本单未编辑（仅 import 复用工厂函数）；文件内 `openIfAllowed()` 为他单 B30-R2 未提交改动，本单消费该入口，归属口径见 §1 补注（补强 D1）。
- B30-R1/R2 四文件本单零编辑（`SheetExitController.kt` 内 `openIfAllowed` 归属 B30-R2，见 §1 补注）；file 域 `FilePickerDialog` / `FileManageScreen` 零改动。
- 地图、名物库、help/artifact、autoTask / source / config / dict / replace 五域已落代码零改动。

## 4. E1 grep 回证（命令 + 原样输出）

### 4.1 全仓常量可见性命中（修复后）

命令：

```
grep -rn "visible\s*=\s*true" app/src/main --include=*.kt
```

原样输出：

```
app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:93:        this.visible = true
app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:232:        visible = true
app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:213:                visible = true,
app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:286:     * 申领只在裁决入口判 visible=true 时到达（生命周期仍 attached），这里再用可空属性取一次，
```

判定：4 行均非本单 B29 HalfSheet 口径——前两行是 `InkContentEditState` 内部编辑器状态 setter；第三行在他单未跟踪文件 `app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:213`，组件为 `app/src/main/java/io/legado/app/ui/card/PersonPopCard.kt:37`（ui.card 族 `AnimatedVisibility`，非 `InkHalfSheet` / `InkBottomSheet` 封装 Sheet），且属关系图单在研产物，本单红线不碰，已入队交接（§10 第 5 条）；第四行是 `InkShelfFragment` 注释文字。`InkHalfSheet` / `InkBottomSheet` 命名参数常量 `visible = true` 形态：**0 处**。

字面计数：

```
grep -rc "visible = true" app/src/main --include=*.kt | grep -v ":0"
```

原样输出：

```
app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:2
app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:1
```

目标文件 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt` 计数 0（`grep -c` 退出码 1，无命中）。

命令：

```
grep -rn "visible=true" app/src/main --include=*.kt; echo "exit=$?"
```

原样输出：仅 `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:286` 注释一行；代码命中 0。

HalfSheet 族形参形态穷举（命名参数 + 位置参数）：

```
grep -rnE "(InkHalfSheet|InkBottomSheet)\([^)]*visible\s*=\s*true" app/src/main --include=*.kt; echo "exit=$?"
grep -rnE "(InkHalfSheet|InkBottomSheet)\(\s*true" app/src/main --include=*.kt; echo "exit=$?"
```

原样输出：两条均空；`exit=1`。

### 4.2 目标文件常量残留排查

命令：

```
grep -n "visible\s*=\s*true" app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt; echo "exit=$?"
```

原样输出：空；`exit=1`。改前 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47` 恒真 `true` 已清零。

### 4.3 接线落位

命令：

```
grep -n "rememberSheetExitController\|openIfAllowed\|exit.visible\|exit.beginExit\|exit.finishExit\|MASK_DURATION_MS\|RISE_DURATION_MS" app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt
```

原样输出：

```
28:import io.legado.app.ui.config.settings.rememberSheetExitController
56:    val exit = rememberSheetExitController()
58:    LaunchedEffect(Unit) { exit.openIfAllowed() }
62:    LaunchedEffect(exit.isExiting) {
64:            delay((HalfSheetAnchors.MASK_DURATION_MS + HalfSheetAnchors.RISE_DURATION_MS).toLong())
65:            exit.finishExit()
66:            onCancel()
70:    InkHalfSheet(visible = exit.visible, onDismiss = { exit.beginExit() }, title = title, content = {
100:                InkButton("取消", { exit.beginExit() }, variant = InkButtonVariant.GHOST)
```

### 4.4 本单改动文件清单

命令：

```
git status --short | grep -v "docs/"
```

原样输出：

```
 M app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt
?? app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt
```

命令：

```
git diff --stat -- app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt
```

原样输出：

```
 .../io/legado/app/ui/components/HandleFileSheet.kt | 28 ++++++++++++++++++++--
 1 file changed, 26 insertions(+), 2 deletions(-)
```

测试断言条数命令：`grep -c "@Test" app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt`，原样输出 `5`。

测试反引号函数名禁字符复核（`. : [ ] / ; < >`）：命令 `grep -n '`' app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt | grep -E '[.:\[\]/;<>]'` 输出空，`exit=1`。

## 5. 阶段机复用链（禁第二份证据）

- 枚举定义：`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:12-16` 引用的 `ReaderSheetExitPhase`（OPEN / EXITING / REMOVED，三态闭集合）。
- 纯 JVM 基类：`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:59` `abstract class SheetExitPhaseGate`；`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:144-145` `visible` 仅 OPEN 段 true；`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:148-149` `isComposed` OPEN/EXITING 保留；`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:152-153` `canOpen` 仅 EXITING 拒收；`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:92-99` `tryOpen()` 仅 REMOVED 段放行。
- B26 守卫：`app/src/main/java/io/legado/app/ui/book/read/NoteDialogExitGate.kt:19` `class NoteDialogExitGate : SheetExitPhaseGate()`；`app/src/main/java/io/legado/app/ui/book/read/NoteDialogExitGate.kt:22` `open()`。
- B29 共享控制器：`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:33` 包装该守卫；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:39` `visible` 代理 `gate.visible`；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:51` `isExiting`；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:74` `openIfAllowed()`；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:77` `beginExit()`；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:83` `finishExit()`；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:93` `rememberSheetExitController()` 工厂。
- 本单：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:56` 经工厂取控制器；未新增枚举、未自写迁移规则、未自写派生判断。

## 6. 逐条判定（全仓调用点对账）

判定口径同 B26 报告 §6：被调组件为 `InkHalfSheet` / `InkBottomSheet` 或薄封装 Sheet，首参 `visible` 传常量 `true`，宿主 dismiss 清槽即摘子树、组件 `visible=false` 离场分支不执行，记同形态。

1. `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:70`（改前 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47`）——`InkHalfSheet`，透明 Activity 壳；**已改两段式**（§3.1）。
2. `app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:93`——`this.visible = true`，编辑器内部状态重置 setter；**无关布尔，不计缺陷**。
3. `app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:232`——`visible = true`，内容就绪加载态 setter；**无关布尔，不计缺陷**。
4. `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:286`——注释文字；**注释命中，不计缺陷**。
5. `app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:213`——他单未跟踪在研文件，组件 `app/src/main/java/io/legado/app/ui/card/PersonPopCard.kt:37` 为 ui.card 族 `AnimatedVisibility`（非 `InkHalfSheet` / `InkBottomSheet` 封装 Sheet），不在 B29 HalfSheet 口径内；**跨族观察项，已入队交关系图单处置**（§10 第 5 条），本单红线不碰。
6. 位置参数 / 多行 `true,` / 薄封装内写死形态：HalfSheet 族穷举零命中（§4.1）。

差额结论：B29 HalfSheet 口径残余 1 条，本单收口后实测差额 0 条；另存跨族在研观察项 1 处，归属他单。

## 7. 二阶三阶影响

### 7.1 对 file 域其它 Sheet

- `app/src/main/java/io/legado/app/ui/file/FilePickerDialog.kt:303` 内部 `CreateFolderDialog` 为裸 `androidx.compose.ui.window.Dialog`，未包 `InkHalfSheet` / `InkBottomSheet`，无组件离场分支可挂，保持原状（B26 报告 §6.3 N3 纯 Dialog 先例）；本单未为其登记闸实例。
- `app/src/main/java/io/legado/app/ui/file/FileManageScreen.kt:55` `visibleFiles` 是列表数据布尔（文件列表是否可见），与浮层可见性无关，不受本单影响。
- `app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt:128` 构造签名未变；唯一行为变化是 `onCancel` 触发时机：从「dismiss 即刻 finish」变为「离场动画收束后 finish」。

### 7.2 对 B26 / B29 口径的一致性

- 派生口径与 B21 / B26 / B29 各域逐条同口径：`visible` 仅 OPEN 段 true；EXITING 段子树保留、`visible=false`；REMOVED 段摘除；`canOpen` 仅 EXITING 拒收。
- 延时时长与组件动画常量同源（`app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:50` 250ms + `app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:53` 200ms），日后组件调时长，收束等待自动跟随，不存在时长漂移。
- 未新增第二套守卫 / 枚举；共享控制器复用链见 §5。

### 7.3 二阶推演

- 离场段 ~450ms 内面板子树仍组合，窗口继续截获宿主触摸；本面板无宿主列表可滚动，不存在与 Sheet 手势抢通道的问题。
- 离场段新打开被 `canOpen=false` 拒收；本面板单实例、外部打开点（Activity 启动）每次新建实例，不存在实例内重开路径。
- 进入动画二阶变化：改前常量 `true`，组件初始 `Animatable(if (visible) 1f else 0f)` 直接置顶，进入动画被跳过；改后初始 REMOVED 段 `visible=false`，`openIfAllowed()` 回 OPEN 后组件 0→1f 进入动画实际播放。此变化与 source / config 域 B29 接线口径一致，不属于本单顺手改动。

### 7.4 三阶推演

- 旋转 / 配置重建：控制器状态由 composition `remember` 持有，阶段不跨重建存活（与 B21 / B26 / B29 各域同一边界）；若日后要求离场中重建保留阶段，需上提到 Activity ViewModel 层，属后续单。
- 包间依赖边：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:28` 使 components 包向上引用 config.settings 控制器；短期可接受（Kotlin 包级不阻断编译），中长期建议把共享控制器 / 守卫下沉到中性 `ui/sheet` 或独立 `ui/exit` 包，消除反向边（见 §10 第 4 条）。
- 组件日后若暴露 `onExitFinished` 完成回调，可把 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:62-68` 的等效延时替换为回调触发，守卫阶段口径不变。

### 7.5 对清单 B29 行数字的影响

- `docs/问题清单.md:73` 现状：「五域 34 条已清零、三份独立验收 PASS；残余=域外一处 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47` 常量 `visible = true`，待派 B29-R1」。
- 本单收口后：B29 口径五域 34 条 + components/file 域 1 条 = 35 处入口全部清零（B26 单另已修阅读批注弹窗 1 条，不在 B29 计数内）；全仓 Compose 命名参数常量 `visible = true` 形态归零。
- 建议清单行状态 🟡在飞 → 🟢已修·待 CI 终验，措辞「五域」补记为「六组入口」；清单行回写归总控 / 验收单执行，本单按红线不改 `docs/问题清单.md`。

### 7.6 系统返回键是否统一走离场闸（D2 评估，只登记不改代码）

**结论：暂判「同口径保留 · 待裁入队」**——本单不实施返回键过闸；是否统一交由后续跨域评估单先定交互口径再批量接入。

**判据（什么情况下该保留，什么情况下需统一）：**

- 保留口径依据：① 非本单回归——`app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt` 同样无 BackHandler 接线，返回键直摘是既有各域共同口径；② 闸的契约覆盖浮层内部关闭路径（遮罩点击 / 下拉 / 取消按钮）与程序化打开，宿主返回键属页面级导航，原本不在闸职责内；③ 闸实例分散在 Compose composition 内，Activity 层不可见，返回键过闸需先在宿主层暴露「当前在场槽位」查询入口或在 Compose 层挂 `BackHandler` 拦截，改造前置是交互口径定稿，不是单点接线。
- 转「需统一」的触发条件：产品规格要求浮层在场时返回键先播两段式离场动画再摘窗；或真机验收确认跳过 450ms 离场动画造成观感割裂；或 EXITING 段内返回键中断收束协程导致 `onCancel()` 不触发被实测为可见缺陷。满足任一即应转为统一接入：返回键 → `beginExit()` → 收束 `finishExit()` → 再摘窗 / `finish()`。

**影响面（静态穷举，本工作区 HEAD `4493d43`）：**

- 闸实例共 42 个：Activity / 主壳宿主侧 38 个槽位，Dialog / DialogFragment 宿主侧 3 个，Reader 内部状态 1 个（`ReaderSheetState.exitGate`）。
- Activity 宿主 12 个 + 主壳 Tab 宿主 1 个：
  1. `app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt`（1 槽，本单面板；无 `BackHandler` / `onBackPressed` 覆写，系统默认直 `finish()`）
  2. `app/src/main/java/io/legado/app/ui/config/ConfigActivity.kt`（`iconExit` 直构 1 + 各 Section 槽 18：Welcome 2 / Theme 4 / Other 2 / CoverFont 1 / Backup 9；scaffold `onBack = { finish() }`，不感知闸）
  3. `app/src/main/java/io/legado/app/ui/config/BottomBarSkinActivity.kt`（2 槽；`onBack = { finish() }`）
  4. `app/src/main/java/io/legado/app/ui/config/BottomBarSkinAssignActivity.kt`（1 槽；`finish()` 路径）
  5. `app/src/main/java/io/legado/app/ui/replace/ReplaceRuleActivity.kt`（2 槽；`onBack = { finish() }`）
  6. `app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditActivity.kt`（1 槽；`onBackPressed` → `viewModel.requestExit()`，回调不感知闸）
  7. `app/src/main/java/io/legado/app/ui/dict/rule/DictRuleActivity.kt`（2 槽；`onBack = { finish() }`）
  8. `app/src/main/java/io/legado/app/ui/autoTask/AutoTaskActivity.kt`（2 槽；`onBack = { finish() }`）
  9. `app/src/main/java/io/legado/app/ui/autoTask/AutoTaskEditActivity.kt`（1 槽；`onBackPressed` → `viewModel.requestExit()`，回调不感知闸）
  10. `app/src/main/java/io/legado/app/ui/book/source/manage/BookSourceActivity.kt`（1 槽；`onBack() = finish()`，不感知闸）
  11. `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt`（1 槽；`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:669` 返回回调服务搜索 / 朗读 / 进度恢复，不感知批注闸）
  12. `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt`（1 槽；无覆写，系统默认直 `finish()`）
  13. 主壳 `app/src/main/java/io/legado/app/ui/main/shell/MainShell.kt:47`（B3SettingScreen 4 槽；`BackHandler` 管 Tab 导航，不感知浮层闸）
- Dialog 宿主 3 个：`app/src/main/java/io/legado/app/ui/config/ThemeListDialog.kt:59`、`app/src/main/java/io/legado/app/ui/autoTask/ImportAutoTaskDialog.kt:86`、`app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:65`；返回键由系统 Dialog 框架 dismiss，不经 Activity 闸。
- 分类：9 个宿主无显式返回回调（系统默认直摘）；4 个有显式回调但回调内不查闸（ReadBook / ReplaceEdit / AutoTaskEdit / BookSource）；3 个 Dialog 走框架 dismiss。
- 处置状态：**已入队（待裁）**——归后续「宿主返回键离场闸统一评估单」；本单红线不实施，不在 `HandleFileActivity` 顺手加 `BackHandler`。

## 8. 反例与边界

- 空动作表：`actions` 为空列表时面板仍在场，离场段机口径不变；`LazyColumn` 空列表不渲染行，遮罩 / 取消按钮关闭路径照常两段式。
- 动作行唤起系统选择器 / 应用内 `FilePickerDialog`：结果回调走 `app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt:321-338` `onResult` → `setResult` + `finish()`，不过面板离场闸；该路径保持直摘，与 B26「写库副作用留在决策时刻」口径一致。
- 重复关闭：离场段重复点遮罩 / 下拉 / 取消，`beginExit()` 在非 OPEN 段为空操作（基类拒收计数 +1），阶段不动、子树不乱摘。
- 手动输入嵌套 Dialog：`showManualDir` / `showManualImg` 两个 `ManualInputDialog` 走自身 `Dialog(onDismissRequest = ...)`，其关闭不触达面板离场闸；输入内容状态由 `remember` 持有，面板离场 ~450ms 内不丢失。
- 离场中配置重建：阶段不跨重建存活（§7.4）；已知边界，本单不解决。
- 等效延时而非完成回调：`InkHalfSheet` 契约未暴露动画结束回调，沿用 B21 / B26 / B29 同一口径（§7.4）。

## 9. 认知成本

- 未新增概念：状态机事实源仍在 B30 基类，控制器是既有 B29 共享件；接手人读 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:56-68` 即可看清两段式收口，无需反推第二套实现。
- 新增一层包间引用边（components → config.settings），已在 §7.4 与 §10 标注；若后续下沉中性包，本文件 import 随行迁移即可。
- 测试分静态回证与守卫同款两层：静态层防常量回潮，守卫层覆盖阶段派生；基类拒收计数 / 空操作兜底由既有 `app/src/test/java/io/legado/app/ui/book/read/NoteDialogExitGateTest.kt` 与 `app/src/test/java/io/legado/app/ui/config/settings/SheetExitControllerOpenGateTest.kt` 覆盖，本单不重复断言。

## 10. 新发现问题

1. 既有未跟踪报告 `docs/验收-清单回写-2026-11-29.md` 首轮闸三复扫曾见裸基名 / 裸行号锚点，归属他单 B30 工作区产物，本单红线不碰；收尾复跑闸三全量已 PASS，该报告锚点由其所属代理修正——**已闭环**（本单未改动该文件）。
2. `app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:93` 与 `app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:232` 两处内部状态 setter 同形 `visible = true`，后续 sweep 易被误判为浮层常量——**已处置**（本单 §6 归类无关布尔，不计 B29 缺陷形态）。
3. `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:286` 注释文字含 `visible=true`，机 grep 会命中——**已处置**（归类注释命中，非代码；后续 sweep 应按「组件形参命名参数」形态过滤）。
4. components 包经 `app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:28` 向上引用 config.settings，形成包间反向依赖边——**待裁**（后续重构单把共享控制器 / 守卫 / 基类下沉中性包 `ui/sheet` 或 `ui/exit`，components 与 settings 同引中性包消除双向边；本单不实施下沉，交接节见 §12 第 2 条）。
9. 宿主系统返回键直 `finish()` 未走离场闸（D2）：`app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt` 无 `BackHandler` / `onBackPressed` 覆写；全仓影响面与保留 / 统一判据见 §7.6——**已入队（待裁）**，归后续跨域返回键统一评估单，本单不改代码。
10. 报告口径归属补注（D1，补强闭环）：`openIfAllowed()` 定义在 `app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:74`，属他单 B30-R2 未提交改动；本单是消费方，报告与锚点卡已删去「控制器本体零改动」表述，改为「本单未编辑该文件、复用工厂与入口」——**已闭环**。
5. `app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:213` 对 `app/src/main/java/io/legado/app/ui/card/PersonPopCard.kt:37` 传常量 `visible = true`，宿主 `popNode?.let` 条件渲染、dismiss 清槽即摘子树；组件属 ui.card 族 `AnimatedVisibility`，非 HalfSheet 口径，文件为关系图单未跟踪在研产物——**已入队**（交关系图对应单复核其进入 / 退出动画是否需两段式收口；本单红线不碰）。
6. `docs/验收-Q549-Q550-独立-2026-11-29.md` 首轮闸四判红：新发现问题小节 1/3 条缺处置状态词；收口复跑闸四全量判红 0 份，已由其所属代理补齐——**已闭环**（本单红线未碰该文件）。
7. `docs/验收-Q550-返工-2026-11-29.md` 首轮闸四判红：新发现问题小节 1/3 条缺处置状态词；收口复跑闸四全量判红 0 份，已由其所属代理补齐——**已闭环**（本单红线未碰该文件）。
8. `docs/修复-D14-力导向改Compose.md` 回执闸判红：指纹行缺正确格式（`docs/机制-xxx.md=<sha256 前 12 位>`）；该文档首轮曾有的裸行号锚点判红，收口复跑闸三已由其所属代理修正闭环——指纹补齐仍**已入队**（他单修复文档，归该单代理；本单红线不碰）。

## 11. 未验证项

- 编译与单测：本地禁编译（无 gradle / JDK21 / SDK），未跑 `./gradlew` / `kotlinc`；`B29R1HandleFileSheetExitTest` 5 例是否全绿以云端 CI `testAppDebugUnitTest` 为准，不假设既有 Verify 已绿。
- 真机交互：离场下降 / 遮罩回亮实际手感、450ms 延时与组件动画帧对齐、离场段窗口触摸截获，未在真机走查；观感由既有 `InkHalfSheet` 组件保证，本单仅接线状态口径。
- 动画时序：两段式摘窗时机为代码静态推断（延时依据 = 组件两段顺序动画时长之和 200+250ms），实际收束帧是否干净待 CI 出包后真机确认。
- 包间反向边在 CI 编译期无循环类加载风险（Kotlin 模块内包间循环不阻断编译），但未经编译验证。

## 12. 交接备注

- 本单改动未 `git add / commit / push`；工作区 B30 相关未提交改动零碰。
- 清单 `docs/问题清单.md:73` B29 行状态与措辞回写（🟡→🟢、五域→六组入口）归总控 / 验收单，本单未改清单文件。
- 后续若改 `InkHalfSheet` 离场时长常量，`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:64` 延时表达式自动跟随；组件若补 `onExitFinished` 回调，优先换回调、删等效延时分支。
- file 域 `FilePickerDialog` 纯 Dialog 族未挂两段式；若日后要求其也走组件离场动画，需先把裸 Dialog 换成 `InkHalfSheet` / `InkBottomSheet` 封装，另立条目。
- 包间反向边交接（D5，只登记不实施）：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:28` 使 components → config.settings 成边，与既有 settings → components 边构成双向包依赖；中长期重构单把 `SheetExitController` 工厂、`NoteDialogExitGate`、`SheetExitPhaseGate` 下沉中性包（`ui/sheet` 或 `ui/exit`），两包同引中性包后消除反向边；下沉前若计划把 components 抽出独立模块，须先完成此项。本单不做下沉改动。
- 宿主返回键交接（D2，只登记不实施）：系统返回键直 `finish()` 未过离场闸的影响面（12 Activity 宿主 + 1 主壳 + 3 Dialog，38 个 Activity 侧槽位）与保留 / 统一判据见 §7.6；归后续跨域评估单，本单不在 `HandleFileActivity` 加 `BackHandler`。

## 13. 守则回执

- 指纹：docs/机制-总控必读.md=4321d8bda542；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4；docs/机制-文档子代理必读.md=6dd8114a6a74
- 逐字引用 1：「只修任务书点名的那一条」（docs/机制-子代理必读.md:8）
- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做」（docs/机制-子代理必读.md:11）
- 逐字引用 3：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生」（docs/机制-子代理必读.md:12）
- 适用条款：R57 一条缺陷一单（§1 范围限定、§3.3 未触碰清单）；禁 git 写操作（全程未 add/commit/push）；禁本地编译（§11 未验证项声明）；文件域独占（B30 四文件与既有工作区改动零碰）；grep 回证（§4 每条改动贴命令与原样输出）；Kotlin 语法预检（§14 闸一 PASS）；测试名反引号禁非法字符（§4.3 复核空命中）。

## 14. 自测四闸结果

- 闸一 `python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt`：**KOTLIN-LINT: PASS（2 个文件）**。
- 闸二 `python3 data_scripts/check-test-corpus-honesty.py --changed`：**TEST-CORPUS-HONESTY: PASS**（扫描 14 个测试文件，四类命中 0；放行 SKIP:ECHO=13 / INVARIANT=28 / NONHAN=126 / SELF=175 / STRUCT=80）。
- 闸三 `python3 data_scripts/check-anchor-normalize.py`：**ANCHOR-NORM: PASS**（全量；本单报告与锚点卡锚点全路径化，无裸基名 / 裸行号）。
- 闸四 `python3 data_scripts/check-problem-finding.py`：**PROBLEM-FINDING: PASS**（现行通过 19 份 / 判红 0 份；本报告 §10 八条均带处置状态词）。
- 回执 `python3 data_scripts/check-onboarding.py`：**本单报告回执核验通过**（指纹与三条逐字引用回源一致）。共享工作区他单文档 `docs/修复-D14-力导向改Compose.md` 缺正确格式指纹行，归属红线外，本单未碰，已入队交接（§10 第 8 条）。
