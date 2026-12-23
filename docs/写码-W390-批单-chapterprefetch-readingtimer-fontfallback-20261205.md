# 写码批单 W-390：chapterprefetch / readingtimer / fontfallback 三包状态机

日期：2026-12-05　分支：wip/q549-q553-20261129　性质：A 段纯新增，纯 JVM 纯标准库 + kotlin.math

## 1. 范围

一次性新建 12 个 Kotlin 文件，三包互不 import，禁 android / androidx / java.io / java.nio /
`System.currentTimeMillis`；时间一律由事件携带的毫秒值传入；单文件 ≤600 行；每包四件
（Model / Host / Stats / 同名 Test），每包 ≥11 条 @Test，无 @Ignore、无占位断言。

主源码 `core/src/main/java/io/legado/app/core/host/`：

- `chapterprefetch/ChapterPrefetchModel.kt`（PrefetchState / PrefetchEvent / PrefetchStage / PrefetchMark / 常量）
- `chapterprefetch/ChapterPrefetchHost.kt`
- `chapterprefetch/ChapterPrefetchStats.kt`
- `readingtimer/ReadingTimerModel.kt`（TimerState / TimerEvent / TimerStage / TimerMark / 常量）
- `readingtimer/ReadingTimerHost.kt`
- `readingtimer/ReadingTimerStats.kt`
- `fontfallback/FontFallbackModel.kt`（FontChain / Coverage / ResolveState / FontEvent / ResolveResult / FontStage / FontMark / 常量）
- `fontfallback/FontFallbackHost.kt`
- `fontfallback/FontFallbackStats.kt`

测试镜像 `core/src/test/java/io/legado/app/core/host/`：

- `chapterprefetch/ChapterPrefetchHostTest.kt`（17 条 @Test）
- `readingtimer/ReadingTimerHostTest.kt`（14 条 @Test）
- `fontfallback/FontFallbackHostTest.kt`（16 条 @Test）

合计新建 12 文件，物理行 1518 行；测试 47 条。

## 2. 契约（判据编号 ↔ 文件:行）

### 包 A chapterprefetch（章节预取）

| 判据 | 落点 |
| --- | --- |
| ① 窗口前后各 2 章，越界不排 | `ChapterPrefetchHost.kt:176`（`candidate < 0 || candidate >= chapterCount` 直接跳过，不计拒数） |
| ② 优先级序 next(center+1) > prev(center-1) > center+2 > center-2，队列顺序确定 | `ChapterPrefetchHost.kt:174`（`listOf(center + 1, center - 1, center + 2, center - 2)`） |
| ③ 并发上限 2，满则不取新任务 | `ChapterPrefetchHost.kt:192`（`inflight.size < MAX_INFLIGHT` 才从队首补派） |
| ④ 同一章连续失败 3 次永久跳过，计 skipped | `ChapterPrefetchHost.kt:140`（`consecutive >= FAIL_LIMIT` 进 skipped 集合并清失败计数） |
| ⑤ 已加载 / 已在队 / 在飞 / 已跳过不重复入队，计 deduped | `ChapterPrefetchHost.kt:182`（占用集合命中即 `dedupedCount + 1`） |
| ⑥ 三态 Ready / Degraded(有失败待重试) / Empty(无待预取) / Failed | `ChapterPrefetchHost.kt:199`（failCount 非空 → Degraded）、`:202`（队列在飞皆空 → Empty）；非法输入进 Failed |

### 包 B readingtimer（阅读计时）

| 判据 | 落点 |
| --- | --- |
| ① 前台累计、后台暂停 | `ReadingTimerHost.kt:118`（Background 收口开口段入账）；开口段起点 / 截止全靠事件 atMs，不读时钟 |
| ② 自然周归组，周一 00:00 为界，跨周按边界切开分别入账（固定 atMs 计算） | `ReadingTimerHost.kt:168`（按 cursor 取 weekKey）、`:171`（旧周尾段）、`:174`（新周首段）、`:189`（weekKey 派生）；跨周专测 `ReadingTimerHostTest.kt:67` |
| ③ 单次会话上限 4 小时（14_400_000ms），超过截止计 capped | `ReadingTimerHost.kt:156`（`raw > SESSION_CAP_MS` 截到封顶值并 `cappedCount + 1`） |
| ④ 单段不足 30 秒不入账，计 dropped | `ReadingTimerHost.kt:161`（`booked < SEGMENT_MIN_MS` 丢弃并 `droppedCount + 1`） |
| ⑤ Tick 不改状态只回报已累计值，必须幂等 | `ReadingTimerHost.kt:130`（onTick 仅刷新 lastAtMs）；`tick(atMs): Long` 重复调用返回同一累计值，专测 `ReadingTimerHostTest.kt:29` |
| ⑥ 三态 Ready / Degraded(有段被丢弃) / Empty(未开始) / Failed | `ReadingTimerHost.kt:191`（droppedCount>0 → Degraded；未开始 → Empty）；倒流 / 负时间戳进 Failed |

