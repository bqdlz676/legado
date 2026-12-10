package io.legado.app.core.host.excerpttag

/**
 * 标签建议宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径：
 * - 文本为空白：进 Empty 态，不出标签。
 * - 词典关键词命中：按标签归并，置信分 = 基准分 + 5×(同标签命中词数 - 1)，
 *   封顶 95；按置信分降序、标签名升序取至多三个。
 * - 零命中：退回两条通用兜底标签，进 Degraded 态。
 */
class ExcerpttagHost {

    private data class DictEntry(val keyword: String, val tag: String, val base: Int)

    private companion object {
        /** 零命中时的通用兜底标签；分数低于任何命中标签。 */
        val GENERIC_TAGS = listOf(TagItem("随笔摘录", 40), TagItem("未分类", 35))

        /** 同标签每多命中一个关键词的加分。 */
        const val HIT_BONUS = 5

        /** 置信分封顶值。 */
        const val SCORE_CAP = 95
    }

    private val dict = listOf(
        DictEntry("山水", "山水田园", 72),
        DictEntry("田园", "山水田园", 72),
        DictEntry("思乡", "思乡抒情", 70),
        DictEntry("抒情", "思乡抒情", 70),
        DictEntry("哲理", "哲理思辨", 68),
        DictEntry("思辨", "哲理思辨", 68),
        DictEntry("相思", "爱情相思", 70),
        DictEntry("爱情", "爱情相思", 70),
        DictEntry("边塞", "边塞征战", 74),
        DictEntry("征战", "边塞征战", 74),
        DictEntry("草木", "咏物寄怀", 66),
        DictEntry("咏物", "咏物寄怀", 66),
        DictEntry("月光", "月夜感怀", 69),
        DictEntry("夜色", "月夜感怀", 69),
    )

    private val recorder = ExcerpttagStatsRecorder()

    private var initialized = false
    private var current: TagStage = TagStage.Empty
    private var last: TagState = TagState(emptyList(), 0, 0L)

    /**
     * 事件入口：壳层只把摘录文本翻译成封闭事件，词典与打分口径收口在本宿主。
     * 先分派到建议或复位分支，便于把零命中与复位事件一并纳入观测打点。
     */
    fun accept(event: TagEvent): TagState = when (event) {
        is TagEvent.Report -> report(event.text, event.nowMs)
        TagEvent.Reset -> onReset()
    }

    /** 上报一段摘录文本，给出标签建议。 */
    fun report(text: String, nowMs: Long): TagState {
        recorder.recordEvent()
        if (text.isBlank()) {
            recorder.recordEmpty()
            current = TagStage.Empty
            initialized = true
            last = TagState(emptyList(), 0, nowMs)
            return last
        }
        val hits = LinkedHashMap<String, Int>()
        var matched = 0
        for (entry in dict) {
            if (text.contains(entry.keyword)) {
                matched++
                val prev = hits[entry.tag] ?: 0
                hits[entry.tag] = prev + 1
            }
        }
        if (matched == 0) {
            recorder.recordFallback()
            recorder.recordDegraded()
            current = TagStage.Degraded
            initialized = true
            last = TagState(GENERIC_TAGS, 0, nowMs)
            return last
        }
        val scored = hits.map { (tag, count) ->
            val base = dict.first { it.tag == tag }.base
            val score = (base + HIT_BONUS * (count - 1)).coerceAtMost(SCORE_CAP)
            TagItem(tag, score)
        }
        val ordered = scored.sortedWith(compareByDescending<TagItem> { it.score }.thenBy { it.tag })
        val top = ordered.take(3)
        recorder.recordTagged()
        recorder.recordReady()
        current = TagStage.Ready
        initialized = true
        last = TagState(top, matched, nowMs)
        return last
    }

    /** 当前建议只读结果。 */
    fun state(): TagState = last

    /** 当前宿主显式状态。 */
    fun stage(): TagStage = if (!initialized) TagStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): ExcerpttagStats = recorder.snapshot()

    private fun onReset(): TagState {
        initialized = false
        current = TagStage.Empty
        last = TagState(emptyList(), 0, 0L)
        return last
    }
}
