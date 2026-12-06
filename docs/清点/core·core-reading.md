# core / core/reading 类清单（机检）

类 22 个，跨文件 19 个，其中简单类名在他处另有同名 3 个。

- `ChapterRef` data class，`core/reading/model/ChapterRef.kt:15`，文件 34 行 ⚠同名3处 —— 章节只读引用：章序号、标题、全书字符偏移半开区间 `[startOffset, endOffset)`。 半开口径与排版分页对齐：左端点属于
- `ReadingBookmark` data class，`core/reading/model/ReadingBookmark.kt:16`，文件 23 行 —— 书签快照：挂在「章号 + 章内偏移」上的一条笔记。 时间口径：[createdAt] 一律由上层入参（`nowMs: Long`）传入，本层
- `ReadingPosition` data class，`core/reading/model/ReadingPosition.kt:14`，文件 45 行 —— 阅读位置：章号 + 章内字符偏移 + 全书进度百分比。 三层定位各管一段：[chapterIndex] 选章、[charOffset] 定位
- `ReadingSettings` data class，`core/reading/model/ReadingSettings.kt:16`，文件 33 行 —— 阅读排版偏好：字号倍率、行距、两端对齐、主题槽位、保持常亮。 本类只存偏好快照，不触碰视图  主题资源；主题用槽位 id（如 `silkIn
- `NoteAnchor` data class，`core/reading/notes/NoteAnchor.kt:12`，文件 22 行 ⚠同名2处 —— 一条注疏锚点：定位只用 `book + line`（可选 [charOffset]），不卷进卷篇骨架与句读层。 字段口径回源 `readin
- `NoteIndex` class，`core/reading/notes/NoteIndex.kt:17`，文件 128 行 —— 注疏锚索引：吃 `readingnotes\*.tsv` 文本（装载函数注入，core 不碰文件系统）， 建 `book → line（升序
- `NoteKind` enum class，`core/reading/notes/NoteKind.kt:10`，文件 36 行 ⚠同名3处 —— 注疏条目五分类。枚举顺序即 `NoteLookup.counts` 的零填充口径；新增类目必须先扩本枚举， 调用方按枚举名取数，不靠源表中文
- `NoteLookup` class，`core/reading/notes/NoteLookup.kt:11`，文件 36 行 —— 注疏定位查询门面：在 [NoteIndex] 之上暴露按书、按行、按区间与分类计数的只读查询。 契约：锚只用 `book + line`（+
- `PhoneticScheme` enum class，`core/reading/notes/PhoneticIndex.kt:4`，文件 69 行 —— 读音标注体例：反切  拼音（含拉丁转写、直音） 原始串无法归类。 *
- `Phonetic` data class，`core/reading/notes/PhoneticIndex.kt:16`，文件 69 行 —— 一条音注反查记录：字 → 读音 + 体例 + 注家（出注本）溯源。 *
- `PhoneticIndex` class，`core/reading/notes/PhoneticIndex.kt:28`，文件 69 行 —— 音注专用反查表：`字 → 反切拼音声调来源`。同一字多读音按注家（[Phonetic.source]）分组； 同注家内按读音、noteId 
- `Variant` data class，`core/reading/notes/VariantIndex.kt:6`，文件 50 行 —— 一条异文记录：原文串  异文串  出注本（锚定正文所属文本）+ 定位行与溯源 id。 *
- `VariantIndex` class，`core/reading/notes/VariantIndex.kt:18`，文件 50 行 —— 异文专用索引：按 `book + line` 取对校串；本件不做字形归并（归并归上层字典层）， 也不判讹正，只把源表对校结果按锚点交出去。
- `PositionBounds` class，`core/reading/position/PositionBounds.kt:14`，文件 105 行 —— 正文拓扑边界：每章段数 [chapters] + 段长查询注入器 [paragraphLengthOf]；位置钳制与 推进  回退的合法性判
- `PositionKey` object，`core/reading/position/PositionKey.kt:9`，文件 43 行 —— 位置稳定序列化：一行 `book|ch|pg|off`，供持久化  跨进程传输；解析容错但不猜脏值。 〔容错口径〕段缺失补 0（老存档只存了
- `PositionMath` object，`core/reading/position/PositionMath.kt:10`，文件 109 行 —— 位置推进  回退纯算法：跨段、跨章自动进位；到书首  书末给封闭标志而不是抛异常。 〔口径〕偏移半开 `[0, 段长]`：段末边界 = 段长
- `PositionRestore` object，`core/reading/position/PositionRestore.kt:14`，文件 105 行 —— 换排版后位置恢复：旧排版段长与新排版段长两套拓扑之间，按「全局字符位」把旧锚换算到新拓扑。 〔为什么按全局字符位换算〕字号  行距  分页变
- `ReadPosition` data class，`core/reading/position/ReadPosition.kt:18`，文件 32 行 —— 阅读位置四元组：书 → 章 → 段 → 段内字符偏移；不可变纯数据，比较  推进  钳制只读本类字段。 〔字段口径〕 - [bookId] 
- `ChapterIndex` class，`core/reading/session/ChapterIndex.kt:14`，文件 61 行 —— 章表只读索引：按全书字符偏移定位章节，供会话推进  进度换算复用。 章表约定按 [ChapterRef.startOffset] 升序排列；
- `ReadingSession` class，`core/reading/session/ReadingSession.kt:18`，文件 88 行 —— 阅读会话：持有当前位置，提供翻章、定位、页内推进的纯状态机。 〔为什么以章为推进边界〕字号、行距、两端对齐一变，章内分页线就整体漂移；而章号
- `SessionHistory` class，`core/reading/session/SessionHistory.kt:14`，文件 42 行 —— 会话位置环形历史：记录最近翻过的阅读位置，支持回退一页。 容量满了丢最旧一条，保留最近 [capacity] 条；只存位置快照，不做跨章合并
- `SessionTimeline` class，`core/reading/session/SessionTimeline.kt:16`，文件 61 行 —— 阅读时长时间线：按入参时间戳累计有效阅读时长，空闲超过窗口不计入。 〔为什么不读系统钟〕时长统计必须可离线、可重放、可在测试里固定时间戳断言
