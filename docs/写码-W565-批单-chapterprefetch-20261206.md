# 写码-W565-批单-chapterprefetch-20261206

## 1 产出
- 目录 `core/src/main/java/io/legado/app/core/host/chapterprefetch/`（包内既有旧 ChapterPrefetch* 状态机三件，本次只新增，未改未删）：
  - `PrefetchModel.kt` 55 行：`PrefetchRequest`、`PrefetchReason{Forward, Backward, Jump, Warmup}`、`PrefetchWindow`、`defaultWindow()`（behind=1, ahead=3）。
  - `PrefetchHost.kt` 110 行：`PrefetchHost(window)`，`next` / `around` / `onJump` / `setWindow`。
  - `PrefetchStats.kt` 70 行：`PrefetchStatsSnapshot(issued, skipped, jumps)` + `PrefetchStats`（bump/skipped/jump/merge/snapshot）。
- 测试 `core/src/test/java/io/legado/app/core/host/chapterprefetch/PrefetchTest.kt` 177 行，19 条（判据要求 ≥14）。
- 体例：纯 Kotlin 纯 JVM；无 android/androidx/协程/IO/日志/时钟/随机；测试框架 org.junit 4，未引 kotlin.test。

## 2 窗口与优先级规则
- 默认窗口 behind=1、ahead=3；`setWindow` 负值夹 0，ahead 上限 10（`MAX_AHEAD=10`）。
- `next`：仅前瞻 Forward，候选 current+1..current+ahead，priority 由近及远 1..n；越界剔除，total≤0 或 current 越界返回空表。
- `around`：前方 Forward、后方 Backward 分列；后方候选 current-1..current-behind，priority 取距离步数。
- `onJump`：以目标章 `to` 为中心重建前后窗，reason 一律 Jump，priority 统一归 0；`from` 仅记来源不参与生成。
- 边界兜底：首章不生成负下标；末章之后截断；total=0/负数、current<0、current≥total 均空表不崩。

## 3 判据锚点（测试覆盖，@Test 起始行）
- next 数量与优先级 → Test.kt:22 / :30；首章无负下标 → :38；末章截断 → :46；total=0/负 → :53；非法 current → :60。
- around 含后方 Backward → :67；前后 reason 分列 → :75；中段前后窗合计数 → :85。
- onJump 重建窗口且全 Jump → :92；priority 全 0 → :102；目标越界空表 → :110。
- setWindow 负值夹 0 → :118；ahead>10 封顶 → :126；换窗后 next 生效 → :135。
- Stats 三计数自增 → :145；merge 三计数分别相加且不改写原组 → :157；Empty 全零 → :170。

## 4 未验证项
- 编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc，未跑语法闸。
- 未联网、未改既有文件；`PrefetchReason.Warmup` 枚举预留，Host 暂不派发。
- 已知取舍：`around` 后方 priority 按距离步数计；Host 不持有在飞/已加载状态，不去重不发请求。

## 判重
DUP: 包内旧 ChapterPrefetch* 为状态机（State/Event/Stage/Mark + 在飞去重失败计数），本次 Prefetch* 为纯调度候选生成；类名、职责、语义三项未全确凿，按只新增处置，判废 0、对照组 0。

RECEIPT: W565 | 新建 3+1 | 测试 19 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W565-批单-chapterprefetch-20261206.md
