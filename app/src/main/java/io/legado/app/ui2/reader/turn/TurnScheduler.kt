package io.legado.app.ui2.reader.turn

import io.legado.app.ui.components.ComponentPalette
import kotlin.math.abs

/**
 * 翻页调度：把「想去第 to 页」的裸意图裁决成 [TurnRequest]，负责越界夹取、动画档位与连点合并。
 *
 * 分层理由：裁决规则集中在本类，手势层只给页号、渲染层只消费请求；
 * 动画档位不读皮肤 reduced 状态（reduced 由渲染层把时长归 0），本类只判「该不该播过渡」。
 */
class TurnScheduler {

    /**
     * 生成一次翻页请求。
     *
     * - 页号越界一律夹回 [0, total-1]；[total] ≤0 时两号都落 0，不抛异常。
     * - 仅相邻页（页号差 ≤1）且真的换页才播过渡；跳章 / 原地翻页 [animated]=false、时长 0。
     * - 方向由页号差派生 [TurnDirection]；请求瞬间进度记 0f（起手），渲染层推进后回填。
     */
    fun request(to: Int, current: Int, total: Int): TurnRequest {
        val lastIndex = (total - 1).coerceAtLeast(0)
        val safeFrom = current.coerceIn(0, lastIndex)
        val safeTo = to.coerceIn(0, lastIndex)
        val adjacent = abs(safeTo - safeFrom) <= 1
        val animated = adjacent && safeTo != safeFrom
        val direction = TurnDirection.of(safeTo - safeFrom)
        return TurnRequest(
            from = safeFrom,
            to = safeTo,
            animated = animated,
            durationMs = if (animated) TURN_DURATION_MS else 0,
            direction = direction,
            progress = 0f,
        )
    }

    /**
     * 合并连点翻页：快速连发的请求只留最后一次，前序请求丢弃，
     * 避免翻页动画叠套、页码来回回弹；空列表返回 null（上层据此不发起翻页）。
     */
    fun coalesce(list: List<TurnRequest>): TurnRequest? {
        if (list.isEmpty()) return null
        return list.last()
    }

    companion object {

        /** 相邻翻页过渡时长（ms）；跳章瞬时切换，不取此值。单源 [ComponentPalette.DURATION_TURN]（400ms）。 */
        const val TURN_DURATION_MS: Int = ComponentPalette.DURATION_TURN
    }
}
