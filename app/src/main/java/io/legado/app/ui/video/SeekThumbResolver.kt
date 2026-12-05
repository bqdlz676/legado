package io.legado.app.ui.video

import kotlin.math.floor

/**
 * 进度条悬停缩略图定位归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 时刻换算：时刻 = 悬停相对位置 × 媒体时长（毫秒）；
 *  - 末帧区夹取：距终点小于末帧区宽度时，夹取到末帧（时刻 = 总时长），原值与夹取值
 *    同时回报，禁静默夹取；恰等于区宽不进末帧区（严格 `<` 口径）；
 *  - 网格吸附：吸附到最近采样序号，序号 = 四舍五入(时刻 / 采样间隔)，平局取上半格
 *    （half-up，固定方向，不随设备 / hash 序漂移）；
 *  - 拒绝：时长非正、位置越界、采样间隔非正、序号超上限或吸附点落在时长之外、末帧区负，
 *    一律返回 [SeekThumbState.Rejected] 并携带原因码，状态不做静默降级；
 *  - 确定性：同输入两次归约结果逐位一致；无 IO、无 clock、无随机、不依赖 hash 序，入参不改写。
 */
object SeekThumbResolver {

    /**
     * 纯函数裁决：四项入参 → 定位 / 夹取 / 拒绝快照；不碰平台 / 播放器类型，不抛业务异常。
     *
     * 校验顺序固定：时长 → 采样间隔 → 末帧区宽度 → 悬停位置；任一前置校验失败即拒绝，
     * 不再进入时刻换算与网格吸附。
     */
    fun evaluate(
        durationMs: Double,
        hoverRatio: Double,
        sampleIntervalMs: Double,
        endZoneWidthMs: Double,
    ): SeekThumbState {
        validate(durationMs, hoverRatio, sampleIntervalMs, endZoneWidthMs)?.let {
            return SeekThumbState.Rejected(it)
        }

        val rawTime = hoverRatio * durationMs

        // 末帧区：距终点小于区宽即夹取到末帧，原值留痕，不先吸附网格。
        if (durationMs - rawTime < endZoneWidthMs) {
            return SeekThumbState.Clamped(
                originalTimeMs = rawTime,
                clampedTimeMs = durationMs,
            )
        }

        val rawIndex = rawTime / sampleIntervalMs
        // 平局取上半格（half-up）：浮点残差使 0.5 上下抖动时，贴近半格即按上半格吸附。
        val sampleIndex = tieAwareSampleIndex(rawIndex)

        if (sampleIndex < 0 || sampleIndex > SeekThumbPolicy.MAX_SAMPLE_INDEX) {
            return SeekThumbState.Rejected(
                SeekThumbRejectReason.SampleIndexOutOfLimit(
                    "采样序号 $sampleIndex 超出上限 ${SeekThumbPolicy.MAX_SAMPLE_INDEX}",
                ),
            )
        }

        val snappedTimeMs = sampleIndex * sampleIntervalMs
        if (snappedTimeMs > durationMs) {
            return SeekThumbState.Rejected(
                SeekThumbRejectReason.SampleIndexOutOfLimit(
                    "吸附点 $snappedTimeMs ms 落在时长 ${durationMs} ms 之外，网格无解",
                ),
            )
        }

        return SeekThumbState.Located(
            timeMs = snappedTimeMs,
            sampleIndex = sampleIndex,
        )
    }

    /**
     * 事件归约：[state] + [event] → 新快照；[SeekThumbEvent.HoverCancel] 回到无悬停态。
     */
    fun reduce(state: SeekThumbState, event: SeekThumbEvent): SeekThumbState = when (event) {
        is SeekThumbEvent.HoverLocate -> evaluate(
            durationMs = event.durationMs,
            hoverRatio = event.hoverRatio,
            sampleIntervalMs = event.sampleIntervalMs,
            endZoneWidthMs = event.endZoneWidthMs,
        )
        SeekThumbEvent.HoverCancel -> SeekThumbState.Idle
    }

    /**
     * 顺序归约一串事件：被拒绝的事件落拒绝态，继续喂后续事件；空序列原样返回 [initial]。
     */
    fun reduceAll(
        initial: SeekThumbState,
        events: List<SeekThumbEvent>,
    ): SeekThumbState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    /** 平局吸附阈值：归一序号与半格之差小于该容差即视为平局，按上半格取号。 */
    private const val TIE_EPSILON: Double = 1e-9

    /** 半格平局向上取号：`frac ≥ 0.5 − epsilon` 进上一格，其余向下取整。 */
    private fun tieAwareSampleIndex(rawIndex: Double): Int {
        val base = floor(rawIndex)
        val fraction = rawIndex - base
        return if (fraction >= 0.5 - TIE_EPSILON) base.toInt() + 1 else base.toInt()
    }

    /**
     * 前置校验：按固定顺序逐项检查，首个失败项即返回对应原因码；全部通过返回 null。
     * 非有限值（NaN / ±Inf）并入同一条非正 / 越界分支，不另开原因码。
     */
    private fun validate(
        durationMs: Double,
        hoverRatio: Double,
        sampleIntervalMs: Double,
        endZoneWidthMs: Double,
    ): SeekThumbRejectReason? {
        if (!durationMs.isFinite() || durationMs <= 0.0) {
            return SeekThumbRejectReason.NonPositiveDuration(
                "时长 $durationMs ms 非有限或非正",
            )
        }
        if (!sampleIntervalMs.isFinite() || sampleIntervalMs <= 0.0) {
            return SeekThumbRejectReason.NonPositiveInterval(
                "采样间隔 $sampleIntervalMs ms 非有限或非正",
            )
        }
        if (!endZoneWidthMs.isFinite() || endZoneWidthMs < SeekThumbPolicy.MIN_END_ZONE_WIDTH_MS) {
            return SeekThumbRejectReason.NegativeEndZone(
                "末帧区宽度 $endZoneWidthMs ms 为负或非有限",
            )
        }
        if (!hoverRatio.isFinite() || hoverRatio < 0.0 || hoverRatio > 1.0) {
            return SeekThumbRejectReason.PositionOutOfRange(
                "悬停位置 $hoverRatio 落在 [0, 1] 之外或非有限",
            )
        }
        return null
    }
}
