# 写码-W364-批单-cron2-rrule2-window2-20261205

## §件头结论
甲组纯计算单 W364：在 `core/src/main/java/io/legado/app/core/a2/` 下新建三个互不 import 的包 `cron2/`、`rrule2/`、`window2/`，各含核心件 + 辅助件 + 统计画像件（`XxxStats2`，`companion object { val Empty }` + `snapshot()`）+ 同名 Test；测试共 45 条（每包 15，正例 / 边界 / 非法均有），断言具体值（epoch 秒或 ISO 口径），无 `@Ignore`、无只 `assertNotNull`。纯算铁律：main 内 `import android.`/`androidx.`/`io.legado.app.ui.` 命中 0；无 IO、无线程 / 线程池、无 `Instant.now()` 等隐式取时，时间一律入参；无可变全局；三态用枚举声明。本单未改既有 `.kt`、未碰 app/ui、core/text、core/render、data_scripts；未跑本地编译、未做 git 写、未联网。

## §查重记录
开写前按派单四条命令原文执行，结果如下：

① `find core app -type d | grep -iE 'cron|rrule|window|aggregat'`
- 命中仅为 `app/build/cronet-dynamic`、`app/cronetlib`、`app/src/cronetRuntime/.../lib/cronet`、`app/src/main/java/io/legado/app/lib/cronet`、`app/src/test/java/io/legado/app/lib/cronet`——均为 Cronet HTTP 网络栈，与定时 / 重复 / 窗口聚合不同域，不判同域。

② `grep -rn --include=*.kt -iE 'class .*(Cron|RRule|Recurrence|TimeWindow|Aggregat)' core app`
- 同域语义命中（对照组，并存不判废、不删、不跳过）：
  1. `app/src/main/java/io/legado/app/utils/CronSchedule.kt`
  2. `app/src/test/java/io/legado/app/utils/CronScheduleTest.kt`
  3. `core/src/main/java/io/legado/app/core/a2/schedule2/Repeat.kt`
  4. `core/src/main/java/io/legado/app/core/a2/schedule2/Slot.kt`
  5. `core/src/main/java/io/legado/app/core/a2/schedule2/ScheduleStats.kt`
  6. `core/src/test/java/io/legado/app/core/a2/schedule2/Schedule2Test.kt`
  7. `core/src/main/java/io/legado/app/core/a2/timer2/TimerWheel2.kt`
  8. `core/src/main/java/io/legado/app/core/a2/timer2/SlotCursor2.kt`
  9. `core/src/main/java/io/legado/app/core/a2/timer2/Timer2Stats2.kt`
  10. `core/src/test/java/io/legado/app/core/a2/timer2/Timer2Test.kt`
  11. `core/src/main/java/io/legado/app/core/compute/ReadingStatsAggregator.kt`
  12. `core/src/test/java/io/legado/app/core/compute/WindowAggregatesTest.kt`
  13. `core/src/main/java/io/legado/app/core/a2/stat2/Aggregate.kt`
- 其余命中为 `CoverRule` / `CoverRuleConfigDialog`（封面规则，不同域）与 cronet 网络栈类，不计对照组。

③ `git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|schedule|timer2)/'`
- HEAD 下既有 `a2/schedule2/`（Repeat/Slot/ScheduleStats）、`a2/timer2/`（TimerWheel2/SlotCursor2/Timer2Stats2）、`a2/timeline2/`、`core/schedule/` 引擎；无 `a2/cron`、`a2/rrule`、`a2/window` 同名目录。

④ `git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(cron|rrule|window)'`
- 退出码 1，无命中。

判废恒 0：本单未判废、未删除、未跳过任何既有文件；三包以 `2` 后缀独立成域并存。

## §三包契约

