# 写码报告 W-414 · 批单一单三包（弹簧动效 / 阅读会话 / 通知角标）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{springmotion,readingsession,notifybadge}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1533：
  - 包 A `core/src/main/java/io/legado/app/core/host/springmotion/`：`SpringMotionModel.kt`（149）、`SpringMotionHost.kt`（200）、`SpringMotionStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/springmotion/SpringMotionHostTest.kt`（159，14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingsession/`：`ReadingSessionModel.kt`（94）、`ReadingSessionHost.kt`（243）、`ReadingSessionStats.kt`（35）；测试 `core/src/test/java/io/legado/app/core/host/readingsession/ReadingSessionHostTest.kt`（160，15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/notifybadge/`：`NotifyBadgeModel.kt`（118）、`NotifyBadgeHost.kt`（156）、`NotifyBadgeStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/notifybadge/NotifyBadgeHostTest.kt`（147，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math.abs` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟（Host 不取系统时钟，不读 `currentTimeMillis` / `nanoTime`）。
- 单文件物理行 ≤243（硬顶 600）；每包 `@Test` ≥11，合计 43 条；无 `@Ignore`、无占位断言，断言均为具体值（改坏行为即变红）。
- 本单未碰工作区其他未提交改动；未读未改 `core/host/` 其他子目录、`core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*`。

## 2. 三包契约

### 2.1 包 A · 弹簧动效状态机（springmotion）

公开签名：
- `data class SpringSpec(stiffness: Float, damping: Float, mass: Float)`（Model.kt:28）；companion 默认值与钳制区间常量（Model.kt:36-63）。
- `data class SpringState(spec, from, to, position, velocity, settled)`（Model.kt:81）；`companion object { val Empty }`（Model.kt:92）。
- `sealed interface SpringMotionEvent`：`Configure(spec)` / `To(target)` / `Step(dtMs)` / `Snap` / `Reset`（Model.kt:104-118）。
- `enum class SpringMotionMark { PLAIN, CLAMPED, REJECTED, SETTLED, RETARGET }`（Model.kt:123）。
- `enum class SpringMotionStage { Ready, Degraded, Empty, Failed }`（Model.kt:144）。
- `class SpringMotionHost`：`dispatch(event): SpringState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:27-45）。
- `data class SpringMotionStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）。

判据编号 ↔ 落点 `文件:行`：
- 判据①（默认 spec 绸缎落下手感 180 / 22 / 1.0）：Model.kt:36-42 默认常量；Model.kt:63 `Default`；Host.kt:27 初始快照取 `SpringState.Empty`。
- 判据②（stiffness 钳 [20,600]、damping 钳 [2,60]、mass 钳 [0.5,5.0]，越界计 clamped）：Host.kt:83 刚度钳制、Host.kt:85 阻尼钳制、Host.kt:87 质量钳制；Host.kt:90-93 任一越界即 `clampedCount+1` 并置 CLAMPED。
- 判据③（半隐式欧拉：v += (-k·(x-to) - c·v)/m·dt；x += v·dt；dt 以秒计；dtMs ≤0 拒绝计 rejected）：Host.kt:124-127 非正帧间隔拒绝；Host.kt:133-134 加速度与速度积分；Host.kt:135 位置积分；dtSec = dtMs/1000f（Host.kt:129）。
- 判据④（|x-to|<0.5 且 |v|<2 判 settled，归位 x=to、v=0，计 settled）：Host.kt:56 位置容差 0.5f、Host.kt:58 速度容差 2f；Host.kt:143-150 收口归位并 `settledCount+1`。
- 判据⑤（`To` 中途改目标保留当前 x 与 v，不归零防顿挫，计 retarget）：Host.kt:108 起点记为当前位置；Host.kt:110-116 已有目标时计 `retargetCount+1` 并置 RETARGET；Host.kt:117-118 目标与收口标志更新，位置速度不动。
- 判据⑥（四态 Ready / Degraded(有 clamped) / Empty(未配置) / Failed）：Host.kt:179-189 `deriveStage`；Failed 由非有限参数 / 目标 / 积分溢出触发（Host.kt:75-80、Host.kt:102-107、Host.kt:138-142）。

### 2.2 包 B · 阅读会话状态机（readingsession）

公开签名：
- `data class SessionState(bookId: String?, startMs: Long, activeMs: Long, pagesTurned: Int, paused: Boolean)`（Model.kt:28）；`companion object { val Empty }`（Model.kt:38）。
- `sealed interface SessionEvent`：`Begin(bookId, atMs)` / `TurnPage` / `Pause(atMs)` / `Resume(atMs)` / `End(atMs)` / `Reset`（Model.kt:49-66）。
- `enum class SessionMark { PLAIN, REJECTED, INVALID, ROLLED }`（Model.kt:71）。
- `enum class SessionStage { Ready, Degraded, Empty, Failed }`（Model.kt:89）。
- `class ReadingSessionHost`：`dispatch(event): SessionState`；`endSession(atMs): Long`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:27-45）。
- `data class ReadingSessionStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）。

