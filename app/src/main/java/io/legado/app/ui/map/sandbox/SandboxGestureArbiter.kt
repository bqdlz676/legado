package io.legado.app.ui.map.sandbox

import kotlin.math.hypot

/**
 * 沙盘手势仲裁口（MAP-GESTURE-01）：纯 JVM 判定，无 Android / Compose 依赖，可直接表驱动单测。
 *
 * 职责收口：
 *  - 命中判定：壳层几何拾取给出命中标记 id，仲裁件只按通道裁决；
 *  - 四边防误触带：带内触点不触发选点 / 详情，拖动旋转与双指缩放仍放行；
 *  - 长按阈值：静置达到 [SandboxGestureThresholds.longPressMs] 且位移不超取消半径 → 详情；
 *    短按上限 [SandboxGestureThresholds.tapMaxMs] 之内为点按区间，两段之间为判定死区；
 *  - 冲突裁决：拖与点同起时点击回调胜出；
 *  - 非法输入（非正尺寸、NaN 坐标、负时长、非正指针数）回落 [SandboxGestureChannel.IGNORED]，不抛异常。
 *
 * 为什么不碰 Density：dp 到 px 的换算留在 Compose 壳层；本件只吃屏幕像素，单测喂固定数值即可断言。
 * 阈值口径参考穿越壳 350ms / 18px 的纯 JVM 判定思路，独立实现，不复用其意图盘映射。
 */

/** 仲裁出的手势通道。 */
enum class SandboxGestureChannel {
    /** 单指拖动 → 旋转相机。 */
    DRAG_ROTATE,

    /** 双指捏合 → 缩放。 */
    PINCH_ZOOM,

    /** 短按命中标记 → 选点。 */
    TAP_SELECT,

    /** 长按命中标记 → 详情卡。 */
    LONG_PRESS_DETAIL,

    /** 四边防误触区内：丢弃本次选点 / 详情意图。 */
    EDGE_GUARDED,

    /** 空地点按 / 阈值死区 / 非法采样：不产生动作。 */
    IGNORED,
}

/**
 * 仲裁阈值（屏幕像素 / 毫秒）。
 * [edgePadPx] 由壳层把 24dp 换算成像素后注入；纯 JVM 层不持有 Density。
 */
data class SandboxGestureThresholds(
    /** 四边防误触带宽度，像素。 */
    val edgePadPx: Float,
    /** 达到此时长且静置 → 长按详情。 */
    val longPressMs: Long,
    /** 短按时长上限；介于短按上限与长按阈值之间为判定死区。 */
    val tapMaxMs: Long,
    /** 长按取消半径：位移超出即作废长按，转入拖动通道。 */
    val longPressCancelPx: Float,
) {
    companion object {
        /**
         * 默认口径：长按 400ms、短按 ≤300ms（301–399ms 死区）、取消半径 18px；
         * 防误触带 24dp 的像素值由壳层换算后覆盖 [edgePadPx]，这里的 24f 仅为单测占位。
         */
        val DEFAULT: SandboxGestureThresholds = SandboxGestureThresholds(
            edgePadPx = 24f,
            longPressMs = 400L,
            tapMaxMs = 300L,
            longPressCancelPx = 18f,
        )
    }
}

/** 一次手势的原始采样（屏幕像素；dx 右正、dy 下正；elapsedMs 为按住时长）。 */
data class SandboxGestureInput(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val pointerCount: Int,
    val elapsedMs: Long,
    val dx: Float,
    val dy: Float,
    /** 壳层几何拾取命中的标记 id；null 表示点空地。 */
    val hitMarkId: String? = null,
)

/** 仲裁结果：通道 + 命中标记（选点 / 详情时携带，其余通道为 null）。 */
data class SandboxGestureDecision(
    val channel: SandboxGestureChannel,
    val markId: String?,
)

object SandboxGestureArbiter {