### 包 C fontfallback（字体缺字回退）

| 判据 | 落点 |
| --- | --- |
| ① 缺字逐级回落：primary 不覆盖依次试 fallbacks，返回第一个覆盖者 | `FontFallbackHost.kt:118`（probes 顺序 `primary + fallbacks`，首个 `contains` 命中即停） |
| ② 全链不覆盖返回 tofu=true、family=null，计 miss | `FontFallbackHost.kt:112`（未知家族）、`:127`（全链未中），均 `missCount + 1` |
| ③ 链上限 4，超限截断计 clamped | `FontFallbackHost.kt:88`（回退预算 `CHAIN_CAP - 1`）、`:90`（超长逐条截断） |
| ④ 循环引用（fallback 出现 primary 或已出现家族）检测去重、计 cycle | `FontFallbackHost.kt:80`（命中 primary / seen 集合即跳过并 `cycle = true`） |
| ⑤ 相邻 / 重叠区间合并，contains 二分扫描保证升序区间（乱序输入专测） | `FontFallbackModel.kt` `Coverage.merge`（排序合并）、`contains`（二分）；注册期合并 `FontFallbackHost.kt:95`；乱序专测 `FontFallbackHostTest.kt:62` |
| ⑥ 三态 Ready / Degraded(有截断或环) / Empty(未注册) / Failed | `FontFallbackHost.kt:155`（chains 空 → Empty）；clamped/cycle>0 → Degraded；空主字体名进 Failed |

统计件口径：`eventTotal`（事件总数）、`rejectedCount`（拒数），基础计数按包取子集——
A：skipped / deduped；B：capped / dropped；C：miss / cycle / clamped。
每件 Stats 提供 `snapshot(): Map<String, Int>` 与 `companion object { val Empty = ... }`。

## 3. 查重五层

1. find 目录：`ls -d` 实测 `chapterprefetch` / `readingtimer` / `fontfallback` 三目录均 No such file or directory，落盘前不存在。
2. 类名 grep：`class (PrefetchState|TimerState|FontChain|ResolveState|ChapterPrefetchHost|ReadingTimerHost|FontFallbackHost|ChapterPrefetchStats|ReadingTimerStats|FontFallbackStats)` 全仓仅命中本单 12 个文件，无既有同名类型。
3. 逐符号 grep：`Coverage` 一名在仓内另有 `core/a2/edges2/Coverage.kt`（object 线段覆盖率）与 `core/text/layout/glyph/GlyphCoverage.kt`，分属不同包；本包 `data class Coverage` 仅在 `fontfallback` 包内使用，三包之间及与既有件均无 import 关联，显式同包 import 消解，禁通配导入。
4. `git ls-tree HEAD`：无 `chapterprefetch` / `readingtimer` / `fontfallback` 条目。
5. `git ls-tree origin/green`：同上，无同名条目。

## 4. 四闸末行

- `kotlin-syntax-lint.py <12 文件>`：
  `KOTLIN-LINT: PASS（12 个文件）`
- `check-core-purity.py`（按三包 main / test 目录逐个扫，合计 12 个 .kt）：
  `✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖`（main ×3 包）
  `✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖`（test ×3 包）
- `check-orphan-entries.py --list`：
  `扫描声明 19 个；无外部引用 0 个：`
- `check-line-budget.py <12 文件>`：
  `LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`

另：手工兜底 grep `java.io|java.nio|System.currentTimeMillis|android|androidx` 在 12 文件内零命中；
`@Ignore` / `assertTrue(true)` / `assertFalse(false)` / `assertEquals(0,0)` 零命中。

