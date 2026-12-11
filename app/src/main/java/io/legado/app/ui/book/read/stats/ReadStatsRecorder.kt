package io.legado.app.ui.book.read.stats

/**
 * 阅读会话采集器：把翻页 / 滚动攒成一段会话留痕，交 [ReadStatsStore] 批量刷盘。
 *
 * 边界口径：
 * - 会话边界：进章 / 切章开新段；壳离开组合（离屏 / 切书）收口当前段；
 * - 空段（无翻页且无字数）不落盘，不凑零充数；
 * - 字数 = 本页正文字符长度合计（W85 字符序列长度口径），页数 = 翻页 / 滚动次数；
 * - 长会话心跳：单段时长满 [HEARTBEAT_MS] 即收口另开续段，防崩溃 / 强杀把整段阅读全丢；
 * - 本对象只采集中段数据与时间戳注入，不读时钟之外的全局状态，不存进度镜像。
 */
object ReadStatsRecorder {

    /** 心跳段上限：60 分钟。满即收口另开续段；阈值集中此处，不散落到采集点。 */
    private const val HEARTBEAT_MS: Long = 60L * 60 * 1000

    /** 进行中的会话段；不可变字段在建段时定，累计字段就地增减。 */
    private class ActiveSession(
        val id: String,
        val bookUrl: String,
        val bookName: String,
        val author: String,
        val startedAt: Long,
        val chapterStart: Int,
        var chapterEnd: Int,
        var charsRead: Int,
        var pageCount: Int,
    )

    private var current: ActiveSession? = null

    /**
     * 进章 / 切章：先收口上一段，按当前书卷开新段。
     * @param chapterIndex 当前章序号；身份串缺失传空串，落库不补 null。
     */
    fun enterChapter(
        bookUrl: String,
        bookName: String,
        author: String,
        chapterIndex: Int,
        now: Long = System.currentTimeMillis(),
    ) {
        flush("chapter")
        current = ActiveSession(
            id = ReadStatsStore.newSessionId(),
            bookUrl = bookUrl,
            bookName = bookName,
            author = author,
            startedAt = now,
            chapterStart = chapterIndex,
            chapterEnd = chapterIndex,
            charsRead = 0,
            pageCount = 0,
        )
    }

    /**
     * 记一次翻页 / 滚动：累加本页字数与页数，并判心跳段收口。
     * @param pageChars 本页正文字符长度；负值按 0 收，不倒扣字数。
     */
    fun recordTurn(chapterIndex: Int, pageChars: Int) {
        val session = current ?: return
        session.charsRead += pageChars.coerceAtLeast(0)
        session.pageCount += 1
        session.chapterEnd = chapterIndex

        // 心跳：段已满 60 分钟 → 收口本段，按同书同章开续段；未达阈值不切段，避免一段 reading 被切碎。
        val now = System.currentTimeMillis()
        if (now - session.startedAt >= HEARTBEAT_MS) {
            val bookUrl = session.bookUrl
            val bookName = session.bookName
            val author = session.author
            flush("heartbeat", now)
            current = ActiveSession(
                id = ReadStatsStore.newSessionId(),
                bookUrl = bookUrl,
                bookName = bookName,
                author = author,
                startedAt = now,
                chapterStart = chapterIndex,
                chapterEnd = chapterIndex,
                charsRead = 0,
                pageCount = 0,
            )
        }
    }

    /**
     * 收口当前段：达标段入刷盘队列一次性落盘；空段丢弃。
     * @param reason 收口原因（chapter / heartbeat / leave），仅留痕用，不上屏。
     */
    fun flush(reason: String, now: Long = System.currentTimeMillis()) {
        val session = current ?: return
        current = null
        val hasTurn = session.pageCount > 0 || session.charsRead > 0
        if (!hasTurn) return
        ReadStatsStore.append(
            listOf(
                ReadStatsEvent(
                    id = session.id,
                    startedAt = session.startedAt,
                    endedAt = now,
                    bookUrl = session.bookUrl,
                    bookName = session.bookName,
                    author = session.author,
                    chapterStart = session.chapterStart,
                    chapterEnd = session.chapterEnd,
                    charsRead = session.charsRead,
                    pageCount = session.pageCount,
                ),
            ),
        )
    }
}
