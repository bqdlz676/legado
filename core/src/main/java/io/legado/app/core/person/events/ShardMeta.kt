package io.legado.app.core.person.events

/**
 * 一片分片的索引元数据：文件名 / 书名 / 事件数 / 人物数 / 字节数 / 摘要指纹。
 *
 * 为什么只装元数据：索引层常驻内存，事件正文留在片文件里按需加载；元数据够做按书定位、
 * 按书排序、容量估算，不必把全量出场表拉进内存。
 */
data class ShardMeta(
    /** 片文件名（相对 people/events 目录）。 */
    val file: String,
    /** 书名，索引内 book 字段。 */
    val book: String,
    /** 该片事件条数，索引内 events 字段。 */
    val events: Int,
    /** 该片出场人物数，索引内 people 字段。 */
    val people: Int,
    /** 片文件字节数，索引内 bytes 字段。 */
    val bytes: Long,
    /** 片文件 SHA-256 小写十六进制；索引内 sha256 字段，缺记为 null。 */
    val sha256: String?,
)
