# 修复-B30-R1 toc 离场双闸

- 改动文件数：3（生产 2：`TocActivity.kt` / `HighlightFragment.kt`；测试 1：`HighlightNoteEntryGateTest.kt`）
- 判据：B30-R1 三条——离场段二次打开被 `canOpen=false` 拒收；在场段重复打开被 `tryOpen` 挡下；正常 REMOVED 段放行一次。
- 门禁结论：`kotlin-syntax-lint` PASS；`check-test-corpus-honesty --changed` PASS；`check-anchor-normalize` PASS；`check-problem-finding` PASS；`check-anchor-card` PASS；`check-onboarding` PASS；`check-line-anchors` 存量红（前序工作区文档引入，本单新增锚点 0 失效，见 §六.3）。
- 未验证项：未编译（沙箱禁 `./gradlew` / kotlinc）、JVM 单测未在沙箱实跑、未上真机；均待云端 CI `testAppDebugUnitTest` 复验。
- 锚点卡：docs/锚点/B30-R1-toc离场双闸.md

守则回执：
- 指纹：docs/机制-总控必读.md=4321d8bda542；docs/机制-子代理必读.md=ab354b280391；docs/机制-验收代理必读.md=51472ea750a4；docs/机制-文档子代理必读.md=6dd8114a6a74
- 逐字引用 1：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:11）
- 逐字引用 2：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:12）
- 逐字引用 3：「没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:18）
- 适用条款：R57 一条缺陷一单（只修 R1，R2 不碰）；禁 git 写操作（未 add/commit/push）；禁本地编译；文件域独占（白名单外文件未动）；§1 证据链 grep 回证；§7.1 Kotlin 语法预检必跑；§7.4 测试函数名反引号内无 JVM 非法字符、断言可证伪；§7.5 新公开入口自证接线。

## 一、任务与范围

