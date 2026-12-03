package io.legado.app.ui.video

import kotlin.math.abs

/**
 * 播放区手势分区与亮度 / 音量调节的纯函数裁决器（不接播放器实例、不碰 Activity / Window / 平台类型）。
 *
 * 〔为什么需要本文件〕所有「落点 × 滑动幅度 × 基线值 → 通道与目标值」的裁决收口在 [evaluate]：起点
 * 左半屏判亮度、右半屏判音量；纵向位移超过最小纵滑距离才认；横向位移超过纵向时不认；目标值按增量累加
 * 后夹取 0..1；屏宽非正、落点越界、非有限值显式拒绝；同一输入多次裁决结果一致（幂等、确定序）。
 * 接线层只翻译事件与执行 [GestureZoneAction]，不得自改通道或调节量。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一事件多次 [evaluate] 必得同一 [GestureZoneResult]，
 * 结果不依赖任何集合遍历序。非法输入不抛异常，返回 [GestureZoneState.Rejected]。
 */
object GestureZoneMachine {

    /**
     * 纯函数裁决：一次竖滑手势 → 分区状态 + 应执行动作。
     *
     * 裁决顺序固定：有限校验 → 屏幕尺寸校验 → 落点越界校验 → 横向主导判定 → 短距竖滑判定 → 通道归属 →
     * 增量累加与夹取；非法输入返回 [GestureZoneState.Rejected]，本函数不抛任何异常。
     */
    fun evaluate(event: GestureZoneEvent.SwipeGesture): GestureZoneResult {
        val fault = validate(event)
        if (fault != null) {
            val state = GestureZoneState.Rejected(fault)
            return GestureZoneResult(state, GestureZoneAction.Rejected(fault))
        }

        val dx = event.end.x - event.start.x
        val dy = event.start.y - event.end.y

        if (abs(dx) > abs(dy)) {
            val reason = UnrecognizedReason.HorizontalDominant(horizontalDx = dx, verticalDy = dy)
            return keepUnrecognized(reason)
        }
        if (abs(dy) <= GestureZonePolicy.MIN_VERTICAL_SWIPE_PX) {
            val reason = UnrecognizedReason.ShortVerticalSwipe(
                verticalDy = dy,
                minThresholdPx = GestureZonePolicy.MIN_VERTICAL_SWIPE_PX,
            )
            return keepUnrecognized(reason)
        }

        val channel = channelOf(event.start.x, event.screenWidth)
        val delta = dy * GestureZonePolicy.INCREMENT_PER_PIXEL
        val rawTarget = event.baseline + delta
        if (!rawTarget.isFinite()) {
            val reason = GestureRejectReason.NonFiniteValue("累加后的目标值非有限：$rawTarget")
            val state = GestureZoneState.Rejected(reason)
            return GestureZoneResult(state, GestureZoneAction.Rejected(reason))
        }
        val target = rawTarget.coerceIn(GestureZonePolicy.VALUE_MIN, GestureZonePolicy.VALUE_MAX)
        val state = GestureZoneState.Adjusted(channel = channel, targetValue = target, delta = delta)
        return GestureZoneResult(state, GestureZoneAction.ApplyAdjustment(channel, target))
    }

    /** 入口校验：有限性 → 屏幕尺寸 → 落点越界；任一不通过返回对应拒绝原因，全部通过返回 null。 */
    private fun validate(event: GestureZoneEvent.SwipeGesture): GestureRejectReason? {
        if (!event.start.isFinite || !event.end.isFinite) {
            return GestureRejectReason.NonFiniteValue(
                "落点坐标含 NaN / ±Inf：start=${event.start}, end=${event.end}",
            )
        }
        if (!event.screenWidth.isFinite() || !event.screenHeight.isFinite() || !event.baseline.isFinite()) {
            return GestureRejectReason.NonFiniteValue(
                "屏宽 / 屏高 / 基线值含 NaN / ±Inf：w=${event.screenWidth}, h=${event.screenHeight}, baseline=${event.baseline}",
            )
        }
        if (event.screenWidth <= 0.0 || event.screenHeight <= 0.0) {
            return GestureRejectReason.NonPositiveScreenSize(
                "屏幕尺寸非正：宽=${event.screenWidth}, 高=${event.screenHeight}",
            )
        }
        val outOfBounds = listOf(event.start, event.end).firstOrNull { point ->
            point.x < 0.0 || point.x > event.screenWidth || point.y < 0.0 || point.y > event.screenHeight
        }
        if (outOfBounds != null) {
            return GestureRejectReason.PointOutOfBounds(
                "落点越界：point=$outOfBounds, 屏宽=${event.screenWidth}, 屏高=${event.screenHeight}",
            )
        }
        return null
    }

    /**
     * 起点横坐标归属通道：左半屏 [0, 屏宽/2) 为亮度，右半屏 [屏宽/2, 屏宽] 为音量；
     * 恰好落在中分线上的起点归右半屏（音量），分界口径写死在本函数，不随调用方改动。
     */
    private fun channelOf(startX: Double, screenWidth: Double): GestureChannel {
        return if (startX < screenWidth / 2.0) GestureChannel.BRIGHTNESS else GestureChannel.VOLUME
    }

    /** 未识别结果：状态为未识别，动作保持，不产生调节量。 */
    private fun keepUnrecognized(reason: UnrecognizedReason): GestureZoneResult {
        val state = GestureZoneState.Unrecognized(reason)
        return GestureZoneResult(state, GestureZoneAction.Keep)
    }
}
