package io.legado.app.core.shelfpin.pin

// 固定位条目：bookId 标识书籍；pinnedAtMs 为固定时间戳，淘汰最旧与冲突比较都靠它；slot 为槽位序号
data class PinEntry(
    val bookId: String,
    val pinnedAtMs: Long,
    val slot: Int
)
