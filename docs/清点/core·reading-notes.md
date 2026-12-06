# core / reading/notes 类清单（机检）

类 9 个，跨文件 6 个，其中简单类名在他处另有同名 2 个。

- `NoteAnchor` data class，`core/reading/notes/NoteAnchor.kt:12`，文件 22 行 ⚠同名2处 —— 一条注疏锚点：定位只用 `book + line`（可选 [charOffset]），不卷进卷篇骨架与句读层。 字段口径回源 `readin
- `NoteIndex` class，`core/reading/notes/NoteIndex.kt:17`，文件 128 行 —— 注疏锚索引：吃 `readingnotes\*.tsv` 文本（装载函数注入，core 不碰文件系统）， 建 `book → line（升序
- `NoteKind` enum class，`core/reading/notes/NoteKind.kt:10`，文件 36 行 ⚠同名3处 —— 注疏条目五分类。枚举顺序即 `NoteLookup.counts` 的零填充口径；新增类目必须先扩本枚举， 调用方按枚举名取数，不靠源表中文
- `NoteLookup` class，`core/reading/notes/NoteLookup.kt:11`，文件 36 行 —— 注疏定位查询门面：在 [NoteIndex] 之上暴露按书、按行、按区间与分类计数的只读查询。 契约：锚只用 `book + line`（+
- `PhoneticScheme` enum class，`core/reading/notes/PhoneticIndex.kt:4`，文件 69 行 —— 读音标注体例：反切  拼音（含拉丁转写、直音） 原始串无法归类。 *
- `Phonetic` data class，`core/reading/notes/PhoneticIndex.kt:16`，文件 69 行 —— 一条音注反查记录：字 → 读音 + 体例 + 注家（出注本）溯源。 *
- `PhoneticIndex` class，`core/reading/notes/PhoneticIndex.kt:28`，文件 69 行 —— 音注专用反查表：`字 → 反切拼音声调来源`。同一字多读音按注家（[Phonetic.source]）分组； 同注家内按读音、noteId 
- `Variant` data class，`core/reading/notes/VariantIndex.kt:6`，文件 50 行 —— 一条异文记录：原文串  异文串  出注本（锚定正文所属文本）+ 定位行与溯源 id。 *
- `VariantIndex` class，`core/reading/notes/VariantIndex.kt:18`，文件 50 行 —— 异文专用索引：按 `book + line` 取对校串；本件不做字形归并（归并归上层字典层）， 也不判讹正，只把源表对校结果按锚点交出去。
