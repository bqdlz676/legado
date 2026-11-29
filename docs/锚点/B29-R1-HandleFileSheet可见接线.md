# 锚点卡 · B29-R1 HandleFileSheet 可见性接线

> 前置设计费卡（2026-11-29 补建）：写码报告 `docs/修复-B29-R1-HandleFileSheet可见接线.md` 配套锚点卡；卡内引文逐字取自实现与参考实现，行号可回源。

## 一、事实锚点

- 缺陷原貌：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:47`（改前）`InkHalfSheet(visible = true, onDismiss = onCancel, ...)`，可见性恒真；宿主 `app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt:128` 以透明 Activity 整窗承载本面板，`onCancel = { finish() }`，dismiss 直摘窗口，`app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:121-129` 的 `visible=false` 离场分支（遮罩回亮 + Sheet 下降）永不执行。
- 阶段机口径来源：`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:144-145` `visible` 仅 OPEN 段 true；`:148-149` `isComposed` OPEN/EXITING 保留、REMOVED 摘除；`:152-153` `canOpen` 仅 EXITING 拒收。
- 共享复用件：`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:39` `visible` 代理 `gate.visible`；`:51` `isExiting`；`:74` `openIfAllowed()` 走基类 `tryOpen()`；`:77` `beginExit()`；`:83` `finishExit()`；`:93` `rememberSheetExitController()` 工厂。
- 守卫：`app/src/main/java/io/legado/app/ui/book/read/NoteDialogExitGate.kt:19` `class NoteDialogExitGate : SheetExitPhaseGate()`；`:22` `open()`。

## 二、可测判据

1. 静态回证：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:70` 为 `visible = exit.visible`（派生），文件内不再出现 `visible = true` 常量形参；`:70` `onDismiss = { exit.beginExit() }`；`:65` 收束 `exit.finishExit()` 后 `:66` 回调 `onCancel()`；`:64` 延时取 `HalfSheetAnchors.MASK_DURATION_MS + RISE_DURATION_MS`。
2. 复用判据：文件 import `rememberSheetExitController`（`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:28`）；本文件不定义 `enum class`，不另写迁移规则。
3. 守卫同款断言（复用 `NoteDialogExitGate`，纯 JVM）：OPEN 段 `visible=true / isComposed=true / canOpen=true`；`beginExit()` 后 EXITING 段 `visible=false / isComposed=true / canOpen=false`；`finishExit()` 后 REMOVED 段 `isComposed=false / visible=false / canOpen=true`；重开回 OPEN 段 `visible=true`。用例落 `app/src/test/java/io/legado/app/ui/components/B29R1HandleFileSheetExitTest.kt:25-84`。
4. 打开过闸：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:58` `LaunchedEffect(Unit) { exit.openIfAllowed() }`，程序化打开唯一入口走 `tryOpen()` 口径。

## 三、边界 / 不覆盖什么

- 不覆盖 file 域纯 Dialog：`app/src/main/java/io/legado/app/ui/file/FilePickerDialog.kt:303` 内部 `CreateFolderDialog` 裸 `androidx.compose.ui.window.Dialog`，未包 `InkHalfSheet` / `InkBottomSheet`，无组件离场分支可挂，保持原状（B26 报告 §6.3 N3 先例）。
- 不覆盖外部结果回调路径：`app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt:321-338` `onResult` 仍 `setResult` + `finish()` 直摘，不过面板离场闸；与 B26 写库副作用留在决策时刻的口径一致。
- 不覆盖配置重建存活：控制器状态由 composition `remember` 持有，旋转 / 重建不跨存活，与 B21 / B26 / B29 各域同一边界，本单不解决。
- 不覆盖宿主系统返回键（D2，已入队待裁）：`app/src/main/java/io/legado/app/ui/file/HandleFileActivity.kt` 无 `BackHandler` / `onBackPressed` 覆写，返回键直 `finish()` 未过离场闸；全仓影响面与保留 / 统一判据见修复报告 §7.6，归后续跨域评估单，本单不加 `BackHandler`。
- 不实施包间反向边下沉（D5，已入队待裁）：`app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt:28` 形成 components → config.settings 边；中长期下沉中性包后消除双向边，本单只登记、不改动包结构。
- 不碰 B30-R1/R2 文件：`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt`、`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt`、`app/src/main/java/io/legado/app/ui/config/sections/BackupSection.kt` 本单零编辑；`app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt` 本单未编辑，仅 import 复用其工厂，文件内 `openIfAllowed()`（`:74`）为他单 B30-R2 未提交改动，本单是消费方（补强 D1 口径补注）。
- 不覆盖编译咬合、JVM 单测实跑与真机离场动画帧对齐：沙箱禁编译，待云端 CI `testAppDebugUnitTest` 与出包后复验。

## 四、豁免排除记录

- `app/src/main/java/io/legado/app/ui/book/read/ink/InkContentEditState.kt:93` `this.visible = true`、`:232` `visible = true`：内部编辑器状态 setter，非浮层可见性形参，判无关布尔，不计 B29 形态。
- `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:286`：注释文字含 `visible=true`，非代码命中。
- 本面板不登记「有意静态常驻」豁免：组件离场分支客观存在且被跳过；壳层宿主（透明 Activity 整窗）与 B26 DialogFragment 壳同形态，具备离场动画需求，按两段式接线收口。
- 跨族观察项（不计 B29 HalfSheet 口径）：`app/src/main/java/io/legado/app/ui/main/RelationGraphCanvas.kt:213` 对 `app/src/main/java/io/legado/app/ui/card/PersonPopCard.kt:37` 传常量 `visible = true`，宿主 `popNode?.let` 条件渲染直摘；ui.card 族 `AnimatedVisibility`，非 HalfSheet 封装 Sheet，文件为关系图单未跟踪在研产物，已入队交该单复核，本单红线不碰。
