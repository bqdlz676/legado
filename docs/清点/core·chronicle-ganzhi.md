# core / chronicle/ganzhi 类清单（机检）

类 11 个，跨文件 6 个，其中简单类名在他处另有同名 0 个。

- `EraAnchor` class，`core/chronicle/ganzhi/EraAnchor.kt:11`，文件 37 行 —— 年号  纪年名 → 公元年锚点表。 史料只记「甲子年」时，公历落点要靠确定的年号锚年推（如「开元元年 → 713」）；锚点表由上层 注入，本
- `Stem` enum class，`core/chronicle/ganzhi/Ganzhi.kt:6`，文件 94 行 —— 十天干：序位 0..9 固定；[label] 为天干字，序位是配甲子与年差取模的唯一来源，禁另立副本。
- `Branch` enum class，`core/chronicle/ganzhi/Ganzhi.kt:22`，文件 94 行 —— 十二地支：序位 0..11 固定；[label] 为地支字，序位与天干同位循环配成六十甲子。
- `Ganzhi` class，`core/chronicle/ganzhi/Ganzhi.kt:41`，文件 94 行 —— 一个合法干支（六十甲子之一）。 非法配法（奇偶不配，如「甲丑」）在六十甲子中不存在，不能构造：只能经 [Companion.of]  [Co
- `GanzhiConverter` class，`core/chronicle/ganzhi/GanzhiConverter.kt:14`，文件 61 行 —— 干支 ↔ 公历年换算内核。纯 JVM 算术：不读时钟、不联网、不引日期库、不读外部年表文件。 ## 口径 - 锚点：公元 4 年为甲子年（与
- `GanzhiParse` object，`core/chronicle/ganzhi/GanzhiParse.kt:10`，文件 32 行 —— 史书干支串解析：在任意包裹语汇中定位相邻的「天干字 + 地支字」，且须配成六十甲子之一。 受理形态（示例，非白名单穷举）：「甲子年」「甲子」
- `YearEntry` data class，`core/chronicle/ganzhi/GanzhiRange.kt:6`，文件 31 行 —— 年表列举条目：一个公历年与其年干支；[year] 为整数（公元前为负），[ganzhi] 由换算内核正推。
- `GanzhiRange` class，`core/chronicle/ganzhi/GanzhiRange.kt:14`，文件 31 行 —— 区间干支列举：闭区间 [lower, upper] 逐年列干支，供年表  时间轴渲染。 有界输出：区间倒置、跨度超 [MAX_SPAN] 一
- `Jianzheng` enum class，`core/chronicle/ganzhi/Jianzheng.kt:9`，文件 70 行 —— 建正口径：三代  先秦历法所建正月不同，同一月份在不同书里可能分属相邻两个干支年。 - [JIAN_YIN] 建寅（夏历，通行）：正月为寅月
- `JianzhengShift` data class，`core/chronicle/ganzhi/Jianzheng.kt:21`，文件 70 行 —— 跨年修正结论。 [yearDelta]：换算到通行建寅口径时年干支的进退年数（-1 退一年  0 同年；反向换算取相反数， 修正幅度恒为 1
- `JianzhengConverter` object，`core/chronicle/ganzhi/Jianzheng.kt:27`，文件 70 行 —— 建正跨年修正器：把「某建正历法所记年月」对齐到通行建寅的年干支归属。纯算术，不排政权、 不查年号在位区间。
