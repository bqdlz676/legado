package io.legado.app.core.host.spineblank2

/**
 * 书脊空态裁决只读快照。
 *
 * @param copyKey 呈现层取用的文案键；书名空 / 书脊窄 / 字号大 / 就绪各一键
 * @param suggestion 对应建议文案；就绪态为空串，不用 null 兜底
 * @param titleLength 送检书名去空白后的字数
 * @param spineWidth 送检书脊宽度整数像素
 * @param fontSize 送检字号整数像素
 * @param stage 裁决后的宿主显式四态
 */
data class Spineblank2Outcome(
    val copyKey: String,
    val suggestion: String,
    val titleLength: Int,
    val spineWidth: Int,
    val fontSize: Int,
    val stage: Spineblank2Stage,
)

/**
 * 空态裁决只读快照。
 *
 * @param title 送检书名原文
 * @param spineWidth 送检书脊宽度整数像素
 * @param fontSize 送检字号整数像素
 * @param outcome 文案键、建议与状态
 * @param reason 判定说明；就绪为空串
 */
data class Spineblank2State(
    val title: String,
    val spineWidth: Int,
    val fontSize: Int,
    val outcome: Spineblank2Outcome,
    val reason: String,
)

/**
 * 空态事件封闭集合。
 *
 * 呈现层只把「送检一次 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [Spineblank2Host]，外部不得就地改快照。
 */
sealed interface Spineblank2Event {

    /** 按书名、书脊宽度、字号裁决一次；nowMs 为注入时间戳，Host 不读系统钟。 */
    data class Assess(
        val title: String,
        val spineWidth: Int,
        val fontSize: Int,
        val nowMs: Long,
    ) : Spineblank2Event

    /** 复位：清空裁决结果；累计统计不清零。 */
    data object Reset : Spineblank2Event
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class Spineblank2Mark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Spineblank2Stage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
