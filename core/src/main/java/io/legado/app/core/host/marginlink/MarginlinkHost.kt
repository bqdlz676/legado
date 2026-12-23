package io.legado.app.core.host.marginlink

import kotlin.math.abs

/**
 * 引线布线宿主：锚点与注文本位置 → 两段折线折点坐标、长度、是否避让再折一次。
 * 为什么用正交折线：页边批注引线沿注框边缘走，斜线段会和相邻注文框打架；
 * 适用条件：纯整数曼哈顿长度，不做 IO，不取系统时钟。
 */
class MarginlinkHost {

    /**
     * 主入口：入参闸 → 算附着点与折点 → 判重合/避让/超长。
     * 二阶影响：折点坐标被绘制层拿去描线，长度被统计层拿去判拥挤，
     * 故折点一律落在注框边线上，长度不做四舍五入。
     */
    fun route(input: MarginlinkInput): MarginlinkResult {
        if (input.noteW < 0 || input.noteH < 0) {
            return MarginlinkResult.Failed(
                code = MarginlinkKey.CODE_NEGATIVE,
                reasonKey = MarginlinkKey.KEY_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.side != MarginlinkKey.SIDE_RIGHT && input.side != MarginlinkKey.SIDE_LEFT) {
            return MarginlinkResult.Failed(
                code = MarginlinkKey.CODE_BAD_SIDE,
                reasonKey = MarginlinkKey.KEY_BAD_SIDE,
                nowMs = input.nowMs
            )
        }
        if (input.noteW == 0 || input.noteH == 0) {
            return MarginlinkResult.Failed(
                code = MarginlinkKey.CODE_SIZE_ZERO,
                reasonKey = MarginlinkKey.KEY_SIZE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.blockedH < 0 || input.blockedY < -1) {
            return MarginlinkResult.Failed(
                code = MarginlinkKey.CODE_BLOCKED_INVALID,
                reasonKey = MarginlinkKey.KEY_BLOCKED_INVALID,
                nowMs = input.nowMs
            )
        }

        val attachX = if (input.side == MarginlinkKey.SIDE_RIGHT) {
            input.noteX
        } else {
            input.noteX + input.noteW
        }
        val attachY = input.noteY + input.noteH / 2
        val elbowX = attachX
        val elbowY = input.anchorY

        if (input.anchorX == attachX && input.anchorY == attachY) {
            return MarginlinkResult.Empty(
                reasonKey = MarginlinkKey.KEY_COINCIDENT,
                nowMs = input.nowMs
            )
        }

        val length = abs(attachX - input.anchorX) + abs(attachY - input.anchorY)
        val blocked = input.blockedY >= 0 && input.blockedH > 0 &&
            input.anchorY >= input.blockedY && input.anchorY < input.blockedY + input.blockedH
        val needsDetour = blocked

        if (length > MarginlinkKey.LONG_LINK) {
            return MarginlinkResult.Degraded(
                elbowX = elbowX,
                elbowY = elbowY,
                attachX = attachX,
                attachY = attachY,
                length = length,
                reasonKey = MarginlinkKey.KEY_TOO_LONG,
                nowMs = input.nowMs
            )
        }

        val segmentCount = if (needsDetour) 3 else 2
        val detourX: Int
        val detourY: Int
        if (needsDetour) {
            detourX = input.anchorX
            detourY = input.blockedY + input.blockedH + MarginlinkKey.DETOUR_GAP
        } else {
            detourX = 0
            detourY = 0
        }
        return MarginlinkResult.Ready(
            elbowX = elbowX,
            elbowY = elbowY,
            attachX = attachX,
            attachY = attachY,
            length = length,
            segmentCount = segmentCount,
            needsDetour = needsDetour,
            detourX = detourX,
            detourY = detourY,
            nowMs = input.nowMs
        )
    }

    /** 引线长度口径：四态中 Failed/Empty 记 0，Degraded/Ready 给实测长度。 */
    fun lengthOf(result: MarginlinkResult): Int = when (result) {
        is MarginlinkResult.Ready -> result.length
        is MarginlinkResult.Degraded -> result.length
        is MarginlinkResult.Empty -> 0
        is MarginlinkResult.Failed -> 0
    }

    /** 是否需要避让再折一次：仅 Ready 且被挡带压住时为真，其余状态不折。 */
    fun detourOf(result: MarginlinkResult): Boolean = when (result) {
        is MarginlinkResult.Ready -> result.needsDetour
        is MarginlinkResult.Degraded -> false
        is MarginlinkResult.Empty -> false
        is MarginlinkResult.Failed -> false
    }
}
