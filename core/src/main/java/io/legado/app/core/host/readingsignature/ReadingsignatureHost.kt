package io.legado.app.core.host.readingsignature

/**
 * 页序签名宿主显式四态；与 [SignatureStage] 同口径，供视觉层按态分流。
 */
enum class ReadingsignatureStage {
    /** 已有访问页。 */
    Ready,

    /** 本包无降级支路，保留四态对齐。 */
    Degraded,

    /** 尚无访问页。 */
    Empty,

    /** 签名数据缺失。 */
    Failed,
}

/**
 * 页序签名宿主（纯 JVM，可单测）。
 * 方向：章号 / 页偏移更大为 Forward，更小为 Backward，同位 None，无对照 Unknown；
 * 跨章：相邻两次章号不同；缓存命中：目标签名已在历史中；下标为负记 INVALID；历史不含当前页。
 */
class ReadingsignatureHost {

    /** 当前签名快照（不可变，外部只读）。 */
    var state: SignatureState = SignatureState(null, emptyList(), FlipDirection.Unknown, false, false)
        private set

    /** 宿主显式四态。 */
    var stage: ReadingsignatureStage = ReadingsignatureStage.Empty
        private set

    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SignatureMark = SignatureMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingsignatureStats = ReadingsignatureStats.Empty
        private set

    /** 此前访问过的页；当前页不在其中。 */
    private val history: MutableList<PageMark> = mutableListOf()

    /** 下一访问序号。 */
    private var seq: Int = 0

    /** 事件入口：先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SignatureEvent): SignatureState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is SignatureEvent.EnterPage -> onEnter(event.chapterIndex, event.pageOffset)
            is SignatureEvent.ReplayCached -> onReplay(event.chapterIndex, event.pageOffset)
            is SignatureEvent.SignatureMissing -> onMissing(event.reason)
            SignatureEvent.Reset -> onReset()
        }
        return state
    }

    private fun onEnter(chapterIndex: Int, pageOffset: Int) {
        if (chapterIndex < 0 || pageOffset < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SignatureMark.INVALID
            reason = "章号或页偏移为负：$chapterIndex / $pageOffset"
            return
        }
        val cached = history.any { it.chapterIndex == chapterIndex && it.pageOffset == pageOffset }
        transition(chapterIndex, pageOffset, cached)
    }

    private fun onReplay(chapterIndex: Int, pageOffset: Int) {
        if (chapterIndex < 0 || pageOffset < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SignatureMark.INVALID
            reason = "章号或页偏移为负：$chapterIndex / $pageOffset"
            return
        }
        val cached = history.any { it.chapterIndex == chapterIndex && it.pageOffset == pageOffset }
        if (!cached) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SignatureMark.INVALID
            reason = "缓存未命中：$chapterIndex / $pageOffset"
            return
        }
        transition(chapterIndex, pageOffset, cached = true)
    }

    private fun transition(chapterIndex: Int, pageOffset: Int, cached: Boolean) {
        val prev = state.current
        val direction = when {
            prev == null -> FlipDirection.Unknown
            chapterIndex > prev.chapterIndex -> FlipDirection.Forward
            chapterIndex < prev.chapterIndex -> FlipDirection.Backward
            pageOffset > prev.pageOffset -> FlipDirection.Forward
            pageOffset < prev.pageOffset -> FlipDirection.Backward
            else -> FlipDirection.None
        }
        val crossChapter = prev != null && prev.chapterIndex != chapterIndex

        var forward = stats.forwardCount
        var backward = stats.backwardCount
        var cross = stats.crossChapterCount
        var cachedCount = stats.cachedCount
        when (direction) {
            FlipDirection.Forward -> forward += 1
            FlipDirection.Backward -> backward += 1
            else -> Unit
        }
        if (crossChapter) cross += 1
        if (cached) cachedCount += 1

        if (prev != null) history.add(prev)
        val current = PageMark(chapterIndex = chapterIndex, pageOffset = pageOffset, seq = seq)
        seq += 1

        stats = stats.copy(
            forwardCount = forward,
            backwardCount = backward,
            crossChapterCount = cross,
            cachedCount = cachedCount,
        )
        stage = ReadingsignatureStage.Ready
        reason = null
        lastMark = SignatureMark.PLAIN
        state = SignatureState(current, history.toList(), direction, crossChapter, cached)
    }

    private fun onMissing(reason: String) {
        stage = ReadingsignatureStage.Failed
        this.reason = reason
        lastMark = SignatureMark.PLAIN
        state = SignatureState(null, history.toList(), FlipDirection.Unknown, false, false)
    }

    private fun onReset() {
        stage = ReadingsignatureStage.Empty
        reason = null
        lastMark = SignatureMark.PLAIN
        history.clear()
        seq = 0
        state = SignatureState(null, emptyList(), FlipDirection.Unknown, false, false)
    }
}