    /**
     * 触点是否落在四边防误触带内（距边 ≤[padPx]）。
     * 非法尺寸 / 负边宽回落 false，不抛异常。
     */
    fun inEdgeBand(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        padPx: Float,
    ): Boolean {
        if (width <= 0f || height <= 0f || padPx <= 0f) return false
        if (!x.isFinite() || !y.isFinite()) return false
        val px = x.coerceIn(0f, width)
        val py = y.coerceIn(0f, height)
        return px <= padPx || px >= width - padPx || py <= padPx || py >= height - padPx
    }

    /**
     * 仲裁入口：纯函数。
     *
     * 裁决顺序：双指 → 缩放；位移超限 → 拖动旋转；边缘带 → 防误触（只拦选点 / 详情）；
     * 静置够久 → 长按详情；短按命中 → 选点；死区 / 空地 / 非法采样 → 忽略。
     */
    fun resolve(
        input: SandboxGestureInput,
        thresholds: SandboxGestureThresholds = SandboxGestureThresholds.DEFAULT,
    ): SandboxGestureDecision {
        // 非法输入安全回落：尺寸非正、坐标 NaN、位移 NaN、指针数非正、时长为负 → 忽略，不抛。
        if (!input.x.isFinite() || !input.y.isFinite() ||
            !input.dx.isFinite() || !input.dy.isFinite() ||
            input.width <= 0f || input.height <= 0f ||
            input.pointerCount <= 0 || input.elapsedMs < 0L
        ) {
            return SandboxGestureDecision(SandboxGestureChannel.IGNORED, null)
        }

        if (input.pointerCount > 1) {
            return SandboxGestureDecision(SandboxGestureChannel.PINCH_ZOOM, null)
        }

        val distance = hypot(input.dx, input.dy)
        if (distance > thresholds.longPressCancelPx) {
            return SandboxGestureDecision(SandboxGestureChannel.DRAG_ROTATE, null)
        }

        if (inEdgeBand(input.x, input.y, input.width, input.height, thresholds.edgePadPx)) {
            // 边缘带只拦选点 / 详情；拖动 / 缩放通道在上面已先行放行。
            return SandboxGestureDecision(SandboxGestureChannel.EDGE_GUARDED, null)
        }

        if (input.elapsedMs >= thresholds.longPressMs) {
            return SandboxGestureDecision(SandboxGestureChannel.LONG_PRESS_DETAIL, input.hitMarkId)
        }

        // 短按上限与长按阈值之间为死区：两侧都不触发，避免临界时长反复横跳。
        if (input.elapsedMs > thresholds.tapMaxMs) {
            return SandboxGestureDecision(SandboxGestureChannel.IGNORED, null)
        }

        // 短按：命中标记才选点；空地忽略（空地收起卡片由壳层既有口径处理）。
        val markId = input.hitMarkId
        return if (markId != null) {
            SandboxGestureDecision(SandboxGestureChannel.TAP_SELECT, markId)
        } else {
            SandboxGestureDecision(SandboxGestureChannel.IGNORED, null)
        }
    }

    /**
     * 冲突裁决：拖与点同起时点击回调胜出。
     * 选点 > 长按详情 > 双指缩放 > 拖动旋转 > 防误触 > 忽略；同票取 [a]。
     */
    fun winner(
        a: SandboxGestureChannel,
        b: SandboxGestureChannel,
    ): SandboxGestureChannel {
        val rank = mapOf(
            SandboxGestureChannel.TAP_SELECT to 4,
            SandboxGestureChannel.LONG_PRESS_DETAIL to 3,
            SandboxGestureChannel.PINCH_ZOOM to 2,
            SandboxGestureChannel.DRAG_ROTATE to 1,
            SandboxGestureChannel.EDGE_GUARDED to 0,
            SandboxGestureChannel.IGNORED to -1,
        )
        return if ((rank[a] ?: 0) >= (rank[b] ?: 0)) a else b
    }
}
