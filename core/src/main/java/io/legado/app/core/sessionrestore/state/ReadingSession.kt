package io.legado.app.core.sessionrestore.state

// 会话状态快照：记录某本书停在哪一章、哪一偏移、哪一页，以及更新时间与设备标签
// 纯数据载体，不依赖 Android/时间库，便于在纯 JVM 层做序列化、恢复判定与多端比对
data class ReadingSession(
    val bookId: String,        // 书籍唯一标识；空串视为无效，由上层兜底流程处理
    val chapterIndex: Int,     // 章节下标，0 起；负值由 SessionSanitize 归零
    val offsetInChapter: Int,  // 章内字符偏移，0 起；负值由 SessionSanitize 归零
    val pageIndex: Int,         // 页码，0 起；负值由 SessionSanitize 归零
    val updatedAtMs: Long,     // 最近更新的毫秒时间戳，由调用方以 nowMs 传入，不在此读系统时钟
    val deviceTag: String      // 产生快照的设备标签；空串兜底为 unknown
)
