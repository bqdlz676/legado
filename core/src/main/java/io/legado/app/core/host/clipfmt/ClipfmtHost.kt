package io.legado.app.core.host.clipfmt

/**
 * 摘录引用格式宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 拼装口径：
 * - 元信息逐项兜底：书名空 →「无题」，作者空 →「佚名」，章节空 →「未分章」。
 * - 四套成品全部由本宿主拼出：纯文本、Markdown 引用块、带页码括注、极简一行。
 * - 页码大于 0 才在带页码格式里附「第 N 页」；页码为 0 视为无页码。
 * - 正文为空：进 Empty 态；元信息有缺失：进 Degraded 态；页码为负：进 Failed 态；
 *   其余正常放行进 Ready 态。
 */
class ClipfmtHost {

    private val recorder = ClipfmtStatsRecorder()

    private var initialized = false
    private var current: FormatStage = FormatStage.Empty
    private var last: FormatOut = blankState(0L)

    /** 投递一个引用格式事件，返回拼装成品。 */
    fun accept(event: FormatEvent): FormatOut = when (event) {
        is FormatEvent.Report -> format(
            title = event.input.title,
            author = event.input.author,
            chapter = event.input.chapter,
            body = event.input.body,
            page = event.input.page,
            nowMs = event.input.nowMs,
        )

        FormatEvent.Reset -> onReset()
    }

    /** 上报一组元信息与正文，拼装四套引用成品。 */
    fun format(
        title: String,
        author: String,
        chapter: String,
        body: String,
        page: Int,
        nowMs: Long,
    ): FormatOut {
        recorder.recordEvent()
        if (page < 0) {
            recorder.recordFailed()
            current = FormatStage.Failed
            initialized = true
            last = blankState(nowMs)
            return last
        }
        if (isBlank(body)) {
            recorder.recordEmpty()
            current = FormatStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val titleFilled = fill(title, FALLBACK_TITLE)
        val authorFilled = fill(author, FALLBACK_AUTHOR)
        val chapterFilled = fill(chapter, FALLBACK_CHAPTER)
        val missingMeta = missingCount(title, author, chapter)
        val plain = "《$titleFilled》 $authorFilled｜章节：$chapterFilled\n$body"
        val markdown = "> $body\n>\n> ——《$titleFilled》·$authorFilled（$chapterFilled）"
        val paged = if (page > 0) {
            "$body ——《$titleFilled》$authorFilled $chapterFilled（第 $page 页）"
        } else {
            "$body ——《$titleFilled》$authorFilled $chapterFilled"
        }
        val minimal = "《$titleFilled》·$authorFilled：${flattenLine(body)}"
        if (missingMeta > 0) {
            recorder.recordDegraded()
            recorder.recordMetaMissing(missingMeta)
            current = FormatStage.Degraded
        } else {
            recorder.recordReady()
            current = FormatStage.Ready
        }
        recorder.recordFormatted()
        initialized = true
        last = FormatOut(
            plain = plain,
            markdown = markdown,
            paged = paged,
            minimal = minimal,
            charCount = plain.length,
            missingMeta = missingMeta,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前拼装只读成品。 */
    fun state(): FormatOut = last

    /** 当前宿主显式状态。 */
    fun stage(): FormatStage = if (!initialized) FormatStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): ClipfmtStats = recorder.snapshot()

    private fun onReset(): FormatOut {
        initialized = false
        current = FormatStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): FormatOut =
        FormatOut("", "", "", "", 0, 0, nowMs)

    private fun fill(raw: String, fallback: String): String =
        if (isBlank(raw)) fallback else raw

    private fun missingCount(title: String, author: String, chapter: String): Int {
        var count = 0
        if (isBlank(title)) count++
        if (isBlank(author)) count++
        if (isBlank(chapter)) count++
        return count
    }

    private fun isBlank(raw: String): Boolean {
        for (c in raw) {
            if (!isSpaceChar(c)) {
                return false
            }
        }
        return true
    }

    private fun isSpaceChar(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\r'

    private fun flattenLine(raw: String): String {
        val builder = StringBuilder(raw.length)
        for (c in raw) {
            if (c == '\n' || c == '\r' || c == '\t') {
                builder.append(' ')
            } else {
                builder.append(c)
            }
        }
        return builder.toString()
    }

    private companion object {
        const val FALLBACK_TITLE = "无题"
        const val FALLBACK_AUTHOR = "佚名"
        const val FALLBACK_CHAPTER = "未分章"
    }
}
