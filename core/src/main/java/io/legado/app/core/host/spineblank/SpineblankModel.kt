package io.legado.app.core.host.spineblank

/**
 * 空态裁决结果只读快照。
 *
 * @param copyKey 呈现层取用的文案键；空架 / 窄屏 / 半径非法 / 就绪各一键
 * @param suggestion 对应建议文案；就绪态为空串，不用 null 兜底
 * @param stage 裁决后的宿主显式四态
 */
data class SpineblankOutcome(
    val copyKey: String,
    val suggestion: String,
    val stage: SpineblankStage,
)

/**
 * 空态裁决只读快照。
 *
 * @param bookCount 送检书序本数
 * @param screenWidth 送检屏宽整数像素
 * @param radius 送检弧半径整数像素
 * @param outcome 文案键、建议与状态
 * @param reason 判定说明；就绪为空串
 */
data class SpineblankState(
    val bookCount: Int,
    val screenWidth: Int,
    val radius: Int,
    val outcome: SpineblankOutcome,
    val reason: String,
)

/**
 * 空态裁决事件封闭集合。
 *
 * 呈现层只把「送检一次 / 复位」翻译成这些事件；文案键与建议口径
 * 全部收口在 [SpineblankHost]，外部不得就地改快照。
 */
sealed interface SpineblankEvent {

    /** 按三项条件裁决一次；nowMs 为注入的时间戳，Host 不读系统钟。 */
    data class Assess(
        val bookCount: Int,
        val screenWidth: Int,
        val radius: Int,
        val nowMs: Long,
    ) : SpineblankEvent

    /** 复位：清空裁决结果；累计统计不清零。 */
    data object Reset : SpineblankEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpineblankMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpineblankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