## 5. 二阶三阶影响、反例边界与认知成本

### 二阶 / 三阶影响

- 三包均为纯状态机，不持有平台类型：装配层后续需把预取事件接进正文加载器、把计时事件接进阅读页前后台生命周期、把回退裁决接进字体加载器；本单不预留平台兼容层（对齐「新逻辑先接好再删旧，不留兼容层」）。
- Stats 键名稳定，后续观测 / 打点直接读 `snapshot()`，不依赖私有字段。
- 包 A 的 loaded / skipped 集合跨中心切换保留：二阶影响是切换书目时必须发 `Reset` 清态，否则上一本书的已加载集串到下一本；Host 已提供 `Reset` 事件收口。
- 包 B 周账 Map 只驻留内存：持久化、跨进程恢复由后续层负责；本件不写盘、不读时钟。
- 包 C 区间合并是注册期一次性成本，裁决期二分 O(log n)；链上 probes 列表每次裁决现算，链长 ≤4，无性能压力。

### 反例边界（≥3）

1. 预取边界：`chapterCount <= 0` 或 `index < 0` 进 Failed，不做除零；空态 / Failed 态下 Next / Prev 与未知章 Loaded / Failed 一律拒绝不崩；在飞满员时新任务滞留队列，待 Loaded / Failed 释放槽位后由 pump 补派。
2. 计时边界：截止时间早于开口时间（倒流）或负时间戳进 Failed；开口段零时长被 `bookSegment` 以 `endMs <= startMs` 拒入；片段恰好落在周一 00:00 整归入旧周（边界闭区间判定）。
3. 字体边界：裁决未知家族计 miss 不崩；空主字体名注册进 Failed；回退为空链时仍可单独裁决主字体；重复注册同名家族覆盖旧链，不产生双份覆盖表。
4. 去重边界：同一章连续失败计数在 Loaded 成功后清除，避免一次成功把历史失败永久记在账上；跳过集在重建窗口时仍然拦截，不会二次入队。

### 认知成本

- 三件套结构与仓内 readpos 等既有批次同构：Model 纯数据（枚举 / 数据类 / 封闭事件）、Host 私有可变字段 + public 只读快照 + `dispatch` 穷尽 when、Stats `snapshot()` + `companion object Empty`。
- 每包常量收口在 Model（窗口 / 并发 / 失败阈值 / 封顶 / 最短段 / 链上限），测试断言对照这些常量与枚举条目，不写脱钩魔法数。
- 新工程师接手路径：先读 Model 事件封闭集合，再读 Host `dispatch` 分发，最后看 Stats 键名；三包无引用，可单独理解、单独单测。

## 6. 未验证项

- 编译：未本地编译（禁跑 gradlew / gradle / javac / kotlinc），待云端 CI。
- 单测：47 条 @Test 未本地执行，待云端 CI 跑绿。
- 四闸均为静态预检；orphan `--list` 默认根未覆盖 core/host 新包，生产接线可达性待接线单验收。
- 包 B 周键公式（epoch 日序 +3 对 7 取模，周一为 0）已用固定时间戳离线验算跨周切片正确，但真实时区 / 夏令时不在纯 JVM 口径内，接线层如需本地时区再补。

## 7. 交接

- 跨包重名提示（接线注意，禁通配 import）：`Coverage` 与 `core.a2.edges2.Coverage`、`glyph.GlyphCoverage` 同名不同形；显式 import 可消解。
- 平台接线不在本单：正文预取拉取、前后台生命周期挂钩、字体文件加载均由后续装配层补；本单只交付排队 / 计时 / 裁决状态机。
- 避让确认：未触碰在飞包（layertoggle、dynastyslider、volumetristate、shelfgroup、shelfsort、shelfdrop、searchinput、searchresult、searchhitnav、tocfold、toccurrent、bookmarkmark、readpos、readprogress、readrestore、sfxqueue、overlaystack、hapticplan、settingsrows、sharecardflow、discoverfeed、quoteshelf、annotlist、personpanel、timelinelegend、mapzoom、inkpaletteflow），未改 `.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt` 及他人 docs；未做任何 git add / commit / push / restore。

域: core/host/{chapterprefetch,readingtimer,fontfallback}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W390 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
