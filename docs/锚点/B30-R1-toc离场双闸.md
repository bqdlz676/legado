# B30-R1 toc 离场双闸

> 前置设计费卡（2026-11-29 补建）：写码报告 `docs/修复-B30-R1-toc离场双闸.md` 配套锚点卡；卡内引文逐字取自实现与参考实现，行号可回源。

## 逐字依据

- `docs/验收-B30-复查-2026-11-29.md:122`：「**R1（另单，toc 域）**：`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163` `showDialogFragment(HighlightNoteDialog(highlight))` 为第二外部打开点，未过宿主闸。」
- `docs/复核-清单B段现状-2026-11-29.md:54`：「B30-R1（toc 域第二打开点未接闸）：`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163` `showDialogFragment(HighlightNoteDialog(highlight))` 为全仓第二处弹窗实例化点，未过 `canOpen` + `tryOpen` 双闸」。
- 参考实现 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1595`：「if (!noteEntryGate.canOpen) return」；`:1597`：「if (!noteEntryGate.tryOpen()) return」；`:1598`：「showDialogFragment(HighlightNoteDialog(highlight))」。

## 归属与参数表

- 闸实例归属：每宿主一份 `NoteDialogExitGate` 实例，非全局单例。阅读页宿主 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:329`：「private val noteEntryGate = NoteDialogExitGate()」；toc 宿主 `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:59`：「private val noteEntryGate = NoteDialogExitGate()」。
- 闸本体：`app/src/main/java/io/legado/app/ui/book/read/NoteDialogExitGate.kt:19`：「class NoteDialogExitGate : SheetExitPhaseGate()」；基类 `app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:92-99` `tryOpen()` 仅 REMOVED 段放行，`:152-153` `canOpen` 仅 EXITING 段拒收。
- toc 宿主入口：`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:135-141` `openHighlightNoteDialog(highlight)`，第一道 `:137` `canOpen`、第二道 `:139` `tryOpen()`，两道都过才在 `:140` show。
- 阶段镜像：`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:79` 注册 `registerNoteEntryGateMirror()`；方法体 `:110-128`，resumed 回 OPEN、destroyed 进离场段后延时收束复位。
- Fragment 收口：`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:160-164` `onLongClick` 委托宿主入口，`:163`：「(activity as? TocActivity)?.openHighlightNoteDialog(highlight)」；Fragment 侧不持有闸实例、不直接实例化弹窗。

## 可测判据

1. 离场段（EXITING）内二次打开：`canOpen=false` 第一道拒收，不触达第二道 `tryOpen()`，阶段停留 EXITING（`app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt:26`）。
2. 在场段（OPEN）重复打开：第一道 `canOpen=true` 放行，第二道 `tryOpen()=false` 挡下，阶段不动、子树保留，拒收计数 +1（`HighlightNoteEntryGateTest.kt:48`）。
3. 正常 REMOVED 段：首次 `tryOpen()` 放行一次到 OPEN，再次打开被挡（`HighlightNoteEntryGateTest.kt:67`）。
4. 收束回 REMOVED 后重开：`beginExit()` → `finishExit()` 后 `isComposed=false` / `visible=false` / `canOpen=true`，再 `tryOpen()=true` 回 OPEN 可见态（`HighlightNoteEntryGateTest.kt:83`，补强 D4）。
5. 接线回源：Fragment 文本不含 `showDialogFragment(HighlightNoteDialog` 与 `NoteDialogExitGate()`；宿主侧含唯一闸实例、双闸顺序与镜像注册（`HighlightNoteEntryGateTest.kt:107`）。

## 边界 / 不覆盖什么

- **宿主约束（显式固化，防重构哑弹）**：`HighlightFragment` 的宿主只能是 `TocActivity`；`HighlightFragment()` 全仓唯一实例化点在 `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:301` 内部适配器 `TabFragmentPageAdapter.getItem`，全仓无 XML 布局声明、无反射实例化。`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163` 的 `(activity as? TocActivity)` 未命中即静默不弹，该路径当前由唯一实例化点兜住、不可达；将来若有重构把本 Fragment 嵌入其它 Activity，不得沿用这条静默 `as?` 委托——须先在新宿主补同型宿主闸入口（`canOpen` → `tryOpen` 双闸 + 阶段镜像），再挂 Fragment，否则长按批注会静默不弹且无报错。
- 不覆盖 B30-R2：`app/src/main/java/io/legado/app/ui/config/sections/BackupSection.kt` 的 `qrExit` 程序化 open 缺 `canOpen` 前置，归 R2 另单，本卡不判。
- 不覆盖 toc 域其它弹窗：`TxtTocRuleDialog` / `AppLogDialog` 是否两段式收口另单评估，本单未为其登记闸实例。
- 不覆盖编译咬合、JVM 单测实跑与真机离场动画帧对齐：沙箱禁编译，待云端 CI `testAppDebugUnitTest` 与出包后复验。
- 不抽公共宿主闸工具：两宿主同型接线即可，抽公共层属后续重构单，不在本卡范围。
