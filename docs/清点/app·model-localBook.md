# app / model/localBook 类清单（机检）

类 11 个，跨文件 10 个，其中简单类名在他处另有同名 0 个。

- `BaseLocalBookParse` interface，`model/localBook/BaseLocalBookParse.kt:11`，文件 22 行 —— companion object interface see EpubFile.kt
- `CloseableCache` internal class，`model/localBook/CloseableCache.kt:3`，文件 33 行
- `EpubFile` class，`model/localBook/EpubFile.kt:35`，文件 515 行
- `EpubTocNode` data class，`model/localBook/EpubToc.kt:6`，文件 30 行 —— The EPUB owns navigation identities; persisted chapter indexes continu
- `LocalBook` object，`model/localBook/LocalBook.kt:114`，文件 697 行 —— 书籍文件导入 目录正文解析 支持在线文件(txt epub umd 压缩文件 本地文件
- `MobiFile` class，`model/localBook/MobiFile.kt:23`，文件 345 行
- `PdfFile` class，`model/localBook/PdfFile.kt:27`，文件 273 行
- `PdfOutlineNode` data class，`model/localBook/PdfOutline.kt:15`，文件 60 行
- `PdfOutline` object，`model/localBook/PdfOutline.kt:24`，文件 60 行 —— Navigation metadata only; existing PDF reading segments and saved posi
- `TextFile` class，`model/localBook/TextFile.kt:26`，文件 624 行
- `UmdFile` class，`model/localBook/UmdFile.kt:13`，文件 133 行
