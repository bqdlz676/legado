package io.legado.app.core.host.excerpttrim

/**
 * 摘录清洗模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的清洗结果与事件，不引用其他 host 包）。
 */

/**
 * 一次清洗的只读结果：清洗后文本、累计改动数、保留行数、回执时刻。
 *
 * @property cleaned 去多余空行、统一省略号、去首尾空白后的文本。
 * @property changes 本次清洗累计修正处数（首尾空白 / 多余空行 / 省略号各计一次）。
 * @property lineCount 清洗后保留的文本行数。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class TrimmedState(
    val cleaned: String,
    val changes: Int,
    val lineCount: Int,
    val nowMs: Long,
)

/**
 * 摘录清洗状态机输入事件封闭集合。
 *
 * 视觉层只把原始摘录翻译成这些事件；清洗口径与改动计数收口在
 * [ExcerpttrimHost]，渲染层不得自行改文本。
 */
sealed interface TrimEvent {

    /** 上报一段待清洗摘录。 */
    data class Report(
        val raw: String,
        val nowMs: Long,
    ) : TrimEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TrimEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TrimStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
