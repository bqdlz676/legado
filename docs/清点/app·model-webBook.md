# app / model/webBook 类清单（机检）

类 9 个，跨文件 7 个，其中简单类名在他处另有同名 1 个。

- `BookChapterList` object，`model/webBook/BookChapterList.kt:34`，文件 332 行 —— 获取目录
- `BookContent` object，`model/webBook/BookContent.kt:38`，文件 334 行 ⚠同名2处 —— 获取正文
- `BookInfo` object，`model/webBook/BookInfo.kt:25`，文件 179 行 —— 获取详情
- `BookList` object，`model/webBook/BookList.kt:32`，文件 309 行 —— 获取书籍列表
- `SearchModel` class，`model/webBook/SearchModel.kt:37`，文件 342 行
- `SearchPageOwner` internal class，`model/webBook/SearchModel.kt:277`，文件 342 行
- `SearchProgressReporter` internal class，`model/webBook/SearchModel.kt:306`，文件 342 行
- `SearchPageCursor` internal class，`model/webBook/SearchPageCursor.kt:12`，文件 30 行 —— 检索页码游标（纯 JVM，可单测）：按「已成功取页数」推进，派发时不占页。 Q-179  验收 N1 修复：旧实现在同 id 派发时即 `s
- `WebBook` object，`model/webBook/WebBook.kt:34`，文件 591 行