### cron2 定时表达式内核
- 包路径 `io.legado.app.core.a2.cron2`；生产件 `Model.kt`（`CronMark2` 枚举、`CronExpr2`、`CronFire2`）、`CronField2.kt`（字段解析辅助件：`*`、`n`、`a-b`、`*/n`、`a-b/n`、逗号并列）、`CronKernel2.kt`（解析 + 下次触发）、`Cron2Stats2.kt`（画像快照 + 累加器）。
- 五段口径：分 0..59、时 0..23、日 1..31、月 1..12、周 0(周日)..6(周六)。
- `CronKernel2.parse(raw: String): CronExpr2`：段数 ≠5、数字越界、token 不可解析判 INVALID；步长 ≤0 夹回 1、区间端点反转按交换收口记 CLAMPED；其余 PLAIN。
- `CronKernel2.next(expr, afterEpoch, horizonDays=366): CronFire2`：推算严格晚于 `afterEpoch` 的下一触发（触发秒固定 0，UTC 民用日历，一日 86400 秒，不计闰秒）；dom 与 dow 双受限按 OR，其一通配时另一项必命中，双通配每日命中；表达式 INVALID 回执不命中且 INVALID；合法但视野内无命中回执 ASSUMED。

### rrule2 重复规则内核
- 包路径 `io.legado.app.core.a2.rrule2`；生产件 `Model.kt`（`RRuleMark2`、`Freq2`、`RRule2`、`RRuleOccurrence2`、`RRuleExpand2`）、`RRuleField2.kt`（别名映射 / 月天数 / 周序号辅助件）、`RRuleKernel2.kt`（解析 + 展开）、`RRule2Stats2.kt`。
- 简化子集：`FREQ=DAILY|WEEKLY|MONTHLY|YEARLY`、`INTERVAL`（默认 1）、`BYDAY`（MO..SU，仅 WEEKLY 生效）、`COUNT`（需展开的非排除次数）；排除日经 `exDates: List<Long>` 带入，命中日跳过且不计入 COUNT，条目保留、序号回 -1。
- `RRuleKernel2.expand(rule, startEpoch, maxOccurrences): RRuleExpand2`：按频次步进；月 / 年锚日超出当月天数夹回当月末日并记 CLAMPED；BYDAY 挂非 WEEKLY 频次时字段被忽略、规则记 ASSUMED；达到调用方条数上限截断记 ASSUMED；候选日落入 9999 年之后判越界终止 `terminated=true`；未知 FREQ、COUNT ≤0、锚点为负判 INVALID。

### window2 时间窗口聚合内核
- 包路径 `io.legado.app.core.a2.window2`；生产件 `Model.kt`（`WindowMark2`、`WindowAlign2`、`WindowMode2`、`WindowSeg2`、`WindowLayout2`、`WindowBucket2`、`WindowAggregate2`）、`WindowAlign2.kt`（日 / 周锚点、跨零点切分辅助件）、`WindowKernel2.kt`（布局 + 聚合）、`Window2Stats2.kt`。
- 形态：`FIXED` 等长平铺；`SLIDING` 按步长平移、窗口可重叠。对齐：`NONE` / `DAY`（当日 00:00）/ `WEEK`（当周周一 00:00）。区间一律半开 `[start, end)`。
- `layoutFixed(span, start, end, align)` / `layoutSliding(span, slide, start, end, align)`：跨度超 31 天夹回上限记 CLAMPED；起点晚于终点、跨度 / 步长非正判 INVALID。
- `aggregate(events, layout)`：事件按半开区间计入对应桶；空桶补位入列，`paddedEmpty` 记补位空桶数；落在整体布局区间之外的事件裁切丢弃，`droppedCount` 入账；任一事件时刻为负判 INVALID；含补位空桶回执记 ASSUMED。

## §45 条测试清单