判据编号 ↔ 落点 `文件:行`：
- 判据①（`Begin` 已有开口会话时先结算旧会话再开新会话，计 rolled）：Host.kt:83-86 旧开口段结算进 activeMs、`rolledCount+1`、置 ROLLED；Host.kt:88-94 以 atMs 开新段并记 `sessionBaseMs`。
- 判据②（`TurnPage` 在 paused 或未开始时被拒，计 rejected）：Host.kt:101-106 两路均 `rejectedCount+1`，翻页计数不动。
- 判据③（`Pause` 累进开口段；`Resume` 重置计时起点；paused 态重复 Pause 幂等）：Host.kt:114-131 `onPause`（Host.kt:120-123 已暂停直接幂等返回）；Host.kt:134-145 `onResume` 重置 `segmentStartMs` 并退出暂停。
- 判据④（`End` 结算并清 bookId，返回本次会话时长；无会话返回 0 且计 rejected）：Host.kt:168-172 无会话返回 0、`rejectedCount+1`；Host.kt:175-180 结算开口段、`duration = activeMs - sessionBaseMs`、清会话后返回。
- 判据⑤（activeMs 不得为负；atMs 回退按 0 计并计 invalid）：Host.kt:198-209 `settleSegment`（Host.kt:203-207 回退段不累计、`invalidCount+1`）；Host.kt:180 时长兜底不为负。
- 判据⑥（四态 Ready / Degraded(有 invalid/rolled) / Empty(无会话) / Failed）：Host.kt:223-233 `deriveStage`；Failed 由负时间戳触发（Host.kt:77-82、Host.kt:116-121、Host.kt:140-145、Host.kt:169-174）。

### 2.3 包 C · 通知角标状态机（notifybadge）

