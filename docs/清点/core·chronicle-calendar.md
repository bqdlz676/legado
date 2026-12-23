# core / chronicle/calendar 类清单（机检）

类 14 个，跨文件 6 个，其中简单类名在他处另有同名 2 个。

- `DayProfile` data class，`core/chronicle/calendar/CalendarFacade.kt:12`，文件 135 行 —— 一日编年画像：干支日  年柱  节气  月相  纳音  旬空  建除  五行一次取完。 口径：任一缺失字段为 null，并在 [reason
- `CalendarFacade` class，`core/chronicle/calendar/CalendarFacade.kt:41`，文件 135 行 —— 历法门面：把日干支  年柱  节气  月相  术数五个查询器合成一个 [describe] 入口。 边界：本件只装配转发，查询口径全归各子查
- `GanzhiDay` data class，`core/chronicle/calendar/GanzhiDay.kt:13`，文件 88 行 ⚠同名2处 —— 日干支解得条目：天干 + 地支 + 六十甲子序位（1–60）。 口径回源：`calendarganzhi_days.tsv`（date  g
- `GanzhiDayResult` sealed interface，`core/chronicle/calendar/GanzhiDay.kt:30`，文件 88 行 —— 日干支查询结论封闭集：命中  缺表覆盖，互斥，禁 null 兜底。 [Missing] 带回中文原因，不就近猜测、不按周期外推。
- `GanzhiDayQuery` class，`core/chronicle/calendar/GanzhiDay.kt:45`，文件 88 行 —— 日干支查询器：绑定一份 [CalendarTables]，纯查表无推算。 边界：日表实测覆盖 1900-01-01 … 2100-12-31
- `GanzhiYear` data class，`core/chronicle/calendar/GanzhiYear.kt:11`，文件 99 行 ⚠同名2处 —— 年柱解得条目：年份 → 年干支  生肖；era_ref 为出处附记，可空。 口径回源：`calendarganzhi_years.tsv`（
- `GanzhiYearResult` sealed interface，`core/chronicle/calendar/GanzhiYear.kt:26`，文件 99 行 —— 年柱查询结论封闭集：命中  缺表覆盖。 [Missing] 带回中文原因；公元前折算、2100 后外推均不在本层。
- `GanzhiYearQuery` class，`core/chronicle/calendar/GanzhiYear.kt:41`，文件 99 行 —— 年柱查询器：绑定一份 [CalendarTables]，纯查表无推算。 边界：年表实测覆盖 -841 … 2100；区间外年份落 [Ganz
- `LunarPhase` data class，`core/chronicle/calendar/LunarPhase.kt:17`，文件 104 行 —— 月相结论：最近朔望时刻 + 月龄 + 月相名 + 亮度近似。 口径回源：`calendarnew_moons.tsv`（datetime_l
- `LunarPhaseCalendar` class，`core/chronicle/calendar/LunarPhase.kt:36`，文件 104 行 —— 月相查询器：绑定一份 [CalendarTables]，朔望时刻全部回源同一张表，不二次推算。 边界：朔望表实测覆盖 1900 … 2100
- `ShushuTable` class，`core/chronicle/calendar/ShushuTable.kt:16`，文件 80 行 —— 术数查表器：纳音  旬空  建除  五行四类，全部回源 `shushu_tables.tsv`。 口径回源： - `nayin`：键为双甲子
- `SolarTermRef` data class，`core/chronicle/calendar/SolarTermCalendar.kt:14`，文件 76 行 —— 节气条目回传：公历年 + 节气名 + 交节时刻 + 太阳黄经附记。 口径回源：`calendarsolar_terms.tsv`（year 
- `TermAt` data class，`core/chronicle/calendar/SolarTermCalendar.kt:31`，文件 76 行 —— 最近节气结论：节气条目 + 距给定日期的日数差。 [daysDiff] 口径：`给定日期 − 节气日`；正值表示节气已过、负值表示节气尚未来
- `SolarTermCalendar` class，`core/chronicle/calendar/SolarTermCalendar.kt:44`，文件 76 行 —— 节气日历查询器：绑定一份 [CalendarTables]，跨年份查表。 边界：节气表实测覆盖 1900 … 2100；跨年边界（12 月下
