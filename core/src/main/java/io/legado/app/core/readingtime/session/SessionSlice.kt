package io.legado.app.core.readingtime.session

/**
 * 一段连续阅读会话的归集结果（会话切分输出）。
 *
 * 为什么切片与曝光页分开：输入是零散曝光流，输出是去噪后的成段会话；两层数据形状不同，
 * 捆在一起会让上层既拿不到被剔除的单页噪声、又拿不到干净会话序列。
 *
 * @param sessionSeq 输出序列内从 0 起的序号；重跑同一份输入必须保持同一编号
 * @param bookId 该会话所属书籍；一段会话只归属一本书
 * @param startMs 会话首曝光时刻纪元毫秒
 * @param endMs 会话末曝光时刻纪元毫秒；恒不早于 [startMs]
 * @param pageCount 会话内有效曝光页数；与 [pageIds] 长度一致
 * @param activeMs 会话跨度毫秒 = endMs - startMs；单页会话恒为 0
 * @param pageIds 会话内页标识，按曝光时刻升序
 */
data class SessionSlice(
    val sessionSeq: Int,
    val bookId: String,
    val startMs: Long,
    val endMs: Long,
    val pageCount: Int,
    val activeMs: Long,
    val pageIds: List<String>,
)