公开签名：
- `enum class BadgeKind { NONE, DOT, COUNT, NEW }`（Model.kt:20）。
- `data class BadgeState(kind, count: Int, cap: Int, visible: Boolean)`（Model.kt:42）；`label` 派生文案（Model.kt:51-57）；`companion object { val Empty }`（Model.kt:63）。
- `sealed interface NotifyBadgeEvent`：`SetCount(n)` / `SetKind(k)` / `Clear` / `SetVisible(on)` / `Reset`（Model.kt:73-87）。
- `enum class NotifyBadgeMark { PLAIN, CAPPED, AUTO_NONE, INVALID, REJECTED }`（Model.kt:92）。
- `enum class NotifyBadgeStage { Ready, Degraded, Empty, Failed }`（Model.kt:113）。
- `class NotifyBadgeHost`：`dispatch(event): BadgeState`；可读字段 `state / stage / reason / lastMark / stats`（Host.kt:27-45）。
- `data class NotifyBadgeStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）。

判据编号 ↔ 落点 `文件:行`：
- 判据①（count 钳 [0, cap]，cap 默认 99；超 cap 存 cap、文案出「99+」，计 capped）：Host.kt:70-75 超上限钳到 cap、`cappedCount+1`；Model.kt:57 COUNT 超上限出 `cap+` 文案；Model.kt:60 默认 cap=99。
- 判据②（count=0 且 kind=COUNT 自动回落 NONE，计 autoNone）：Host.kt:129-135 `applyAutoNone`；在 SetCount / SetKind 改完状态后统一触发（Host.kt:78、Host.kt:94）。
- 判据③（kind 未知值回落 NONE，计 invalid）：Host.kt:86-91 `SetKind(null)` 回落 NONE、`invalidCount+1`。
- 判据④（`Clear` 清 count 与 kind，visible 保持）：Host.kt:98-103 只动 count / kind，`visible` 字段不参与。
- 判据⑤（visible=false 时 SetXxx 仍更新状态但不显示，不计拒绝）：Host.kt:106-111 `onSetVisible` 只翻标志；其余事件支路均不读 visible 做拒绝判断（Model.kt:33 KDoc 口径）。
- 判据⑥（四态 Ready / Degraded(有 capped/autoNone/invalid) / Empty(未设置) / Failed）：Host.kt:137-147 `deriveStage`；Failed 枚举保留，当前事件集无内部触发路径。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name springmotion -o -name readingsession -o -name notifybadge \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/notifybadge
core/src/main/java/io/legado/app/core/host/readingsession
core/src/main/java/io/legado/app/core/host/springmotion
core/src/test/java/io/legado/app/core/host/notifybadge
core/src/test/java/io/legado/app/core/host/readingsession
core/src/test/java/io/legado/app/core/host/springmotion
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前 `ls` 实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE '(class|object|interface|enum class) (SpringMotionHost|SpringMotionStats|SpringMotionMark|SpringMotionStage|SpringMotionEvent|ReadingSessionHost|ReadingSessionStats|SessionMark|SessionStage|SessionEvent|NotifyBadgeHost|NotifyBadgeStats|NotifyBadgeMark|NotifyBadgeStage|NotifyBadgeEvent|BadgeKind|BadgeState)\b' core/src app/src --include=*.kt | grep -vE '/(springmotion|readingsession|notifybadge)/'
```
输出：本单 12 文件之外，仅一处既有同名简单类型 `SessionEvent`（详见 §3.3）；无既有同名 Host / Stats / Mark / Stage 类，无 main/test 同名冲突。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SpringMotionHost|SpringMotionStats|SpringMotionMark|SpringMotionStage|SpringMotionEvent|ReadingSessionHost|ReadingSessionStats|SessionMark|SessionStage|SessionEvent|NotifyBadgeHost|NotifyBadgeStats|NotifyBadgeMark|NotifyBadgeStage|NotifyBadgeEvent|BadgeKind|BadgeState)\b' core/src app/src --include=*.kt | grep -vE '/(springmotion|readingsession|notifybadge)/'
```
输出：
- `SpringMotion*` / `ReadingSessionHost` / `ReadingSessionStats` / `NotifyBadge*` / `BadgeKind` / `BadgeState` 全仓无外部命中。
- 既有同名简单类型（FQN 不同，本单未 import、未触碰）：
  - `core/src/main/java/io/legado/app/core/compute/ReadingStatsAggregator.kt:57`：嵌套 `data class SessionEvent(id, start, end, startCh, endCh, chars)`，包 `...core.compute`；本单 `SessionEvent` 为 `...core.host.readingsession` 顶层封闭接口，字段与语义均不同。
  - `core/src/main/java/io/legado/app/core/session/ReadingSessionSnapshot.kt:100`：`data class SessionState(...)`，包 `...core.session`；本单 `SessionState(bookId, startMs, activeMs, pagesTurned, paused)` 在 `...core.host.readingsession`。
  - `core/src/main/java/io/legado/app/core/text/layout/spring/SpringSpec.kt:19` / `SpringState.kt:16`：Double 口径弹簧参数与状态；本单 `SpringSpec` / `SpringState` 为 Float 口径、挂在 `...core.host.springmotion`，互不引用。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'springmotion|readingsession|notifybadge'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'springmotion|readingsession|notifybadge'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：首轮 S5 基线把 `SpringSpec` 登记给了 compose / ui.motion.contract 包，同包显式 import 触发包不符；按同包可见性规则删除该 import 后复跑通过。枚举条目各占一行；`when` 多语句分支全部用 `{ }` 包裹；未 import 不存在的顶层函数；Float 口径处无 Int×Long 混乘；命名参数与 data class 字段逐字对账；未使用 `IntRange.end` / `split` 谓词重载 / `Char.isHexDigit()` 等不存在 API。

2. core 纯净度（六个目录分包各跑一次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/springmotion
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingsession
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/notifybadge
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/springmotion
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingsession
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/notifybadge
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
补充复扫（`--roots` 指向本单三个 main 目录、`--globs SpringMotion* ReadingSession* NotifyBadge*`，list 模式只列不拦）：
```
扫描声明 17 个；无外部引用 16 个：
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
12 件全部 IN-BAND：Model 有效行 38-62、Host 有效行 119-200、Test 有效行 127-139。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SpringState` / `SessionState` / `BadgeState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：弹簧包接翻页 / 卡片隆起 / 浮层收合的逐帧驱动（每帧喂 `Step`，目标切换喂 `To`）；会话包接阅读页开口 / 暂停 / 翻页 / 收口的时长归集；角标包接书架与入口的红点、计数、更新提示渲染；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark` / `Stats` 两件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；`SessionState` / `SpringSpec` / `SpringState` 与别包既有简单同名类型需在接线单按全限定名区分。
- 回收面：三包条目 / 计数都是 Host 内内存状态，不落盘；后续若要跨会话保留弹簧偏好 / 历史时长 / 角标记录，应另起持久化件，不要在本 Host 内引入 IO。包 A 的钳制区间与收口容差、包 B 的会话时长口径、包 C 的 cap=99 与「99+」文案都是包内常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 未 `Configure` 时 `Step` / `To` 仍可驱动，但阶段停 Empty，不崩；包 B 无会话时 `Pause` / `Resume` / `TurnPage` / `End` 一律拒绝或返回 0；包 C 未设置时 `Clear` / `SetVisible` 不报错，初始即 NONE 零计数。全程不抛异常、不留空白态。
2. 越界与非法入参：包 A 参数越界双向钳制并计 clamped，非有限参数 / 目标 / 积分溢出进 Failed；包 B 时间戳回退按 0 兜底并计 invalid，负时间戳进 Failed；包 C 负计数按 0 收并走 invalid 支路，超 cap 钳到 cap 不把溢出值塞进状态。
3. 重复与一次性：包 A 重复 `Configure` 不重置当前位置速度；重复 `Snap` 幂等停在目标；包 B 暂停态重复 `Pause` 幂等不改账，`Begin` 重入先收口旧会话再开新段；包 C 重复 `SetCount` / `SetKind` 以最后一次为准，`Clear` 不清可见性。
4. 模式迁移死路：包 A 收口后再 `Step` 不会脱离目标（除非新 `To`）；包 B 未开口不接受记账类事件；包 C 隐藏态不拒绝任何内容更新，恢复可见即最新内容，不需要重算缓存。
5. 能力回落：包 A `Failed` 为粘滞态，须 `Reset` 才回 Empty；包 B `End` 返回时长与 `state.activeMs` 口径不同——前者是本次开口会话增量，后者是累计在屏时长，接线侧勿混用；包 C `Failed` 枚举当前无内部触发路径，保留供后续扩展，验收勿把「Failed 不可达」误读为缺迁移分支。

### 5.3 认知成本

- 本单延续既有 Host/Mark/Stats 口径，每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats；阶段统一四态 Ready / Degraded / Empty / Failed。三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 invalid / autoNone 键位，包 B 无 capped / autoNone 键位，包 C 无 retarget / rolled 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一条主线「事件进、快照出」。`degraded` 类标记是一次性置位的降级标记，复位只走 `Reset` 或重建 Host，不在常规事件里清零。
- 同名提醒：`core.compute.ReadingStatsAggregator.SessionEvent`、`core.session.SessionState`、`core.text.layout.spring.SpringSpec/SpringState` 与本单简单名相同、FQN 不同；后续若口径需要合并，应按全限定名核对，本单未改既有件。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`SpringMotionHost` / `ReadingSessionHost` / `NotifyBadgeHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为弹簧动效域、阅读会话域、通知角标域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 同名类型口径：上述别包同名简单类型与本单 FQN 不同；接线时务必按全限定名引用，不要靠简单名推断来源。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的逐帧间隔由壳层渲染循环喂入，Host 不自取时钟；包 B 的开口 / 暂停 / 恢复节奏归阅读页交互层，Host 只记账；包 C 的角标文案 `label` 是派生只读值，持久化只需存 kind / count / visible，不必存文案。

## 8. 回执

域: core/host/{springmotion,readingsession,notifybadge}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W414 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
