package io.legado.app.core.host.spinetik

/**
 * 刻字进度裁决只读快照。
 *
 * @param carvedCount 已刻字数（整数，向下取整）
 * @param strokeWidth 当前字描边宽度（整数像素）
 * @param goldRatio 金字亮起比例 0–1000
 * @param currentIndex 正在刻的字下标；无在刻字为 -1
 * @param copyKey 呈现层取用的文案键
 * @param suggestion 对应建议；刻满态为空串，不用 null 兜底
 * @param stage 裁决后的宿主显式四态
 */
data class SpinetikOutcome(
    val carvedCount: Int,
    val strokeWidth: Int,
    val goldRatio: Int,
    val currentIndex: Int,
    val copyKey: String,
    val suggestion: String,
    val stage: SpinetikStage,
)

/**
 * 刻字进度只读快照。
 *
 * @param progress 送检进度 0–1000
 * @param totalGlyphs 送检刻字字册总字数
 * @param outcome 已刻字数、描边、亮起比例与状态
 * @param reason 判定说明；刻满为空串
 */
data class SpinetikState(
    val progress: Int,
    val totalGlyphs: Int,
    val outcome: SpinetikOutcome,
    val reason: String,
)

/**
 * 刻字事件封闭集合。
 *
 * 呈现层只把「推进一次 / 复位」翻译成这些事件；进度口径全部收口在
 * [SpinetikHost]，外部不得就地改快照。
 */
sealed interface SpinetikEvent {

    /** 按进度与字册字数裁决一次；nowMs 为注入时间戳，Host 不读系统钟。 */
    data class Assess(
        val progress: Int,
        val totalGlyphs: Int,
        val nowMs: Long,
    ) : SpinetikEvent

    /** 复位：清空刻字结果；累计统计不清零。 */
    data object Reset : SpinetikEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpinetikMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpinetikStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
