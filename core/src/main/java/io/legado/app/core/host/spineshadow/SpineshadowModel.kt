package io.legado.app.core.host.spineshadow

/**
 * 书脊矩形只读快照（纯整数像素）。
 *
 * @param x 矩形左上 x
 * @param y 矩形左上 y
 * @param width 矩形宽；合法 >=1
 * @param height 矩形高；合法 >=1
 */
data class SpineshadowRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * 投影结果只读快照。
 *
 * @param offsetX 投影水平偏移整数像素；光源在左投影落右为正，反之为负
 * @param offsetY 投影竖直偏移整数像素；向下为正
 * @param length 投影长度整数像素；越界截断后不下探 0
 * @param clipped 投影是否曾被屏界截断
 */
data class SpineshadowOutcome(
    val offsetX: Int,
    val offsetY: Int,
    val length: Int,
    val clipped: Boolean,
)

/**
 * 投影排布只读快照。
 *
 * @param rect 参与投影的书脊矩形
 * @param outcome 偏移与长度结果
 * @param reason 判定说明；正常通过为空串，不用 null 兜底
 */
data class SpineshadowState(
    val rect: SpineshadowRect,
    val outcome: SpineshadowOutcome,
    val reason: String,
)

/**
 * 投影事件封闭集合。
 *
 * 呈现层只把「投一次影 / 复位」翻译成这些事件；偏移、长度与截断
 * 口径全部收口在 [SpineshadowHost]，外部不得就地改快照。
 */
sealed interface SpineshadowEvent {

    /** 按矩形与光源方向计算一次投影；nowMs 为注入的时间戳，Host 不读系统钟。 */
    data class Cast(
        val rect: SpineshadowRect,
        val lightFromLeft: Boolean,
        val screenWidth: Int,
        val screenHeight: Int,
        val nowMs: Long,
    ) : SpineshadowEvent

    /** 复位：清空投影结果；累计统计不清零。 */
    data object Reset : SpineshadowEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpineshadowMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpineshadowStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
