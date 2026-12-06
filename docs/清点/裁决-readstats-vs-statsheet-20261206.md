# 裁决 readstats × statsheet（2026-12-06）

范围：`core/src/main/java/io/legado/app/core/host/readstats/` 与 `.../statsheet/` 下全部 .kt；测试目录为空。`readstats/achievement`、`readstats/snapshot` 为空目录，无文件。

## 1. 双方清单

### readstats（3 件，session 子包）
- ReadEvent.kt — data class `ReadEvent(atMs: Long, chapterIndex: Int, positionChars: Int)`；纯输入模型，无公开方法、无状态。
- ReadingSegment.kt — sealed interface `SegmentKind { Continuous / Paused / ChapterSwitch }` + data class `ReadingSegment(order, startMs, endMs, netMs, charsRead, chapterIndex, kind)`；纯数据，无方法、无状态。
- SessionSegmenter.kt — object `SessionSegmenter`；`fun segment(events: List<ReadEvent>, pauseThresholdMs: Long): List<ReadingSegment>`；按跳章/停顿阈值把事件流切成会话段；纯函数对象，无内部可变状态。

### statsheet（12 件，window/agg/view 三子包）
- window/StatsWindow.kt — data class `StatsWindow(type: Type{DAY, WEEK, MONTH}, startMs, endMs)`；`fun contains(epochMs: Long): Boolean`；半开区间模型，不可变。
- window/WindowLabel.kt — class `WindowLabel(zoneId: ZoneId)`；`fun label(window: StatsWindow): String`；窗口→中文短标签；仅持有注入时区。
- window/WindowMerger.kt — class `WindowMerger`；`fun dedupSort(windows: List<StatsWindow>): List<StatsWindow>`；`fun fillEmpty(anchors: List<StatsWindow>, type: Type, splitter: WindowSplitter): List<StatsWindow>`；去重升序/补空窗；无持久内部状态。
- window/WindowSplitter.kt — class `WindowSplitter(zoneId: ZoneId)`；`fun containing(epochMs: Long, type: Type): StatsWindow`；时刻归到日历半开窗；仅持有注入时区。
- agg/ReadingDelta.kt — data class `ReadingDelta(chars: Int, durationMs: Long, pageTurns: Int)`；`isZero()`、`operator plus(...)`、`companion zero()/ZERO`；纯增量值对象，不可变。
- agg/DeltaBucket.kt — class `DeltaBucket(window: StatsWindow, delta: ReadingDelta)`；`fun record(atMs: Long, increment: ReadingDelta): DeltaBucket`（越窗抛异常，返回新桶）；不可变折叠单元。
- agg/Aggregator.kt — class `Aggregator(splitter: WindowSplitter, type: Type)`；`fun record(atMs: Long, chars: Int, durationMs: Long, pageTurns: Int)`；`fun snapshot(): List<DeltaBucket>`；**带状态**：内部 buckets 累计映射，增量归桶。
- agg/AggregateCheck.kt — object `AggregateCheck`；`sumsConserved(snapshot, total): Boolean`、`monotonicNotDecreasing(snapshot): Boolean`、`noResetAcrossWindows(snapshot): Boolean`；守恒/非负/跨窗不重置三闸；纯函数对象。
- view/StatRow.kt — data class `StatRow(label, chars, durationMs, pageTurns, trendPercent: Double, direction: TrendDirection)`；展示行值对象，无状态。
- view/StatSheet.kt — class `StatSheet(rows: List<StatRow>)`；`companion empty(): StatSheet`（单行「暂无记录」占位）；行容器。
- view/TrendCalc.kt — object `TrendCalc`；`fun trend(current: Long, previous: Long): Trend(percent, direction)`；enum `TrendDirection{UP, DOWN, FLAT}`；环比纯计算。
- view/StatFormat.kt — object `StatFormat`；`fun count(chars: Int): String`、`fun duration(durationMs: Long): String`；字数/时长中文格式化；纯函数对象。

## 2. 语义对照（四维）

- 统计什么：readstats 统计翻页事件间的会话归属与段内净时长/前进字数/主章号；statsheet 统计增量三度量（字数/时长/翻页次数）的周期累计与环比。度量集合不同：readstats 无翻页次数字段，statsheet 无章号、无字符偏移字段。
- 按什么窗口：readstats 按「相邻事件停顿阈值 + 章号切换」在事件流上切段，属会话间断判据，无日历口径、无时区；statsheet 按日/周/月日历半开窗归桶，时区由 WindowSplitter/WindowLabel 注入。切段依据与边界来源均不同。
- 输出形状：readstats 出口 `List<ReadingSegment>`（段序列，带 kind 标签）；statsheet 出口 `List<DeltaBucket>` 快照，再经趋势/格式汇成 `StatSheet(List<StatRow>)`，带窗签与环比方向。
- 是否带状态：readstats 全部为不可变数据 + 无状态 object；statsheet 仅 Aggregator 为增量累计器（持 buckets 映射），其余为不可变值对象或仅持有注入配置的无状态类。
- 是否同一件事的不同写法：无。最接近的 SessionSegmenter 与 Aggregator 都遍历事件流做分组，但分组键（停顿/跳章 vs 日历窗）、批量 vs 增量、出口类型均不同，不可互换。
- 确实不同：ReadEvent↔ReadingDelta 字段口径不同；ReadingSegment↔DeltaBucket/StatRow 一个是会话段、一个是周期桶/视图行；SegmentKind↔Type/TrendDirection 三个枚举各自封闭，取值无重合。

## 3. 判定

**职责不同全部保留。** 两包同属阅读统计大域，但分层与口径不同：readstats 是会话级切段（间断识别），statsheet 是周期级折叠 + 出表（日历聚合 → 视图行）。不存在「同包职责 + 同语义 + 可替换」的成对件，不构成判重。

## 4. 处置建议

- 两边均就地保留，不进 `archive/dup-20261206/`，不移动、不删除。
- 服务面分工：readstats 服务单次阅读过程的会话切段与段级时长/字数口径，上游接翻页事件流；statsheet 服务按日/周/月周期落表、环比趋势与上屏文案，上游接已折叠增量，下游接视图行渲染。
- 衔接提示（非重复，留待后续接线单核实）：readstats 的段出口可作为 statsheet `Aggregator.record` 的增量来源之一；本单不改既有件、不立依赖。

RECEIPT: 裁决 15 件 | 判重 0 件 | 未读 0
