# app / help/book 类清单（机检）

类 15 个，跨文件 8 个，其中简单类名在他处另有同名 1 个。

- `BookContent` data class，`help/book/BookContent.kt:5`，文件 19 行 ⚠同名2处
- `ContentSaveKey` internal data class，`help/book/BookHelp.kt:59`，文件 997 行
- `ContentSaveState` internal data class，`help/book/BookHelp.kt:60`，文件 997 行
- `ChapterSourceMatch` internal sealed interface，`help/book/BookHelp.kt:61`，文件 997 行
- `ContentSaveToken` data class，`help/book/BookHelp.kt:67`，文件 997 行
- `PendingResourceChapter` internal data class，`help/book/BookHelp.kt:73`，文件 997 行
- `ContentSaveFence` internal class，`help/book/BookHelp.kt:81`，文件 997 行
- `BookHelp` object，`help/book/BookHelp.kt:128`，文件 997 行
- `ContentHelp` object，`help/book/ContentHelp.kt:8`，文件 630 行
- `ProcessedBookParagraphs` internal data class，`help/book/ContentProcessor.kt:34`，文件 264 行
- `ContentProcessor` class，`help/book/ContentProcessor.kt:64`，文件 264 行
- `ReadRecordCoverCache` object，`help/book/ReadRecordCoverCache.kt:26`，文件 106 行 —— History owns these copies independently of the bookshelf and Glide's e
- `ReadRecordIndex` class，`help/book/ReadRecordIndex.kt:12`，文件 45 行 —— 阅读记录的书籍索引,用于判断书籍是否读过 阅读记录按书名和作者区分；旧记录、旧备份以及书源未提供作者时都可能为空, 任意一方作者为空时只能退
- `ResourceThemeGeneration` internal object，`help/book/ResourceThemeGeneration.kt:7`，文件 32 行 —— Resource provenance is local cache state, so it must not be restored w
- `SearchBookShelfHelp` object，`help/book/SearchBookShelfHelp.kt:8`，文件 122 行
