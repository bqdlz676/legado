# 写码报告 W-399 · 批单一单三包（选词菜单 / 词典弹窗 / 滚动节奏）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{selectionmenu,dictionarypopup,scrollbeat}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1385：
  - 包 A `core/src/main/java/io/legado/app/core/host/selectionmenu/`：`SelectionMenuModel.kt`（89）、`SelectionMenuHost.kt`（172）、`SelectionMenuStats.kt`（31）；测试 `core/src/test/java/io/legado/app/core/host/selectionmenu/SelectionMenuHostTest.kt`（190，15 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/dictionarypopup/`：`DictionaryPopupModel.kt`（78）、`DictionaryPopupHost.kt`（173）、`DictionaryPopupStats.kt`（31）；测试 `core/src/test/java/io/legado/app/core/host/dictionarypopup/DictionaryPopupHostTest.kt`（167，14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/scrollbeat/`：`ScrollBeatModel.kt`（71）、`ScrollBeatHost.kt`（187）、`ScrollBeatStats.kt`（33）；测试 `core/src/test/java/io/legado/app/core/host/scrollbeat/ScrollBeatHostTest.kt`（163，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math.abs`、`org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`（Host 不取系统时钟，时间毫秒值全部由 `Tick(nowMs, dtMs)` 事件入参携带）。
- 单文件物理行 ≤190（硬顶 600）；每包 `@Test` ≥11，合计 43 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 选词菜单状态机

公开签名：
- `enum class MenuAction { COPY, HIGHLIGHT, NOTE, SHARE, SEARCH }`（Model.kt:13）
- `data class Selection(text: String, start: Int, end: Int, rectBottomPx: Int)`（Model.kt:24）
- `data class MenuState(selection: Selection?, visible: Boolean, actions: List<MenuAction>)`（Model.kt:39）
- `sealed interface SelectionEvent`：`Select(sel)` / `Clear` / `TapAction(action)` / `SetAvailable(actions)` / `Reset`（Model.kt:48-62）
- `enum class Mark { PLAIN, REJECTED, DEDUP, SWAPPED, FLIPPED, INVALID }`（Model.kt:71）
- `enum class SelectionStage { Ready, Degraded, Empty, Failed }`（Model.kt:84）
- `class SelectionMenuHost`：`dispatch(event): MenuState`；可读字段 `state / stage / lastMark / available / flipped / swapped / stats`（Host.kt:25）
- `data class SelectionMenuStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（选中文本首尾 trim，trim 后为空不显示菜单，计 rejected）：Host.kt:68-76 `onSelect` 空文本分支（`trimmed.isEmpty()` → `Mark.REJECTED`、`rejectedCount+1`、菜单隐藏，既有选中保留）。
- 判据 ②（端点 start>end 自动交换，计 swapped）：Host.kt:78-81（`swapped` 判定后取 min/max）；Host.kt:93 `swappedCount+1`。
- 判据 ③（rectBottomPx < 120 菜单朝下弹出，记 flipped）：Host.kt:85（`normalized.rectBottomPx < FLIP_BELOW_PX`）；Host.kt:96 `flippedCount+1`；阈值 Host.kt:167 `FLIP_BELOW_PX = 120`。
- 判据 ④（SetAvailable 只能收窄不能扩；未在可用集合里的 TapAction 计 rejected）：Host.kt:122-126 `onTap` 拒绝分支；Host.kt:133-134 `onSetAvailable`（`available.intersect(actions.toSet())`，交集收窄）。
- 判据 ⑤（指纹判同：同文本 + 同区间重复 Select 不重建菜单，计 dedup）：Host.kt:83-88（`current.text/start/end` 全等 → `Mark.DEDUP`、`dedupCount+1`，状态原样返回）。
- 判据 ⑥（Ready / Degraded(有交换或翻转) / Empty(无选中) / Failed）：Host.kt:157-163 `recomputeStage`；Model.kt:84 `SelectionStage`。

### 2.2 包 B · 词典弹窗状态机

