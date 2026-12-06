package io.legado.app.core.host.readstats.session

/**
 * 阅读会话分段器：为什么需要它——一串翻页事件混着停顿、跳章与连续阅读，不先切段，
 * 速度均值会把挂钟空档算进阅读速率、把跳章算成跳读；本件只做纯规则切分，不出视图、不读时钟。
 *
 * 切分口径：
 * - 相邻事件章号不同 → 章节切换边界，新开段标 [SegmentKind.ChapterSwitch]；
 * - 章号相同但间隔 > [pauseThresholdMs] → 停顿边界，新开段标 [SegmentKind.Paused]；
 * - 其余相邻事件并入当前段，段性质为 [SegmentKind.Continuous]；
 * - 间隔恰好等于阈值不算停顿（阈值是闭上限），与「踩到阈值仍算连续」的判据对齐。
 *
 * 纯度：时刻全部来自事件入参，不调系统钟、不碰 IO、不打日志、不引随机；
 * 倒序时间在出段时净时长归 0，不产生负时长。
 */
object SessionSegmenter {

    /**
     * 把事件流切成会话段列表。
     *
     * @param events 阅读事件；按到达顺序传入，内部不重排（重排由上层负责）。
     * @param pauseThresholdMs 停顿阈值（毫秒）；非正按 0 处理，即任意正间隔都断开。
     * @return 按段序升序的不可变段列表；空事件流返空列表，不返 null。
     */
    fun segment(events: List<ReadEvent>, pauseThresholdMs: Long): List<ReadingSegment> {
        if (events.isEmpty()) return emptyList()
        val threshold = pauseThresholdMs.coerceAtLeast(0L)
        val segments = mutableListOf<ReadingSegment>()

        var startEvent = events.first()
        var lastEvent = events.first()
        var chapter = events.first().chapterIndex
        var chars = 0
        var order = 0

        fun emit(kind: SegmentKind) {
            val net = (lastEvent.atMs - startEvent.atMs).coerceAtLeast(0L)
            segments.add(
                ReadingSegment(
                    order = order++,
                    startMs = startEvent.atMs,
                    endMs = lastEvent.atMs,
                    netMs = net,
                    charsRead = chars,
                    chapterIndex = chapter,
                    kind = kind,
                ),
            )
        }

        for (index in 1 until events.size) {
            val event = events[index]
            val chapterChanged = event.chapterIndex != chapter
            val gap = event.atMs - lastEvent.atMs

            if (chapterChanged || gap > threshold) {
                emit(SegmentKind.Continuous)
                startEvent = event
                chapter = event.chapterIndex
                chars = 0
            } else {
                val forward = event.positionChars - lastEvent.positionChars
                if (forward > 0) chars += forward
            }
            lastEvent = event
        }
        emit(SegmentKind.Continuous)
        return segments
    }
}
