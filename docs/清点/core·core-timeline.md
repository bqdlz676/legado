# core / core/timeline 类清单（机检）

类 16 个，跨文件 9 个，其中简单类名在他处另有同名 0 个。

- `EraAxisTicks` object，`core/timeline/EraAxisTicks.kt:28`，文件 423 行 —— 纪年时间轴刻度分段纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。 为什么归 core：把一段纪年区间切成时间轴刻度、并把朝代分段
- `MarxEntry` data class，`core/timeline/MarxTable.kt:26`，文件 97 行 —— 马克思年表条目：一条时间地点事件记录。 *
- `ParseResult` data class，`core/timeline/MarxTable.kt:42`，文件 97 行 —— 解析结果：条目清单 + 告警字符串清单；两类清单均不可变快照。 *
- `MarxTable` object，`core/timeline/MarxTable.kt:48`，文件 97 行 —— 年表解析器：纯函数，重复调用结果一致，无全局可变状态。 *
- `JsonMini` internal object，`core/timeline/topic/JsonMini.kt:13`，文件 160 行 —— 最小 JSON 只读解析器（纯 JDK，零外部库；core main 不引 org.json  kotlinx）。 为什么自建：core m
- `PersonPresence` class，`core/timeline/topic/PersonPresence.kt:18`，文件 134 行 —— 章回人物出场表：四大名著回目级人物出场归一与检索。 职责边界：本件只回答「某人在哪几回出场  某回有哪些人物」；人物同名异地消歧、 人物卡生
- `ChapterSpan` data class，`core/timeline/topic/PersonPresence.kt:121`，文件 134 行 —— 某书某人物的出场回目区间（不可变纯数据）。 @param book 书名（资产原串） @param person 查询用人物名 @param
- `BookIndex` private data class，`core/timeline/topic/PersonPresence.kt:129`，文件 134 行 —— 单书回目索引：回目 → 人物名集；人物 → 出场回目列表；总回目上界。 *
- `RouteLine` class，`core/timeline/topic/RouteLine.kt:19`，文件 206 行 —— 行迹折线：把马克思城市行迹段与长征节点序列归一成折线点序列 + 每段起讫年。 职责边界：本件只出「走哪些点、哪一年起  止、哪里断档」的事实
- `RouteSegment` data class，`core/timeline/topic/RouteLine.kt:179`，文件 206 行 —— 一条行迹段：起讫地点  起讫年  两端点（含中间点序列占位） 是否断档。 @param id 段唯一锚点；马克思回源 routes.id，长
- `RoutePoint` data class，`core/timeline/topic/RouteLine.kt:199`，文件 206 行 —— 折线上的一个点：地名标签 + 经纬度 + 落点年月。 @param label 地名  节点名；缺考为 null @param lon 经度
- `TimelineKind` enum class，`core/timeline/topic/TimelineEntry.kt:10`，文件 63 行 —— 专题时间轴条目类别（归一后的封闭分型；纯 JVM，零平台依赖）。 为什么单独枚举：马克思 schema v2 的 `kind` 取 even
- `TimelineEntry` data class，`core/timeline/topic/TimelineEntry.kt:48`，文件 63 行 —— 归一后的时间轴条目（不可变纯数据；字段缺失一律 null，不填默认值）。 〔口径〕id  topic  title 为必填锚点：解析不出 i
- `TimelineEntryPoint` class，`core/timeline/topic/TimelineEntryPoint.kt:14`，文件 78 行 —— 时间轴域内核入口：把装载器  窗口  行迹  人物出场四件串成一条纯内核链路。 接线自证：本件是内核侧对外门面，构造期即持有 [Timeli
- `TimelineWindow` class，`core/timeline/topic/TimelineWindow.kt:16`，文件 93 行 —— 时间轴年份窗口：在归一后的条目表上做按年检索  区间检索  就近检索。 职责边界：本件只回答「某一年  某段年  最近一年有哪些条目」；条目
- `TopicTimelineLoader` class，`core/timeline/topic/TopicTimelineLoader.kt:19`，文件 122 行 —— 专题时间轴装载器：把马克思 schema v2 扁平记录与党史 events 归一成统一 [TimelineEntry]。 职责边界：本件只
