package io.legado.app.core.text.layout.tapzone

/**
 * 点击 / 拖动分界：只按位移平方和与阈值比较，不做惯性、不做速度估计。
 *
 * 〔为什么拖动在此层丢弃意图〕拖动翻页交给手势层按方向与距离判定；本层一旦判成
 * 拖动，触点区意图即失效，避免「划字选区被误当成点右区翻页」。
 */
object Gesture {

    /** 阈值非法（≤0）时回落的默认位移阈值，单位像素。 */
    const val DEFAULT_THRESHOLD_PX: Float = 8f

    /**
     * 手势判定结果。
     *
     * @param intent 点击时保留触点区意图；拖动时归 [TapIntent.NONE]。
     * @param dragged true 为拖动（位移超阈），false 为点击。
     * @param assumed 阈值输入 ≤0、回落默认 8px 时为 true。
     */
    data class Result(
        val intent: TapIntent,
        val dragged: Boolean,
        val assumed: Boolean,
    )

    /**
     * @param intent 触点区给出的候选意图。
     * @param dx 起始到当前的水平位移；@param dy 垂直位移。
     * @param thresholdPx 点击判定阈值；≤0 判 invalid 回落 8px 并标 assumed。
     */
    fun gesture(
        intent: TapIntent,
        dx: Float,
        dy: Float,
        thresholdPx: Float,
    ): Result {
        val threshold = if (thresholdPx <= 0f) DEFAULT_THRESHOLD_PX else thresholdPx
        val assumed = thresholdPx <= 0f
        // 非有限位移不参与平方和比较：脏坐标按拖动处理，避免误发一次点击。
        val finite = dx.isFinite() && dy.isFinite()
        val displaced = !finite || dx * dx + dy * dy > threshold * threshold
        return if (displaced) {
            Result(TapIntent.NONE, dragged = true, assumed = assumed)
        } else {
            Result(intent, dragged = false, assumed = assumed)
        }
    }
}
