# app / model 类清单（机检）

类 35 个，跨文件 23 个，其中简单类名在他处另有同名 0 个。

- `AudioCacheKey` data class，`model/AudioCacheKey.kt:6`，文件 30 行
- `AudioCacheStateChanged` data class，`model/AudioCacheStateChanged.kt:3`，文件 9 行
- `AudioPlayUrlKey` internal data class，`model/AudioPlay.kt:42`，文件 985 行
- `PreloadedAudioPlayUrl` internal data class，`model/AudioPlay.kt:48`，文件 985 行
- `AudioPlayUrlPreloadStore` internal class，`model/AudioPlay.kt:53`，文件 985 行
- `AudioReadTimeTracker` internal class，`model/AudioPlay.kt:112`，文件 985 行
- `AudioPlay` object，`model/AudioPlay.kt:156`，文件 985 行
- `AutoTask` object，`model/AutoTask.kt:17`，文件 310 行
- `LegacyAutoTaskRulesLoader` internal class，`model/AutoTask.kt:275`，文件 310 行
- `AutoTaskProtocol` object，`model/AutoTaskProtocol.kt:33`，文件 444 行
- `AutoTaskRunner` object，`model/AutoTaskRunner.kt:16`，文件 131 行
- `AutoTaskLogFormatter` object，`model/AutoTaskRunner.kt:90`，文件 131 行
- `AutoTaskSchedulePolicy` object，`model/AutoTaskSchedulePolicy.kt:7`，文件 57 行
- `BatchContentContext` class，`model/BatchContentContext.kt:31`，文件 156 行 —— 批量正文下载上下文。 书源在 contentBatch 规则(或 JS 源的 getContentBatch 函数)里拿到本批章节数组后, 
- `CoverFontSizes` data class，`model/BookCover.kt:44`，文件 300 行
- `BookCover` object，`model/BookCover.kt:53`，文件 300 行
- `CacheBook` object，`model/CacheBook.kt:45`，文件 562 行
- `ChapterDownloadState` internal class，`model/ChapterDownloadState.kt:6`，文件 122 行 —— One owner per chapter; a manual cache request survives a reader borrow
- `CheckSource` object，`model/CheckSource.kt:16`，文件 95 行
- `CheckSourceStatus` enum class，`model/Debug.kt:22`，文件 634 行
- `CheckSourceResult` data class，`model/Debug.kt:29`，文件 634 行
- `CheckSourceSnapshot` data class，`model/Debug.kt:34`，文件 634 行
- `Debug` object，`model/Debug.kt:39`，文件 634 行
- `Download` object，`model/Download.kt:8`，文件 21 行
- `ImageProvider` object，`model/ImageProvider.kt:31`，文件 230 行
- `ParagraphTtsStart` data class，`model/ReadAloud.kt:25`，文件 268 行
- `ParagraphTtsStopped` data class，`model/ReadAloud.kt:32`，文件 268 行
- `ReadAloud` object，`model/ReadAloud.kt:52`，文件 268 行
- `ReadAloudManualPagePolicy` object，`model/ReadAloudManualPagePolicy.kt:3`，文件 15 行
- `ReadBook` object，`model/ReadBook.kt:146`，文件 2293 行
- `ReadManga` object，`model/ReadManga.kt:48`，文件 668 行
- `RuleUpdate` object，`model/RuleUpdate.kt:21`，文件 123 行
- `SharedJsScope` object，`model/SharedJsScope.kt:30`，文件 315 行
- `SourceCallBack` object，`model/SourceCallBack.kt:26`，文件 192 行
- `VideoPlay` object，`model/VideoPlay.kt:55`，文件 542 行
