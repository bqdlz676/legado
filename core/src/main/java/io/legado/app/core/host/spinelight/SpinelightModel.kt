package io.legado.app.core.host.spinelight

/**
 * 书脊光照裁决只读快照。
 *
 * @param bandStart 高光带起点（整数像素，自书脊左侧起算）
 * @param bandEnd 高光带终点（整数像素，自书脊左侧起算）
 * @param bandWidth 高光带宽度（终点减起点）
 * @param brightness 亮度 0–1000
 * @param needSecond 是否需要第二次高光补光
 * @param copyKey 呈现层取用的文案键
 * @param suggestion 对应建议；单高光就绪态为空串，不用 null 兜底
 * @param stage 裁决后的宿主显式四态
 */
data class SpinelightOutcome(
    val bandStart: Int,
    val bandEnd: Int,
    val bandWidth: Int,
    val brightness: Int,
    val needSecond: Boolean,
    val copyKey: String,
    val suggestion: String,
    val stage: SpinelightStage,
)

/**
 * 光照只读快照。
 *
 * @param angle 送检光照角度（度，0–360）
 * @param spineWidth 送检书脊宽度整数像素
 * @param outcome 高光带、亮度、补光标记与状态
 * @param reason 判定说明；就绪为空串
 */
data class SpinelightState(
    val angle: Int,
    val spineWidth: Int,
    val outcome: SpinelightOutcome,
    val reason: String,
)

/**
 * 光照事件封闭集合。
 *
 * 呈现层只把「送检一次 / 复位」翻译成这些事件；高光口径全部收口在
 * [SpinelightHost]，外部不得就地改快照。
 */
sealed interface SpinelightEvent {

    /** 按角度与书脊宽度裁决一次；nowMs 为注入时间戳，Host 不读系统钟。 */
    data class Assess(
        val angle: Int,
        val spineWidth: Int,
        val nowMs: Long,
    ) : SpinelightEvent

    /** 复位：清空光照结果；累计统计不清零。 */
    data object Reset : SpinelightEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpinelightMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpinelightStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