### cron2/Cron2Test.kt（15 条）
1. `everyMinuteNextMinute` 正例：`* * * * *`，10:00:00 后命中 10:01:00（1767261660）。
2. `fixedMinuteHourSameDay` 正例：`30 8 * * *`，07:00 后命中当天 08:30（1767256200）。
3. `dayOfMonthMatch` 正例：`0 12 15 * *`，命中 1 月 15 日 12:00（1768478400）。
4. `dayOfWeekMatch` 正例：`0 9 * * 1`，周四之后下一命中周一 1 月 5 日 09:00（1767603600）。
5. `monthRestriction` 正例：`0 0 1 6 *`，命中 6 月 1 日 00:00（1780272000）。
6. `hourRangeField` 正例：`0 9-18 * * *`，10:00 后下一整点 11:00（1767265200）。
7. `stepMinuteField` 正例：`*/15 * * * *`，10:00 后命中 10:15（1767262500）。
8. `exactInstantNotRepeated` 边界：参照时刻恰为触发点，不重复当下，取下一日同时刻（1767348000）。
9. `monthEndDecember31` 边界：`0 23 31 12 *`，命中 2026-12-31 23:00（1798758000）。
10. `sundayDowZero` 边界：dow=0 周日，命中 1 月 4 日周日 12:00（1767528000）。
11. `domDowOrSemantics` 边界：dom/dow 双受限 OR，周一 1 月 5 日早于 15 号先命中（1767614400）。
12. `wrongTokenCountInvalid` 非法：仅 4 段，整式 INVALID，推算不命中、时刻回 0。
13. `outOfRangeMinuteInvalid` 非法：分钟 60 越出 0..59，整式 INVALID。
14. `nonNumericTokenInvalid` 非法：字段 token `abc` 不可解析，整式 INVALID。
15. `statsSnapshotBuckets` 混合：PLAIN / CLAMPED / INVALID 解析各一 + 命中推算一次；快照对账 4 轮、解析 3、推算 1、命中 1、空 0、推定 0、钳制 1、非法 1；步长兜底表达式仍可推算至 00:01（1767225660）。

### rrule2/RRule2Test.kt（15 条）
1. `dailyEveryDay` 正例：DAILY 展开 3 次，时刻 1767225600 / 1767312000 / 1767398400，序号 0/1/2。
2. `dailyInterval2` 正例：INTERVAL=2 隔日步进，1767225600 / 1767398400 / 1767571200。
3. `weeklyByDay` 正例：WEEKLY+BYDAY=MO,FR，命中 1 月 2 日五、5 日一、9 日五（1767312000 / 1767571200 / 1767916800）。
4. `countExact` 正例：COUNT=3 恰好三条非排除条目，未越界终止。
5. `exdateSkipped` 边界：排除日命中跳过、不计入 COUNT；保留条目序号 -1，非排除序号 0/1。
6. `monthlySameDay` 正例：MONTHLY 同月日步进，1/2/3 月 1 日（1767225600 / 1769904000 / 1772323200）。
7. `yearlyStep` 正例：YEARLY 步进，2026 / 2027 / 2028-01-01（1767225600 / 1798761600 / 1830297600）。
8. `intervalClamped` 钳制：INTERVAL=0 夹回 1，规则 CLAMPED，展开按每日。
9. `monthlyDayClamp` 边界：锚日 31 在短月夹回 2 月 28 日（1772236800），该条目记 CLAMPED。
10. `anchorIncluded` 边界：锚点日本身入列，序号从 0 起。
11. `invalidUnknownFreq` 非法：FREQ=HOURLY 不在子集，INVALID；展开回空。
12. `invalidCountZero` 非法：COUNT=0 判 INVALID。
13. `invalidNegativeStart` 非法：锚点为负，展开 INVALID 且序列为空。
14. `byDayIgnoredOnDaily` 推定：BYDAY 挂 DAILY 被忽略，规则 ASSUMED；展开仍每日。
15. `statsSnapshotBuckets` 混合：PLAIN / CLAMPED / INVALID / ASSUMED 解析各一 + 展开一批；快照对账 5 轮、解析 4、展开 1、条目 3、排除 0、推定 1、钳制 1、非法 1。

### window2/Window2Test.kt（15 条）
1. `fixedOneHourWindows` 正例：1 小时固定窗平铺一日 24 段，首段 [00:00,01:00)，末段起 1767308400、止 1767312000。
2. `slidingOverlap` 正例：1 小时窗、30 分滑动，起点 0 / 30 / 60 / 90 分，共 4 段彼此重叠。
3. `dayAlignment` 正例：按日对齐，首窗回绕当日 00:00，早于请求起点 01:00。
4. `weekAlignment` 正例：按周对齐，首窗回绕周一 2025-12-29 00:00（1766966400）。
5. `crossMidnightSplit` 边界：23:00→次日 02:00 长区间在 00:00 切成两段（1767308400–1767312000、1767312000–1767319200）。
6. `eventCountedInBucket` 正例：两事件分别落入首桶 / 次桶，各计 1，首桶非空。
7. `emptyBucketPadded` 边界：仅一事件三窗，补位空桶 2 个，回执 ASSUMED。
8. `eventsOutsideRangeDropped` 钳制：布局外两事件裁切丢弃，droppedCount=2，回执 CLAMPED。
9. `invalidStartAfterEnd` 非法：起点晚于终点，布局 INVALID 且不出段。
10. `invalidSpanNonPositive` 非法：跨度 ≤0，布局 INVALID。
11. `weekAnchorMonday` 边界：周对齐首窗锚点为周一 2025-12-29 00:00（1766966400）。
12. `slidingFirstBucketAtAnchor` 正例：不对齐时滑动窗首窗起点即请求起点。
13. `invalidNegativeEvent` 非法：事件时刻为负，聚合 INVALID 且不出桶。
14. `fixedNoGapNoOverlap` 边界：固定窗首尾相接，段间无空隙无重叠，末段止点等于布局终点。
15. `statsSnapshotBuckets` 混合：PLAIN / INVALID 布局各一 + 含空桶聚合一批 + 跨夜切分两段；快照对账 4 轮、布局 2、聚合 1、桶 2、空桶 1、切分 2、推定 1、钳制 0、非法 1。

