package io.legado.app.core.emptystate

/**
 * 信号 → [EmptyState] 的纯判定器。为什么优先级写死在函数里：同屏多信号并存时（如断网同时
 * 列表为空），必须由失败态先出面，避免先画空态把真正的网络问题藏掉；优先级为
 * 失败 > 加载 > 空 > 就绪，顺序即契约，改顺序要同步改单测。
 */
object StateClassifier {

    /** 单帧耗时越过该值（毫秒）判为掉线；33ms 对应不足每秒 30 帧。 */
    const val FRAME_DROP_THRESHOLD_MS: Int = 33

    /**
     * 按固定优先级归类；任一非法或越界输入（负命中数、负帧耗时）都夹取到安全侧，不抛异常。
     */
    fun classify(signals: StateSignals): EmptyState {
        with(signals) {
            // 失败组：权限 > 链路 > 画质 > 消歧，先处置硬阻塞。
            if (!permissionGranted) return EmptyState.PermissionDenied
            if (!hasNetwork) return EmptyState.NetworkDown
            if (frameDurationMs > FRAME_DROP_THRESHOLD_MS) return EmptyState.FrameDropped
            if (candidateCount > 1) return EmptyState.DisambiguationFailed

            // 加载优先于空态：回灌途中不抢画空态文案。
            if (loading) return EmptyState.Loading

            // 空组：年份缺失误导性最弱，排在检索无果与无数据之前提示。
            if (!parsedYear) return EmptyState.YearMissing
            if (hitCount <= 0) {
                return if (hasQuery) EmptyState.SearchNoResult else EmptyState.NoData
            }
            if (candidateCount == 0) return EmptyState.NoData
            if (!hasContent) return EmptyState.NoData

            return EmptyState.Ready
        }
    }
}
