package io.legado.app.core.host.excerptcard2

/**
 * 书摘卡片装配宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径：
 * - 字数上限非正整数：参数非法，进 Failed 态，不出块。
 * - 正文为空白：无卡片可装，进 Empty 态，不出块。
 * - 正文字数超出上限：截断到上限，进 Degraded 态，块照常装配。
 * - 其余：完整装配，进 Ready 态。
 * - 落款三段（书名 / 章节 / 页码）逐段判空白，缺省段不出块，不兜底占位。
 */
class Excerptcard2Host {

    private val recorder = Excerptcard2StatsRecorder()

    private var initialized = false
    private var current: CardStage = CardStage.Empty
    private var last: Excerptcard2State = emptyState(0L)

    /**
     * 事件入口：壳层只把正文、落款与上限翻译成封闭事件，块顺序与截断口径收口在本宿主。
     * 先分派到装配或复位分支，便于把非法与复位事件一并纳入观测打点。
     */
    fun accept(event: CardEvent): Excerptcard2State = when (event) {
        is CardEvent.Report -> report(event.body, event.book, event.chapter, event.page, event.maxChars, event.nowMs)
        CardEvent.Reset -> onReset()
    }

    /** 用书摘正文与三段落款装配一张卡片。 */
    fun report(body: String, book: String, chapter: String, page: String, maxChars: Int, nowMs: Long): Excerptcard2State {
        recorder.recordEvent()
        if (maxChars < 1) {
            recorder.recordFailed()
            current = CardStage.Failed
            initialized = true
            last = emptyState(nowMs)
            return last
        }
        if (body.isBlank()) {
            recorder.recordEmpty()
            current = CardStage.Empty
            initialized = true
            last = emptyState(nowMs)
            return last
        }
        val trimmedBody = body.trim()
        val truncated = trimmedBody.length > maxChars
        val bodyText = if (truncated) trimmedBody.substring(0, maxChars) else trimmedBody
        val blocks = assembleBlocks(bodyText, book.trim(), chapter.trim(), page.trim())
        if (truncated) {
            recorder.recordDegraded()
            current = CardStage.Degraded
        } else {
            recorder.recordReady()
            recorder.recordBlocks(blocks.size)
            current = CardStage.Ready
        }
        initialized = true
        last = Excerptcard2State(blocks, bodyText, bodyText.length, truncated, nowMs)
        return last
    }

    private fun assembleBlocks(bodyText: String, book: String, chapter: String, page: String): List<CardBlock> {
        val out = ArrayList<CardBlock>()
        out.add(CardBlock("body", bodyText))
        if (book.isNotBlank()) {
            out.add(CardBlock("book", book))
        }
        if (chapter.isNotBlank()) {
            out.add(CardBlock("chapter", chapter))
        }
        if (page.isNotBlank()) {
            out.add(CardBlock("page", page))
        }
        return out
    }

    /** 当前装配只读结果。 */
    fun state(): Excerptcard2State = last

    /** 当前宿主显式状态。 */
    fun stage(): CardStage = if (!initialized) CardStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): Excerptcard2Stats = recorder.snapshot()

    private fun onReset(): Excerptcard2State {
        initialized = false
        current = CardStage.Empty
        last = emptyState(0L)
        return last
    }

    private fun emptyState(nowMs: Long): Excerptcard2State =
        Excerptcard2State(emptyList(), "", 0, false, nowMs)
}
