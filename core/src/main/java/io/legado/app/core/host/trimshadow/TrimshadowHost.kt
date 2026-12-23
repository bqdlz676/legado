package io.legado.app.core.host.trimshadow

/**
 * 投影宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 裁边宽或层数为负：进 Failed 态，记非法输入。
 * - 层数为 0：进 Empty 态，记零层，层列表为空。
 * - 层数超过上限：进 Degraded 态，按上限夹取层数，记层数越界。
 * - 以上均未命中：进 Ready 态，逐层算偏移并判定是否需要二次描边。
 */
class TrimshadowHost {

    private val recorder = TrimshadowStatsRecorder()

    private var initialized = false
    private var current: TrimShadowStage = TrimShadowStage.Empty
    private var last: TrimShadowOut = blankState(0L)

    /** 投递一个投影探测事件，返回分层阴影结果。 */
    fun accept(event: TrimShadowEvent): TrimShadowOut = when (event) {
        is TrimShadowEvent.Probe -> probe(
            trim = event.trim,
            layers = event.layers,
            nowMs = event.nowMs,
        )

        TrimShadowEvent.Reset -> onReset()
    }

    /** 上报裁边宽与层数，返回各层偏移、总投影宽与描边标志。 */
    fun probe(
        trim: Int,
        layers: Int,
        nowMs: Long,
    ): TrimShadowOut {
        recorder.recordEvent()
        if (trim < 0 || layers < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = TrimShadowStage.Failed
            initialized = true
            last = TrimShadowOut(emptyList(), 0, false, REASON_NEGATIVE, nowMs)
            return last
        }
        if (layers == 0) {
            recorder.recordEmpty()
            recorder.recordNoLayer()
            current = TrimShadowStage.Empty
            initialized = true
            last = TrimShadowOut(emptyList(), 0, false, REASON_NO_LAYER, nowMs)
            return last
        }
        val overflow = layers > MAX_LAYERS
        val clamped = if (overflow) MAX_LAYERS else layers
        val built = buildLayers(trim, clamped)
        val totalProjection = trim * clamped + trim
        val strokeNeeded = trim >= STROKE_TRIM || clamped >= STROKE_LAYERS
        if (strokeNeeded) {
            recorder.recordStroked()
        }
        if (overflow) {
            recorder.recordDegraded()
            recorder.recordLayerOverflow()
            current = TrimShadowStage.Degraded
            initialized = true
            last = TrimShadowOut(built, totalProjection, strokeNeeded, REASON_OVERFLOW, nowMs)
            return last
        }
        recorder.recordReady()
        current = TrimShadowStage.Ready
        initialized = true
        last = TrimShadowOut(built, totalProjection, strokeNeeded, REASON_OK, nowMs)
        return last
    }

    /** 当前投影只读结果。 */
    fun state(): TrimShadowOut = last

    /** 当前宿主显式状态。 */
    fun stage(): TrimShadowStage = if (!initialized) TrimShadowStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): TrimshadowStats = recorder.snapshot()

    private fun onReset(): TrimShadowOut {
        initialized = false
        current = TrimShadowStage.Empty
        last = blankState(0L)
        return last
    }

    private fun buildLayers(trim: Int, count: Int): List<ShadowLayer> {
        val out = ArrayList<ShadowLayer>(count)
        var index = 1
        while (index <= count) {
            val offset = trim * index
            out.add(ShadowLayer(index, offset, offset, trim))
            index++
        }
        return out
    }

    private fun blankState(nowMs: Long): TrimShadowOut =
        TrimShadowOut(emptyList(), 0, false, REASON_OK, nowMs)

    private companion object {
        const val MAX_LAYERS = 8
        const val STROKE_TRIM = 12
        const val STROKE_LAYERS = 5

        const val REASON_OK = "ok"
        const val REASON_OVERFLOW = "layerOverflow"
        const val REASON_NO_LAYER = "noLayer"
        const val REASON_NEGATIVE = "negative"
    }
}
