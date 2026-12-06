# 写码-W566-批单-readinggoal-20261206

## 1 产出
- 目录 `core/src/main/java/io/legado/app/core/host/readinggoal/`：
  - `GoalModel.kt` 71 行：`ReadingGoal(minutesPerDay, pagesPerDay, daysPerWeek)` + `clamped()`；`DayProgress(dayIndex, minutes, pages)`；`GoalVerdict(met, minuteRatio, pageRatio, streakDays)`。
  - `ReadingGoalHost.kt` 77 行：`ReadingGoalHost(goal)`，`record` / `today` / `weeklyMet` / `streak` / `setGoal`。
  - `ReadingGoalStats.kt` 64 行：`GoalStatsSnapshot(daysMet, daysMissed, bestStreak)` + `ReadingGoalStats`（bumpMet / bumpMissed / observeStreak / merge / snapshot）。
- 测试 `core/src/test/java/io/legado/app/core/host/readinggoal/ReadingGoalTest.kt` 184 行，18 条（判据要求 ≥14）。
- 体例：纯 Kotlin 纯 JVM；无 android/androidx/协程/IO/日志/时钟/随机；测试 org.junit 4，未引 kotlin.test。

## 2 判定与连击规则
- 钳制：分钟 5..720、页 1..500、周天数 1..7；构造与 `setGoal` 各钳一次。
- 达标：分钟 ≥ 目标分钟，或页数 ≥ 目标页数，两项任一满足即 met；比例各自除目标后夹 0..1。
- 同日累加：同一 dayIndex 再次 `record`，分钟与页数叠加；回执 streakDays 为当日往前连击。
- `weeklyMet`：列表内达标记 1，未出现的缺日计 0，空表为 0。
- `streak`：从指定日序往前逐日回查，达标续计；断档或缺记录即停；无记录为 0。
- Stats：达标 / 未达标计数相加，最佳连击取历史最大；`merge` 计数可结合、最大值可结合，Empty 为单位元。

## 3 判据锚点（测试覆盖）
- clamped 三边界 → Test.kt:18 / :25 / :32 / :39；同日累加 → :46；分钟达标 → :57；页达标 → :65；两项不达 → :73。
- 比例夹取（超额封顶 1、负值压 0）→ :82；weeklyMet 缺日 → :94；streak 连续 → :106；streak 断档 → :116；streak 无记录 0 → :126。
- setGoal 再钳 → :132；Stats 三计数与低连击不回写 → :143；merge 相加取大且不改原组 → :158；Empty 全零 → :171；未记录日序 null → :180。

## 4 未验证项
- 编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc，未跑语法闸。
- 未联网；未改其他 host 包；旧 W405 残留状态机三件（GoalTarget/GoalState/Event/Mark/Stage/Recorder）已从本包清除，清点索引对应条目已随新三件刷新。
- 已知取舍：Host 不持有在飞会话与持久化存储；dayIndex 为纯序号，不接系统时钟；负数进度不拒收，仅比例压 0。

## 判重
DUP: 包内旧 ReadingGoal* 为 W405 月度读完本数状态机（Event/Stage/Mark + 月度达成计数），本次 W566 为日打卡达标判定与连击统计；类名、职责、语义三项未全确凿，旧残留判废 1 组（3 文件 + 1 旧测试），对照组 0。

RECEIPT: W566 | 新建 3+1 | 测试 18 条 | 判废 1 组 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W566-批单-readinggoal-20261206.md
