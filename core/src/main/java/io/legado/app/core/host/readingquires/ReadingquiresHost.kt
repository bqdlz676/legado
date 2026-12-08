package io.legado.app.core.host.readingquires

/**
 * 折帖切分宿主（纯 JVM，可单测）。
 * 段落整体入帖；超长段独立成帖并标断开、落 Degraded；空段占段落位不计字数；
 * 容量非正落 Failed；空段落落 Empty；MarkBreak 越界记 INVALID。
 */
class ReadingquiresHost {

    /** 当前切分快照（不可变，外部只读）。 */
    var state: QuiresState = QuiresState(emptyList(), 0, 0)
        private set

    /** 宿主显式四态。 */
    var stage: QuiresStage = QuiresStage.Empty
        private set

    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: QuiresMark = QuiresMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingquiresStats = ReadingquiresStats.Empty
        private set

    /**
     * 事件入口：先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：容量校验、按帖切分与越界标注只此一处改内部帖序列，
     * 外部不就地拆帖，保证 Ready/Degraded/Empty/Failed 四态迁移与切分口径一致。
     */
    fun dispatch(event: QuiresEvent): QuiresState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is QuiresEvent.LoadChapter -> onLoadChapter(event.paragraphs, event.charsPerQuire)
            is QuiresEvent.MarkBreak -> onMarkBreak(event.quireIndex)
            is QuiresEvent.ChapterMissing -> onMissing(event.reason)
            QuiresEvent.Reset -> onReset()
        }
        return state
    }

    private fun onLoadChapter(paragraphs: List<QuiresParagraph>, capacity: Int) {
        if (capacity <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = QuiresStage.Failed
            reason = "charsPerQuire 非正：$capacity"
            lastMark = QuiresMark.INVALID
            state = QuiresState(emptyList(), 0, 0)
            return
        }
        if (paragraphs.isEmpty()) {
            stage = QuiresStage.Empty
            reason = null
            lastMark = QuiresMark.PLAIN
            state = QuiresState(emptyList(), 0, 0)
            return
        }

        val quires = mutableListOf<Quire>()
        var offset = 0
        var curStart = 0
        var curChars = 0
        var curParas = 0
        var overflow = 0

        fun closeQuire(index: Int) {
            quires.add(
                Quire(index, curStart, offset, curParas, curChars, brokenAcrossPage = false),
            )
        }

        for (paragraph in paragraphs) {
            val len = paragraph.text.length
            if (len == 0) {
                curParas += 1
                continue
            }
            if (len > capacity) {
                if (curParas > 0) {
                    closeQuire(quires.size)
                    curParas = 0
                    curChars = 0
                }
                quires.add(Quire(quires.size, offset, offset + len, 1, len, brokenAcrossPage = true))
                offset += len
                overflow += 1
                continue
            }
            if (curParas == 0) {
                curStart = offset
                curChars = len
                curParas = 1
            } else if (curChars + len <= capacity) {
                curChars += len
                curParas += 1
            } else {
                closeQuire(quires.size)
                curStart = offset
                curChars = len
                curParas = 1
            }
            offset += len
        }
        if (curParas > 0) {
            closeQuire(quires.size)
        }

        stats = stats.copy(overflowCount = stats.overflowCount + overflow, quireCount = quires.size)
        stage = if (overflow > 0) QuiresStage.Degraded else QuiresStage.Ready
        reason = null
        lastMark = if (overflow > 0) QuiresMark.DEGRADED else QuiresMark.PLAIN
        state = QuiresState(quires = quires, totalChars = offset, droppedParagraphs = 0)
    }

    private fun onMarkBreak(index: Int) {
        if (stage == QuiresStage.Failed || stage == QuiresStage.Empty) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = QuiresMark.INVALID
            return
        }
        val list = state.quires
        if (index < 0 || index >= list.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = QuiresMark.INVALID
            return
        }
        val rebuilt = list.mapIndexed { i, quire ->
            if (i == index) quire.copy(brokenAcrossPage = true) else quire
        }
        lastMark = QuiresMark.PLAIN
        reason = null
        state = state.copy(quires = rebuilt)
    }

    private fun onMissing(reason: String) {
        stage = QuiresStage.Failed
        this.reason = reason
        lastMark = QuiresMark.PLAIN
        state = QuiresState(emptyList(), 0, 0)
    }

    private fun onReset() {
        stage = QuiresStage.Empty
        reason = null
        lastMark = QuiresMark.PLAIN
        state = QuiresState(emptyList(), 0, 0)
    }
}
