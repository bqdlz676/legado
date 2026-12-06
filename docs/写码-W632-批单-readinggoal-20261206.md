# 写码 W632 · 批单 readinggoal：阅读目标纯计算件（日/周/月目标、达成判定、连续达成）
- 单号 W632（纯 JVM）｜2026-12-07｜根 legado；仅新建 `core/.../core/goal/progress/{target,judge,streak}` 三包，未碰 `core/habit`、`core/stats`、`core/host/readinggoal` 既有件，未碰 app/ui、assets、data_scripts、dist、scratch

## §一 件头结论
- 新建 15 .kt：main 12（target/judge/streak 三包各 4）、test 3；断言 89 条（31/29/29）均 ≥11；判废 0。
- 无 android/androidx/java.io/java.time/kotlinx/协程/IO/日志/随机/系统钟；时间 `nowMs: Long + offsetSeconds: Int` 入参注入；纯函数 + 不可变 data class；不删不改旧件。

## §二 DUP 查重
- DUP：同名 `StreakCounter` 两处——既有 `core.stats.aggregate.StreakCounter`（日桶分钟活跃、只出最长连续），本单 `core.goal.progress.streak.StreakCounter`（达成日当前/最长/断点连续，带 nowMs 锚点）；FQN 隔离，互不引用。
- DUP：对照 `core.habit.{GoalUnit,DayActual,GoalPlan,ReadingStreak,ReadingStreakTracker,StreakResult}`、`core.host.readinggoal.{ReadingGoalModel,ReadingGoalHost,ReadingGoalStats}`；本单符号 `GoalMeasure/GoalPeriod/GoalTargetSpec/GoalTargetKeeper/GoalPeriodArchive/GoalTargetSwitchResult/JudgeStatus/JudgeReading/JudgeCompletion/JudgeAdvisor/StreakCalendar/StreakDay/StreakState/StreakCounter` 无既有同名声明；三包单向：judge/streak 不引用 target，target 不引用 judge/streak，无环。

## §三 三包契约
### target（目标设定）
- GoalMeasure：MINUTES/PAGES/WORDS 三计量；日默认 30 分 / 50 页 / 500 字。
- GoalPeriod：DAILY/WEEKLY/MONTHLY；倍率 1/7/30，月按 30 日摊算不做日历天数折算。
- GoalTargetSpec：measure/period/rawValue/value/fallbackReason；≤0 兜底后 value 恒 >0，rawValue 原样留痕；adopted 派生自原因 null。
- GoalTargetKeeper：`sanitize` 正值采纳、≤0 回落「计量日默认 × 周期倍率」并留 `target-non-positive`；`switchPeriod` 旧周期实绩冻结为 `GoalPeriodArchive` 保留，新周期保留计量口径、新值 ≤0 再兜底；归档复制快照不随外部 map 漂移。
### judge（达成判定）
- JudgeStatus：ACHIEVED/PARTIAL/NOT_ACHIEVED/NOT_RECORDED 四态；未记录与未达成并列可区分。
- JudgeReading：recorded + amount；`unrecorded()` 工厂恒 `(false, 0)`。
- JudgeCompletion：status/target/read/ratio/capped；ratio 闭区间 [0,1]。
- JudgeAdvisor：完成度 = read/target，超额封顶 1.0 并置 capped、read 原值保留；未记录先短路出 NOT_RECORDED、read=0、ratio=0；target ≤0 防御兜底为 1 防除零。
### streak（连续达成）
- StreakCalendar：nowMs + offsetSeconds → 本地日序号 / 日键 yyyyMMdd；手写 proleptic Gregorian（Hinnant 算法，正反互逆），不引 java.time；跨月/跨年按日序号差 1 判相邻；`dayStartMs` 供注入指定日。
- StreakDay：dayKey + achieved 单日留痕。
- StreakState：current/longest/lastAchievedDayKey/brokenDayKey/days；`empty()` 空基线全零；不可变快照。
- StreakCounter：`record` 首日起算 1；相邻日序号差 1 累加，断档 current 清零并留断点日；断后再达成从 1 重起、旧断点保留；缺日不接前段；最长连续随段更新。

## §四 测试清单与未验证项
- 覆盖：三计量默认值、三周期倍率、正值采纳、0/负兜底留原因、周/月折算、切换归档条目保留与口径延续、新周期非正再兜底；足额达标、超额封顶留原值、部分折算、零实绩未达成、未记录五字段区分、非正目标防御、未记录工厂；空基线、首日起算、相邻累加、断档清零留断点、断后重起保断点、跨月/跨年连续、缺日不接、日键格式、偏移归属日、留痕累积。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未实跑，待云端 CI；平台时间源、持久化与上层回表由接线层翻译接入，本包不出平台类型。
---
RECEIPT: W632 | 新建 15（main 12 + test 3）| 测试 89 断言（31/29/29）| 判废 0 | 对照组 0
RECEIPT: 读了：habit 兄弟包体例与测试格式、host/readinggoal 既有符号名单、W606/W609 批单格式；未读 assets/data_scripts/dist/scratch/sources_chunks/_unresolved
CI: 待云端（本地禁编译、禁 add/commit/push；公历算法已用 Python 复刻回源核对闰年/跨月/跨年）
OUT: docs/写码-W632-批单-readinggoal-20261206.md