公开签名：
- `enum class PopupPhase { IDLE, LOADING, READY, NOT_FOUND, FAILED }`（Model.kt:12）
- `data class DictResult(word: String, phonetic: String?, definitions: List<String>, source: String)`（Model.kt:28）
- `sealed interface DictionaryEvent`：`Query(word)` / `Result(res)` / `Timeout` / `Retry` / `Dismiss`（Model.kt:38-52）
- `enum class DictMark { PLAIN, REJECTED, DEDUP, STALE, CACHED, INVALID }`（Model.kt:60）
- `enum class DictStage { Ready, Degraded, Empty, Failed }`（Model.kt:73）
- `class DictionaryPopupHost`：`dispatch(event): PopupPhase`；可读字段 `phase / stage / currentQuery / result / lastMark / stats`（Host.kt:24）
- `data class DictionaryPopupStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（同词重复 Query 不重发计 dedup，换词进入 LOADING）：Host.kt:89-94（`q == currentQuery && phase == LOADING` → `Mark.DEDUP`、`dedupCount+1`）；Host.kt:97-101 换词 / 未命中缓存 → `LOADING`。
- 判据 ②（Timeout → FAILED 且保留上次 word；Retry 回到 LOADING 同一词）：Host.kt:128-139 `onTimeout`（仅 LOADING 转 FAILED，`currentQuery` 不清）；Host.kt:141-151 `onRetry`（FAILED 态回 LOADING，词不变）。
- 判据 ③（Result 的 word 与当前查询词不一致则丢弃，计 stale）：Host.kt:106-112（`res.word != currentQuery` → `Mark.STALE`、`staleCount+1`，相位与既有结果不变）。
- 判据 ④（definitions 为空视为 NOT_FOUND，不是 FAILED）：Host.kt:116-122（空表 → `NOT_FOUND`，不写缓存；非空 → `READY` 并落缓存）。
- 判据 ⑤（Dismiss 回 IDLE 但保留缓存；同词再来一次直接 READY，计 cached）：Host.kt:77-86 缓存命中分支（`Mark.CACHED`、`cachedCount+1`）；Host.kt:154-161 `onDismiss`（清展示，`cache` Map 保留）。
- 判据 ⑥（五相位如上；Degraded = 有 stale 丢弃）：Host.kt:165-171 `recomputeStage`（`staleSeen` 一旦置位持续 Degraded）；Model.kt:12 `PopupPhase`。

### 2.3 包 C · 滚动节奏状态机

公开签名：
- `data class BeatState(offsetPx: Int, velocityPx: Float, atTop: Boolean, atBottom: Boolean)`（Model.kt:18）
- `sealed interface BeatEvent`：`Drag(deltaPx, dtMs)` / `Release` / `Fling(velocityPx)` / `Tick(nowMs, dtMs)` / `Clamp(maxPx)`（Model.kt:28-42）
- `enum class BeatMark { PLAIN, REJECTED, CLAMPED, OVERSCROLL, SETTLED, STOPPED, INVALID }`（Model.kt:51）
- `enum class BeatStage { Ready, Degraded, Empty, Failed }`（Model.kt:66）
- `class ScrollBeatHost`：`dispatch(event): BeatState`；可读字段 `state / stage / lastMark / stats`（Host.kt:24）
- `data class ScrollBeatStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:10）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（Drag 累加 offset 并钳到 [0, maxPx]，触顶 / 触底置标志并计 overscroll）：Host.kt:80-107（`rawOffset = offset + delta`，`coerceIn(0, upper)`；`belowTop / aboveBottom` 判定越界，`overscrollCount+1`，`atTop / atBottom` 置位）。
- 判据 ②（速度按 delta/dt 算，dtMs=0 时不更新速度，计 rejected）：Host.kt:70-76（`dt <= 0` → `Mark.REJECTED`、`rejectedCount+1`，offset 与速度均不动）；速度折算 Host.kt:89 `delta.toFloat() / dt.toFloat()`。
- 判据 ③（Fling 后每 tick 按 0.92 衰减，|v| < 20 停止，计 settled）：Host.kt:145-151（`decayed = velocity * DECAY`，`abs(decayed) < SETTLE_EPS` → 速度清零、`settledCount+1`）；系数 Host.kt:181 `DECAY = 0.92f`；阈值 Host.kt:184 `SETTLE_EPS = 20f`。
- 判据 ④（到达边界立即清速度，不回弹，计 stopped）：Host.kt:91-94 拖动贴边清速度；Host.kt:134-140 贴边惯性 tick 直接 `STOPPED`、`stoppedCount+1`。
- 判据 ⑤（静止时 Tick 无副作用且不计事件）：Host.kt:55-58（`mode == IDLE && velocityPx == 0f` 的 Tick 直接返回，不走事件总数累加）。
- 判据 ⑥（Ready / Degraded(有 overscroll) / Empty(未布局 maxPx=0) / Failed）：Host.kt:172-177 `recomputeStage`；Model.kt:66 `BeatStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name selectionmenu -o -name dictionarypopup -o -name scrollbeat \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/dictionarypopup
core/src/main/java/io/legado/app/core/host/scrollbeat
core/src/main/java/io/legado/app/core/host/selectionmenu
core/src/test/java/io/legado/app/core/host/dictionarypopup
core/src/test/java/io/legado/app/core/host/scrollbeat
core/src/test/java/io/legado/app/core/host/selectionmenu
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前 `ls -d` 实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (SelectionMenuHost|SelectionMenuModel|SelectionMenuStats|DictionaryPopupHost|DictionaryPopupModel|DictionaryPopupStats|ScrollBeatHost|ScrollBeatModel|ScrollBeatStats)\b|enum class (MenuAction|PopupPhase|BeatMark|DictMark|BeatStage|DictStage|SelectionStage)\b|data class (Selection|MenuState|DictResult|BeatState)\b' core/src app/src
```
输出：本单 12 文件内的定义之外，仅两处既有同名简单类型（详见 §3.3 备查），无既有同名 Host / Stats 类，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SelectionMenuHost|SelectionMenuModel|SelectionMenuStats|DictionaryPopupHost|DictionaryPopupModel|DictionaryPopupStats|ScrollBeatHost|ScrollBeatModel|ScrollBeatStats|MenuAction|MenuState|SelectionStage|DictResult|PopupPhase|DictMark|DictStage|BeatState|BeatMark|BeatStage|SelectionEvent|DictionaryEvent|BeatEvent)\b' core/src app/src | grep -vE '/(selectionmenu|dictionarypopup|scrollbeat)/'
```
输出：`app/src` 无任何命中；`core/src` 仅两处既有同名简单类型，均为不同包 FQN，本单未 import、未触碰：
- `core/src/main/java/io/legado/app/core/host/card/CardHostContract.kt:53`：嵌套 `enum class MenuAction { Pin, ExportAnnotation, Delete }`，包 `io.legado.app.core.host.card`；本单 `MenuAction` 在包 `io.legado.app.core.host.selectionmenu`，全限定名不同。
- `core/src/main/java/io/legado/app/core/layers/PlanetLayerStackArbiter.kt:98`：`data class Selection(kind: SelectionKind, id: String)`，包 `io.legado.app.core.layers`；本单 `Selection` 在 `...host.selectionmenu`，字段与 FQN 均不同。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'selectionmenu|dictionarypopup|scrollbeat'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'selectionmenu|dictionarypopup|scrollbeat'
```
输出：空（0 行，grep 退出码 1；远支树共 17679 个文件已列）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import `kotlin.math.isFinite` 等不存在的顶层函数，速度比较只用成员表达式与 `kotlin.math.abs`。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/selectionmenu
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/dictionarypopup
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/scrollbeat
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/selectionmenu
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/dictionarypopup
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/scrollbeat
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs SelectionMenu* DictionaryPopup* ScrollBeat*`，list 模式只列不拦）：
```
扫描声明 18 个；无外部引用 16 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；16 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29-40、Host 有效行 121-137、Test 有效行 143-166。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`MenuState` / `PopupPhase + DictResult` / `BeatState`）与事件封闭集合，Host 是纯迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 谁将来消费：长按选词手势层接包 A，查词弹窗接包 B，翻页 / 长文滚动手势层接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；`MenuAction` / `Selection` 与 `core.host.card`、`core.layers` 既有简单同名类型需在接线单按全限定名区分。
- 回收面：包 B 的本地缓存是 Host 内 `MutableMap`，不落盘；后续若要跨会话保留词库，应另起缓存件，不要在本 Host 内引入 IO。包 C 的衰减系数 / 停止阈值是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A trim 后空文本拒绝弹菜单且保留既有选中；包 B 空词 Query 拒绝、不落 LOADING；包 C 未布局（maxPx=0）落 Empty，Drag 偏移钳在 0，不计 Degraded。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 端点倒挂自动交换、矩形底边负值按低于阈值处理（翻转分支不报错）；包 B 结果词与查询词不符整条 stale 丢弃，不覆盖既有 READY 结果；包 C 拖动双向越界钳到 [0,maxPx]，贴边立即清速度不回弹，dtMs=0 拒绝速度计算。
3. 重复与一次性：包 A 同文本同区间重复 Select 走 dedup 不重建；包 B 同词加载中重复 Query 走 dedup 不重发，Dismiss 后同词走缓存直接 READY；包 C 静止 Tick 不计数、不改状态，避免帧节拍把事件总数灌水。
4. 模式迁移死路：包 B 非 FAILED 态 Retry 计 INVALID 不迁移；非 LOADING 态 Timeout 计 INVALID；包 A `SetAvailable` 只能交窄，已移除动作不会被再次传入扩回；包 C Release 清速度回 IDLE，Fling 只在惯性帧参与衰减。
5. 能力回落：包 B 释义为空落 NOT_FOUND 而非 FAILED，且不写缓存，下次同词仍走真实查询；包 A 可用动作交空时菜单隐藏，不残留不可点项。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 stale/cached 键位，包 B 无 swapped/flipped/overscroll 键位，包 C 无 dedup/stale 键位；缺省键位不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。包 B 的 `staleSeen` / 包 C 的 `overscrollSeen` 是一次性置位的降级标记，复位只走 Reset（包 A）或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 当前无内部触发路径（包 A 空文本走 rejected/Empty，包 B 失败走 FAILED 相位，包 C 无报错源），枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`SelectionMenuHost` / `DictionaryPopupHost` / `ScrollBeatHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为长按选词域、查词弹窗域、滚动节奏域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：`core.host.card.CardHostContract.kt` 的嵌套 `MenuAction`、`core.layers.PlanetLayerStackArbiter.kt` 的 `Selection` 与本单简单名相近，后续若口径需要合并，应按全限定名核对，本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 C 的视口可滚上限由壳层 `Clamp(maxPx)` 注入，Host 不自取系统显示度量；接线时若壳层已有布局尺寸来源，应在接线单把 `maxPx` 与真实内容高度对位。包 A 的翻转阈值 120px 是 companion 常量，接真机时若需按视口高度比例换算，应在接线单集中调整，勿散落到手势层。

## 8. 回执

域: core/host/{selectionmenu,dictionarypopup,scrollbeat}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W399 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
