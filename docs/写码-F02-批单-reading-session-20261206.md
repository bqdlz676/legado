# 写码-F02 阅读会话层交付报告 2026-12-06
范围：纯 JVM Kotlin，只新增 12 生产件 + 3 测试件；未改既有文件、未 git 写、未本地编译、未联网。
## 生产件清单（12）
- model/ChapterRef.kt（33）：章引用半开区间，length/contains；锚 ChapterRef.kt:32
- model/ReadingPosition.kt（44）：三层定位，normalized 夹取 + percent 重算；锚 ReadingPosition.kt:27
- model/ReadingBookmark.kt（22）：书签快照，createdAt 入参传入不读钟；锚 ReadingBookmark.kt:16
- model/ReadingSettings.kt（32）：排版偏好，clamped 夹 0.8–1.6 / 1.0–2.0；锚 ReadingSettings.kt:28
- session/ChapterIndex.kt（60）：二分定位章表；锚 ChapterIndex.kt:31
- session/ReadingSession.kt（87）：会话状态机；锚 ReadingSession.kt:65
- session/SessionTimeline.kt（60）：入参时间戳累计时长，超窗口不计；锚 SessionTimeline.kt:35
- session/SessionHistory.kt（41）：环形位置历史 push/last/back；锚 SessionHistory.kt:36
- mark/BookmarkStore.kt（21）：书签存储契约；锚 BookmarkStore.kt:11
- mark/InMemoryBookmarkStore.kt（35）：按书分组，同位置去重覆盖；锚 InMemoryBookmarkStore.kt:17
- mark/Highlight.kt（81）：overlaps/merge，区间并集、颜色取前者、批注去重拼接；锚 Highlight.kt:48
- mark/MarkQuery.kt（25）：按章 + 半开区间相交过滤，起点升序；锚 MarkQuery.kt:15
## 位置模型
章表半开 `[start,end)`；位置 = 章号 + 章内偏移 + percent 快照；归一化先夹章号再夹偏移，percent 按全局偏移/总字数重算；空表兜底书首，总字数 0 不除零。
## 会话推进规则
页内推进先吃本章边界，章尾自动进下一章首字，章首自动退上一章末字；首尾再翻原地停住，不越界、不回绕；seek 越界贴最近合法位置。
时间口径：时长与书签时间全由 `nowMs: Long` 入参传入，本层不读系统钟、不引时钟库，离线可重放、测试可固定断言。
合并规则：相交高亮区间取并集；颜色取前者（先标注的既有高亮），新并入段不覆盖原配色；批注相同去重、不同以全角竖线拼接。
## 测试条数（org.junit，禁 kotlin.test）
- ReadingModelTest.kt 17 条（≥13）：端点命中、长度反转、三级夹取、percent 重算、空表兜底、clamped 边界、书签快照。
- ReadingSessionTest.kt 18 条（≥14）：跨章 next/prev、页内推进、首尾不越界、seek 夹取、globalPercent 单调、时间线空闲不计、历史回退。
- MarkTest.kt 14 条（≥12）：去重覆盖、删除、排序、相交判定、合并区间/颜色/批注、区间查询过滤与升序。
## 未验证项
编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与断言期望值待 CI 轮验；本层尚无生产调用方，存储仅内存态；竖排映射、代理对归属留对应排版单。
## 机检留痕
`python3 data_scripts/check-core-purity.py`：✓ core 纯净：4346 个 .kt 无平台/androidx 与 ui 反向依赖；新文件无 android/androidx/kotlin.test/系统钟/随机/线程/协程/IO/日志命中（仅 KDoc 文字提及 kotlin.test）。
RECEIPT: F02 | 12 生产件 + 3 测试件 | 测试 17/18/14 | 未验证：CI 编译与执行
RECEIPT: 锚点回源 ChapterRef.kt:32、ReadingPosition.kt:27、Highlight.kt:48、MarkQuery.kt:15
RECEIPT: 适用条款 core 零平台依赖、时间入参化、只新增不改既有、禁本地编译禁联网
