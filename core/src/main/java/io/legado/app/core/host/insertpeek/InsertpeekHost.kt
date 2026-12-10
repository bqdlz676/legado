package io.legado.app.core.host.insertpeek

/**
 * 露出角热区宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 伸出量 / 角高为负、最小可点宽高非正：进 Failed 态，不做命中推算。
 * - 伸出量为 0：进 Empty 态，没有可露出的角。
 * - 触点坐标为负：夹紧到原点，进 Degraded 态。
 * - 命中 = 触点落在 [0, regionW) × [0, regionH) 矩形内。
 * - 区域宽或高低于最小可点尺寸：标记需要放大热区。
 */
class InsertpeekHost {

    private val recorder = InsertpeekStatsRecorder()

    private var initialized = false
    private var current: PeekStage = PeekStage.Empty
    private var last: PeekOut = blankState(0L)

    /** 投递一个露出角探测事件，返回热区结果。 */
    fun accept(event: PeekEvent): PeekOut = when (event) {
        is PeekEvent.Probe -> probe(
            protrude = event.protrude,
            cornerHeight = event.cornerHeight,
            tapX = event.tapX,
            tapY = event.tapY,
            minTapW = event.minTapW,
            minTapH = event.minTapH,
            nowMs = event.nowMs,
        )

        PeekEvent.Reset -> onReset()
    }

    /** 上报伸出量、角高与触点，返回可点区域与命中判定。 */
    fun probe(
        protrude: Int,
        cornerHeight: Int,
        tapX: Int,
        tapY: Int,
        minTapW: Int,
        minTapH: Int,
        nowMs: Long,
    ): PeekOut {
        recorder.recordEvent()
        if (protrude < 0 || cornerHeight < 0 || minTapW <= 0 || minTapH <= 0) {
            recorder.recordFailed()
            current = PeekStage.Failed
            initialized = true
            last = blankState(nowMs)
            return last
        }
        if (protrude == 0) {
            recorder.recordEmpty()
            current = PeekStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        var clampedX = tapX
        var clampedY = tapY
        val rawNegative = tapX < 0 || tapY < 0
        if (clampedX < 0) {
            clampedX = 0
        }
        if (clampedY < 0) {
            clampedY = 0
        }
        val regionW = protrude
        val regionH = cornerHeight
        val hit = clampedX >= 0 && clampedX < regionW && clampedY >= 0 && clampedY < regionH
        val needEnlarge = regionW < minTapW || regionH < minTapH
        // 负坐标夹紧到原点的命中不算真实命中：降级支路不计 hit。
        if (hit && !needEnlarge && !rawNegative) {
            recorder.recordHit()
        }
        if (needEnlarge) {
            recorder.recordEnlarge()
        }
        when {
            rawNegative -> {
                recorder.recordDegraded()
                current = PeekStage.Degraded
            }
            !needEnlarge -> {
                recorder.recordReady()
                current = PeekStage.Ready
            }
            else -> current = PeekStage.Ready
        }
        initialized = true
        last = PeekOut(
            regionW = regionW,
            regionH = regionH,
            hit = hit,
            needEnlarge = needEnlarge,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前热区只读结果。 */
    fun state(): PeekOut = last

    /** 当前宿主显式状态。 */
    fun stage(): PeekStage = if (!initialized) PeekStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): InsertpeekStats = recorder.snapshot()

    private fun onReset(): PeekOut {
        initialized = false
        current = PeekStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): PeekOut =
        PeekOut(0, 0, false, false, nowMs)
}
