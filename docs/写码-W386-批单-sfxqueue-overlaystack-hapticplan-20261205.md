# 写码 W-386 · 批单一单三包（sfxqueue / overlaystack / hapticplan）

分支 `wip/q549-q553-20261129`。本单只写状态机：不调 SoundPool、不碰 Vibrator、不碰 View；纯 JVM，只用 kotlin 标准库与 kotlin.math。

## 1. 范围

白名单 12 文件，三包互不 import（siblingFree，Model 与 Mark 各自声明，未抽公共基类）：

- 包 A `core/src/main/java/io/legado/app/core/host/sfxqueue/`：`SfxQueueModel.kt`、`SfxQueueHost.kt`、`SfxQueueStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/sfxqueue/SfxQueueHostTest.kt`（15 条 @Test）。
- 包 B `core/src/main/java/io/legado/app/core/host/overlaystack/`：`OverlayStackModel.kt`、`OverlayStackHost.kt`、`OverlayStackStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/overlaystack/OverlayStackHostTest.kt`（15 条 @Test）。
- 包 C `core/src/main/java/io/legado/app/core/host/hapticplan/`：`HapticPlanModel.kt`、`HapticPlanHost.kt`、`HapticPlanStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/hapticplan/HapticPlanHostTest.kt`（14 条 @Test）。

合计 12 文件，物理行 1621；@Test 合计 44（≥33）；无 `@Ignore`、无占位断言。

## 2. 三包契约（判据编号 ↔ 落点 文件:行）

### 包 A · 音效触发队列（SfxQueueHost.kt）

- A1 优先级：CONFIRM/ERROR/SUCCESS=2，PAGE_TURN/BUBBLE_POP/OPEN_BOOK/CLOSE_BOOK=1，其余=0 —— `SfxQueueHost.kt:204`（`priorityOf`）；枚举 13 项见 `SfxQueueModel.kt:14`。
- A2 队列上限 3；超限丢档次最低者，同档次丢最旧；在播项不逐出 —— `SfxQueueHost.kt:162`（`evictOverflow`）、上限常量 `:201`。
- A3 节流 120ms：同 kind 窗口内重复只保留先到，新 atMs 不覆盖；比较只用事件携带 atMs，不读系统时钟 —— `SfxQueueHost.kt:84`、窗口常量 `:202`。
- A4 muted=true 不入队计 suppressed，队列与在播不变；SetMuted(false) 恢复 —— `SfxQueueHost.kt:78`。
- A5 插队：优先级高于队首且高于在播才插队首，否则排队尾；同级/更高在播不被打断 —— `SfxQueueHost.kt:92`-`:97`。
- A6 单条时长查表（PAGE_TURN 220 / BUBBLE_POP 180 / TAP 90 / 其余 300）；Tick 超时结束该条计 clipped 并播下一条 —— `SfxQueueHost.kt:119`-`:124`、`durationOf` `:217`。
- A7 三态 Ready/Degraded（未知 kind 丢弃计 unknown）/Empty/Failed —— unknown 支路 `:72`，状态归并 `:185`-`:192`；Failed 由 `DataMissing` 触发。

### 包 B · 浮层栈（OverlayStackHost.kt）

- B1 同 id 重复 Push 只置顶不新增，计 reordered —— `OverlayStackHost.kt:79`-`:84`。
- B2 TOAST 不入栈计 bypassed；TOAST 的 Push/Pop 对栈无影响 —— `OverlayStackHost.kt:72`-`:76`。
- B3 栈深上限 5；超限拒绝新推入，REJECTED —— `OverlayStackHost.kt:86`-`:89`、上限常量 `:203`。
- B4 BackPressed 只关栈顶且 dismissible；栈顶不可关闭则 consumed=false 且栈不变 —— `OverlayStackHost.kt:139`-`:156`。
- B5 ScrimTap(id) 仅当 id 为栈顶且 scrim=true 且 dismissible=true 时关闭，否则 consumed=false 穿透 —— `OverlayStackHost.kt:158`-`:169`。
- B6 PopTo(id) 关闭该层之上所有可关闭层；途中遇不可关闭层停止且 consumed=false —— `OverlayStackHost.kt:108`-`:135`。
- B7 三态 Ready/Empty/Degraded（栈顶不可关闭，返回键退不出）/Failed —— 状态归并 `:187`-`:194`。

### 包 C · 触感计划（HapticPlanHost.kt）

