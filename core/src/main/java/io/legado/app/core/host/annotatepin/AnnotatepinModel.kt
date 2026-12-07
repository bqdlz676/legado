package io.legado.app.core.host.annotatepin

/**
 * 标注定位状态机模型（正文 · 偏移落段）。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的定位结果与状态枚举，不引用其他 host 包。
 */

/**
 * 定位结果：偏移所落段落序号与段内行内位置。
 *
 * @property paragraphIndex 段落全量下标（从 0 起）。
 * @property lineOffset 段内行内偏移（从 0 起）。
 */
data class PinPoint(
    val paragraphIndex: Int,
    val lineOffset: Int,
)

/**
 * 定位快照（不可变，外部只读）。
 *
 * @property point 最近一次定位结果；Empty / Failed 态下为 [PinPoint](0, 0) 哨兵，不做 null 兜底。
 * @property paragraphCount 本次正文参与定位的段落总数。
 * @property sourceLength 本次正文拼接后的总字符数。
 */
data class PinState(
    val point: PinPoint,
    val paragraphCount: Int,
    val sourceLength: Int,
)

/** 事件封闭集合：视觉侧发动作，定位规则收口在 [AnnotatepinHost]。 */
sealed interface PinEvent {
    /** 在给定段落正文上定位偏移；段落按出现顺序，偏移按拼接字符计。 */
    data class Locate(val paragraphs: List<String>, val offset: Int) : PinEvent

    /** 正文缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : PinEvent

    /** 复位：清空定位结果。 */
    data object Reset : PinEvent
}

/** 本包内收口标记。[PLAIN] 命中段内；[CLAMPED] 越界已钳制；[INVALID] 请求非法；[DEGRADED] 数据经降级处置。 */
enum class PinVerdict { PLAIN, CLAMPED, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 命中段内；[Degraded] 越界已钳制；[Empty] 零段落正文；[Failed] 正文缺失。
 */
enum class PinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
