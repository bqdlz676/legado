# core / chronicle 类清单（机检）

类 29 个，跨文件 16 个，其中简单类名在他处另有同名 1 个。

- `ChronicleEntry` class，`core/chronicle/ChronicleEntry.kt:14`，文件 29 行 —— 编年域对外入口：把历法五表查询收口到一个门面，供时间轴  观测台  实验台同一日期 取同一套干支、节气、月相与术数结论。 本件只做装配转发，
- `ChronicleTableContract` interface，`core/chronicle/ChronicleTable.kt:26`，文件 435 行 —— 史实年表编制与纪年换算内核（纯 JVM，功能侧冻结项；不联网、不读外部年表文件）。 ## 职责边界（与既有内核的分工） - 对 W60 回放
- `ChronicleTableAdvisor` object，`core/chronicle/ChronicleTable.kt:413`，文件 435 行 —— 年表纯函数门面（归功能侧）：规则收口在 [ChronicleTableContract.Contract]， 本对象只做门面转发。写法口径同
- `CooccurPair` data class，`core/chronicle/Cooccurrence.kt:27`，文件 118 行 ⚠同名2处 —— 一条共现对（不可变纯数据）。 @param a 字典序较小的实体写法。 @param b 字典序较大的实体写法。 @param count 
- `Cooccurrence2` object，`core/chronicle/Cooccurrence2.kt:21`，文件 127 行 —— FU-124 古籍共现抽取纯 JVM 内核（对照组 2 号件）：输入若干篇古籍段落文本与实体表， 输出共现对（a, b, count, fi
- `CooccurPair2` data class，`core/chronicle/Cooccurrence2.kt:120`，文件 127 行 —— 一条共现对（不可变纯数据，2 号对照形）。 @param a 字典序较小的实体写法。 @param b 字典序较大的实体写法。 @param
- `DeitySeedContract` interface，`core/chronicle/DeitySeedIndex.kt:26`，文件 412 行 —— 国学层「神仙体系」46 条种子索引与消歧裁决内核（纯 JVM 纯数据 + 纯函数查询）。 数据唯一映射源：`docs落文-规格切片切片-27
- `DeitySeedIndex` object，`core/chronicle/DeitySeedIndex.kt:391`，文件 412 行 —— 神仙种子索引门面（归功能侧）：规则收口在 [DeitySeedContract.Contract]， 本对象只做门面转发，全限定嵌套类型不绕
- `DynasticVitalityContract` interface，`core/chronicle/DynasticVitality.kt:15`，文件 485 行 —— 王朝盛衰强度曲线推演内核（纯 JVM；不联网、不读外部年表文件、不引插值库）。 分工：对 W75 年表（[ChronicleTableCon
- `DynasticVitalityAdvisor` object，`core/chronicle/DynasticVitality.kt:460`，文件 485 行 —— 盛衰曲线纯函数门面（归功能侧）：规则收口在 [DynasticVitalityContract.Contract]， 本对象只做门面转发。写
- `GanzhiCosmoContract` interface，`core/chronicle/GanzhiCosmo.kt:21`，文件 440 行 —— 国学层干支  五行  卦气判定内核（纯 JVM 纯函数；不联网、不读时钟、不读历书、 不引日期库、不引平台包）。 补四组纯判定：月建地支、五
- `GanzhiCosmoAdvisor` object，`core/chronicle/GanzhiCosmo.kt:410`，文件 440 行 —— 国学干支  五行  卦气纯函数门面（归功能侧）：规则收口在 [GanzhiCosmoContract.Contract]，本对象只做门面转发
- `GuaStripPlannerContract` interface，`core/chronicle/GuaStripPlanner.kt:35`，文件 358 行 —— 国学层「十二消息卦条连续推进与高亮过渡」刻度内核（纯 JVM 纯函数；不联网、不读时钟、 不读文件、不引平台包、不渲染）。 ## 职责（切片
- `GuaStripPlanner` object，`core/chronicle/GuaStripPlanner.kt:338`，文件 358 行 —— 十二消息卦条规划纯函数门面（归功能侧）：规则收口在 [GuaStripPlannerContract.Contract]，本对象只做门面转发
- `JieqiSolverContract` interface，`core/chronicle/JieqiSolver.kt:32`，文件 416 行 —— 二十四节气定气求解内核（纯 JVM，只引 kotlin.math；不联网、不读外部历书、不读系统时钟）。 ## 职责边界（与既有内核的分工）
- `JieqiSolver` object，`core/chronicle/JieqiSolver.kt:405`，文件 416 行 —— 节气定气求解纯函数门面（归功能侧）：规则收口在 [JieqiSolverContract.Contract]， 本对象只做门面转发，供壳层按
- `LuliTemperamentContract` interface，`core/chronicle/LuliTemperament.kt:32`，文件 407 行 —— 国学层十二律吕 · 三分损益生律与五音对应内核（纯 JVM 纯函数；不联网、不读时钟、 不读文件、不引平台包、不生成音频、不写波形文件、不碰
- `LunarMonthCalendarContract` interface，`core/chronicle/LunarMonthCalendar.kt:37`，文件 374 行 —— 农历月表与闰月（朔望大小月）推演内核（纯 JVM，自实现归并判定；不联网、不读外部历书、 不读系统时钟、不引任何第三方历法库）。 ## 要解
- `LunarMonthCalendarAdvisor` object，`core/chronicle/LunarMonthCalendar.kt:365`，文件 374 行 —— 农历月表纯函数门面（归功能侧）：规则收口在 [LunarMonthCalendarContract.Contract]， 本对象只做门面转发
- `RegimeCalendarContract` interface，`core/chronicle/RegimeCalendar.kt:33`，文件 362 行 —— 政权并行纪年对照内核（纯 JVM，功能侧冻结项；不联网、不读外部年表文件）。 ## 要解决的问题 同一公元年在多个并立政权下各有年号与年次：
- `RegimeCalendarAdvisor` object，`core/chronicle/RegimeCalendar.kt:345`，文件 362 行 —— 政权并行纪年对照纯函数门面（归功能侧）：规则收口在 [RegimeCalendarContract.Contract]，本对象只做门面转发。
- `SexagenaryCycleContract` interface，`core/chronicle/SexagenaryCycle.kt:31`，文件 395 行 —— 干支纪年与生肖换算内核（纯 JVM，自实现算术；不联网、不读外部年表文件、不引日期库）。 ## 要解决的问题 给定公元自然年，正推该年的干支
- `SexagenaryCycleAdvisor` object，`core/chronicle/SexagenaryCycle.kt:365`，文件 395 行 —— 干支生肖换算纯函数门面（归功能侧）：规则收口在 [SexagenaryCycleContract.Contract]， 本对象只做门面转发。
- `SolarTermPhenologyContract` interface，`core/chronicle/SolarTermPhenology.kt:26`，文件 390 行 —— 二十四节气七十二候物候与农事对应内核（纯 JVM，功能侧冻结项；不联网、不读外部历书、不读系统时钟）。 ## 职责边界（与既有内核的分工） 
- `SolarTermPhenologyAdvisor` object，`core/chronicle/SolarTermPhenology.kt:376`，文件 390 行 —— 物候农事纯函数门面（归功能侧）：规则收口在 [SolarTermPhenologyContract.Contract]， 本对象只做门面转发
- `SolarTermWeatherContract` interface，`core/chronicle/SolarTermWeather.kt:26`，文件 591 行 —— 二十四节气与书中气象联动契约（功能侧冻结项，纯 JVM，不联网、不读真实天气、不读系统时钟）。 ## 职责边界（与既有内核的分工） - 对 
- `SolarTermWeatherAdvisor` object，`core/chronicle/SolarTermWeather.kt:573`，文件 591 行 —— 节气气象纯函数门面（归功能侧）：规则收口在 [SolarTermWeatherContract.Contract]， 本对象只做门面转发，供
- `YuelingCardPlannerContract` interface，`core/chronicle/YuelingCardPlanner.kt:24`，文件 444 行 —— 月令卡「头部 + 正文行 + 出处行」三区内容裁决契约（纯 JVM 内核；不联网、不读文件、不读系统时钟、不渲染）。 ## 职责边界（与既有
- `YuelingCardPlanner` object，`core/chronicle/YuelingCardPlanner.kt:438`，文件 444 行 —— 月令卡三区裁决纯函数门面（归功能侧）：规则收口在 [YuelingCardPlannerContract.Contract]， 本对象只做门