- C1 固定序列：LONG_PRESS 单 MEDIUM 40ms；PAGE_TURN 单 LIGHT 30ms；SELECT_WORD LIGHT20+LIGHT20（间隔 40ms，偏移 0/60）；BOUNDARY MEDIUM30+MEDIUM30（间隔 60ms，偏移 0/90）；TOGGLE 单 LIGHT 15ms —— `HapticPlanHost.kt:176`（`sequenceFor`）。
- C2 序列总时长上限 200ms，超限截尾部计 clipped —— `HapticPlanHost.kt:118`、常量 `:172`。
- C3 单序列强度不得递减；HEAVY 之后 MEDIUM/LIGHT 钳到前值计 clamped（专测 `strength decrease after heavy clamps to previous and counts`）—— `HapticPlanHost.kt:139`（`clampNonDecreasing`）、计数 `:112`-`:115`。
- C4 合并：同 kind 80ms 内重复只出一份计划计 merged —— `HapticPlanHost.kt:75`、常量 `:171`。
- C5 单计划 pulse 数上限 4，超限截尾部计 clipped —— `HapticPlanHost.kt:122`、常量 `:173`。
- C6 三态 Ready/Empty/Degraded（未知 kind → 空计划）/Failed —— unknown 支路 `:66`-`:72`，状态归并 `:162`-`:168`。

## 3. 查重五层（命令与输出）

1. 目录名查重：
   - 命令：`find core app -type d | grep -iE 'sfxqueue|overlaystack|hapticplan'`
   - 输出：仅本单六个新目录（main/test × 三包），无既有同名目录。
2. Host 类名查重：
   - 命令：`git grep -n 'class SfxQueueHost\|class OverlayStackHost\|class HapticPlanHost' -- core/src app/src`
   - 输出：空（grep rc=1，HEAD 中三类名命中 0）。
3. 逐公开符号声明查重（仅 `*.kt`，匹配 class/interface/enum class/object/sealed interface 声明位）：
   - 命令：`git grep -nE "(class|interface|enum class|object|sealed interface) <符号>\b" -- '*.kt'`，逐符号跑 24 个公开符号。
   - 结论：`SfxKind/SfxState/SfxEvent/SfxMark/SfxStage/SfxQueueStats/SfxQueueHost/OverlayKind/Overlay/StackState/StackEvent/StackMark/StackStage/OverlayStackStats/OverlayStackHost/HapticKind/Pulse/HapticPlan/HapticEvent/HapticMark/HapticStage/HapticPlanStats/HapticPlanHost` 在 HEAD 均无声明。
   - 跨包重名两处（不同包、不同形状，未构成同包冲突，详见 §8 交接）：`core/audio/SfxPriorityPolicy.kt:75` 嵌套 `data class SfxRequest`（字段 id/category/durationMs）；`core/anomaly/AnomalyPlanetWireArbiter.kt:45`、`core/anomaly/AnomalyWitnessJudge.kt:32` 嵌套 `enum class Strength { MARKED, COMMON, MARGINAL }`，`core/text/layout/cooccur/Strength.kt:30` 顶层 `class Strength`。
4. HEAD 树查重：
   - 命令：`git ls-tree -r --name-only HEAD | grep -iE 'sfxqueue|overlaystack|hapticplan'`
   - 输出：空（rc=1，0 行）。
5. origin/green 树查重：
   - 命令：`git ls-tree -r --name-only origin/green | grep -iE 'sfxqueue|overlaystack|hapticplan'`
   - 输出：空（rc=1，0 行）。

## 4. 四闸末行

- 闸 1 语法 lint：`python3 data_scripts/kotlin-syntax-lint.py <12 文件>`
  - 末行：`KOTLIN-LINT: PASS（12 个文件）`
- 闸 2 纯净度：`python3 data_scripts/check-core-purity.py`
  - 末行：`✓ core 纯净：3485 个 .kt 无平台/androidx 与 ui 反向依赖`（rc=0）
- 闸 3 孤儿入口：`python3 data_scripts/check-orphan-entries.py --list`
  - 末行：`扫描声明 19 个；无外部引用 0 个：`（rc=0；--list 只列不判，默认根不含 core/host 新包）
