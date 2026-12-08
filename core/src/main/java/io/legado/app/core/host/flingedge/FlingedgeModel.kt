package io.legado.app.core.host.flingedge

/**
 * 滚动边界判定模型（纯 JVM 纯数据，不持有 View / 平台类型）。
 *
 * 口径：由内容总高、视口高、当前偏移与速度判定触顶 / 触底、可滚动余量与越界
 * 回弹距离。全部整数运算，中间量走 Long 防溢出；偏移越界不截断原值，只在
 * 余量与回弹字段上分别记账。
 *
 * 数学约定：
 * - 可滚动高度 scrollable = max(0, contentHeight - viewportHeight)；
 * - 触顶 offset ≤ 0，触底 offset ≥ scrollable；
 * - 余量 = max(0, 对应方向偏移)；越界量 = 偏移越过边界的绝对值；
 * - 回弹距离 = 顶部越界量 + 底部越界量。
 */

/** 边界参数契约；上限保护非法输入，避免 Long 中间量在除法与乘法外溢出。 */
data class EdgeSpec(
    val contentHeight: Long,
    val viewportHeight: Long,
    val offsetPx: Long,
) {

    companion object {
        /** 内容高度上限：超出视为非法输入。 */
        const val MAX_CONTENT: Long = 100_000_000L

        /** 视口高度上限：超出视为非法输入。 */
        const val MAX_VIEWPORT: Long = 100_000_000L

        /** 偏移绝对值上限：超出视为非法输入。 */
        const val MAX_OFFSET: Long = 100_000_000L

        /** 速度绝对值上限：超出视为非法输入。 */
        const val MAX_VELOCITY: Int = 1_000_000
    }
}

/**
 * 一次边界判定的只读快照（不可变，外部只读）。
 *
 * @property contentHeight 内容总高（px）。
 * @property viewportHeight 视口高（px）。
 * @property offsetPx 当前偏移（带符号，px）。
 * @property velocityPxS 当前速度（带符号，px/s）。
 * @property scrollablePx 可滚动高度（px，非负）。
 * @property atTop 是否触顶。
 * @property atBottom 是否触底。
 * @property remainingTop 距顶部余量（px，非负）。
 * @property remainingBottom 距底部余量（px，非负）。
 * @property topOvershoot 顶部越界量（px，非负）。
 * @property bottomOvershoot 底部越界量（px，非负）。
 * @property reboundPx 越界回弹距离（px，非负）。
 * @property direction 速度方向：1 正向 / -1 反向 / 0 静止。
 * @property nowMs 判定时刻（外部入参，本层不读系统钟）。
 */
data class EdgeSnapshot(
    val contentHeight: Long,
    val viewportHeight: Long,
    val offsetPx: Long,
    val velocityPxS: Int,
    val scrollablePx: Long,
    val atTop: Boolean,
    val atBottom: Boolean,
    val remainingTop: Long,
    val remainingBottom: Long,
    val topOvershoot: Long,
    val bottomOvershoot: Long,
    val reboundPx: Long,
    val direction: Int,
    val nowMs: Long,
) {

    companion object {
        /** 空基线：未判定，全部归零。 */
        val Empty: EdgeSnapshot = EdgeSnapshot(
            contentHeight = 0L,
            viewportHeight = 0L,
            offsetPx = 0L,
            velocityPxS = 0,
            scrollablePx = 0L,
            atTop = false,
            atBottom = false,
            remainingTop = 0L,
            remainingBottom = 0L,
            topOvershoot = 0L,
            bottomOvershoot = 0L,
            reboundPx = 0L,
            direction = 0,
            nowMs = 0L,
        )
    }
}

/** 最近一次事件的处置标记。 */
enum class EdgeMark {
    /** 常规判定，未碰边界。 */
    PLAIN,

    /** 命中边界或存在越界回弹。 */
    EDGE_HIT,

    /** 事件被拒（尺寸 / 偏移 / 速度非法）。 */
    REJECTED,
}

/** 宿主显式四态封闭集合。 */
sealed interface EdgeHostState {

    /** 输入合法且可滚动。 */
    data class Ready(val snapshot: EdgeSnapshot) : EdgeHostState

    /** 内容不足一屏不可滚动，或曾命中边界。 */
    data class Degraded(val snapshot: EdgeSnapshot, val reason: String) : EdgeHostState

    /** 尚未完成一次判定。 */
    data class Empty(val snapshot: EdgeSnapshot) : EdgeHostState

    /** 收到非法输入，终端语义。 */
    data class Failed(val snapshot: EdgeSnapshot, val reason: String) : EdgeHostState
}

/** 边界判定事件封闭集合；迁移规则收口在 [FlingedgeHost]。 */
sealed interface EdgeEvent {

    /** 提交一次边界判定。 */
    data class Assess(
        val contentHeight: Long,
        val viewportHeight: Long,
        val offsetPx: Long,
        val velocityPxS: Int,
        val nowMs: Long,
    ) : EdgeEvent

    /** 全量复位：回到未判定基线；累计统计不清零。 */
    data object Reset : EdgeEvent
}