- 来源：`docs/验收-B30-复查-2026-11-29.md` §3.2 R1；`docs/复核-清单B段现状-2026-11-29.md:54`。
- 缺陷：改前 `app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163` 直接 `showDialogFragment(HighlightNoteDialog(highlight))`，是全仓第二处 `HighlightNoteDialog` 实例化点，未过宿主离场双闸；阅读页侧 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1595` / `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1597` 已接，toc 侧绕过。
- 范围：只补 toc 这一处入口。B30-R2（`app/src/main/java/io/legado/app/ui/config/sections/BackupSection.kt`）不碰；toc 域其它弹窗与其它模块不碰。本单不做 git 写、不编译。

## 二、闸实例归属（证据：每宿主一份，非全局单例）

结论：`NoteDialogExitGate` 按宿主各持一份实例，全仓不存在全局单例；阶段枚举（OPEN / EXITING / REMOVED）、迁移规则与 `visible` / `isComposed` / `canOpen` 派生口径全部同源 B30 纯 JVM 基类，本单不造第二份阶段定义、不造第二份闸类。

- `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:329`：`private val noteEntryGate = NoteDialogExitGate()`（阅读页宿主一份）
- `app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:65`：`private val exitGate = NoteDialogExitGate()`（弹窗实例内镜像闸一份）
- `app/src/main/java/io/legado/app/ui/config/ConfigActivity.kt:55`：`SheetExitController(NoteDialogExitGate(), mutableStateOf(false))`（config 域一份）
- `app/src/main/java/io/legado/app/ui/config/settings/SheetExitController.kt:75`：`val gate = remember { NoteDialogExitGate() }`（config 槽位一份）
- `app/src/main/java/io/legado/app/ui/book/source/SourceSheetExitController.kt:75`：`remember { NoteDialogExitGate() }`（source 槽位一份）
- 闸本体：`app/src/main/java/io/legado/app/ui/book/read/NoteDialogExitGate.kt:19` `class NoteDialogExitGate : SheetExitPhaseGate()`；基类 `app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:92-99` `tryOpen()`、`app/src/main/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGate.kt:152-153` `canOpen`。
- 反证：全仓无 `object` / companion 单例持有 `NoteDialogExitGate`，归属口径为「每宿主一份」。toc 宿主 `TocActivity` 据此补同型一份，Fragment 不另 new 实例。

## 三、改法（before / after，文件:行）

### 3.1 `app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt`

改前（`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163`）：

```kotlin
override fun onLongClick(highlight: BookHighlight) {
    showDialogFragment(HighlightNoteDialog(highlight))
}
```

改后（`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:160-164`）：打开点收口到宿主 `TocActivity` 入口，双闸在宿主侧判；Fragment 侧不再持有闸实例、不再直接实例化弹窗。

```kotlin
override fun onLongClick(highlight: BookHighlight) {
    // B30-R1：打开点收口到宿主 [TocActivity] 入口，过宿主级离场双闸
    // （canOpen 挡离场段、tryOpen 挡在场段叠节点），不在 Fragment 侧另造闸实例。
    (activity as? TocActivity)?.openHighlightNoteDialog(highlight)
}
```

同文件清理两处随改失效的旧 import（`io.legado.app.ui.book.read.HighlightNoteDialog`、`io.legado.app.utils.showDialogFragment`），不留废旧引用。

### 3.2 `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt`（必要宿主入口，仅此一处宿主文件）

对照阅读页参考实现 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1593-1599`（打开点双闸）与 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:542-560`（阶段镜像）同型接线：

1. 宿主闸与收束负载（`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:59`、`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:62`、`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:65`、`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:67`）：
   - `private val noteEntryGate = NoteDialogExitGate()`（宿主单实例，归属见 §二）
   - `private val noteEntryExitMs = HalfSheetExitDurations.exitMs`（两段动画时长同源，不另造魔法数）
   - `private val noteEntryExitRunnable = Runnable { noteEntryGate.finishExit() }`
   - `private val handler by lazy { buildMainHandler() }`
2. 镜像注册（`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:79` `registerNoteEntryGateMirror()`；方法体 `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:110-128`）：Fragment resumed 且闸未组合 → `open()` 回在场段；Fragment destroyed → `beginExit()` + 延时 `finishExit()` 收束复位；回调只认 `HighlightNoteDialog` 类型，不串其它弹窗阶段。
3. 唯一宿主打开点（`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:135-141`）：

```kotlin
fun openHighlightNoteDialog(highlight: BookHighlight) {
    // 第一道：离场段拒收（动画播放中不叠新弹窗）；在场段判重不归本闸，走第二道。
    if (!noteEntryGate.canOpen) return
    // 第二道：在场段不叠第二个 Fragment 节点；tryOpen 仅 REMOVED 放行并登记新会话。
    if (!noteEntryGate.tryOpen()) return
    showDialogFragment(HighlightNoteDialog(highlight))
}
```

4. 销毁摘除（补强 D1，`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:110-113` `onDestroy`）：`handler.removeCallbacks(noteEntryExitRunnable)` 后 `super.onDestroy()`。只摘本闸这一条延时回调——本宿主 handler 仅此一条延时负载（镜像回调 `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:135` postDelayed），不存在其它排队消息；不照搬参考宿主 `removeCallbacksAndMessages(null)` 全清：全清是面向多消息宿主的兜底口径，本宿主无此契约，窄口径摘除与镜像回调内的 `removeCallbacks` 同型。

## 四、grep 回证

全仓 `HighlightNoteDialog(` 实例化点扫描（生产代码）：

```
app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:50:class HighlightNoteDialog() : DialogFragment() {
app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1568:                ACTION_HIGHLIGHT_NOTE -> openHighlightNoteDialog(highlight)
app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1593:    private fun openHighlightNoteDialog(highlight: BookHighlight) {
app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1598:        showDialogFragment(HighlightNoteDialog(highlight))
app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163:        (activity as? TocActivity)?.openHighlightNoteDialog(highlight)
app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:135:    fun openHighlightNoteDialog(highlight: BookHighlight) {
app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:140:        showDialogFragment(HighlightNoteDialog(highlight))
```

Fragment 侧残留符号扫描（`HighlightNoteDialog` / `showDialogFragment` / `NoteDialogExitGate` 在 `HighlightFragment.kt` 内仅余委托行一处命中）：

```
163:        (activity as? TocActivity)?.openHighlightNoteDialog(highlight)
```

新公开入口调用方扫描：`TocActivity.openHighlightNoteDialog` 的调用方为 `app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163`，不在孤儿入口清单（`check-orphan-entries.py --list` 过滤无命中）。

## 五、新增用例清单

测试文件：`app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt`（纯 JVM，不依赖 Compose / Android 运行时；命名随现有 `NoteDialogExitGateTest.kt` / `SheetExitPhaseGateTest.kt` 习惯）。

1. `app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt:26` `离场段二次打开 canOpen 第一道拒收 不触达第二道`：`tryOpen()` → `beginExit()` 后 `canOpen=false`；模拟宿主入口判闸顺序，第一道不过即返回、不触达 `tryOpen()`；阶段停留 EXITING。
2. `app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt:48` `在场段重复打开 canOpen 放行 tryOpen 第二道挡下`：首次 `tryOpen()` 放行到 OPEN；第二次 `canOpen=true` 但 `tryOpen()=false`，阶段不动、子树保留；`rejectedTransitionCount=1`、`lastRejectedPhase=OPEN`。
3. `app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt:67` `REMOVED 段首次打开两道放行一次 再次打开被挡`：初始 REMOVED 段 `canOpen=true`，首次 `tryOpen()=true` 到 OPEN；再次 `tryOpen()=false`。
4. `app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt:83` `收束回 REMOVED 后可再次打开 闸复位到放行态`（补强 D4）：`tryOpen()` → `beginExit()` → `finishExit()` 收束回 REMOVED；断言 `isComposed=false` / `visible=false` / `canOpen=true`，再 `tryOpen()=true` 回 OPEN 且 `isComposed=true` / `visible=true`。自包含覆盖「收束后重开放行」，不再依赖基类测试代覆盖本文件场景。
5. `app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt:107` `toc 接线收口到宿主闸 Fragment 不直接实例化弹窗`：文本回源断言 Fragment 委托宿主入口、无直接 `showDialogFragment(HighlightNoteDialog`、无 `NoteDialogExitGate()` 实例；宿主侧含唯一闸实例、双闸顺序与镜像注册。

改坏推演（断言可证伪）：若宿主入口漏写第一道 `canOpen`，用例 1 的「不触达第二道」路径虽不直接断言宿主代码，但用例 4 的文本回源会红；若漏写第二道 `tryOpen`，用例 2 / 3 闸行为断言与用例 4 文本断言同时红；若 Fragment 回退直 show，用例 4 的 `assertFalse(fragment.contains("showDialogFragment(HighlightNoteDialog"))` 红。

## 六、机检门禁原样输出

### 6.1 Kotlin 语法预检

命令：`python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt`

```
KOTLIN-LINT: PASS（3 个文件）
```

### 6.2 测试语料诚实性

命令：`python3 data_scripts/check-test-corpus-honesty.py --changed`

```
TEST-CORPUS-HONESTY: PASS（扫描 10 个测试文件，LITERAL-ENTRY/LITERAL-TSV/API-EXPECTED/CORPUS-WORDING 0 命中；放行 SKIP:ECHO=13 / SKIP:INVARIANT=19 / SKIP:NONHAN=99 / SKIP:SELF=165 / SKIP:STRUCT=76）
EXIT=0
```

### 6.3 行号锚点漂移守卫

命令：`python3 data_scripts/check-line-anchors.py`

结果：退出码 1，报「新增 DEADFILE/OUTOFRANGE 43 条 / 基线豁免存量 3633 条 / 白名单缺理由 0 条」。逐条核对：43 条 NEW 全部落在本单开工前已处于工作区改动 / 未跟踪状态的前序文档（`docs/复核-清单B段现状-2026-11-29.md`、`docs/修红-62闸锚点B组-2026-11-29.md`、`docs/修红-62闸锚点D组-2026-11-29.md` 等），锚点指向 `HandleFileSheet.kt` / `SheetExitController.kt` / `Pathfinder.kt` 等本单未触碰文件；本单报告与锚点卡无 DEADFILE / OUTOFRANGE，仅有若干区间锚点末行落 `}` 的 SUSPECT（WARN，不计退出码）。按红线「禁碰其它模块」，前序文档的锚点回修归对应修红单，本单不动。

### 6.4 锚点规范化门

命令：`python3 data_scripts/check-anchor-normalize.py`

```
== 锚点规范化门（G-12）==
ANCHOR-NORM: PASS
```

### 6.5 新发现问题门

命令：`python3 data_scripts/check-problem-finding.py docs/修复-B30-R1-toc离场双闸.md`

```
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）
```

### 6.6 锚点卡门

命令：`python3 data_scripts/check-anchor-card.py docs/修复-B30-R1-toc离场双闸.md`

```
── docs/修复-B30-R1-toc离场双闸.md  → PASS
汇总: PASS=1 FAIL=0（共 1 份）
```

### 6.7 回执与未推送报告门

```
ONBOARD: PASS（2 份报告）
UNPUSHED-REPORTS: PASS（本轮 16 份报告（含已提交未推送）回执合规）
```

## 七、二阶三阶影响推演

### 7.1 对 B30-R2（config 域 `BackupSection.kt`）

无直接耦合：R2 是 config 域 `qrExit` 控制器程序化 `open()` 缺 `canOpen` 前置，闸实例在 `SheetExitController` 内持有；本单 toc 闸与它各走各的宿主实例，不共享状态。本单不改 `BackupSection.kt`，R2 闭环口径仍按其另单登记。后续若抽公共宿主闸工具，toc 与 config 两域可同型收敛，但那是重构动作，不在本单最小面内。

### 7.2 对 B21 口径

B21 `ReaderSheetExitGate` 与 B26 `NoteDialogExitGate` 同继承 B30 基类 `SheetExitPhaseGate`，派生取值矩阵已由 `app/src/test/java/io/legado/app/ui/book/read/ink/SheetExitPhaseGateTest.kt:65` 逐阶段锁定。本单复用同一 `NoteDialogExitGate`，未另写阶段判断；toc 闸的 `canOpen` / `tryOpen` 语义与 B21 `openReaderSheet` 的 `isOpen || isExiting` 双闸口径一致（见 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1615-1618` 对照注释）。三阶影响：若日后基类调整派生规则，toc 闸自动跟随，不存在平行实现需要同步改。

### 7.3 对 toc 域其它弹窗

`TocActivity` 内另有 `TxtTocRuleDialog`（菜单规则弹窗）、`AppLogDialog`（日志弹窗）、`WaitDialog`（等待框）。本单镜像回调只认 `HighlightNoteDialog` 类型，不会把这些弹窗的生命周期串进批注闸阶段；它们是否需要两段式离场闸属另单评估（见 §十一），本单不扩。

### 7.4 其它二阶 / 三阶影响

- 双闸职责分工：宿主闸（`noteEntryGate`）挡「叠第二个 Fragment 节点 / 离场动画中叠新浮层」；弹窗内 `submitted` 单点出口（`app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:217-227`）挡二次写库与二次 dismiss。两层不重叠，toc 接入后不替代弹窗内既有兜底。
- 配置重建场景：镜像在 Fragment resumed 时把宿主闸拉回 OPEN，覆盖 Activity 重建、Fragment 被系统保留而宿主闸复位的场景；与阅读页 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:545-548` 同口径。
- 收束延时同源：`noteEntryExitMs` 取 `HalfSheetExitDurations.exitMs`（遮罩回亮 + Sheet 下降两段之和），与弹窗内 `app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:109` 的 `LaunchedEffect` 延时同一常量来源；动画时长调整时两处跟随。
- 实例回收：闸实例随 `TocActivity` 销毁而回收，不进全局容器，无跨 Activity 阶段残留；toc 退出后下次进入为初始 REMOVED 态。
- 嵌入宿主边界：`activity as? TocActivity` 未命中时静默不弹，不兜底直 show——兜底直 show 会重新引入绕闸路径。生产链路中 `HighlightFragment` 唯一宿主即 `TocActivity`（`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:301` `2 -> HighlightFragment()`），该分支当前不可达。
- 三阶维护成本：toc 域新增第三个 `HighlightNoteDialog` 实例化点时，必须走 `openHighlightNoteDialog` 入口；测试用例 4 已文本锁死 Fragment 侧不得直接实例化，后续绕过会被单测拦住。

## 八、反例与边界

- 空参数 / 进程重建：`HighlightNoteDialog` 缺 `arguments` 时自关（`app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:87-91`）；宿主闸已 `tryOpen` 登记，镜像 destroyed 回调 `beginExit()` → 延时 `finishExit()` 复位，不会卡死在 OPEN。
- 快速连点：第一道 `canOpen` 在 OPEN 段为 true，第二道 `tryOpen` 挡下在场重复节点；拒收计数可观测（`rejectedTransitionCount` / `lastRejectedPhase`）。
- 离场动画中再点：`canOpen=false` 第一道拒收，不叠新浮层。
- Activity 销毁落在收束延时窗口内：补强 D1 后由 `onDestroy` 摘除收束 Runnable（见 §3.2 第 4 条）；闸为纯 JVM 对象，回调只改阶段字段、不触 UI，不崩。
- 同名 / 多标注：闸不区分 highlight 内容，只按节点会话判重；不同标注之间的切换由弹窗自身关闭后重开，不经过同一闸会话。

## 九、认知成本

- 新增概念：无。复用既有 `NoteDialogExitGate` / 双闸口径，toc 侧只是同型接线；接手人按阅读页 `ReadBookActivity.openHighlightNoteDialog` 一处对照即可读懂 toc 入口。
- 新增抽象层：0 层。未抽公共宿主闸工具（抽工具属重构，留待后续单统一评估）。
- 命名：`noteEntryGate` / `openHighlightNoteDialog` / `registerNoteEntryGateMirror` 与阅读页同名同义，跨宿主对照无歧义。

## 十、未验证项

- 沙箱禁 `./gradlew` / kotlinc：编译咬合、JVM 单测实跑结果待云端 CI `testAppDebugUnitTest`。
- 真机离场动画帧对齐、触摸截获、配置重建（旋转）下的镜像同步，待出包后复验。
- `check-line-anchors` 前序文档存量红未在本单修（见 §六.3）。

## 十一、新发现问题（跨模块观察项与交接）

- **toc 宿主 handler 收束回调销毁摘除（已闭环，补强 D1）**：阅读页在 `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:3535` `handler.removeCallbacksAndMessages(null)` 统一清消息；`TocActivity` 原无 `onDestroy` 覆写，收束延时 Runnable 在 Activity 销毁窗口内仍可能排队。补强落地：`app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:110-113` 新增 `onDestroy`，`handler.removeCallbacks(noteEntryExitRunnable)` 后 `super.onDestroy()`；窄口径只摘本闸这一条回调，不做全清（理由见 §3.2 第 4 条）。风险窗约为两段动画时长之和（`HalfSheetExitDurations.exitMs`），回调只 mutate 纯 JVM 闸字段、不触 UI。处置状态：已闭环（静态层）。
- **宿主约束显式固化（已闭环，补强 D5）**：`HighlightFragment` 宿主只能是 `TocActivity`，`HighlightFragment()` 全仓唯一实例化点在 `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:301` 适配器内；`app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt:163` 的 `as? TocActivity` 未命中静默路径当前不可达。约束已写入锚点卡「边界 / 不覆盖什么」首条：将来嵌入新宿主须先补同型宿主闸入口，不得沿用静默 `as?` 委托。处置状态：已闭环。
- **toc 域其它弹窗未接两段式离场闸（已入队）**：`TxtTocRuleDialog` / `AppLogDialog` 非 `HighlightNoteDialog` 同型半屏，是否两段式收口另单评估；本单未为它们登记闸实例，镜像回调也不串其生命周期。处置状态：已入队，归 toc 域弹窗离场闸统一评估单。
- **前序文档锚点存量红 43 条（已入队）**：`docs/复核-清单B段现状-2026-11-29.md`、`docs/修红-62闸锚点B组-2026-11-29.md`、`docs/修红-62闸锚点D组-2026-11-29.md` 内 43 条 NEW DEADFILE / OUTOFRANGE 归对应修红单回修；本单未触碰这些文档与指向源码。处置状态：已入队，不属本单文件域。
- **B30-R1 toc 双闸接线（已闭环）**：本单补的宿主闸 + 双闸顺序 + 镜像接线，由四条闸行为用例（含补强 D4 收束后重开）与一条接线文本用例覆盖；编译咬合与 JVM 单测实跑待云端 CI `testAppDebugUnitTest` 复验。处置状态：已闭环（静态层），CI 复验通过后转已修。