- 闸 4 行数预算：`python3 data_scripts/check-line-budget.py <12 文件>`
  - 末行：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`

## 5. 二阶三阶影响 + 反例边界（逐条写怎么兜）

1. 节流边界与乱序时刻：窗口判定用 `abs(atMs - existing.atMs) < 120`，恰好 120ms 不节流（专测 `throttle boundary at 120 keeps both`）；atMs 为负或乱序到达时差值绝对值比较不崩；Tick 的 nowMs 早于开播时刻时 elapsed 为负，不触发截断，不会误 clip。
2. 逐出不得伤及在播：playing 不进入 queue，`evictOverflow` 只扫队列；插队裁决要求严格大于队首且严格大于在播，同级/更高在播项不被新请求打断（专测 `equal priority does not interrupt playing`）。
3. 浮层阻断语义：PopTo 自上而下收可关闭层，遇不可关闭层即停，只收走其上方可关闭层，阻断层与之下保留；BackPressed/ScrimTap 必须三条件（栈顶、scrim、dismissible）全满足才消费，任一不满足穿透且栈不变（专测 `scrim tap non top id penetrates`、`scrim tap on top without scrim penetrates`、`pop to stops at non dismissible layer`）。
4. 触感强度钳制：按 `Strength.ordinal` 非递减，后值低于历史最高则钳回历史最高并计 clamped；固定序列本身非递减，钳制支路由同包内部入口 `admit` 喂入构造脉冲专测覆盖（HEAVY→LIGHT 钳为 HEAVY，时长保留）。
5. 未知 kind 兜底：事件 kind 传 null，丢弃不入队/不出计划，计 unknown 落 Degraded；unknown 后清掉上次请求指纹（lastKind/lastAtMs），避免后续同类请求拿陈旧 atMs 误合并进空计划。
6. 状态归并优先级：Degraded 与 Empty 同时满足时取 Degraded（异常提示优先于空态）；Failed 态下除 Reset/DataMissing 外事件一律 INVALID 不动作，不崩。
7. 统计口径：Stats 只读累计、不参与判定；Reset 清计划/队列不清计数，保证跨复位观测连续。
8. 二阶接线影响：三包不持平台类型，后续装配层需自行把 SfxRequest/Overlay/Pulse 翻译成 SoundPool/Vibrator/View 调用；本包不预留平台兼容层。

## 6. 认知成本

- 三件套结构与仓内 readpos 等既有批次同构：Model 纯数据（枚举/数据类/封闭事件）、Host 私有可变字段 + public 只读快照 + `dispatch` 穷尽 when、Stats `snapshot(): Map<String,Int>` + `companion object Empty`。
- 每包一个 Host companion 收口常量表（上限/窗口/档位/序列），测试断言对照这些表与枚举条目，不写脱钩魔法数。
- 新工程师接手路径：先读 Model 事件封闭集合，再读 Host `dispatch` 分发，最后看 Stats 键名；三包之间无引用，可单独理解。

## 7. 未验证项

- 编译：未本地编译（禁跑 gradlew/gradle/javac/kotlinc），待云端 CI。
- 单测：44 条 @Test 未本地执行，待云端 CI 跑绿。
- 四闸均为静态预检；orphan --list 默认根未覆盖 core/host 新包，生产接线可达性待接线单验收。
- 浮点/时间比较：本包时间均为 Long 毫秒整数比较，无浮点；节流/合并窗口用严格小于，边界值有专测。

## 8. 交接

- 跨包重名（接线注意，禁通配 import）：`core.audio.SfxRequest(id, category, durationMs)` 与本包 `sfxqueue.SfxRequest(kind, atMs, priority)` 同名不同形；`anomaly` 嵌套 `Strength` 枚举、`cooccur.Strength` 类与本包 `hapticplan.Strength` 枚举同名。显式 import 可消解，混通配导入会编译歧义。
- 平台接线不在本单：SoundPool 播放、Vibrator 震动、View 浮层挂载均由后续装配层补；本单只交付排队/裁决/计划状态机。
- 资源映射待补：SfxKind 13 项到实际音频资源、HapticKind 到震动波形的映射，归后续接线层。
- 避让确认：未触碰 W381/W382/W383/W384/W385 在飞包、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt` 及其他 docs；未做任何 git add/commit/push/restore。

域: core/host 状态机三包（sfxqueue / overlaystack / hapticplan），纯 JVM，无平台依赖
未验证: 编译与 44 条单测未本地执行，待云端 CI；生产接线可达性待接线单
state: 待验
RECEIPT: W386 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