## §四闸末行原文
- `kotlin-syntax-lint.py`（15 件）：`KOTLIN-LINT: PASS（15 个文件）`
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3216 个 .kt 无平台/androidx 与 ui 反向依赖`
- `check-orphan-entries.py`（默认根）：`ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）`
- `check-line-budget.py`（15 件）：`LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）`，十五件全部 IN-BAND。

## §三态说明
三包各自声明同名枚举 `XxxMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`，包内自声明、不跨包引用：
- `PLAIN`：正常解析 / 命中 / 落窗，无兜底痕迹。
- `ASSUMED`：推定口径——cron 视野内推算不出下一触发；rrule 被条数上限截断，或 BYDAY 挂非 WEEKLY 被忽略；window 空桶系补位推定空缺而非实测。
- `CLAMPED`：钳制口径——cron 步长 ≤0 夹回 1 / 区间端点反转收口；rrule 锚日超月长夹回月末；window 跨度超 31 天夹回上限 / 越界事件裁切。
- `INVALID`：非法输入——段数 / 范围 / token 非法；未知频次、COUNT ≤0、负锚点；区间倒挂、跨度 / 步长非正、负事件时刻。
- 标记合并口径与 duration2 对齐：INVALID > ASSUMED > CLAMPED > PLAIN（取最严态）。

## §二三阶影响
- 一阶：三包均为纯算内核，不接线定时调度、不投递提醒、不渲染窗口；上层接线程 / 回调 / UI 时自带副作用，本层无隐式取时，重复调用同入参必得同结果。
- 二阶：cron 与 rrule 都做日历步进，window 做日 / 周对齐，三处各自维护周序号与月长口径；后续若引入共享日历边界（闰二月、周一起算），需两层以上同改，避免一处修口径另一处漂移。rrule 排除日只标记不剔除条目，上层按条目数对账时必须自行区分 `excluded`，不能直接取 `occurrences.size`。
- 三阶：本层尚无生产调用方，orphan 静态扫描覆盖不到；CI 单测只验纯算口径，真机调度链路的时区、夏令时、提醒回落归上层与 tz2 接线单验收。事件列表为入参快照，window 聚合不持有事件、不累积状态，反复聚合不会内存增长；空桶补位只表达“该窗无事件”，不等同于用户在该窗有阅读行为。
- 反例与边界：cron 不支持 `?`/`L`/`#` 与周名 / 月名别名；rrule 不支持 BYMONTHDAY / BYHOUR / BYSETPOS；window 滑动窗步长 ≤0 直接判非法，不做钳制；cron 触发秒固定为 0，不做秒级精度。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析与 45 条断言期望值待 CI 测试轮验。
- orphan 闸默认根为 `ui/map/globe` 下 astro/host/render，不覆盖 `core/a2` 新层；待生产接线后回扫静态引用。
- 测试基线 `data_scripts/core-test-baseline.json` 本单不改；新增 45 条后基线抬升由调度侧同提交处理，当前只触发新增 notice 不强红。
- 三包与既有 `app/utils/CronSchedule.kt`、`a2/schedule2`、`a2/timer2`、`compute/ReadingStatsAggregator` 仅为同域对照，未做行为对齐或复用；后续若合并口径需另单评估。

域: core/a2/cron2,core/a2/rrule2,core/a2/window2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W364 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 13
