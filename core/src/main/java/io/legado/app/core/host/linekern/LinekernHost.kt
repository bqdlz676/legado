package io.legado.app.core.host.linekern

/**
 * 字距与标点挤压状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 全角标点压缩到原始宽度的 0.5 倍，汉字与字母保持原宽 ② 连续标点簇长度 ≥3 记 Degraded
 * ③ 压缩后宽度跌破可读下限 0.1f 记 Degraded ④ 负宽度判 Failed ⑤ savedWidth = 原始总宽 − 压缩后总宽
 * ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class LinekernHost {

    private companion object {
        const val PUNCT_RATIO = 0.5f
        const val MIN_READABLE = 0.1f
        const val CLUSTER_RUN = 3
        val PUNCT = setOf(
            '。', '、', '，', '！', '？', '；', '：',
            '「', '」', '『', '』', '（', '）', '《', '》', '〈', '〉', '【', '】',
            '—', '…', '·', '“', '”', '‘', '’',
        )
    }

    var state: KernState = KernState(emptyList(), 0f, 0f, 0f, 0L)
        private set
    var stage: LinekernStage = LinekernStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: KernMark = KernMark.PLAIN
        private set
    var stats: LinekernStats = LinekernStats.Empty
        private set

    private var entries: List<KernEntry> = emptyList()
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么标点识别、宽度压缩与长簇判定收口在本入口：压缩倍率、可读下限与连排串长只随本入口推进，
     * 外部不就地改字符宽，保证同一组字符重复挤压结论一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: LinekernEvent): KernState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LinekernEvent.Kern -> onKern(event.glyphs, event.nowMs)
            is LinekernEvent.Reset -> onReset()
        }
    }

    private fun onKern(glyphs: List<KernGlyph>, nowMs: Long): KernState {
        if (stage == LinekernStage.Failed) return reject()
        for (glyph in glyphs) {
            if (!glyph.width.isFinite()) {
                fail("字符宽度为非有限：char=${glyph.char}, width=${glyph.width}")
                return publish(nowMs)
            }
            if (glyph.width < 0f) {
                fail("字符宽度为负：char=${glyph.char}, width=${glyph.width}")
                return publish(nowMs)
            }
        }
        if (glyphs.isEmpty()) {
            entries = emptyList()
            degraded = false
            stage = LinekernStage.Empty
            lastMark = KernMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val assessed = glyphs.mapIndexed { index, glyph ->
            val squeezed = PUNCT.contains(glyph.char)
            val compressed = if (squeezed) glyph.width * PUNCT_RATIO else glyph.width
            KernEntry(index, glyph.char, glyph.width, compressed, squeezed)
        }
        val maxRun = maxPunctRun(assessed)
        val belowFloor = assessed.any { it.squeezed && it.compressedWidth < MIN_READABLE }
        val cluster = maxRun >= CLUSTER_RUN
        entries = assessed
        degraded = cluster || belowFloor
        val squeezedCount = assessed.count { it.squeezed }
        lastMark = when {
            cluster -> KernMark.CLUSTER
            squeezedCount > 0 -> KernMark.SQUEEZED
            else -> KernMark.PLAIN
        }
        stats = stats.copy(
            squeezedGlyphs = stats.squeezedGlyphs + squeezedCount,
            clusterBatches = stats.clusterBatches + if (cluster) 1 else 0,
            successCount = stats.successCount + 1,
        )
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): KernState {
        entries = emptyList()
        degraded = false
        reason = ""
        stage = LinekernStage.Empty
        lastMark = KernMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == LinekernStage.Failed) return
        stage = when {
            entries.isEmpty() -> LinekernStage.Empty
            degraded -> LinekernStage.Degraded
            else -> LinekernStage.Ready
        }
    }

    /** 统计连续被压缩标点的最长串长度。 */
    private fun maxPunctRun(rows: List<KernEntry>): Int {
        var best = 0
        var cur = 0
        for (row in rows) {
            cur = if (row.squeezed) cur + 1 else 0
            if (cur > best) best = cur
        }
        return best
    }

    private fun reject(): KernState {
        lastMark = KernMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = LinekernStage.Failed
        lastMark = KernMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): KernState {
        val totalOriginal = entries.sumOf { it.originalWidth.toDouble() }.toFloat()
        val totalCompressed = entries.sumOf { it.compressedWidth.toDouble() }.toFloat()
        val saved = totalOriginal - totalCompressed
        state = KernState(entries, totalOriginal, totalCompressed, saved, nowMs)
        return state
    }
}
